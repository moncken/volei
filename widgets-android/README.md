# Cartões do Dia (widgets Android)

Dois widgets para a tela inicial, feitos para o Galaxy S24+ (One UI), Android 8 ou mais novo:

- **Curiosidades**: 150 curiosidades com explicação. Toque no cartão para ver o porquê.
- **Boas notícias**: 3 notícias por dia, de fontes diferentes, filtrando celebridades, política, tragédias e histórias pessoais banais. Toque no título para abrir a matéria.

Dois modos, escolhidos no app:

- **Deslizar (padrão):** deslize o cartão da frente para cima ou para baixo. Usa o StackView do Android, o único componente de widget que aceita gesto; os cartões de trás aparecem só como bordas coloridas, como no protótipo. Cada cartão é uma imagem desenhada em `Arte.kt` (o launcher da Samsung ignora fontes próprias em widgets), com ícone da categoria, rótulo, botão e contador. Os cartões precisam ocupar todo o espaço (minWidth/minHeight grandes em `item_cartao_N.xml`): se forem menores que a área, o Android espalha a pilha em escada. `PilhaTest` desenha a pilha real em `build/visual/pilha_*.png`.
- **Tocar:** cartões tortos como no protótipo, com animação ao passar, mas só por toque (botão › ou cartões de trás). Widgets não aceitam arrastar nesse desenho.

As notícias são buscadas pelo próprio app, no celular, a cada 4 horas (WorkManager), com internet. As 3 escolhidas ficam fixas até o dia seguinte.

## Instalar

1. Baixe `apk/CartoesDoDia.apk` no celular.
2. Abra o arquivo e permita "instalar apps desconhecidos" para o navegador ou o app Arquivos, se o Android pedir.
3. Abra o app **Cartões do Dia** e toque em "Adicionar … à tela inicial", ou segure um espaço vazio da tela › Widgets › Cartões do Dia.

## Compilar

Precisa do JDK 17+ e do Android SDK 35. Rode `gradle assembleRelease` nesta pasta. `gradle testDebugUnitTest` gera imagens dos cartões em `build/visual/`. Com `-Dnoticias.live=true`, também testa a busca de verdade nos feeds.

A chave de assinatura (`app/widgets.keystore`) fica fora do Git. Sem ela, o build usa a chave de debug, e o Android pede para desinstalar a versão anterior antes de instalar a nova.

## Onde mexer

- Curiosidades: `app/src/main/assets/curiosidades.json`
- Fontes e filtro de notícias: `app/src/main/java/br/moncken/widgets/Noticias.kt`
- Cores: `app/src/main/res/drawable/card_*.xml`

## Tempo (pixel art)

- `Tempo.kt`: previsão do Open-Meteo (grátis, sem chave) para o Grajaú, ou "onde estou" pelo botão no app. Decide o clima de cada hora (noite, névoa da manhã, sol, nublado, chuva, pôr do sol, anoitecer) e o texto da condição.
- `Cena.kt`: desenha a cena pixel a pixel em 180 de largura (lago com reflexo, montanha com neve, casinha, pinheiros, juncos, sol/lua, nuvens, chuva) e amplia sem suavizar.
- `TempoArte.kt`: nome, condição, temperatura em fonte pixelada e a barra das 24 horas por cima da cena; o mesmo desenho serve o widget e a camada de arrastar.
- `widget_tempo.xml`: 24 faixas de toque invisíveis na borda esquerda (0h no topo, 23h logo acima da barra). A faixa da hora i vai da altura dela até o fundo, na largura toda, para que o retângulo informado pelo launcher dê a posição exata do widget.
- `ReguaActivity.kt`: o toque pula para a hora e abre uma camada transparente, sem animação, exatamente por cima do widget; ali o arrasto troca a hora ao vivo. Ao soltar, encaixa na hora, o widget fica nela e volta sozinho à hora atual depois de 5 minutos.
- Testes: `TempoTest` desenha as 24 horas em `build/visual/tempo_*.png`; `ReguaTest` confere as faixas, a posição da camada e o arrasto. `-Dtempo.live=true` busca a previsão de verdade.
