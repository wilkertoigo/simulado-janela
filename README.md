# Janela Simulado

App Android que mostra o Simulado no celular. Ele le o estado do PC por wifi e
desenha o mundo quadro a quadro: zonas, obras e agentes.

## Como usar

1. No PC, rode o servidor (ele so le `output/timeline_2d.json`, nao roda Godot
   nem a simulacao):

       cd ~/Simulado
       npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8090

2. No celular, instale `app.apk` e abra.
3. Digite o endereco do PC, igual ao do passo 1: `http://192.168.1.12:8090`
4. Toque em **Conectar**. Depois toque em **Tocar** para ver a simulacao correndo.

## Cores

- Fundo das zonas: verde = segura, amarelo = media, vermelho = risco.
- Pontos: branco = normal, laranja = panico, azul = abrigo, cinza = morto.
- Quadrados: obra em andamento (cinza) ou concluida (verde).

## Servidor (rotas)

| Rota | Resposta |
|---|---|
| `/` | resumo em texto |
| `/meta` | cenario, mundo, zonas, total de quadros |
| `/frames` | `{total}` |
| `/frame?i=N` | quadro N |

## Compilar o APK

Sem Gradle. Usa so as ferramentas do Android SDK:

    ./build.sh

Precisa de JDK 17 ou mais novo, Android SDK build-tools 35.0.0 e a plataforma
android-35. O APK final fica em `out/app.apk`.
