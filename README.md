# Janela Simulado

App Android que mostra o mundo do Simulado no celular. Ele le os mesmos dados
que o Godot desenha: mapa de biomas, atlas de tiles, arvores, arbustos, pedras,
plantas, casa e os animais.

## Dois modos no PC

1. **Mundo ao vivo** (protagonista controlado por LLM):

       cd ~/Simulado
       npx tsx tools/servidor_vivo.ts --host 192.168.1.12 --port 8090

   O protagonista pensa com o modelo `opencode/muse-ember-1.1-free`, chamado pelo
   `opencode` no terminal (agente `plan`, so leitura, em pasta temporaria).
   Sem o opencode, use `--sem-llm` para so ver os animais andando.

2. **Gravacao** (o mundo que o Godot ja usou):

       cd ~/Simulado
       npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8091

## No celular

1. Instale `app.apk` e abra.
2. O app tenta `http://192.168.1.12:8090` sozinho. Se o IP ou a porta mudarem,
   digite no campo do topo e toque em **Ir**.
3. No modo ao vivo a barra do topo mostra a fome, a sede, a energia, a acao atual
   e o motivo que o modelo deu. Arraste para andar pelo mapa e use `+`/`-` no zoom.

## Rotas do servidor

| Rota | Resposta |
|---|---|
| `/mapa` | `{largura, altura, biomas, rio}` |
| `/atlas` | `atlas.png` (o mesmo do Godot) |
| `/objetos` | arvores, arbustos, pedras, plantas e casa |
| `/total` | `{total}` ou `{total:0, vivo:true}` no modo ao vivo |
| `/quadro?i=N` | quadro N (gravacao) |
| `/quadro` | estado atual (ao vivo) |

## Compilar o APK

Sem Gradle. Usa so as ferramentas do Android SDK:

    ./build.sh

Precisa de JDK 17 ou mais novo, Android SDK build-tools 35.0.0 e a plataforma
android-35. O APK final fica em `out/app.apk`.
