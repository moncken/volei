# Cartões do Dia (widgets Android)

Dois widgets para a tela inicial, feitos para o Galaxy S24+ (One UI), Android 8 ou mais novo:

- **Curiosidades**: 150 curiosidades com explicação. Toque no cartão para ver o porquê.
- **Boas notícias**: 3 notícias por dia, de fontes diferentes, filtrando celebridades, política, tragédias e histórias pessoais banais. Toque no título para abrir a matéria.

Cartões em cor sólida, empilhados e levemente tortos, sobre fundo transparente. Toque no botão › ou nos cartões de trás para passar ao próximo: o da frente sai com animação e vai para o fim da pilha. (Widgets Android não aceitam arrastar com o dedo fora do StackView, que desenha os cartões em cascata; por isso a pilha é montada à mão.)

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
