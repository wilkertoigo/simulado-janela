# Janela Simulado

App Android que mostra o mundo do Simulado no celular. Ele le os mesmos dados
que o Godot desenha no PC: mapa de biomas, atlas de tiles e eventos do mundo
vivo (protagonista, veados, coelhos, cabras).

## Como usar

1. No PC, rode o servidor. Ele so le arquivos, nao abre o Godot nem a Forja:

       cd ~/Simulado
       npx tsx tools/servidor_janela.ts --host 192.168.1.12 --port 8090

2. Instale `app.apk` no celular e abra.
3. O app ja tenta `http://192.168.1.12:8090` sozinho. Se o IP mudar, digite o
   novo no campo do topo e toque em **Ir**.
4. O mundo toca sozinho. Use **Tocar/Pausar**, `-` e `+` para o zoom, e arraste
   com o dedo para andar pelo mapa.

## Rotas do servidor

| Rota | Resposta |
|---|---|
| `/` | resumo em texto |
| `/mapa` | `{largura, altura, biomas, rio}` |
| `/atlas` | `atlas.png` (o mesmo do Godot) |
| `/total` | `{total}` de quadros |
| `/quadro?i=N` | atores no tick do quadro N |

## Cores

- Protagonista: amarelo. Veado: marrom. Coelho: branco. Cabra: bege.
- Agua funda: azul escuro. Agua rasa: azul claro. Praia: areia. Planicie e
  floresta: verdes. Deserto: amarelo palido. Colina e montanha: cinzas. Neve: branco.
- Rio: azul claro animado.

## Compilar o APK

Sem Gradle. Usa so as ferramentas do Android SDK:

    ./build.sh

Precisa de JDK 17 ou mais novo, Android SDK build-tools 35.0.0 e a plataforma
android-35. O APK final fica em `out/app.apk`.
