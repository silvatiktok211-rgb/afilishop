# AfiliShop: visitas e curtidas no perfil

Base: `build/afilishop-2026-10-09-unificado` at `eef82689cb43616680ea5c07d9ae7d5e8672f5c1`.

## Comportamento

- “Editar perfil” e “Compartilhar” permanecem como ações com texto. O botão extra de adicionar pessoas foi removido; o menu existente mantém seus destinos.
- No próprio perfil, “Visitas” abre uma lista compacta com foto, nome e horário. Tocar em uma pessoa abre seu perfil.
- O histórico começa desativado. Só registra visitas quando os dois usuários ativaram a opção. Não revela visitas anteriores à ativação. Desativar apaga os registros identificados nos dois sentidos.
- A lista mostra a última visita de cada pessoa nos últimos 30 dias, com páginas de 30 pessoas.
- Em outro perfil, o coração permite curtir e desfazer. Cada conta tem uma curtida, com contagem separada das curtidas em vídeos.
- Bloqueios e permissões sociais são verificados no servidor. O usuário pode remover a própria curtida mesmo após bloqueio ou mudança de permissão.
- Visitas não geram push. Analytics de visitas e todas as funções de chat anteriores permanecem independentes.

## Ativação no backend existente

Executar **somente** `supabase/sql/profile_visits_and_likes.sql` no projeto Lovable usado por site e Android (`mdfmqslxlpwjczleyfjn`). Não executar o conjunto de migrations antigas. Não usar o projeto Supabase conectado de outro aplicativo.

O script é aditivo e repetível. Depende de `public.profiles(id,display_name,avatar_url)`, `auth.uid()`, `public.is_blocked_between(uuid,uuid)` e `public.social_features_allowed(uuid)` já usados no backend atual. Usa um schema privado com RLS e sem privilégios diretos de tabela para clientes. As funções públicas são invokers; as funções privilegiadas internas validam o usuário autenticado. Não adicionar o schema `afilishop_profile_social` à lista de schemas expostos pela Data API.

O SQL **não foi aplicado à produção** neste trabalho. Até a ativação, os novos controles mostram falha com retentativa; perfil, edição, vídeos e chat continuam disponíveis.

## Validação

`supabase/tests/profile_social.mjs` executa 39 verificações PostgreSQL com PGlite e um fixture isolado de autenticação, perfil, bloqueios e permissões. Cobre instalação repetida, usuário anônimo, acesso direto negado, histórico bilateral, exclusividade do dono, desativação, reativação, janela de 30 dias, paginação com horários iguais, auto-curtida, idempotência, bloqueio, restrição social, remoção de curtida, RLS e exclusão em cascata. O fixture não substitui uma validação no projeto Lovable.

`ProfileSocialTest` valida o contrato JSON usado pelo Android e timestamps reais do formato PostgreSQL. A compilação completa está pendente: o ambiente não consegue resolver `com.android.application:8.10.1`.

## Teste no aparelho após ativação

1. Compilar com workflow `afilishop-preview-1-4-24` na branch unificada.
2. Usar duas contas, ativar o histórico nas duas e visitar o perfil uma da outra. Confirmar nome, foto e horário somente na lista do dono.
3. Desativar em uma conta; confirmar remoção em ambas. Reativar não deve recuperar visitas antigas.
4. Curtir, desfazer, repetir toques e simular perda de conexão. A contagem deve atualizar imediatamente e voltar ao estado anterior quando o servidor recusar.
5. Bloquear uma conta; confirmar que não aparece na lista nem consegue curtir.
6. Trocar de conta durante uma requisição, navegar entre perfis e conferir telas estreitas/fontes ampliadas.
