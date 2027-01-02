# Meu Player TV para Samsung (Tizen)

Versão do app para TVs Samsung. Não substitui o app do Fire TV (pasta `app/`). **Toda alteração no app vale para as duas versões** (veja o README da raiz).

## Atualização automática

A cada abertura o app baixa de `main/tizen/` os arquivos listados em `version.json` (`boot.js`). Se falhar, usa a cópia do instalador. **Publicar uma mudança = fazer o merge na `main`** (pode levar uns 5 minutos para chegar à TV).

Em toda mudança: subir a versão em `version.json`, `VERSION`/`NEWS` em `app.js` e `LOCAL.version` em `boot.js`. Arquivo novo entra na lista `files` do `version.json` e do `boot.js`.

Só exigem reinstalar: `config.xml`, `index.html`, `boot.js` e `icon.png`.

Gerar o instalador: `cd tizen && zip -X ../MeuPlayerTV.wgt config.xml index.html boot.js style.css view.js core.js player.js app.js version.json icon.png`

Instalação: TV em modo desenvolvedor (Apps → 12345) e Apps2Samsung. A assinatura é feita na instalação.

O `.wgt` não fica guardado no repositório: gere-o de novo com o comando acima quando precisar.

Ainda sem trailer. A 1.3.0 passa a mostrar, uma vez depois de atualizar, tudo o que mudou desde a versão anterior (▲ ▼ rolam o texto). A 1.2.0 foi instalada e abriu na TV do Geraldo (Samsung 65" Crystal UHD) em 26/12/2026. A atualização automática foi testada só em navegador com servidor simulado; falta confirmar na TV na primeira mudança publicada.

## Guia na faixa, relógio e vencimento (1.5.0)

Igual ao Fire TV. A consulta do guia com o vídeo aberto ainda precisa ser conferida na TV (a conta permite 1 conexão). Testado em navegador com servidor simulado.

## Proporção e faixa do vídeo (1.8.0)

Botão de proporção na faixa (filmes e séries), faixa mais baixa e janela de ajustes no canto. No AVPlay, `setDisplayMethod` é chamado antes de `setDisplayRect`: na ordem inversa o 21:9 não mudava a imagem na TV do Geraldo. A correção foi testada só em navegador; falta confirmar na TV. O log de diagnóstico anota a área aplicada e a resolução do vídeo (linhas `tela:`).

## Busca por cima da data (1.8.1)

Só na Samsung: `layoutTop` não mede nada com a tela inicial escondida. No APK o topo é montado pelo Android e não usa essa conta.

## Último canal (1.6.0)

Igual ao Fire TV: OK, OK volta para o último canal assistido por 10 segundos ou mais. Testado em navegador com servidor simulado; falta conferir na TV.

## Senha dos grupos de adultos

Vale nas duas TVs (Fire TV e Samsung); o celular não tem bloqueio. A senha fica só no aparelho (não sincroniza e não está no código). Esqueceu: reinstalar o app na TV Samsung, ou limpar os dados do app no Fire TV.

## Temporadas nas séries (1.9.0)

Botões de temporada acima dos episódios, como no APK. A coluna da esquerda não mudou na Samsung (a sinopse já tinha espaço). Testado em navegador com servidor simulado; falta conferir na TV.

## Assistidos (1.10.0)

Como no APK. Testado em navegador com servidor simulado; falta conferir na TV.

## Diferença em relação ao APK

- As setas de canal tocáveis na tela, a lista compacta de canais, a telinha na lista e a janela flutuante são só do celular Android; não existem na TV Samsung (nem no Fire Stick).
