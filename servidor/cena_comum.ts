/**
 * Cena do Simulado: leitura do mapa, dos eventos e montagem do cenario.
 * Regras copiadas do Godot (f_stage.gd) para o app mostrar o mesmo mundo.
 */
import * as fs from "fs";

export interface Mapa {
  largura: number;
  altura: number;
  biomas: number[];
  rio: number[];
}

export interface EventoMundo {
  tick: number;
  ator: string;
  acao: string;
  objeto: string;
  x: number;
  y: number;
  direcao?: number;
}

export interface Ator {
  id: string;
  x: number;
  y: number;
  acao: string;
  objeto: string;
  direcao: number;
}

export interface Quadro {
  tick: number;
  atores: Ator[];
}

export interface Objeto {
  k: string;
  v: number;
  x: number;
  y: number;
  a: number;
  f: number;
}

export function lerMapa(caminho: string): Mapa {
  const m = JSON.parse(fs.readFileSync(caminho, "utf-8")) as {
    largura: number;
    altura: number;
    biomas: number[];
    rio: number[] | boolean[];
  };
  if (!m || !Array.isArray(m.biomas)) throw new Error(`mapa invalido: ${caminho}`);
  const rio = (m.rio ?? []).map((v) => (v ? 1 : 0));
  return { largura: m.largura, altura: m.altura, biomas: m.biomas, rio };
}

export function lerEventos(caminho: string): EventoMundo[] {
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
  return eventos;
}

/** Mesmo hash inteiro do Godot (f_stage.gd _hash2i). */
export function hash2i(x: number, y: number, s: number): number {
  let h = (x * 374761393 + y * 668265263 + s * 974634) >>> 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177) >>> 0;
  h = (h ^ (h >>> 16)) >>> 0;
  return h;
}

/** Repete _build_objetos_mundo e _build_recursos do Godot, so os dados. */
export function montarObjetos(mapa: Mapa, eventos: EventoMundo[]): Objeto[] {
  const objetos: Objeto[] = [];
  let minx = 1e9, miny = 1e9, maxx = 0, maxy = 0;
  for (const e of eventos) {
    minx = Math.min(minx, Math.floor(e.x));
    maxx = Math.max(maxx, Math.floor(e.x));
    miny = Math.min(miny, Math.floor(e.y));
    maxy = Math.max(maxy, Math.floor(e.y));
  }
  if (minx > maxx) return objetos;
  const x0 = Math.max(0, minx - 8);
  const y0 = Math.max(0, miny - 8);
  const x1 = Math.min(mapa.largura, maxx + 9);
  const y1 = Math.min(mapa.altura, maxy + 9);

  let nTree = 0, nBush = 0, nStone = 0;
  for (let ty = y0; ty < y1; ty++) {
    for (let tx = x0; tx < x1; tx++) {
      const i = ty * mapa.largura + tx;
      const b = mapa.biomas[i];
      const h = hash2i(tx, ty, 99) % 100;
      if (b === 4 && h < 42 && nTree < 90) {
        const v = h % 3;
        objetos.push({ k: "tree", v, x: tx + 0.5, y: ty + 0.5, a: 2 + 0.5 * v, f: h % 7 });
        nTree++;
      } else if ((b === 3 || b === 4) && h >= 90 && h < 97 && nBush < 40) {
        objetos.push({ k: "bush", v: 0, x: tx + 0.5, y: ty + 0.5, a: 2.5, f: h % 7 });
        nBush++;
      } else if ((b === 3 || b === 6) && h >= 97 && nBush < 40) {
        objetos.push({ k: "plant", v: 1 + (h % 2), x: tx + 0.5, y: ty + 0.5, a: 2.5, f: h % 7 });
        nBush++;
      } else if ((b === 6 || b === 7) && h >= 88 && nStone < 25) {
        objetos.push({ k: "stone", v: 0, x: tx + 0.5, y: ty + 0.5, a: 2.5, f: h % 7 });
        nStone++;
      }
    }
  }

  let melhorX = 121, melhorY = 63, melhorD = 1e18;
  for (let ty = 54; ty < 74; ty++) {
    for (let tx = 112; tx < 132; tx++) {
      const ii = ty * mapa.largura + tx;
      if (mapa.biomas[ii] === 3) {
        const dd = Math.hypot(tx - 121, ty - 63);
        if (dd < melhorD) { melhorD = dd; melhorX = tx; melhorY = ty; }
      }
    }
  }
  objetos.push({ k: "house", v: 0, x: melhorX + 0.5, y: melhorY + 1.0, a: 2.5, f: 0 });

  const vistos = new Set<string>();
  for (const e of eventos) {
    if (e.acao !== "coletar_fim") continue;
    const nome = String(e.objeto ?? "");
    if (nome !== "arvore" && nome !== "arbusto") continue;
    const tx = Math.floor(e.x), ty = Math.floor(e.y);
    const chave = `${nome}@${tx},${ty}`;
    if (vistos.has(chave)) continue;
    vistos.add(chave);
    objetos.push({
      k: nome === "arvore" ? "tree" : "bush",
      v: 0,
      x: tx + 0.5,
      y: ty + 0.5,
      a: 2.5,
      f: hash2i(tx, ty, 5) % 10,
    });
  }
  return objetos;
}

/** Agrupa os eventos por tick e guarda a ultima posicao conhecida de cada ator. */
export function montarQuadros(eventos: EventoMundo[]): Quadro[] {
  const ordenados = [...eventos].sort((a, b) => a.tick - b.tick);
  const quadros: Quadro[] = [];
  const posicoes = new Map<string, Ator>();
  let i = 0;
  while (i < ordenados.length) {
    const tick = ordenados[i].tick;
    while (i < ordenados.length && ordenados[i].tick === tick) {
      const e = ordenados[i];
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
