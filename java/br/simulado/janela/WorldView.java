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

    private String[] anome = new String[0];
    private float[] ax = new float[0], ay = new float[0];
    private int[] adir = new int[0];
    private int[] atipo = new int[0]; // 0 humanoide, 1 veado, 2 coelho, 3 cabra, 4 outro
    private float[] afase = new float[0];
    private boolean[] abebe = new boolean[0];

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

        // atores, do mais ao fundo (norte) para a frente (sul)
        float k = e / PX_TILE;
        for (int i = 0; i < anome.length; i++) {
            float px = ox + ax[i] * e;
            float py = oy + ay[i] * e;
            if (px < -80 || py < -80 || px > getWidth() + 80 || py > getHeight() + 80) continue;
            c.save();
            c.translate(px, py);
            c.scale(k * adir[i], k);
            if (atipo[i] == 0) desenharHumanoide(c, afase[i]);
            else desenharAnimal(c, atipo[i], afase[i], abebe[i]);
            c.restore();
        }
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
