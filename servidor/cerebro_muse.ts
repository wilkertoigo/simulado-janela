/**
 * Cerebro do protagonista: chama o opencode no terminal com o modelo
 * opencode/muse-ember-1.1-free (agente plan, so leitura) e devolve a decisao.
 *
 * Nao usa rede externa direta nem chave: usa o opencode que ja esta logado.
 * Roda em pasta temporaria, com stdin fechado, e exige JSON na resposta.
 */
import { spawn } from "child_process";
import * as os from "os";

export interface Situacao {
  x: number;
  y: number;
  bioma: string;
  fome: number;
  sede: number;
  energia: number;
  inventario: Record<string, number>;
  perto: string[];
  animais: string[];
  passo: number;
}

export interface Decisao {
  acao: string;
  alvo_x: number;
  alvo_y: number;
  motivo: string;
}

const MODELO = "opencode/muse-ember-1.1-free";
const ACESSO = ["ir", "coletar_madeira", "colher_fruta", "beber", "comer", "dormir", "explorar"];

function montarPrompt(s: Situacao): string {
  return [
    "Voce e o protagonista de um mundo de blocos. Escolha a proxima acao.",
    "Responda SOMENTE com um JSON, sem texto antes ou depois, no formato:",
    '{"acao":"ir|coletar_madeira|colher_fruta|beber|comer|dormir|explorar","alvo_x":numero,"alvo_y":numero,"motivo":"uma frase curta"}',
    "",
    `Situacao: posicao (${s.x.toFixed(1)}, ${s.y.toFixed(1)}) no bioma ${s.bioma}.`,
    `Fome ${s.fome.toFixed(0)} de 100. Sede ${s.sede.toFixed(0)} de 100. Energia ${s.energia.toFixed(0)} de 100.`,
    `Inventario: ${JSON.stringify(s.inventario)}.`,
    `Perto de voce: ${s.perto.slice(0, 8).join("; ") || "nada"}.`,
    `Animais por perto: ${s.animais.slice(0, 5).join(", ") || "nenhum"}.`,
    `Regra: fome acima de 60 pede comida, sede acima de 60 pede agua, energia abaixo de 30 pede dormir.`,
    `O mapa tem 256x144. Use coordenadas inteiras dentro desse intervalo.`,
  ].join("\n");
}

/** Extrai o primeiro objeto JSON da saida do modelo. */
export function extrairJson(texto: string): Record<string, unknown> | null {
  const inicio = texto.indexOf("{");
  const fim = texto.lastIndexOf("}");
  if (inicio < 0 || fim <= inicio) return null;
  const bruto = texto.slice(inicio, fim + 1);
  try {
    return JSON.parse(bruto) as Record<string, unknown>;
  } catch {
    return null;
  }
}

export function decidir(s: Situacao, tempoLimiteMs = 90000): Promise<Decisao | null> {
  return new Promise((resolve) => {
    const prompt = montarPrompt(s);
    const filho = spawn(
      "opencode",
      ["run", "--agent", "plan", "-m", MODELO, prompt],
      { cwd: os.tmpdir(), stdio: ["ignore", "pipe", "pipe"] },
    );
    let saida = "";
    let erro = "";
    const limite = setTimeout(() => {
      filho.kill("SIGKILL");
      resolve(null);
    }, tempoLimiteMs);

    filho.stdout.on("data", (b: Buffer) => { saida += b.toString(); });
    filho.stderr.on("data", (b: Buffer) => { erro += b.toString(); });
    filho.on("error", () => {
      clearTimeout(limite);
      resolve(null);
    });
    filho.on("close", () => {
      clearTimeout(limite);
      const json = extrairJson(saida);
      if (!json) {
        if (erro.trim()) console.error("[cerebro] erro:", erro.trim().slice(0, 200));
        resolve(null);
        return;
      }
      const acao = String(json.acao ?? "explorar");
      const alvoX = Number(json.alvo_x);
      const alvoY = Number(json.alvo_y);
      resolve({
        acao: ACESSO.includes(acao) ? acao : "explorar",
        alvo_x: Number.isFinite(alvoX) ? alvoX : s.x,
        alvo_y: Number.isFinite(alvoY) ? alvoY : s.y,
        motivo: String(json.motivo ?? ""),
      });
    });
  });
}
