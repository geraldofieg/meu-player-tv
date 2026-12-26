# Histórico de versões do app (Novidades)

O app mostra `app/src/main/assets/novidades.md` em Engrenagem → "Novidades das versões" e, uma vez, depois de cada atualização.

Toda mudança que o usuário perceba precisa entrar nesse arquivo, no mesmo PR:

- A seção do topo se chama sempre `## Nova versão` (o app troca esse título pelo número instalado).
- Linhas `- ` curtas, em português simples, dizendo o que mudou para quem usa (sem termos técnicos).
- Ao começar a próxima versão: renomeie a `## Nova versão` anterior para `## Versão 0.1.N • dd/mm/aaaa`, com o N publicado (número da execução do workflow "Compilar APK" que publicou), e crie uma nova `## Nova versão` em cima.
- Mudanças só de código, documentação ou robô, sem efeito para quem usa, não entram.
