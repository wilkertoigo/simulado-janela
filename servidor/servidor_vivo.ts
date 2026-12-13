/**
 * Mundo ao vivo do Simulado com o protagonista controlado por LLM.
 *
 * - Desenha o mesmo mapa e cenario do Godot (mapa, atlas, objetos).
 * - O protagonista recebe ordens do opencode (modelo opencode/muse-ember-1.1-free).
 *   Enquanto o modelo pensa, ele continua andando para o alvo atual.
 * - Animais andam sozinhos pelo mapa.
 *
 * Uso:
 *   npx tsx tools/servidor_vivo.ts --host 192.168.1.12 --port 8090
 *
 * Rotas: /mapa /atlas /objetos /total /quadro /sprites.png /sprites.json
 */
import * as fs from "fs";
import * as path from "path";
import * as http from "http";
import { lerMapa, lerEventos, montarObjetos, type Mapa, type Objeto } from "./cena_comum";
import { decidir, type Decisao, type Situacao } from "./cerebro_muse";

interface Args {
  host: string;
  port: number;
  mapa: string;
  atlas: string;
  eventos: string;
  semLlm: boolean;
}

const NOMES_BIOMA = [
  "oceano fundo", "oceano raso", "praia", "planicie", "floresta",
  "deserto", "colina", "montanha", "neve",
];

const NOMES_ANIMAL = ["Veado", "Coelho", "Cabra"];

/** Folha de sprites do Muse (lida do disco a cada pedido, sem cache). */
const PASTA_SPRITES = path.resolve(process.cwd(), "sprites_muse");

function lerArgs(argv: string[]): Args {
  const raiz = process.cwd();
  const p = (v: string): string => path.resolve(raiz, v);
  const a: Args = {
    host: "127.0.0.1",
    port: 8090,
    mapa: p("godot/data/map.json"),
    atlas: p("godot/data/atlas.png"),
    eventos: p("godot/data/f_events.jsonl"),
    semLlm: false,
  };
  for (let i = 0; i < argv.length; i++) {
    const chave = argv[i];
    const valor = (): string => {
      const v = argv[i + 1];
      if (!v) throw new Error(`argumento ${chave} exige um valor`);
      i++;
      return v;
    };
    if (chave === "--host") a.host = valor();
    else if (chave === "--port") a.port = Number.parseInt(valor(), 10);
    else if (chave === "--mapa") a.mapa = p(valor());
    else if (chave === "--atlas") a.atlas = p(valor());
    else if (chave === "--eventos") a.eventos = p(valor());
    else if (chave === "--sem-llm") a.semLlm = true;
    else if (chave === "--help" || chave === "-h") {
      console.log("Uso: tsx tools/servidor_vivo.ts [--host IP] [--port N] [--sem-llm]");
      process.exit(0);
    } else throw new Error(`argumento desconhecido: ${chave}`);
  }
  return a;
}

interface Animal {
  id: string;
  x: number;
  y: number;
  dir: number;
  acao: string;
  espera: number;
}

interface Protagonista {
  x: number;
  y: number;
  dir: number;
  fome: number;
  sede: number;
  energia: number;
  inventario: Record<string, number>;
  acao: string;
  objeto: string;
  alvo: { x: number; y: number } | null;
  decidindo: boolean;
  motivo: string;
  agindo: number;
}

function biomaEm(mapa: Mapa, x: number, y: number): number {
  const tx = Math.max(0, Math.min(mapa.largura - 1, Math.floor(x)));
  const ty = Math.max(0, Math.min(mapa.altura - 1, Math.floor(y)));
  return mapa.biomas[ty * mapa.largura + tx];
}

function passo(mapa: Mapa, x: number, y: number, alvo: { x: number; y: number }, v: number): { x: number; y: number; dir: number } {
  const dx = alvo.x - x;
  const dy = alvo.y - y;
  const d = Math.hypot(dx, dy);
  if (d < 0.001) return { x, y, dir: 1 };
  const dir = dx >= 0 ? 1 : -1;
  // tenta a linha reta e, se a frente for agua, desvia para os lados
  const tentativas = [0, 0.6, -0.6, 1.2, -1.2, 1.7, -1.7];
  for (const giro of tentativas) {
    const ang = Math.atan2(dy, dx) + giro;
    const nx = x + Math.cos(ang) * Math.min(v, d);
    const ny = y + Math.sin(ang) * Math.min(v, d);
    if (biomaEm(mapa, nx, ny) >= 2) return { x: nx, y: ny, dir };
  }
  return { x, y, dir };
}

/** Terra mais perto de um ponto (para o herói nunca nascer na agua). */
function terraPerto(mapa: Mapa, x: number, y: number): { x: number; y: number } {
  let melhor = { x, y };
  let melhorD = 1e18;
  for (let ty = Math.max(0, Math.floor(y) - 25); ty < Math.min(mapa.altura, Math.floor(y) + 26); ty++) {
    for (let tx = Math.max(0, Math.floor(x) - 25); tx < Math.min(mapa.largura, Math.floor(x) + 26); tx++) {
      if (mapa.biomas[ty * mapa.largura + tx] < 2) continue;
      const d = Math.hypot(tx + 0.5 - x, ty + 0.5 - y);
      if (d < melhorD) { melhorD = d; melhor = { x: tx + 0.5, y: ty + 0.5 }; }
    }
  }
  return melhor;
}

/** Simbolo igual ao que o Godot colhe: arvore, arbusto, pedra. */
function acharAlvo(mapa: Mapa, objetos: Objeto[], acao: string, x: number, y: number): { x: number; y: number } | null {
  const tipo = acao === "coletar_madeira" ? "tree" : acao === "colher_fruta" ? "bush" : null;
  if (!tipo) return null;
  let melhor: { x: number; y: number } | null = null;
  let melhorD = 1e18;
  for (const o of objetos) {
    if (o.k !== tipo) continue;
    const d = Math.hypot(o.x - x, o.y - y);
    if (d < melhorD) { melhorD = d; melhor = { x: o.x, y: o.y }; }
  }
  return melhor;
}

function acharAgua(mapa: Mapa, objetos: Objeto[], x: number, y: number): { x: number; y: number } | null {
  let melhor: { x: number; y: number } | null = null;
  let melhorD = 1e18;
  for (let ty = Math.max(0, Math.floor(y) - 20); ty < Math.min(mapa.altura, Math.floor(y) + 21); ty++) {
    for (let tx = Math.max(0, Math.floor(x) - 20); tx < Math.min(mapa.largura, Math.floor(x) + 21); tx++) {
      if (mapa.rio[ty * mapa.largura + tx] === 1 || mapa.biomas[ty * mapa.largura + tx] === 1) {
        const d = Math.hypot(tx - x, ty - y);
        if (d < melhorD) { melhorD = d; melhor = { x: tx + 0.5, y: ty + 0.5 }; }
      }
    }
  }
  return melhor;
}

function main(): void {
  const args = lerArgs(process.argv.slice(2));
  const mapa = lerMapa(args.mapa);
  const objetos = montarObjetos(mapa, lerEventos(args.eventos));
  const atlas = fs.readFileSync(args.atlas);

  const inicio = terraPerto(mapa, 121.5, 63.5);
  const heroi: Protagonista = {
    x: inicio.x, y: inicio.y, dir: 1,
    fome: 20, sede: 20, energia: 90,
    inventario: { madeira: 0, fruta: 0, pedra: 0 },
    acao: "parado", objeto: "chao",
    alvo: null, decidindo: false, motivo: "acordou na margem", agindo: 0,
  };

  const animais: Animal[] = NOMES_ANIMAL.map((nome, i) => ({
    id: nome,
    x: 118 + i * 3,
    y: 66 + (i % 2) * 2,
    dir: 1,
    acao: "mover",
    espera: 0,
  }));

  let tick = 0;
  let semente = 42;
  const aleatorio = (): number => {
    semente = (Math.imul(semente, 1664525) + 1013904223) >>> 0;
    return semente / 4294967296;
  };

  function pensar(): void {
    if (args.semLlm || heroi.decidindo) return;
    heroi.decidindo = true;
    const perto: string[] = [];
    for (const o of objetos) {
      const d = Math.hypot(o.x - heroi.x, o.y - heroi.y);
      if (d < 14) perto.push(`${o.k} em (${o.x.toFixed(0)},${o.y.toFixed(0)}) a ${d.toFixed(0)} tiles`);
    }
    const situacao: Situacao = {
      x: heroi.x, y: heroi.y,
      bioma: NOMES_BIOMA[biomaEm(mapa, heroi.x, heroi.y)] ?? "?",
      fome: heroi.fome, sede: heroi.sede, energia: heroi.energia,
      inventario: heroi.inventario,
      perto,
      animais: animais.filter((a) => Math.hypot(a.x - heroi.x, a.y - heroi.y) < 18).map((a) => a.id),
      passo: tick,
    };
    console.log(`[tick ${tick}] pensando...`);
    decidir(situacao).then((d: Decisao | null) => {
      heroi.decidindo = false;
      if (!d) {
        heroi.motivo = "o modelo nao respondeu; sigo explorando";
        heroi.acao = "explorar";
        heroi.alvo = { x: 20 + aleatorio() * 210, y: 20 + aleatorio() * 100 };
        return;
      }
      heroi.acao = d.acao;
      heroi.motivo = d.motivo || d.acao;
      if (d.acao === "beber") heroi.alvo = acharAgua(mapa, objetos, heroi.x, heroi.y) ?? { x: d.alvo_x, y: d.alvo_y };
      else if (d.acao === "coletar_madeira" || d.acao === "colher_fruta") {
        heroi.alvo = acharAlvo(mapa, objetos, d.acao, heroi.x, heroi.y) ?? { x: d.alvo_x, y: d.alvo_y };
      } else if (d.acao === "dormir") heroi.alvo = null;
      else heroi.alvo = { x: Math.max(0, Math.min(255, d.alvo_x)), y: Math.max(0, Math.min(143, d.alvo_y)) };
      console.log(`[tick ${tick}] decisao: ${d.acao} -> (${d.alvo_x.toFixed(0)},${d.alvo_y.toFixed(0)}) motivo: ${d.motivo}`);
    }).catch(() => {
      heroi.decidindo = false;
    });
  }

  function passoMundo(): void {
    tick++;

    // necessidades sobem com o tempo
    heroi.fome = Math.min(100, heroi.fome + 0.06);
    heroi.sede = Math.min(100, heroi.sede + 0.08);
    heroi.energia = Math.max(0, heroi.energia - 0.04);

    if (heroi.agindo > 0) {
      heroi.agindo--;
      if (heroi.agindo === 0) {
        heroi.acao = "parado";
        heroi.objeto = "chao";
        heroi.alvo = null;
      }
    } else if (heroi.alvo) {
      const d = Math.hypot(heroi.alvo.x - heroi.x, heroi.alvo.y - heroi.y);
      if (d <= 0.8) {
        heroi.objeto = heroi.acao;
        heroi.agindo = 14;
        if (heroi.acao === "coletar_madeira") heroi.inventario.madeira = (heroi.inventario.madeira ?? 0) + 1;
        else if (heroi.acao === "colher_fruta") heroi.inventario.fruta = (heroi.inventario.fruta ?? 0) + 1;
        else if (heroi.acao === "beber") heroi.sede = 0;
        else if (heroi.acao === "comer") {
          if ((heroi.inventario.fruta ?? 0) > 0) {
            heroi.inventario.fruta -= 1;
            heroi.fome = 0;
          }
        }
      } else {
        const r = passo(mapa, heroi.x, heroi.y, heroi.alvo, 0.42);
        heroi.x = r.x;
        heroi.y = r.y;
        heroi.dir = r.dir;
      }
    } else if (heroi.acao === "dormir") {
      heroi.energia = Math.min(100, heroi.energia + 0.6);
      if (heroi.energia >= 100) {
        heroi.acao = "parado";
        heroi.motivo = "acordei";
      }
    }

    // pede decisao nova quando esta livre, sem alvo, ou a cada 60 ticks
    if (!heroi.alvo && !heroi.decidindo && heroi.agindo === 0 && (tick % 60 === 0 || heroi.acao === "parado")) {
      pensar();
    }

    for (const a of animais) {
      if (a.espera > 0) { a.espera--; continue; }
      if (aleatorio() < 0.02) {
        a.dir = aleatorio() < 0.5 ? -1 : 1;
        a.espera = 20 + Math.floor(aleatorio() * 40);
      }
      const nx = a.x + a.dir * 0.06;
      if (biomaEm(mapa, nx, a.y) >= 2) a.x = nx;
      else a.dir = -a.dir;
      if (aleatorio() < 0.01) a.y += aleatorio() < 0.5 ? -0.5 : 0.5;
      a.y = Math.max(1, Math.min(mapa.altura - 2, a.y));
    }
  }

  setInterval(passoMundo, 120);

  const responder = (res: http.ServerResponse, tipo: string, corpo: string | Buffer): void => {
    res.writeHead(200, { "Content-Type": tipo, "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" });
    res.end(corpo);
  };

  const servidor = http.createServer((req, res) => {
    const url = new URL(req.url ?? "/", `http://${args.host}:${args.port}`);
    if (url.pathname === "/mapa") {
      responder(res, "application/json; charset=utf-8", JSON.stringify(mapa));
      return;
    }
    if (url.pathname === "/atlas") {
      responder(res, "image/png", atlas);
      return;
    }
    if (url.pathname === "/sprites.png" || url.pathname === "/sprites.json") {
      const nome = url.pathname === "/sprites.png" ? "sprites.png" : "sprites.json";
      const arquivo = path.join(PASTA_SPRITES, nome);
      if (!fs.existsSync(arquivo)) {
        res.writeHead(404, { "Content-Type": "application/json; charset=utf-8", "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" });
        res.end(JSON.stringify({ erro: `${nome} ainda nao existe em sprites_muse/` }));
        return;
      }
      const corpo = fs.readFileSync(arquivo);
      responder(res, nome.endsWith(".png") ? "image/png" : "application/json; charset=utf-8", corpo);
      return;
    }
    if (url.pathname === "/objetos") {
      responder(res, "application/json; charset=utf-8", JSON.stringify({ objetos }));
      return;
    }
    if (url.pathname === "/total") {
      responder(res, "application/json; charset=utf-8", JSON.stringify({ total: 0, vivo: true }));
      return;
    }
    if (url.pathname === "/quadro") {
      const atores = [
        { id: "Protagonista", x: heroi.x, y: heroi.y, acao: heroi.acao, objeto: heroi.objeto, direcao: heroi.dir },
        ...animais.map((a) => ({ id: a.id, x: a.x, y: a.y, acao: "mover", objeto: "margem", direcao: a.dir })),
      ];
      responder(res, "application/json; charset=utf-8", JSON.stringify({
        tick,
        vivo: true,
        atores,
        mente: {
          acao: heroi.acao,
          motivo: heroi.motivo,
          pensando: heroi.decidindo,
          fome: Math.round(heroi.fome),
          sede: Math.round(heroi.sede),
          energia: Math.round(heroi.energia),
          inventario: heroi.inventario,
        },
      }));
      return;
    }
    responder(res, "text/plain; charset=utf-8",
      `Mundo ao vivo\nmundo: ${mapa.largura}x${mapa.altura}\nobjetos: ${objetos.length}\n` +
      `modelo: opencode/muse-ember-1.1-free${args.semLlm ? " (desligado)" : ""}\n\n` +
      `GET /mapa\nGET /atlas\nGET /objetos\nGET /total\nGET /quadro\nGET /sprites.png\nGET /sprites.json\n`);
  });

  servidor.listen(args.port, args.host, () => {
    console.log(`Mundo ao vivo: http://${args.host}:${args.port}`);
    console.log(`Objetos: ${objetos.length} | LLM: ${args.semLlm ? "desligado" : "opencode/muse-ember-1.1-free"}`);
    if (!args.semLlm) setTimeout(pensar, 1500);
  });
}

main();
