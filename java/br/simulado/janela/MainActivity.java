package br.simulado.janela;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Janela do Simulado: le o estado por wifi e mostra o mundo, quadro a quadro. */
public class MainActivity extends Activity {

    private static final String URL_PADRAO = "http://192.168.1.12:8090";
    private static final long INTERVALO_MS = 220;

    private WorldView mundo;
    private EditText campoUrl;
    private TextView rotulo;
    private Button play;
    private int total;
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

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF0A0E12);
        raiz.setPadding(24, 24, 24, 12);

        LinearLayout linhaTopo = new LinearLayout(this);
        linhaTopo.setOrientation(LinearLayout.HORIZONTAL);
        campoUrl = new EditText(this);
        campoUrl.setText(URL_PADRAO);
        campoUrl.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        campoUrl.setSingleLine(true);
        campoUrl.setTextColor(0xFFECEFF1);
        campoUrl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button conectar = new Button(this);
        conectar.setText("Conectar");
        conectar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { conectar(); }
        });
        linhaTopo.addView(campoUrl);
        linhaTopo.addView(conectar);
        raiz.addView(linhaTopo);

        rotulo = new TextView(this);
        rotulo.setTextColor(0xFFB0BEC5);
        rotulo.setTextSize(14);
        rotulo.setGravity(Gravity.START);
        rotulo.setPadding(0, 8, 0, 8);
        rotulo.setText("Toque em Conectar. Endereco do PC na mesma rede.");
        raiz.addView(rotulo);

        mundo = new WorldView(this);
        mundo.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        raiz.addView(mundo);

        LinearLayout linhaBaixo = new LinearLayout(this);
        linhaBaixo.setOrientation(LinearLayout.HORIZONTAL);
        Button anterior = new Button(this);
        anterior.setText("<");
        anterior.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { tocando = false; atualizarPlay(); carregar(Math.max(0, atual - 1)); }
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
        Button proximo = new Button(this);
        proximo.setText(">");
        proximo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { tocando = false; atualizarPlay(); carregar(atual + 1); }
        });
        linhaBaixo.addView(anterior, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        linhaBaixo.addView(play, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        linhaBaixo.addView(proximo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        raiz.addView(linhaBaixo);

        setContentView(raiz);
    }

    private void atualizarPlay() {
        play.setText(tocando ? "Pausar" : "Tocar");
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
        rotulo.setText("Conectando em " + b + "...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final JSONObject meta = new JSONObject(baixar(b + "/meta"));
                    total = meta.optInt("totalFrames", 0);
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                mundo.configurar(meta);
                            } catch (Exception e) {
                                rotulo.setText("Erro nos dados: " + e.getMessage());
                                return;
                            }
                            rotulo.setText(meta.optString("cenario", "?") + " · seed "
                                    + meta.optInt("seed", 0) + " · " + total + " quadros");
                            atual = -1;
                            carregar(0);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            rotulo.setText("Sem conexao: " + e.getMessage());
                            Toast.makeText(MainActivity.this,
                                    "Confira o IP, a porta e o servidor no PC.",
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void carregar(final int i) {
        if (carregando) return;
        if (i < 0) return;
        if (total > 0 && i >= total) {
            tocando = false;
            atualizarPlay();
            return;
        }
        carregando = true;
        final String b = base();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final JSONObject frame = new JSONObject(baixar(b + "/frame?i=" + i));
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            carregando = false;
                            try {
                                mundo.aplicarFrame(frame);
                            } catch (Exception e) {
                                rotulo.setText("Erro no quadro: " + e.getMessage());
                                return;
                            }
                            atual = i;
                            JSONObject m = frame.optJSONObject("metricas");
                            int vivos = m == null ? 0 : m.optInt("sobreviventes", 0);
                            rotulo.setText("quadro " + i + "/" + (total - 1) + " · "
                                    + frame.optString("tempoRestanteLabel", "") + " · vivos " + vivos);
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
                            rotulo.setText("Falhou o quadro " + i + ": " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private String baixar(String endereco) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endereco).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(6000);
        c.setRequestProperty("Accept", "application/json");
        try {
            int codigo = c.getResponseCode();
            InputStream in = codigo >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) throw new Exception("HTTP " + codigo);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            if (codigo >= 400) throw new Exception("HTTP " + codigo);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }
}
