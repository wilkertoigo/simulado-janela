package br.simulado.janela;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** Desenha o mundo do Simulado com o mesmo atlas de tiles do Godot. */
public class WorldView extends View {

    private int mapaLarg = 256;
    private int mapaAlt = 144;
    private int[] biomas = new int[0];
    private int[] rio = new int[0];
    private Bitmap atlas;

    private float[] ax = new float[0], ay = new float[0];
    private int[] acor = new int[0], atam = new int[0];
    private String[] anome = new String[0];

    private float zoom = 1f;
    private float panX = 0f, panY = 0f;
    private float inicioX, inicioY, panInicioX, panInicioY;
    private boolean arrastando;

    private final Paint p = new Paint();
    private final Paint pborda = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();

    public WorldView(Context ctx) {
        super(ctx);
        p.setFilterBitmap(false);
        p.setAntiAlias(false);
        pborda.setAntiAlias(true);
        pborda.setStyle(Paint.Style.STROKE);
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
        ax = new float[n]; ay = new float[n]; acor = new int[n]; atam = new int[n];
        anome = new String[n];
        for (int i = 0; i < n; i++) {
            JSONObject a = atores.optJSONObject(i);
            if (a == null) continue;
            ax[i] = (float) a.optDouble("x", 0);
            ay[i] = (float) a.optDouble("y", 0);
            anome[i] = a.optString("id", "?");
            String ator = anome[i];
            if (ator.startsWith("Protagonista")) {
                acor[i] = Color.rgb(255, 241, 118);
                atam[i] = 7;
            } else if ("Veado".equals(ator)) {
                acor[i] = Color.rgb(161, 136, 127);
                atam[i] = 6;
            } else if ("Coelho".equals(ator)) {
                acor[i] = Color.rgb(224, 224, 224);
                atam[i] = 5;
            } else if ("Cabra".equals(ator)) {
                acor[i] = Color.rgb(215, 204, 200);
                atam[i] = 6;
            } else {
                acor[i] = Color.rgb(255, 112, 67);
                atam[i] = 6;
            }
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

        int fase = 0;
        for (int ty = l0; ty <= l1; ty++) {
            for (int tx = t0; tx <= t1; tx++) {
                int i = ty * mapaLarg + tx;
                if (i < 0 || i >= biomas.length) continue;
                int b = biomas[i];
                int sx = 0, sy = 0;
                if (i < rio.length && rio[i] == 1) {
                    sx = (8 + ((tx + ty + fase) % 4)) * 16;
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
                    p.setFilterBitmap(false);
                }
            }
        }

        pborda.setStrokeWidth(Math.max(1.5f, e * 0.35f));
        for (int i = 0; i < acor.length; i++) {
            float px = ox + ax[i] * e;
            float py = oy + ay[i] * e;
            pborda.setColor(Color.argb(200, 0, 0, 0));
            c.drawCircle(px, py, (atam[i] / 2f) * Math.max(1f, e * 0.9f), pborda);
            p.setColor(acor[i]);
            c.drawCircle(px, py, (atam[i] / 2f) * Math.max(1f, e * 0.9f) * 0.8f, p);
        }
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
