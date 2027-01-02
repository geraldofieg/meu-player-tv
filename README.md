# Meu Player TV

Aplicativo pessoal para **Fire TV / Fire Stick, celular Android e TV Samsung (Tizen)** que reproduz listas de IPTV autorizadas pelo usuário. Foi feito para uso próprio e organiza canais, filmes e séries em categorias, com guia de programação, sinopse, trailer, busca, favoritos e ajustes de tela pensados para uma TV que corta as bordas da imagem.

> **Uso legal.** Use apenas transmissões próprias, de domínio público ou para as quais você tenha autorização. O aplicativo não fornece, vende nem procura conteúdo. Nenhum canal, servidor, lista, usuário ou senha vem incluído no código.

## Comece por aqui (para quem for dar continuidade)

**Regra: toda mudança atualiza este README** (e o `tizen/README.md`, se tocar a versão Samsung), na mesma entrega. O Geraldo não é programador: responder em português do Brasil, sem jargão, e avisar sobre custo e sobre o que muda no uso.

**Situação em 01/01/2027:** séries separadas por temporada (Tizen 1.9.0 e APK), ainda não conferido nos aparelhos. A tabela abaixo é o estado anterior, de 29/12/2026.

**Situação em 29/12/2026:**

| Onde | Versão | Estado |
| --- | --- | --- |
| TV Samsung 65" (sala) | Tizen 1.8.2 (tirar itens de Continuar assistindo) | Chega sozinha ao reabrir o app. 21:9 e botão de proporção confirmados na TV. O Automático não detecta filme gravado esticado em 16:9, e a TV não aceita o modo Preencher (CROPPED_FULL) |
| Celular | APK | Versão nova com **downloads** e **botão de legenda** (só no celular): falta testar no aparelho |
| Fire Stick (quarto) | APK | Atualizar para a 0.1.135 (não testada em aparelho; a correção da telinha só muda o celular) |

Os favoritos de filmes que já estão no Fire Stick sobem para a nuvem na primeira sincronização dele; as listas se somam.

## Regra obrigatória: toda alteração vale para as duas versões

O app existe em **duas versões**, e **toda alteração no aplicativo tem que ser feita nas duas, na mesma entrega**:

| Versão | Pasta | Onde roda | Como a atualização chega |
| --- | --- | --- | --- |
| APK (Android) | `app/` | Fire Stick e celular | Publicar pelo workflow **Compilar APK** (`workflow_dispatch`); o app avisa e instala |
| Tizen | `tizen/` | TV Samsung | Automática: a TV baixa da `main` ao abrir (ver `tizen/README.md`). Reinstalar só se mudar `config.xml`, `index.html`, `boot.js` ou o ícone |

Antes de encerrar uma mudança: alterar `app/` **e** `tizen/`, anotar as novidades nas duas (`app/src/main/assets/novidades.md` e `NEWS`/`VERSION` em `tizen/app.js`, além de `version` em `tizen/config.xml`), publicar o APK e fazer o merge na `main` (que já entrega a versão Tizen). Se algo não puder ser feito em uma das versões, avisar o Geraldo e anotar em `tizen/README.md`.

## Sincronização de favoritos (recurso particular)

Favoritos e "continuar assistindo" são sincronizados pelo Realtime Database do projeto Firebase **meu-player** (plano gratuito Spark), em `casas/<código>`. Engrenagem → **Sincronizar favoritos entre aparelhos** e digite o código em cada aparelho. Sem código, nada é enviado e o app funciona como antes (é o caso dos 2 colegas que usam o APK).

- **Quando sincroniza:** ao abrir o app ou voltar à tela principal, ao favoritar ou desfavoritar e ao sair de um vídeo (envia o ponto onde parou). Não há conferência de tempos em tempos.
- **Regras do banco** (Realtime Database, us-central1; `SEU-CODIGO` é trocado só no console, na conta pessoal do Geraldo): `".read": false`, `".write": false` na raiz e `true` apenas em `casas/SEU-CODIGO`.
- **Junção:** por item, vale a mudança mais nova; desfavoritar também se propaga. Lógica em `data/CloudSync.kt` e em `Sync` de `tizen/core.js`.
- O "Minhas Finanças" não participa: o projeto Firebase é só do player.
 Usuário e senha do IPTV não são enviados. O código fica só nos aparelhos e nas regras do banco: **nunca gravar o código no repositório**.

## Resumo do que o app faz

| Área | O que tem |
| --- | --- |
| Fonte de conteúdo | Login por **Xtream Codes** ou lista **M3U/M3U8** |
| Navegação | Abas **Ao vivo**, **Filmes** e **Séries**, com coluna de categorias à esquerda |
| Organização | **Continuar assistindo**, **Favoritos** (separados por aba), **Todos** e as categorias do servidor, na ordem original e com contagem |
| Busca | Campo de busca em cada aba, sem diferenciar acentos nem maiúsculas |
| Ao vivo | Logo do canal, programa atual com barra de progresso e o próximo (EPG) |
| Filmes | Grade de capas e tela de detalhes (sinopse, ano, gênero, duração, nota, direção, elenco) |
| Séries | Capa, sinopse e elenco, mais episódios com imagem e resumo |
| Trailer | Toca **dentro do app** (YouTube embutido) |
| Reprodução | Player Media3/ExoPlayer, com **continuar de onde parou** |
| Ajustes de tela | Margem de segurança, proporção do vídeo, tamanho da imagem |
| Legenda | Seis estilos de cor/contorno/faixa e quatro tamanhos |
| Diagnóstico | Log salvo no aparelho e vigia de travamentos |
| Atualização | Avisa quando sai versão nova (ao abrir e a cada 6 horas), baixa e instala por cima, sem perder favoritos |

## Como usar

### Primeira configuração

1. Abra o app. Na primeira vez, a tela **Configurar fonte** aparece sozinha.
2. Escolha **Xtream Codes**. O campo do servidor já vem com `http://livebr.in`, e dá para editar.
3. Digite **usuário** e **senha** na TV. Eles ficam guardados no aparelho, cifrados pelo Android Keystore, e não vão para o código nem para o log.
4. Toque em **Salvar e abrir**.

Para usar uma lista **M3U**, escolha a opção M3U/M3U8 e cole o link completo.

Para mudar a fonte depois: engrenagem (canto direito da barra de cima) → **Configurar fonte**.

### Tela principal

- Linha de cima: **Ao vivo | Filmes | Séries | dia, data e hora (24h) | Buscar | engrenagem**. A data começa alinhada com a lista; a busca ocupa o resto e, ao clicar, cresce por cima da data.
- No fim do menu da engrenagem aparece o **vencimento da assinatura** (só Xtream, lido do servidor ao abrir o menu), em amarelo quando faltar 7 dias ou menos.
- A engrenagem abre o menu com **Ajustes de tela e legenda**, **Ver log de diagnóstico**, **Configurar fonte**, **Sincronizar favoritos entre aparelhos**, **Novidades das versões** e **Procurar atualização**.
- No celular o app abre sempre deitado. No player e no trailer, as barras do Android ficam escondidas (`Device.immersive`); arrastar da borda mostra por alguns segundos.
- **Novidades das versões** mostra o que mudou em cada versão. Depois de cada atualização, o app (APK e TV Samsung) mostra uma vez **tudo o que mudou desde a última versão que a pessoa tinha**, mesmo que ela tenha pulado várias. O texto fica em `app/src/main/assets/novidades.md`.
- Coluna da esquerda: categorias. Ao andar nela, a lista da direita troca sozinha. Aperte a seta para a direita para entrar na lista.
- **Segure OK** em um item para adicionar ou remover dos favoritos. Os favoritos são separados por aba. A estrela aparece nas listas normais e não aparece dentro de **Favoritos**.
- Dentro de **Continuar assistindo**, segurar OK **tira o item da lista** (não mexe nos favoritos). Na série, saem os pontos de parada de todos os episódios.
- **Continuar assistindo** aparece em Filmes e Séries quando há algo começado e não terminado.
- O app sempre começa em **Ao vivo → Favoritos**, com o primeiro canal selecionado: ao abrir, ao ligar a TV e ao voltar pelo botão Home.
- As duas colunas têm uma **barrinha de rolagem** à direita, que mostra em que altura da lista você está.
- Ao voltar de um canal, filme ou série, o item que estava sendo assistido já volta **selecionado**.
- Na lista, **▼ no último item volta para o primeiro** do mesmo grupo. Segurando ▼, a lista para no último. Para trocar de grupo, use a seta para a esquerda.
- Engrenagem → **Restaurar favoritos do Geraldo (25 canais)**: recoloca os favoritos de Ao vivo da versão antiga, procurando pelo nome do canal. Soma aos favoritos que já existem e some do menu depois de usado.

### Adicionados recentemente

Em **Filmes** e **Séries**, logo depois de Todos: os 100 títulos mais novos pela data que o servidor Xtream manda (`added` nos filmes, `last_modified` nas séries, então série com episódio novo também sobe). Os grupos Reel Short e de adultos protegidos ficam de fora. Se o servidor não mandar data (ou em lista M3U), o grupo não aparece.

### Canal ao vivo

Com os controles escondidos, **▲ ou ◀** vai para o canal de cima na lista do grupo aberto (por exemplo, Favoritos) e **▼ ou ▶** vai para o de baixo. No fim da lista, volta ao começo. O nome do canal e a posição (ex.: 2/25) aparecem no canto por 4 segundos. O vídeo só troca quando você para de apertar, para não travar ao passar vários canais. Os botões de pause e avançar não aparecem sozinhos ao trocar de canal, para dar para trocar de novo na hora. **OK** mostra os controles; com eles na tela, as setas andam pelos botões. Nas TVs, a mesma faixa dos controles mostra o **programa atual** (horário, barra e quanto falta) e o **próximo**, sem aumentar a altura; só em fonte Xtream e só consulta o servidor quando a faixa aparece. Nas TVs, o primeiro botão da faixa é o **último canal** (⇄ e o nome), já selecionado: **OK, OK** vai até ele e, repetindo, volta. Só conta canal assistido por 10 segundos ou mais; sem canal anterior o botão não aparece; canal de grupo adulto nunca é guardado; depois de voltar, as setas seguem a lista daquele canal. A memória vale enquanto o app está aberto. No Fire TV, o canal ao vivo usa uma faixa própria (último canal, pausa, tela) no lugar dos controles padrão do player. Isso vale só para canais ao vivo: em filmes e séries as setas continuam voltando e adiantando o vídeo.

### No celular: telinha e janela flutuante

Só no celular Android (`Device.isPhone` desliga tudo no Fire TV e em TVs):

- **Telinha na lista** (só ao vivo): em tela cheia, **Voltar** leva para a lista com o canal continuando à direita. Tocar em outro canal troca a telinha; tocar na telinha (ou no mesmo canal) volta à tela cheia; **Voltar** de novo fecha. Ir para a aba **Filmes** ou **Séries** também fecha a telinha e para o canal.
- **Janela flutuante:** o botão **Início** encolhe o vídeo (PIP do Android 8+), a partir da tela cheia (canal, filme ou episódio) ou da lista com a telinha. Bloquear a tela para o vídeo.
- **Lista compacta:** na aba Ao vivo, cada canal usa `item_channel_compact.xml`, com ícone menor e altura calculada para caberem 5.
- **Setas na tela** (só ao vivo): em tela cheia, ⏮ e ⏭ da barra do player vão para o canal de cima e de baixo da lista.
- É sempre **um único player e um canal só** (`ui/PhonePlayback.kt`), por causa do limite de 1 conexão da conta.

### No celular: baixar filmes e episódios

Só no celular (`Device.isPhone`); Fire TV e Samsung não mudam (exceção combinada à regra das duas versões).

- **Baixar** fica na ficha do filme e em cada episódio. Quem baixa é o `DownloadManager` do Android: só no Wi-Fi, **um por vez** (os outros ficam na fila), com notificação, numa pasta privada do app (desinstalar apaga tudo). Código em `data/Downloads.kt` e `ui/DownloadUi.kt`.
- O grupo **⬇ Baixados** aparece em Filmes e Séries e lista tudo, com Assistir e Apagar. Sem conexão, o app abre direto nele.
- O áudio e as legendas embutidas vêm dentro do arquivo. O botão **Legenda** do player (filmes e episódios) escolhe ou desliga; legenda gravada na imagem não dá para desligar.
- **Limite de 1 conexão:** abrir um vídeo da internet durante um download mostra um aviso. **A testar no aparelho:** se o download derruba as TVs (ou o contrário) e se o servidor informa o tamanho antes de baixar.
- Segunda etapa, ainda não feita: buscar legenda no OpenSubtitles.

### Filme

Ao abrir um filme aparece a ficha com **Assistir**, **Favoritar** e, quando o servidor informa, **▶ Trailer**.

Controles do trailer: OK pausa e continua, ◀ ▶ voltam e avançam 10 segundos, Voltar fecha. Se o YouTube recusar tocar dentro do app, ou se o trailer não começar em 20 segundos, o app abre o aplicativo do YouTube.

### Série

A tela da série mostra capa, sinopse e elenco à esquerda e os episódios à direita. Com mais de uma temporada, há um botão para cada uma acima da lista, que mostra só os episódios da escolhida (nas TVs, ▲ no primeiro episódio leva aos botões). A tela abre no último episódio aberto no aparelho ou com ponto de parada vindo de outro (`ui/Seasons.kt`).

**Assistidos:** o episódio que chega ao fim fica marcado (barra cheia e "✓ Assistido"); o começado mostra quanto falta; o botão da temporada tem um tracinho proporcional. Segurar OK no botão marca ou desmarca a temporada. As marcas sincronizam em `casas/<código>/seen` (`data/WatchedStore.kt`, `Seen` em `tizen/core.js`). O que terminou antes desta versão não tem marca. A pedido do Geraldo, aparelhos com código da casa já começam com Emily em Paris marcada (temporadas 1 a 5 e T6E01): é um caso fixo no código, que pode sair depois. Segure OK em um episódio para favoritar.

### Continuar de onde parou

- O app grava a posição de filmes e episódios a cada 10 segundos e ao sair.
- Ao reabrir um item parado depois de 15 segundos, aparece **Continuar de HH:MM:SS** ou **Começar do início**.
- Conta como terminado, e o registro é apagado, se faltar menos de 1 minuto ou se passou de 95%.
- Canais ao vivo não guardam posição.

### Ajustes de tela e legenda

Abra pela engrenagem da tela principal, pela **engrenagem da barra do player** ou pela tecla **Menu** do controle. Se o vídeo tiver mais de um idioma de áudio, a engrenagem do player também oferece **Idioma do áudio**. As mudanças valem na hora e ficam salvas. Com o vídeo aberto, a janela fica no canto, sem escurecer a imagem. Em filmes e séries há também o botão **▭ proporção** na barra do vídeo: cada OK passa para a próxima.

Em filmes e séries a proporção escolhida vale **só para aquele título** (na série, para todos os episódios) e fica no aparelho; os demais abrem no Automático. Canais ao vivo usam uma escolha única. O Automático segue o tamanho informado pelo vídeo: um arquivo gravado já esticado em 16:9 não é detectado, e aí se escolhe 21:9 à mão.

Com o vídeo aberto, o botão e a janela **pulam as opções que dariam a mesma imagem**: num vídeo 16:9 em tela 16:9 ficam só Automático, 4:3 e 21:9.

| Ajuste | Opções |
| --- | --- |
| Margem de segurança | 0% a 10% (padrão 4%). Afasta menus, botões, tempo e legenda das bordas que a TV corta |
| Proporção do vídeo | Automático (padrão), Forçar 16:9, Forçar 4:3, Forçar 21:9, Preencher a tela (corta as bordas), Esticar até as bordas |
| Tamanho da imagem | 50% a 100%, de 5 em 5 |
| Estilo da legenda | Branca com contorno preto, branca com sombra, branca sobre faixa preta, amarela com contorno, preta com contorno branco, preta sobre faixa clara |
| Tamanho da legenda | Pequena, Média, Grande, Muito grande |

O modo **Automático** mostra cada vídeo na proporção real: 16:9 para quem já é 16:9 e faixas pretas nos demais, sem esticar. As opções de forçar existem para quando o servidor entrega a proporção errada. O estilo de legenda só vale para legendas de texto; legendas em imagem não mudam.

### Log de diagnóstico

Engrenagem → **Ver log de diagnóstico**. Abre mostrando só os problemas, do mais novo para o mais antigo. **Ver tudo** mostra os eventos normais. **Limpar log** apaga tudo.

O log anota:

- travamentos da tela (mais de 2,5 s sem responder) com o ponto do código onde parou;
- erros que fecham o app;
- memória em uso e atividade do coletor de lixo;
- pedidos de memória do Android e, no Android 11 ou mais novo, o motivo do último encerramento;
- tempo e tamanho das respostas do servidor, carregamento da lista, buscas, ficha do filme, trailer e mudanças de ajuste.

Usuário e senha são trocados por `***` antes de gravar. O arquivo fica em `Android/data/com.geraldofieg.meuplayertv/files/meu-player-tv-log.txt` no aparelho.

## Instalação no celular Android

Baixe `https://github.com/geraldofieg/meu-player-tv/releases/download/v0.1.0/meu-player-tv-v0.1.0.apk` no celular, toque no arquivo e permita instalar dessa fonte. As atualizações chegam pelo próprio app.

## Instalação na TV Samsung

Ver `tizen/README.md`.

## Instalação no Fire Stick

O APK fica na [release v0.1.0](https://github.com/geraldofieg/meu-player-tv/releases/tag/v0.1.0), no arquivo `meu-player-tv-v0.1.0.apk`.

1. Instale o app **Downloader** no Fire Stick.
2. Digite no Downloader o endereço de download do APK, ou um código curto gerado em [go.aftvnews.com](https://go.aftvnews.com) para esse endereço. O código aponta para o endereço do arquivo, que não muda entre versões.
3. Baixe e instale.
4. Se aparecer **App não instalado**, desinstale o app antigo e instale de novo. Será preciso digitar usuário e senha outra vez. Isso acontece uma única vez, ao sair das versões antigas (sem lacre fixo) para a primeira com lacre fixo.

### Atualizações

O app confere o arquivo `version.json` da release ao abrir e a cada 6 horas, só na tela principal. Se houver versão nova, pergunta **Atualizar agora / Depois**. Em "Atualizar agora", baixa o APK e abre o instalador do Fire TV. Na primeira vez, o Fire TV pede para liberar **Instalar apps desconhecidos** para o Meu Player TV. A versão nova entra por cima e mantém login, favoritos e posição dos filmes. Também dá para procurar na mão: engrenagem → **Procurar atualização**.

O número da versão (`0.1.N`) é o número da execução do robô no GitHub. O nome do arquivo e o endereço do APK nunca mudam.

A release e o código de download só funcionam enquanto o repositório estiver **público**. Se ele virar privado, o Downloader deixa de conseguir baixar o arquivo.

O app não foi publicado na Amazon Appstore. O APK é do tipo `debug`, assinado com o **lacre fixo** `app/signing/meu-player-tv.p12`. O arquivo fica no repositório trancado por senha forte, e a senha fica só no segredo `ANDROID_KEYSTORE_PASSWORD` do GitHub. Sem esse segredo o robô não publica (ele confere o lacre antes). Se o lacre mudar, nenhuma versão nova instala por cima e os favoritos se perdem na reinstalação: não troque esse arquivo.

## Como o app é montado

| Pasta ou arquivo | Função |
| --- | --- |
| `data/XtreamClient.kt` | Lê a API Xtream: categorias, canais, filmes, séries, EPG curto, ficha de filme e de série |
| `data/M3uParser.kt` | Lê listas M3U e separa canais, filmes e séries pelo nome e pelo grupo |
| `data/ContentRepository.kt` | Escolhe entre Xtream e M3U |
| `data/HttpSupport.kt` | Segue páginas de desvio em HTML/JavaScript e mascara credenciais em mensagens |
| `data/SecureProfileStore.kt` | Guarda a fonte cifrada com o Android Keystore |
| `data/FavoritesStore.kt` | Favoritos |
| `data/ProgressStore.kt` | Posição de filmes e episódios |
| `model/Models.kt` | Modelos de dados |
| `ui/MainActivity.kt` | Tela principal: abas, categorias, busca, EPG sob demanda |
| `ui/Recent.kt` | Grupo "Adicionados recentemente" |
| `ui/LiveBar.kt`, `ui/LiveQueue.kt` | Faixa do canal ao vivo na TV, lista de canais e memória do último canal |
| `ui/ProgramPanel.kt`, `ui/ScreenInfo.kt` | Programação na faixa do canal (TV) e textos do relógio e do vencimento |
| `ui/DetailsActivity.kt` | Ficha do filme |
| `ui/SeriesActivity.kt` | Tela da série |
| `ui/PlayerActivity.kt` | Player, retomada, proporção, tamanho e legenda |
| `ui/TrailerActivity.kt`, `ui/Trailer.kt` | Trailer embutido (WebView com a API do YouTube) |
| `ui/ScreenSettingsDialog.kt`, `settings/` | Janela de ajustes, preferências e margem de segurança |
| `ui/SetupActivity.kt` | Configuração da fonte |
| `ui/LogActivity.kt`, `debug/` | Tela de log, gravação em arquivo e vigia de travamento |
| `update/` | Procura versão nova, baixa e abre o instalador |
| `MeuPlayerApp.kt` | Inicia o log, registra erros fatais e aplica a margem de segurança nas telas |

Principais bibliotecas: Media3/ExoPlayer, OkHttp, Coil (imagens), RecyclerView e Kotlin Coroutines.

## Pontos técnicos que importam

- **Crachá do app (User-Agent).** Muitos servidores recusam aplicativos desconhecidos. O app se identifica como um navegador comum, tanto nas consultas à lista quanto no player. Isso resolveu o erro "formato inesperado" do início.
- **Páginas de desvio.** Se o servidor responde com uma página HTML que redireciona por JavaScript, o app segue o desvio por até 3 saltos.
- **Memória e desempenho.** A busca monta um índice de nomes uma única vez e filtra em segundo plano. Isso corrigiu o travamento com mais de 17 mil filmes. O EPG só é pedido para os canais visíveis, com no máximo 4 pedidos ao mesmo tempo, e fica em cache até o programa acabar.
- **EPG, ficha e trailer** dependem da API Xtream. Em listas M3U essas informações não aparecem.
- **Endereço padrão.** Só o servidor `http://livebr.in` vem preenchido na configuração. Usuário e senha nunca ficam no código.

## Compilação

O workflow `Compilar APK` (`.github/workflows/build-apk.yml`):

- roda os testes e gera o `app-debug.apk` a cada push na `main` e em pull requests;
- guarda o APK como artefato por 30 dias;
- ao ser disparado manualmente (`workflow_dispatch`), apaga o APK antigo da release `v0.1.0`, envia o novo e mantém na descrição da release o link para copiar e gerar o código do Downloader.

Requisitos para compilar localmente: Java 17, Android SDK 35 e Gradle 8.10.2.

Testes automáticos (`app/src/test`): leitura de M3U, endereços de stream, categorias, EPG, ficha de filme, link do trailer, regras de "continuar assistindo" e mascaramento de credenciais no log.

## Limitações conhecidas

- Servidores Xtream diferentes podem ter variações que o app ainda não cobre. Se uma lista não carregar, a mensagem de erro mostra o começo da resposta do servidor, com usuário e senha escondidos.
- O trailer embutido depende do navegador interno do Fire Stick e de o vídeo permitir exibição fora do YouTube.
- Sem o código de sincronização, a posição de "continuar assistindo" e os favoritos ficam só no aparelho, e desinstalar o app apaga tudo.
- A release e o arquivo continuam com o nome `v0.1.0` para o link do Downloader não mudar. A versão real (`0.1.N`) aparece no app e no `version.json`.
- **Um canal por vez.** A conta no servidor permite só 1 conexão ao mesmo tempo. Por isso não há tela dividida nem um **segundo** canal na telinha (a janela flutuante do celular mostra o mesmo canal e não conta como outro): a versão 0.1.66 testou a telinha, o servidor cortou o segundo canal, e ela foi retirada na 0.1.72. Se duas pessoas usarem o mesmo login ao mesmo tempo, quem abre um canal derruba o outro. Para mudar isso, o dono do servidor precisa aumentar o limite da conta.

## Itens fora do app, no repositório

- Na página de releases existe um **rascunho** chamado "APK Lotus (terceiros)", com um aplicativo de outra empresa baixado para estudo. Ele não faz parte do Meu Player TV, e rascunhos não aparecem para quem não tem acesso de edição. Convém apagá-lo antes de qualquer divulgação do repositório.
- Existem branches antigos de trabalho (por exemplo `baixar-apk-lotus` e `lotus-ajustado`) que não são usados pelo app.

## Histórico resumido

1. Primeiro player com Xtream e M3U, abas e favoritos.
2. Correção de conexão: crachá do app e leitura de respostas diferentes do servidor.
3. Categorias do servidor em coluna e favoritos por aba.
4. EPG, capas, sinopse, trailer e busca.
5. Correção do travamento da busca e criação do log de diagnóstico.
6. Ajustes de tela e legenda, trailer dentro do app e botões com seleção mais visível.
7. Continuar de onde parou.
8. Tela principal compacta com menu na engrenagem.
9. Servidor Xtream padrão preenchido na configuração.
10. Trailer volta a tocar dentro do app (o YouTube exigia a identificação do app) e log detalhado do trailer.
11. 0.1.53: lacre fixo do APK, aviso de versão nova com atualização por cima, lista em loop, início em Ao vivo → Favoritos e restaurar favoritos do Geraldo.
12. 0.1.55: barrinha de rolagem, foco volta no item assistido e troca de canal pelas setas no Ao vivo.
13. 0.1.59: engrenagem do player com tela e legenda (e idioma do áudio) e Novidades das versões.
14. 0.1.63: controles não aparecem sozinhos ao trocar de canal.
15. 0.1.66 a 0.1.72: teste da telinha no canto (PIP) e do limite de conexões; retirada por o servidor permitir 1 canal por vez.
16. 0.1.81: versão para TV Samsung (Tizen) e sincronização de favoritos e "continuar assistindo" pelo Firebase **meu-player**.
17. Tizen 1.2.0: a TV Samsung passa a se atualizar sozinha ao abrir.
18. 0.1.85: no celular o app abre sempre deitado.
19. 0.1.90 (e Tizen 1.3.0): o aviso de novidades junta todas as versões que a pessoa ainda não tinha visto.
20. 0.1.95: no celular, telinha do canal ao lado da lista e janela flutuante.
21. 0.1.103: no celular, lista de canais compacta (5 por tela) e setas ⏮ ⏭ trocando de canal.
22. Tizen 1.3.1: o vídeo de filmes e séries deixa de ficar atrás da ficha.
23. Senha de 4 números nos grupos com "Adultos" no nome, só nas TVs (Fire TV e Samsung). Cada aparelho cria e guarda a sua; itens protegidos ficam fora de Todos, Favoritos, busca e Continuar assistindo.
