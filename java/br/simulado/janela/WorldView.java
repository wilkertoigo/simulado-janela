package br.simulado.janela;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** Desenha o estado do Simulado (contrato v1): zonas, obras e agentes. */
public class WorldView extends View {

    private float larguraMundo = 1000f;
    private float alturaMundo = 800f;

    private float[] zx0 = new float[0], zy0 = new float[0], zx1 = new float[0], zy1 = new float[0];
    private int[] zcor = new int[0];

    private float[] ax = new float[0], ay = new float[0], cx = new float[0], cy = new float[0];
    private int[] acor = new int[0], ccor = new int[0];

    private String aviso = "sem dados";

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public WorldView(Context ctx) {
        super(ctx);
        p.setStyle(Paint.Style.FILL);
    }

    public void configurar(JSONObject meta) throws Exception {
        larguraMundo = (float) meta.optDouble("largura", 1000);
        alturaMundo = (float) meta.optDouble("altura", 800);

        JSONArray zonas = meta.optJSONArray("zonas");
        int n = zonas == null ? 0 : zonas.length();
        zx0 = new float[n]; zy0 = new float[n]; zx1 = new float[n]; zy1 = new float[n];
        zcor = new int[n];
        for (int i = 0; i < n; i++) {
            JSONObject z = zonas.getJSONObject(i);
            zx0[i] = (float) z.optDouble("x0", 0);
            zy0[i] = (float) z.optDouble("y0", 0);
            zx1[i] = (float) z.optDouble("x1", larguraMundo);
            zy1[i] = (float) z.optDouble("y1", alturaMundo);
            double risco = z.optDouble("risco", 0.5);
            int base = risco < 0.4 ? Color.rgb(76, 175, 80)
                    : risco < 0.7 ? Color.rgb(255, 179, 0)
                    : Color.rgb(229, 57, 53);
            zcor[i] = Color.argb(70, Color.red(base), Color.green(base), Color.blue(base));
        }
        invalidate();
    }

    public void aviso(String texto) {
        aviso = texto;
        invalidate();
    }

    public void aplicarFrame(JSONObject frame) throws Exception {
        JSONArray agentes = frame.optJSONArray("agentes");
        int n = agentes == null ? 0 : agentes.length();
        ax = new float[n]; ay = new float[n]; acor = new int[n];
        for (int i = 0; i < n; i++) {
            JSONObject a = agentes.getJSONObject(i);
            ax[i] = (float) a.optDouble("x", 0);
            ay[i] = (float) a.optDouble("y", 0);
            if (!a.optBoolean("vivo", true)) {
                acor[i] = Color.rgb(90, 90, 90);
            } else {
                String estado = a.optString("estado", "normal");
                if ("panico".equals(estado)) acor[i] = Color.rgb(255, 152, 0);
                else if ("abrigo".equals(estado)) acor[i] = Color.rgb(79, 195, 247);
                else acor[i] = Color.rgb(236, 239, 241);
            }
        }

        JSONArray objs = frame.optJSONArray("construcoes");
        int m = objs == null ? 0 : objs.length();
        cx = new float[m]; cy = new float[m]; ccor = new int[m];
        for (int i = 0; i < m; i++) {
            JSONObject o = objs.getJSONObject(i);
            cx[i] = (float) o.optDouble("x", 0);
            cy[i] = (float) o.optDouble("y", 0);
            ccor[i] = o.optBoolean("concluida", false)
                    ? Color.rgb(129, 199, 132)
                    : Color.rgb(120, 144, 156);
        }
        aviso = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.rgb(10, 14, 18));

        float esc = Math.min(getWidth() / larguraMundo, getHeight() / alturaMundo);
        float ox = (getWidth() - larguraMundo * esc) / 2f;
        float oy = (getHeight() - alturaMundo * esc) / 2f;

        for (int i = 0; i < zcor.length; i++) {
            r.set(ox + zx0[i] * esc, oy + zy0[i] * esc, ox + zx1[i] * esc, oy + zy1[i] * esc);
            p.setColor(zcor[i]);
            c.drawRect(r, p);
            p.setColor(Color.argb(90, 255, 255, 255));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            c.drawRect(r, p);
            p.setStyle(Paint.Style.FILL);
        }

        float meio = 5f;
        for (int i = 0; i < ccor.length; i++) {
            p.setColor(ccor[i]);
            r.set(ox + (cx[i] - meio) * esc, oy + (cy[i] - meio) * esc,
                  ox + (cx[i] + meio) * esc, oy + (cy[i] + meio) * esc);
            c.drawRect(r, p);
        }

        float raio = Math.max(2.2f, 2.6f * esc);
        for (int i = 0; i < acor.length; i++) {
            p.setColor(acor[i]);
            c.drawCircle(ox + ax[i] * esc, oy + ay[i] * esc, raio, p);
        }

        if (aviso != null) {
            p.setColor(Color.rgb(200, 210, 220));
            p.setTextSize(34f);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(aviso, getWidth() / 2f, getHeight() / 2f, p);
        }
    }
}
