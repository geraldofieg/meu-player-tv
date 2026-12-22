# Meu Player TV

Aplicativo pessoal para Fire TV que reproduz fontes IPTV autorizadas pelo usuário.

## Recursos da primeira versão

- Login por **M3U/M3U8** ou **Xtream Codes**.
- Abas **Ao vivo**, **Filmes**, **Séries** e **Favoritos**.
- Temporadas e episódios fornecidos por servidores Xtream Codes.
- Reprodução pelo Android Media3/ExoPlayer.
- Navegação preparada para controle remoto.
- Credenciais cifradas no aparelho com Android Keystore.
- Nenhum canal, servidor, lista ou credencial incluído no aplicativo.

## Limitações

- Em listas M3U, a separação entre canais, filmes e séries depende do campo `group-title` e dos nomes fornecidos pela lista.
- A versão `0.1.0` é um APK de teste. Ela não foi enviada à Amazon Appstore.
- Servidores diferentes podem implementar variações incompatíveis da API Xtream Codes.

## Uso legal

Use apenas transmissões próprias, de domínio público ou para as quais você tenha autorização. O aplicativo não fornece, vende nem procura conteúdo.

## Compilação

O workflow `Compilar APK` executa os testes e gera `app-debug.apk`. O artefato fica disponível na execução correspondente do GitHub Actions.

Requisitos para compilação local: Java 17, Android SDK 35 e Gradle 8.10.2.
