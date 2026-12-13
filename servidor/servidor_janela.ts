/**
 * Janela do Simulado — servidor minimo (sem dependencias) que publica o mundo
 * do PC para o app Android na mesma rede, em modo gravacao (timeline).
 *
 * Dados: godot/data/map.json, godot/data/atlas.png e godot/data/f_events.jsonl.
 * Nao abre o Godot nem roda a simulacao.
 *
 * Uso:
 *   npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8091
 *
 * Rotas: /mapa /atlas /objetos /total /quadro?i=N
 */
import * as fs from "fs";
import * as path from "path";
import * as http from "http";
import { lerMapa, lerEventos, montarObjetos, montarQuadros } from "./cena_comum";

interface Args {
  host: string;
  port: number;
  mapa: string;
  atlas: string;
  eventos: string;
}

function lerArgs(argv: string[]): Args {
  const raiz = process.cwd();
  const p = (v: string): string => path.resolve(raiz, v);
  const a: Args = {
    host: "127.0.0.1",
    port: 8091,
    mapa: p("godot/data/map.json"),
    atlas: p("godot/data/atlas.png"),
    eventos: p("godot/data/f_events.jsonl"),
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
    else if (chave === "--help" || chave === "-h") {
      console.log("Uso: tsx tools/servidor_janela.ts [--host IP] [--port N] [--mapa F] [--atlas F] [--eventos F]");
      process.exit(0);
    } else throw new Error(`argumento desconhecido: ${chave}`);
  }
  if (!Number.isFinite(a.port) || a.port < 1) throw new Error("--port invalido");
  return a;
}

function responder(res: http.ServerResponse, codigo: number, tipo: string, corpo: string | Buffer): void {
  res.writeHead(codigo, { "Content-Type": tipo, "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" });
  res.end(corpo);
}

function main(): void {
  const args = lerArgs(process.argv.slice(2));
  const mapa = lerMapa(args.mapa);
  const eventos = lerEventos(args.eventos);
  const quadros = montarQuadros(eventos);
  const objetos = montarObjetos(mapa, eventos);
  const atlas = fs.readFileSync(args.atlas);
  const total = quadros.length;

  const servidor = http.createServer((req, res) => {
    const url = new URL(req.url ?? "/", `http://${args.host}:${args.port}`);
    if (url.pathname === "/mapa") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify(mapa));
      return;
    }
    if (url.pathname === "/atlas") {
      responder(res, 200, "image/png", atlas);
      return;
    }
    if (url.pathname === "/objetos") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify({ objetos }));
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
    responder(res, 200, "text/plain; charset=utf-8",
      `Janela do Simulado (gravacao)\nmundo: ${mapa.largura}x${mapa.altura}\n` +
      `quadros: ${total}\nobjetos: ${objetos.length}\natlas: ${atlas.length} bytes\n\n` +
      `GET /mapa\nGET /atlas\nGET /objetos\nGET /total\nGET /quadro?i=N\n`);
  });

  servidor.listen(args.port, args.host, () => {
    console.log(`Janela (gravacao): http://${args.host}:${args.port}`);
    console.log(`Quadros: ${total} | Mundo: ${mapa.largura}x${mapa.altura} | Objetos: ${objetos.length}`);
  });
}

main();
