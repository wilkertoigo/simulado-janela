/**
 * Janela do Simulado — servidor minimo (sem dependencias) que publica o estado
 * da simulacao para o app Android na mesma rede (ver contrato v1).
 *
 * Le um timeline_2d.json ja gerado (nao roda a simulacao, nao abre o Godot).
 *
 * Uso:
 *   npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8090
 *   npx tsx tools/servidor_janela.ts --arquivo output/timeline_2d.json
 *
 * Rotas:
 *   GET /                  texto com o resumo e as rotas
 *   GET /meta              cenario, tamanho, zonas e total de quadros
 *   GET /frame?i=N         quadro N (0..total-1)
 *   GET /frames            {total}
 */
import * as fs from "fs";
import * as path from "path";
import * as http from "http";

interface Arg {
  host: string;
  port: number;
  arquivo: string;
}

function lerArgs(argv: string[]): Arg {
  let host = "127.0.0.1";
  let port = 8090;
  let arquivo = path.resolve(process.cwd(), "output", "timeline_2d.json");
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const valor = (): string => {
      const v = argv[i + 1];
      if (!v) throw new Error(`argumento ${a} exige um valor`);
      i++;
      return v;
    };
    if (a === "--host") host = valor();
    else if (a === "--port") port = Number.parseInt(valor(), 10);
    else if (a === "--arquivo") arquivo = path.resolve(valor());
    else if (a === "--help" || a === "-h") {
      console.log("Uso: tsx tools/servidor_janela.ts [--host IP] [--port N] [--arquivo CAMINHO]");
      process.exit(0);
    } else throw new Error(`argumento desconhecido: ${a}`);
  }
  if (!Number.isFinite(port) || port < 1) throw new Error("--port invalido");
  return { host, port, arquivo };
}

interface Timeline {
  meta: Record<string, unknown> & { zonas: unknown[] };
  frames: unknown[];
  eventos: unknown[];
}

function carregar(caminho: string): Timeline {
  const bruto = JSON.parse(fs.readFileSync(caminho, "utf-8")) as Timeline;
  if (!bruto.meta || !Array.isArray(bruto.frames)) {
    throw new Error(`arquivo sem meta/frames: ${caminho}`);
  }
  return bruto;
}

function responder(res: http.ServerResponse, codigo: number, tipo: string, corpo: string): void {
  res.writeHead(codigo, {
    "Content-Type": tipo,
    "Access-Control-Allow-Origin": "*",
    "Cache-Control": "no-store",
  });
  res.end(corpo);
}

function main(): void {
  const args = lerArgs(process.argv.slice(2));
  const timeline = carregar(args.arquivo);
  const meta = timeline.meta as Record<string, unknown>;
  const total = timeline.frames.length;

  const resumo: Record<string, unknown> = {
    cenario: meta.cenario,
    cenarioId: meta.cenarioId,
    seed: meta.seed,
    largura: meta.largura,
    altura: meta.altura,
    duracaoSimulada: meta.duracaoSimulada,
    zonaSegura: meta.zonaSegura,
    zonaRisco: meta.zonaRisco,
    zonas: meta.zonas,
    totalFrames: total,
  };

  const servidor = http.createServer((req, res) => {
    const url = new URL(req.url ?? "/", `http://${args.host}:${args.port}`);
    if (url.pathname === "/") {
      responder(res, 200, "text/plain; charset=utf-8",
        `Janela do Simulado\ncenario: ${meta.cenario} (seed ${meta.seed})\n` +
        `mundo: ${meta.largura}x${meta.altura}\nquadros: ${total}\n\n` +
        `GET /meta\nGET /frames\nGET /frame?i=N\n`);
      return;
    }
    if (url.pathname === "/meta") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify(resumo));
      return;
    }
    if (url.pathname === "/frames") {
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify({ total }));
      return;
    }
    if (url.pathname === "/frame") {
      const i = Number.parseInt(url.searchParams.get("i") ?? "", 10);
      if (!Number.isFinite(i) || i < 0 || i >= total) {
        responder(res, 400, "application/json; charset=utf-8", JSON.stringify({ erro: "indice invalido" }));
        return;
      }
      responder(res, 200, "application/json; charset=utf-8", JSON.stringify(timeline.frames[i]));
      return;
    }
    responder(res, 404, "application/json; charset=utf-8", JSON.stringify({ erro: "rota desconhecida" }));
  });

  servidor.listen(args.port, args.host, () => {
    console.log(`Janela do Simulado: http://${args.host}:${args.port}`);
    console.log(`Arquivo: ${args.arquivo}`);
    console.log(`Quadros: ${total} | Mundo: ${meta.largura}x${meta.altura}`);
    console.log("Ctrl+C para parar.");
  });
}

main();
