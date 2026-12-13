package br.simulado.janela;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Desenha o mundo do Simulado com o mesmo atlas de tiles do Godot.
 * Os atores seguem o desenho procedural do Godot (f_animal.gd e humanoid.gd):
 * 16 px por tile, origem nos pes e Y para cima negativo.
 */
public class WorldView extends View {

    private static final float PX_TILE = 16f;
    private static final int OUT = Color.rgb(38, 32, 26);

    private int mapaLarg = 256;
    private int mapaAlt = 144;
    private int[] biomas = new int[0];
    private int[] rio = new int[0];
    private Bitmap atlas;

    // folha do Muse: se o download funcionar, ela substitui o desenho por poligonos
    private Bitmap sprites;
    private java.util.HashMap<String, Rect> recortes = new java.util.HashMap<>();

    private String[] anome = new String[0];
    private float[] ax = new float[0], ay = new float[0];
    private int[] adir = new int[0];
    private int[] atipo = new int[0]; // 0 humanoide, 1 veado, 2 coelho, 3 cabra, 4 outro
    private float[] afase = new float[0];
    private boolean[] abebe = new boolean[0];

    private String[] ok = new String[0];
    private int[] ov = new int[0];
    private int[] ordemObjetos = new int[0];
    private float[] obx = new float[0], oby = new float[0], oba = new float[0], obf = new float[0];

    private float zoom = 1f;
    private float panX = 0f, panY = 0f;
    private float inicioX, inicioY, panInicioX, panInicioY;
    private boolean arrastando;

    private final Paint p = new Paint();
    private final Paint pborda = new Paint();
    private final Paint pSombra = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private final RectF oval = new RectF();
    private final RectF dstF = new RectF();
    private final Path caminho = new Path();

    public WorldView(Context ctx) {
        super(ctx);
        p.setFilterBitmap(false);
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);
        pborda.setAntiAlias(true);
        pborda.setStyle(Paint.Style.STROKE);
        pborda.setStrokeCap(Paint.Cap.ROUND);
        pSombra.setAntiAlias(true);
        pSombra.setColor(Color.argb(56, 0, 0, 0));
    }

    public void configurar(JSONObject mapa) throws Exception {
        mapaLarg = mapa.optInt("largura", 256);
        mapaAlt = mapa.optInt("altura", 144);
        JSONArray b = mapa.getJSONArray("biomas");
        biomas = new int[b.length()];
        for (int i = 0; i < biomas.length; i++) biomas[i] = b.getInt(i);
        JSONArray rr = mapa.optJSONArray("rio");
        int n = rr == null ? 0 : rr.length();
        rio = new int[n];
        for (int i = 0; i < n; i++) rio[i] = rr.getInt(i) == 1 ? 1 : 0;
        zoom = 1f;
        panX = 0f;
        panY = 0f;
        invalidate();
    }

    public void setAtlas(Bitmap bmp) {
        atlas = bmp;
        invalidate();
    }

    /**
     * Usa a folha de sprites e os recortes do sprites.json.
     * Se faltar algo, o desenho por poligonos continua valendo.
     */
    public void setSprites(Bitmap bmp, org.json.JSONObject json) {
        if (bmp == null || json == null) return;
        org.json.JSONObject q = json.optJSONObject("quadros");
        if (q == null) return;
        java.util.HashMap<String, Rect> novos = new java.util.HashMap<>();
        java.util.Iterator<String> nomes = q.keys();
        while (nomes.hasNext()) {
            String nome = nomes.next();
            org.json.JSONObject o = q.optJSONObject(nome);
            if (o == null) continue;
            int x = o.optInt("x", -1), y = o.optInt("y", -1);
            int w = o.optInt("w", 0), h = o.optInt("h", 0);
            if (x < 0 || y < 0 || w <= 0 || h <= 0) continue;
            novos.put(nome, new Rect(x, y, x + w, y + h));
        }
        if (novos.isEmpty()) return;
        sprites = bmp;
        recortes = novos;
        invalidate();
    }

    /** Recorta um quadro na escala de 1 tile = 16 px, com a base no ponto local (0,0). */
    private boolean desenharSprite(Canvas c, String nome) {
        if (sprites == null || nome == null) return false;
        Rect r = recortes.get(nome);
        if (r == null) return false;
        dstF.set(-r.width() / 2f, -r.height(), r.width() / 2f, 0f);
        c.drawBitmap(sprites, r, dstF, p);
        return true;
    }

    private String nomeDoObjeto(String tipo, int variante) {
        if ("tree".equals(tipo)) return "arvore_" + Math.abs(variante % 3);
        if ("bush".equals(tipo)) return "arbusto";
        if ("stone".equals(tipo)) return "pedra";
        if ("house".equals(tipo)) return "casa";
        return "planta";
    }

    private String nomeDoAtor(int tipo) {
        if (tipo == 0) return "protagonista";
        if (tipo == 1) return "veado";
        if (tipo == 2) return "coelho";
        if (tipo == 3) return "cabra";
        return null;
    }

    /** Arvores, arbustos, pedras, plantas e casa (mesma regra do Godot). */
    public void configurarObjetos(JSONArray lista) throws Exception {
        int n = lista == null ? 0 : lista.length();
        ok = new String[n]; ov = new int[n];
        obx = new float[n]; oby = new float[n]; oba = new float[n]; obf = new float[n];
        for (int i = 0; i < n; i++) {
            JSONObject o = lista.getJSONObject(i);
            ok[i] = o.optString("k", "tree");
            ov[i] = o.optInt("v", 0);
            obx[i] = (float) o.optDouble("x", 0);
            oby[i] = (float) o.optDouble("y", 0);
            oba[i] = (float) o.optDouble("a", 2.5);
            obf[i] = (float) o.optDouble("f", 0);
        }
        ordemObjetos = new int[n];
        for (int i = 0; i < n; i++) ordemObjetos[i] = i;
        for (int i = 1; i < n; i++) {
            int atual = ordemObjetos[i];
            int j = i - 1;
            while (j >= 0 && oby[ordemObjetos[j]] > oby[atual]) {
                ordemObjetos[j + 1] = ordemObjetos[j];
                j--;
            }
            ordemObjetos[j + 1] = atual;
        }
        invalidate();
    }

    public void aplicarQuadro(JSONObject quadro, int indice) {
        JSONArray atores = quadro.optJSONArray("atores");
        int n = atores == null ? 0 : atores.length();
        int tick = quadro.optInt("tick", indice);
        anome = new String[n];
        ax = new float[n]; ay = new float[n];
        adir = new int[n]; atipo = new int[n];
        afase = new float[n]; abebe = new boolean[n];
        for (int i = 0; i < n; i++) {
            JSONObject a = atores.optJSONObject(i);
            if (a == null) continue;
            anome[i] = a.optString("id", "?");
            ax[i] = (float) a.optDouble("x", 0);
            ay[i] = (float) a.optDouble("y", 0);
            adir[i] = a.optInt("direcao", 1) < 0 ? -1 : 1;
            String ator = anome[i];
            if (ator.startsWith("Protagonista")) atipo[i] = 0;
            else if ("Veado".equals(ator)) atipo[i] = 1;
            else if ("Coelho".equals(ator)) atipo[i] = 2;
            else if ("Cabra".equals(ator)) atipo[i] = 3;
            else atipo[i] = 4;
            String acao = a.optString("acao", "");
            afase[i] = (tick % 17) / 17f + i * 0.21f;
            abebe[i] = acao.startsWith("beber");
        }
        invalidate();
    }

    private float escala() {
        float base = Math.max(getWidth() / (float) mapaLarg, getHeight() / (float) mapaAlt);
        return base * zoom;
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.rgb(8, 12, 16));
        float e = escala();
        float ox = (getWidth() - mapaLarg * e) / 2f + panX;
        float oy = (getHeight() - mapaAlt * e) / 2f + panY;

        int t0 = Math.max(0, (int) ((0 - ox) / e));
        int t1 = Math.min(mapaLarg - 1, (int) ((getWidth() - ox) / e) + 1);
        int l0 = Math.max(0, (int) ((0 - oy) / e));
        int l1 = Math.min(mapaAlt - 1, (int) ((getHeight() - oy) / e) + 1);

        for (int ty = l0; ty <= l1; ty++) {
            for (int tx = t0; tx <= t1; tx++) {
                int i = ty * mapaLarg + tx;
                if (i < 0 || i >= biomas.length) continue;
                int b = biomas[i];
                int sx, sy;
                if (i < rio.length && rio[i] == 1) {
                    sx = (8 + ((tx + ty) % 4)) * 16;
                    sy = 0;
                } else if (b <= 1) {
                    sx = (b == 0 ? 0 : 4) * 16 + (((tx * 7 + ty * 13) % 4) * 16);
                    sy = 0;
                } else {
                    sx = ((tx * 7 + ty * 13) % 4) * 16;
                    sy = (b - 1) * 16;
                }
                int nx = (int) (ox + tx * e);
                int ny = (int) (oy + ty * e);
                int nw = (int) (ox + (tx + 1) * e) - nx;
                int nh = (int) (oy + (ty + 1) * e) - ny;
                src.set(sx, sy, sx + 16, sy + 16);
                dst.set(nx, ny, nx + Math.max(1, nw), ny + Math.max(1, nh));
                if (atlas != null) {
                    c.drawBitmap(atlas, src, dst, p);
                } else {
                    p.setColor(corBioma(b));
                    c.drawRect(dst, p);
                }
            }
        }

        // cenario (arvores, pedras, casa), de tras para a frente
        float k = e / PX_TILE;
        for (int idx = 0; idx < ordemObjetos.length; idx++) {
            int i = ordemObjetos[idx];
            float px = ox + obx[i] * e;
            float py = oy + oby[i] * e;
            if (px < -120 || py < -200 || px > getWidth() + 120 || py > getHeight() + 200) continue;
            c.save();
            c.translate(px, py);
            c.scale(k, k);
            if (!desenharSprite(c, nomeDoObjeto(ok[i], ov[i]))) {
                desenharObjeto(c, ok[i], ov[i], oba[i], obf[i]);
            }
            c.restore();
        }

        // atores, do mais ao fundo (norte) para a frente (sul)
        for (int i = 0; i < anome.length; i++) {
            float px = ox + ax[i] * e;
            float py = oy + ay[i] * e;
            if (px < -80 || py < -80 || px > getWidth() + 80 || py > getHeight() + 80) continue;
            c.save();
            c.translate(px, py);
            c.scale(k * adir[i], k);
            String quadro = nomeDoAtor(atipo[i]);
            if (!desenharSprite(c, quadro)) {
                if (atipo[i] == 0) desenharHumanoide(c, afase[i]);
                else desenharAnimal(c, atipo[i], afase[i], abebe[i]);
            }
            c.restore();
        }
    }

    /** Segue a_obj.gd: contorno escuro, 2 ou 3 tons e sombra no chao. */
    private void desenharObjeto(Canvas c, String tipo, int variante, float alturaBlocos, float fase) {
        float h = alturaBlocos * 16f;
        if ("tree".equals(tipo)) {
            sombra(c, 11f);
            p.setColor(Color.rgb(150, 108, 66));
            caminho.reset();
            caminho.moveTo(-2.5f, 0);
            caminho.lineTo(0, 0);
            caminho.lineTo(0, -h * 0.55f);
            caminho.lineTo(-1.8f, -h * 0.55f);
            caminho.close();
            c.drawPath(caminho, p);
            p.setColor(Color.rgb(112, 78, 46));
            caminho.reset();
            caminho.moveTo(0, 0);
            caminho.lineTo(2.5f, 0);
            caminho.lineTo(1.8f, -h * 0.55f);
            caminho.lineTo(0, -h * 0.55f);
            caminho.close();
            c.drawPath(caminho, p);
            int escuro = Color.rgb(43, 94, 38), medio = Color.rgb(66, 130, 52), claro = Color.rgb(104, 168, 74);
            float topo = -h;
            if (variante == 0) {
                circulo(c, 0, topo - 4f, 11f, escuro);
                circulo(c, -4f, topo - 8f, 8f, medio);
                circulo(c, -6f, topo - 11f, 4.5f, claro);
            } else if (variante == 1) {
                for (int i = 0; i < 3; i++) {
                    float yy = -h * (0.42f + 0.2f * i);
                    float w = 13f - 3.5f * i;
                    p.setColor(i == 0 ? escuro : (i == 1 ? medio : claro));
                    caminho.reset();
                    caminho.moveTo(-w, yy + 5f);
                    caminho.lineTo(0, yy - 8f);
                    caminho.lineTo(w, yy + 5f);
                    caminho.close();
                    c.drawPath(caminho, p);
                    pborda.setStrokeWidth(1.2f);
                    pborda.setColor(OUT);
                    c.drawPath(caminho, pborda);
                }
            } else {
                circulo(c, 0, topo - 5f, 13f, medio);
                circulo(c, -7f, topo - 9f, 7f, claro);
                circulo(c, 7f, topo - 8f, 6f, escuro);
            }
            return;
        }
        if ("bush".equals(tipo)) {
            sombra(c, 10f);
            circulo(c, 0, -5f, 8f, Color.rgb(43, 94, 38));
            circulo(c, -5f, -8f, 6f, Color.rgb(66, 130, 52));
            circulo(c, 5f, -7f, 5.5f, Color.rgb(58, 118, 48));
            circulo(c, -6f, -11f, 3f, Color.rgb(104, 168, 74));
            p.setColor(Color.rgb(214, 84, 84));
            c.drawCircle(-3f, -9f, 1.4f, p);
            c.drawCircle(3f, -11f, 1.4f, p);
            c.drawCircle(1f, -6f, 1.4f, p);
            return;
        }
        if ("stone".equals(tipo)) {
            sombra(c, 9f);
            p.setColor(Color.rgb(128, 128, 134));
            caminho.reset();
            caminho.moveTo(-9f, 0);
            caminho.lineTo(-6f, -7f);
            caminho.lineTo(0, -10f);
            caminho.lineTo(6f, -8f);
            caminho.lineTo(9f, -2f);
            caminho.lineTo(6f, 0);
            caminho.close();
            c.drawPath(caminho, p);
            p.setColor(Color.rgb(168, 168, 172));
            caminho.reset();
            caminho.moveTo(-6f, -7f);
            caminho.lineTo(0, -10f);
            caminho.lineTo(0, 0);
            caminho.lineTo(-9f, 0);
            caminho.close();
            c.drawPath(caminho, p);
            p.setColor(Color.rgb(102, 102, 108));
            caminho.reset();
            caminho.moveTo(0, -10f);
            caminho.lineTo(6f, -8f);
            caminho.lineTo(9f, -2f);
            caminho.lineTo(6f, 0);
            caminho.lineTo(0, 0);
            caminho.close();
            c.drawPath(caminho, p);
            return;
        }
        if ("house".equals(tipo)) {
            sombra(c, 20f);
            p.setColor(Color.rgb(226, 198, 152));
            c.drawRect(-17f, -20f, 0f, 0f, p);
            p.setColor(Color.rgb(196, 166, 120));
            c.drawRect(0f, -20f, 17f, 0f, p);
            p.setColor(Color.rgb(176, 128, 66));
            caminho.reset();
            caminho.moveTo(-21f, -20f);
            caminho.lineTo(21f, -20f);
            caminho.lineTo(0, -34f);
            caminho.close();
            c.drawPath(caminho, p);
            pborda.setStrokeWidth(1.6f);
            pborda.setColor(Color.rgb(128, 92, 44));
            for (int i = 0; i < 3; i++) {
                float yy = -22f - 4f * i;
                float w = 17f - 5f * i;
                c.drawLine(-w, yy, w, yy, pborda);
            }
            p.setColor(Color.rgb(92, 64, 40));
            c.drawRect(2f, -11f, 9f, 0f, p);
            p.setColor(Color.rgb(245, 222, 150));
            c.drawRect(-13f, -16f, -7f, -10f, p);
            return;
        }
        // planta: 3 folhas e uma flor
        float sway = (float) Math.sin(fase) * 1.2f;
        pborda.setStrokeWidth(1.6f);
        int[] tons = {Color.rgb(52, 112, 44), Color.rgb(76, 146, 58), Color.rgb(96, 168, 70)};
        for (int i = 0; i < 3; i++) {
            float bx = -4f + 4f * i;
            pborda.setColor(tons[i]);
            c.drawLine(bx, 0f, bx + sway + (i - 1) * 2f, -7f - 2f * (i % 2), pborda);
        }
        p.setColor(variante == 2 ? Color.rgb(250, 210, 80) : Color.rgb(240, 120, 170));
        c.drawCircle(sway, -9f, 2f, p);
    }

    private void sombra(Canvas c, float w) {
        pSombra.setColor(Color.argb(56, 0, 0, 0));
        oval.set(-w, -w * 0.38f, w, w * 0.38f);
        c.drawOval(oval, pSombra);
    }

    private void circulo(Canvas c, float x, float y, float r, int cor) {
        p.setColor(cor);
        c.drawCircle(x, y, r, p);
        pborda.setStrokeWidth(1.2f);
        pborda.setColor(OUT);
        c.drawCircle(x, y, r, pborda);
    }

    /** Segue f_animal.gd: corpo, pernas, pescoco, cabeca e detalhes por especie. */
    private void desenharAnimal(Canvas c, int tipo, float fase, boolean bebendo) {
        int corpo, escuro, claro;
        if (tipo == 2) {
            corpo = Color.rgb(178, 168, 158); claro = Color.rgb(150, 140, 130); escuro = Color.rgb(110, 102, 94);
        } else if (tipo == 3) {
            corpo = Color.rgb(196, 190, 178); claro = Color.rgb(168, 160, 146); escuro = Color.rgb(120, 110, 96);
        } else {
            corpo = Color.rgb(172, 124, 78); claro = Color.rgb(142, 98, 58); escuro = Color.rgb(104, 72, 42);
        }
        float baixa = bebendo ? 6f : 0f;
        float s1 = (float) Math.sin(fase * 2 * Math.PI);
        float s2 = (float) Math.sin(fase * 2 * Math.PI + Math.PI);

        pSombra.setColor(Color.argb(56, 0, 0, 0));
        oval.set(-11f, -3.4f, 11f, 3.4f);
        c.drawOval(oval, pSombra);

        pborda.setStrokeWidth(2.2f);
        pborda.setColor(escuro);
        float[] base = {-7f, -4f, 5f, 8f};
        float[] fs = {s1, s2, s2, s1};
        for (int i = 0; i < 4; i++) {
            c.drawLine(base[i], -8f, base[i] + fs[i] * 4.5f, 0f, pborda);
        }

        float cy = -11f;
        p.setColor(corpo);
        oval.set(-11f, cy - 5.5f + baixa * 0.25f, 11f, cy + 5.5f + baixa * 0.25f);
        c.drawOval(oval, p);
        pborda.setStrokeWidth(1.2f);
        pborda.setColor(OUT);
        c.drawOval(oval, pborda);

        float hx = 12f, hy = -16f + baixa;
        if (tipo == 2) {
            p.setColor(corpo);
            c.drawCircle(hx, hy, 4.5f, p);
            pborda.setStrokeWidth(1.0f);
            pborda.setColor(OUT);
            c.drawCircle(hx, hy, 4.5f, pborda);
            for (int s = -1; s <= 1; s += 2) {
                caminho.reset();
                caminho.moveTo(hx + s * 2.0f - 1.2f, hy - 4f);
                caminho.lineTo(hx + s * 2.0f + 1.2f, hy - 4f);
                caminho.lineTo(hx + s * 2.0f + 2.2f, hy - 13f);
                caminho.lineTo(hx + s * 2.0f - 0.4f, hy - 13f);
                caminho.close();
                p.setColor(corpo);
                c.drawPath(caminho, p);
                c.drawPath(caminho, pborda);
            }
        } else {
            caminho.reset();
            caminho.moveTo(7f, cy - 2f);
            caminho.lineTo(13f, cy - 9f + baixa * 0.6f);
            caminho.lineTo(16f, cy - 6f + baixa);
            caminho.lineTo(10f, cy + 1f);
            caminho.close();
            p.setColor(corpo);
            c.drawPath(caminho, p);

            c.drawCircle(hx, hy, 4.8f, p);
            pborda.setStrokeWidth(1.2f);
            pborda.setColor(OUT);
            c.drawCircle(hx, hy, 4.8f, pborda);
            p.setColor(escuro);
            c.drawCircle(hx + 5f, hy + 3f + baixa * 0.7f, 1.8f, p);
            p.setColor(OUT);
            c.drawCircle(hx + 1.5f, hy - 1.5f, 0.9f, p);
            pborda.setStrokeWidth(1.4f);
            pborda.setColor(escuro);
            if (tipo == 1) {
                for (int s = -1; s <= 1; s += 2) {
                    float b0x = hx + s * 1.5f, b0y = hy - 4.5f;
                    c.drawLine(b0x, b0y, b0x + s * 3.0f, b0y - 5f, pborda);
                    c.drawLine(b0x + s * 1.8f, b0y + 1.5f, b0x + s * 4.5f, b0y + 0.5f, pborda);
                }
            } else {
                pborda.setStrokeWidth(1.4f);
                for (int s = -1; s <= 1; s += 2) {
                    oval.set(hx + s * 2.5f - 3.2f, hy - 3.5f - 3.2f, hx + s * 2.5f + 3.2f, hy - 3.5f + 3.2f);
                    c.drawArc(oval, -23f, 160f, false, pborda);
                }
            }
        }

        pborda.setStrokeWidth(2.0f);
        pborda.setColor(escuro);
        c.drawLine(-11f, cy - 1f, -14f, cy - 4f, pborda);
    }

    /** Segue humanoid.gd: sombra, pernas, tronco, bracos, cabeca e cabelo. */
    private void desenharHumanoide(Canvas c, float fase) {
        int pele = Color.rgb(198, 134, 66);
        int cabelo = Color.rgb(27, 27, 27);
        int torso = Color.rgb(141, 110, 99);
        int pernas = Color.rgb(93, 64, 55);
        int contorno = Color.argb(230, 41, 26, 15);
        float s = (float) Math.sin(fase * 2 * Math.PI);

        pSombra.setColor(Color.argb(77, 0, 0, 0));
        oval.set(-9f, -3.2f, 9f, 3.2f);
        c.drawOval(oval, pSombra);

        p.setColor(pernas);
        oval.set(-6f, -14f, -1.5f, 0f);
        c.drawRect(oval, p);
        oval.set(0.8f, -14f, 0.8f + 4.5f, 0f);
        c.drawRect(oval, p);
        pborda.setStrokeWidth(1f);
        pborda.setColor(contorno);
        oval.set(-6f, -14f, -1.5f, 0f);
        c.drawRect(oval, pborda);
        oval.set(0.8f, -14f, 0.8f + 4.5f, 0f);
        c.drawRect(oval, pborda);

        p.setColor(torso);
        oval.set(-5.5f, -27f, 5.5f, -14f);
        c.drawRect(oval, p);
        c.drawRect(oval, pborda);

        p.setColor(Color.rgb(64, 46, 31));
        oval.set(-5.2f, -16f, 5.2f, -14.2f);
        c.drawRect(oval, p);

        p.setColor(pele);
        float braco = s * 2.5f;
        oval.set(-9.5f, -26f, -5.5f, -17f);
        c.drawRect(oval, p);
        oval.set(5.5f, -26f + braco * 0.5f, 9.5f, -17f + braco * 0.5f);
        c.drawRect(oval, p);

        p.setColor(cabelo);
        oval.set(-5.5f, -30f, 5.5f, -21f);
        c.drawRect(oval, p);

        p.setColor(pele);
        c.drawCircle(0f, -33f, 5.5f, p);
        pborda.setStrokeWidth(1.2f);
        pborda.setColor(contorno);
        c.drawCircle(0f, -33f, 5.5f, pborda);

        p.setColor(cabelo);
        oval.set(-5.6f, -39f, 5.6f, -32f);
        c.drawRect(oval, p);

        p.setColor(contorno);
        oval.set(-3.4f, -34.4f, -1.9f, -32.2f);
        c.drawRect(oval, p);
        oval.set(1.6f, -34.4f, 3.1f, -32.2f);
        c.drawRect(oval, p);
        oval.set(-1.6f, -30.6f, 1.6f, -29.8f);
        c.drawRect(oval, p);
    }

    private int corBioma(int b) {
        switch (b) {
            case 0: return Color.rgb(22, 62, 120);
            case 1: return Color.rgb(45, 105, 170);
            case 2: return Color.rgb(224, 205, 148);
            case 3: return Color.rgb(120, 168, 92);
            case 4: return Color.rgb(62, 122, 66);
            case 5: return Color.rgb(214, 190, 128);
            case 6: return Color.rgb(143, 156, 106);
            case 7: return Color.rgb(120, 116, 110);
            case 8: return Color.rgb(233, 238, 240);
            default: return Color.rgb(90, 90, 90);
        }
    }

    /** Coloca o protagonista no centro da tela. Retorna false se ainda nao ha quadro. */
    public boolean centralizarProtagonista() {
        for (int i = 0; i < anome.length; i++) {
            if (atipo[i] != 0) continue;
            if (getWidth() == 0 || getHeight() == 0) return false;
            float e = escala();
            panX = (mapaLarg / 2f - ax[i]) * e;
            panY = (mapaAlt / 2f - ay[i]) * e;
            arrastando = false;
            invalidate();
            return true;
        }
        return false;
    }

    public void ajustar(float z) {
        zoom = Math.max(0.6f, Math.min(8f, z));
        invalidate();
    }

    public float zoomAtual() {
        return zoom;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                inicioX = ev.getX();
                inicioY = ev.getY();
                panInicioX = panX;
                panInicioY = panY;
                arrastando = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (arrastando) {
                    panX = panInicioX + (ev.getX() - inicioX);
                    panY = panInicioY + (ev.getY() - inicioY);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                arrastando = false;
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }
}
