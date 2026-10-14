# Respostas da IA no Android — 14/10/2026

A resposta para links sem resultados passa a dizer que os detalhes não puderam ser carregados e pergunta pelo nome, marca ou modelo. Não afirma que o anúncio está inativo, que o link está errado ou que abriu um produto exato sem evidência.

- Saudações, ajuda, agradecimentos, seleção, validação e publicação usam linguagem mais direta. “Não deu certo” e “E agora?” após falha de link oferecem continuidade sem iniciar outra pesquisa automaticamente.
- O app extrai a URL quando o usuário cola o texto de compartilhamento junto com o link. Preserva query e fragmento de afiliado; valida o host por limite de domínio, sem aceitar o nome da loja no endereço de terceiros. A resolução de links curtos continua no serviço existente.
- Uma nova busca limpa os resultados anteriores antes da consulta, para não mostrar produtos antigos sob uma mensagem de falha. Respostas de conversa não sobrescrevem o termo usado por “Mais opções”.
- Erros de limite diário, sessão, acesso, link divergente, produto indisponível e vitrine cheia recebem orientações próprias a partir do código do servidor. Falhas genéricas não expõem texto técnico.
- Link apenas aceito não é apresentado como correspondência confirmada. A autorização de publicação e os critérios de validação do servidor não foram alterados.

Não há mudança no banco, no login, nos serviços do Mercado Livre, nos preços ou nas regras de publicação. Este ajuste não comprova que o servidor consegue carregar todo link compartilhado.

## Verificação

- 6 testes JUnit aprovados: texto compartilhado, parâmetros preservados, domínios indevidos, ausência de promessas falsas, continuidade da conversa e erros com recuperações diferentes.
- Compilação Kotlin/Compose isolada aprovada para a tela e o repositório completos, com dependências reais e fixtures apenas de IDs de recursos/BuildConfig; isso não equivale ao build do APK.
- Análise sintática dos 4 arquivos Kotlin alterados/novos sem erros; `git diff --check` aprovado.
- O build completo permanece bloqueado no ambiente pela resolução do plugin Android `com.android.application:8.10.1`, como verificado na atualização anterior da mesma sessão. Nenhuma configuração de compilação foi alterada.
- Sem teste em aparelho ou consulta autenticada ao Mercado Livre. No APK, conferir um link com resultados, um sem resultados, texto compartilhado com link, “não deu certo”, pesquisa por nome e limites de uso.
