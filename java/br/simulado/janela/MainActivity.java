package br.simulado.janela;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;

/** Janela do Simulado: le o mundo do PC por wifi e desenha com o mesmo atlas. */
public class MainActivity extends Activity {

    private static final String URL_PADRAO = "http://192.168.1.12:8090";
    private static final long INTERVALO_MS = 130;

    private WorldView mundo;
    private EditText campoUrl;
    private TextView rotulo;
    private Button play;
    private int total;
    private boolean vivo;
    private int atual = -1;
    private boolean tocando;
    private boolean carregando;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Runnable passo = new Runnable() {
        @Override
        public void run() {
            if (tocando) carregar(atual + 1);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            montar();
        } catch (Throwable t) {
            mostrarFalha(t);
        }
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (campoUrl != null) conectar();
            }
        }, 800);
    }

    private void telaCheia() {
        View raiz = getWindow().getDecorView();
        raiz.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void montar() {
        final LinearLayout coluna = new LinearLayout(this);
        coluna.setOrientation(LinearLayout.VERTICAL);
        coluna.setBackgroundColor(0xFF080C10);

        mundo = new WorldView(this);
        FrameLayout quadro = new FrameLayout(this);
        quadro.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        quadro.addView(mundo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setBackgroundColor(0xCC101418);
        barra.setPadding(12, 8, 12, 8);

        Button menos = new Button(this);
        menos.setText("-");
        menos.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { mundo.ajustar(mundo.zoomAtual() / 1.4f); }
        });
        Button mais = new Button(this);
        mais.setText("+");
        mais.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { mundo.ajustar(mundo.zoomAtual() * 1.4f); }
        });
        play = new Button(this);
        play.setText("Tocar");
        play.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tocando = !tocando;
                atualizarPlay();
                if (tocando) carregar(atual + 1);
            }
        });
        Button centro = new Button(this);
        centro.setText("Centrar");
        centro.setTextSize(12);
        centro.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { mundo.centralizarProtagonista(); }
        });
        barra.addView(menos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        barra.addView(centro, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        barra.addView(play, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        barra.addView(mais, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        rotulo = new TextView(this);
        rotulo.setTextColor(0xFFECEFF1);
        rotulo.setBackgroundColor(0xCC101418);
        rotulo.setTextSize(13);
        rotulo.setPadding(14, 8, 14, 8);
        rotulo.setText("iniciando...");

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setBackgroundColor(0xCC101418);
        topo.setPadding(12, 8, 12, 8);
        campoUrl = new EditText(this);
        campoUrl.setText(URL_PADRAO);
        campoUrl.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        campoUrl.setSingleLine(true);
        campoUrl.setTextColor(0xFFECEFF1);
        campoUrl.setTextSize(12);
        campoUrl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button conectar = new Button(this);
        conectar.setText("Ir");
        conectar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { conectar(); }
        });
        topo.addView(campoUrl);
        topo.addView(conectar);

        coluna.addView(topo);
        coluna.addView(rotulo);
        coluna.addView(quadro);
        coluna.addView(barra);

        final View conteudo = coluna;
        conteudo.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int baixo = insets.getSystemWindowInsetBottom();
                int cima = insets.getSystemWindowInsetTop();
                v.setPadding(0, cima, 0, baixo);
                return insets;
            }
        });

        setContentView(coluna);
        telaCheia();
    }

    private void mostrarFalha(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        TextView texto = new TextView(this);
        texto.setTextSize(12);
        texto.setTextColor(0xFFFF8A80);
        texto.setBackgroundColor(0xFF101418);
        texto.setPadding(20, 20, 20, 20);
        texto.setText("Falha ao abrir o app:\n\n" + sw.toString());
        setContentView(texto);
    }

    private void atualizarPlay() {
        if (play != null) play.setText(tocando ? "Pausar" : "Tocar");
    }

    private String base() {
        String u = campoUrl.getText().toString().trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private void conectar() {
        tocando = false;
        atualizarPlay();
        final String b = base();
        rotulo.setText("conectando em " + b + " ...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final JSONObject mapa = new JSONObject(baixarTexto(b + "/mapa"));
                    final JSONObject cenario = new JSONObject(baixarTexto(b + "/objetos"));
                    final JSONObject tot = new JSONObject(baixarTexto(b + "/total"));
                    final byte[] png = baixarBytes(b + "/atlas");
                    final Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
                    // folha do Muse: se falhar, o desenho por poligonos continua
                    Bitmap folha = null;
                    JSONObject recortes = null;
                    try {
                        byte[] sp = baixarBytes(b + "/sprites.png");
                        folha = BitmapFactory.decodeByteArray(sp, 0, sp.length);
                        recortes = new JSONObject(baixarTexto(b + "/sprites.json"));
                    } catch (Exception e) {
                        folha = null;
                        recortes = null;
                    }
                    final Bitmap folhaFinal = folha;
                    final JSONObject recortesFinal = recortes;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                mundo.configurar(mapa);
                            } catch (Exception e) {
                                rotulo.setText("erro no mapa: " + e.getMessage());
                                return;
                            }
                            if (bmp == null) rotulo.setText("atlas invalido no servidor");
                            else mundo.setAtlas(bmp);
                            if (folhaFinal != null) mundo.setSprites(folhaFinal, recortesFinal);
                            try {
                                mundo.configurarObjetos(cenario.optJSONArray("objetos"));
                            } catch (Exception e) {
                                rotulo.setText("erro no cenario: " + e.getMessage());
                            }
                            total = tot.optInt("total", 0);
                            vivo = tot.optBoolean("vivo", false) || total == 0;
                            rotulo.setText("mundo " + mapa.optInt("largura", 0) + "x"
                                    + mapa.optInt("altura", 0)
                                    + (vivo ? " · ao vivo" : " · " + total + " quadros"));
                            atual = -1;
                            tocando = true;
                            atualizarPlay();
                            mundo.post(new Runnable() {
                                @Override
                                public void run() { mundo.centralizarProtagonista(); }
                            });
                            carregar(0);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            rotulo.setText("sem conexao: " + e.getClass().getSimpleName()
                                    + " " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void carregar(final int i) {
        if (carregando) return;
        if (i < 0) return;
        if (!vivo && total > 0 && i >= total) {
            tocando = false;
            atualizarPlay();
            return;
        }
        carregando = true;
        final String b = base();
        final String endereco = vivo ? b + "/quadro" : b + "/quadro?i=" + i;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final JSONObject quadro = new JSONObject(baixarTexto(endereco));
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            carregando = false;
                            mundo.aplicarQuadro(quadro, i);
                            atual = i;
                            JSONObject mente = quadro.optJSONObject("mente");
                            if (mente != null) {
                                rotulo.setText("ao vivo · fome " + mente.optInt("fome")
                                        + " sede " + mente.optInt("sede")
                                        + " energia " + mente.optInt("energia")
                                        + " · " + mente.optString("acao")
                                        + (mente.optBoolean("pensando") ? " · pensando..." : "")
                                        + "\n" + mente.optString("motivo"));
                            } else {
                                rotulo.setText("quadro " + i + "/" + Math.max(0, total - 1)
                                        + " · tick " + quadro.optInt("tick", 0));
                            }
                            if (tocando) ui.postDelayed(passo, INTERVALO_MS);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            carregando = false;
                            tocando = false;
                            atualizarPlay();
                            rotulo.setText("falhou o quadro " + i + ": " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private byte[] baixarBytes(String endereco) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endereco).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(8000);
        try {
            int codigo = c.getResponseCode();
            InputStream in = codigo >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) throw new Exception("HTTP " + codigo);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            if (codigo >= 400) throw new Exception("HTTP " + codigo);
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private String baixarTexto(String endereco) throws Exception {
        return new String(baixarBytes(endereco), "UTF-8");
    }
}
