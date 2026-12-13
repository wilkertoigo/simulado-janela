/**
 * Janela do Simulado — servidor minimo (sem dependencias) que publica o mundo
 * real do PC para o app Android na mesma rede.
 *
 * Dados servidos (os mesmos que o Godot desenha, sem abrir o Godot):
 *   godot/data/map.json     -> biomas 256x144 e rios
 *   godot/data/atlas.png    -> atlas de tiles 16px
 *   godot/data/f_events.jsonl -> eventos do mundo vivo (protagonista e animais)
 *
 * Uso:
 *   npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8090
 *
 * Rotas:
 *   GET /            texto com o resumo
 *   GET /mapa        {largura, altura, biomas, rio}
 *   GET /atlas       atlas.png
 *   GET /total       {total}
 *   GET /quadro?i=N  atores no tick do quadro N
 */
import * as fs from "fs";
import * as path from "path";
import * as http from "http";

interface Args {
  host: string;
  port: number;
  mapa: string;
  atlas: string;
  eventos: string;
}

interface EventoMundo {
  tick: number;
  ator: string;
  acao: string;
  objeto: string;
  x: number;
  y: number;
  direcao?: number;
}

interface Ator {
  id: string;
  x: number;
  y: number;
  acao: string;
  objeto: string;
  direcao: number;
}

interface Quadro {
  tick: number;
  atores: Ator[];
}

function lerArgs(argv: string[]): Args {
  const raiz = process.cwd();
  const padrao = (p: string): string => path.resolve(raiz, p);
  const a: Args = {
    host: "127.0.0.1",
    port: 8090,
    mapa: padrao("godot/data/map.json"),
    atlas: padrao("godot/data/atlas.png"),
    eventos: padrao("godot/data/f_events.jsonl"),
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
    else if (chave === "--mapa") a.mapa = padrao(valor());
    else if (chave === "--atlas") a.atlas = padrao(valor());
    else if (chave === "--eventos") a.eventos = padrao(valor());
    else if (chave === "--help" || chave === "-h") {
      console.log("Uso: tsx tools/servidor_janela.ts [--host IP] [--port N] [--mapa F] [--atlas F] [--eventos F]");
      process.exit(0);
    } else throw new Error(`argumento desconhecido: ${chave}`);
  }
  if (!Number.isFinite(a.port) || a.port < 1) throw new Error("--port invalido");
  return a;
}

function lerMapa(caminho: string): { largura: number; altura: number; biomas: number[]; rio: number[] } {
  const m = JSON.parse(fs.readFileSync(caminho, "utf-8")) as {
    largura: number; altura: number; biomas: number[]; rio: number[] | boolean[];
  };
  if (!m || !Array.isArray(m.biomas)) throw new Error(`mapa invalido: ${caminho}`);
  const rio = (m.rio ?? []).map((v) => (v ? 1 : 0));
  return { largura: m.largura, altura: m.altura, biomas: m.biomas, rio };
}

/** Agrupa os eventos por tick e guarda a ultima posicao conhecida de cada ator. */
function montarQuadros(caminho: string): Quadro[] {
  const texto = fs.readFileSync(caminho, "utf-8");
  const eventos: EventoMundo[] = [];
  for (const linha of texto.split("\n")) {
    const l = linha.trim();
    if (!l) continue;
    try {
      eventos.push(JSON.parse(l) as EventoMundo);
    } catch {
      // linha quebrada: ignora
    }
  }
  eventos.sort((a, b) => a.tick - b.tick);

  const quadros: Quadro[] = [];
  const posicoes = new Map<string, Ator>();
  let i = 0;
  while (i < eventos.length) {
    const tick = eventos[i].tick;
    while (i < eventos.length && eventos[i].tick === tick) {
      const e = eventos[i];
      posicoes.set(e.ator, {
        id: e.ator,
        x: e.x,
        y: e.y,
        acao: e.acao,
        objeto: e.objeto,
        direcao: e.direcao ?? 1,
      });
      i++;
    }
    quadros.push({ tick, atores: Array.from(posicoes.values()) });
  }
  return quadros;
}

function responder(res: http.ServerResponse, codigo: number, tipo: string, corpo: string | Buffer): void {
  res.writeHead(codigo, {
    "Content-Type": tipo,
    "Access-Control-Allow-Origin": "*",
    "Cache-Control": "no-store",
  });
  res.end(corpo);
}

function main(): void {
  const args = lerArgs(process.argv.slice(2));
  const mapa = lerMapa(args.mapa);
  const quadros = montarQuadros(args.eventos);
  const atlas = fs.readFileSync(args.atlas);
  const total = quadros.length;

  const servidor = http.createServer((req, res) => {
    const url = new URL(req.url ?? "/", `http://${args.host}:${args.port}`);
    if (url.pathname === "/") {
      responder(res, 200, "text/plain; charset=utf-8",
        `Janela do Simulado\nmundo: ${mapa.largura}x${mapa.altura} biomas\n` +
        `quadros: ${total}\natlas: ${atlas.length} bytes\n\n` +
        `GET /mapa\nGET /atlas\nGET /total\nGET /quadro?i=N\n`);
      return;
    }
    if (url.pathname === "/mapa") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify(mapa));
      return;
    }
    if (url.pathname === "/atlas") {
      responder(res, 200, "image/png", atlas);
      return;
    }
    if (url.pathname === "/total") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify({ total }));
      return;
    }
    if (url.pathname === "/quadro") {
      const i = Number.parseInt(url.searchParams.get("i") ?? "", 10);
      if (!Number.isFinite(i) || i < 0 || i >= total) {
        responder(res, 400, "application/json; charset=utf-8", JSON.stringify({ erro: "indice invalido" }));
        return;
      }
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify(quadros[i]));
      return;
    }
    responder(res, 404, "application/json; charset=utf-8", JSON.stringify({ erro: "rota desconhecida" }));
  });

  servidor.listen(args.port, args.host, () => {
    console.log(`Janela do Simulado: http://${args.host}:${args.port}`);
    console.log(`Mapa: ${args.mapa} (${mapa.largura}x${mapa.altura})`);
    console.log(`Eventos: ${args.eventos} -> ${total} quadros`);
    console.log("Ctrl+C para parar.");
  });
}

main();
