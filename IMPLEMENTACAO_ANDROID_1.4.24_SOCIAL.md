# AfiliShop 1.4.24 — interações, moderação e molduras

Base: `fix/android-auth-interactions-review-2026-10-02`, commit `b0f0772517ebc94184600334b31ec54d2f7d3e3f`. Alterações na implementação oficial em `android-native/source/`. A versão e o código de versão da base são mantidos.

## Comportamento implementado

- Visualizações são qualificadas após 2,5 segundos de reprodução efetiva. Pausa e buffering não contam. O contador responde imediatamente, confirma a gravação, reverte falhas e recebe alterações pelo Realtime do vídeo ativo. A reconciliação de 30 segundos cobre reconexões.
- Abrir uma conversa remove o indicador imediatamente. `mark_conversation_read` atualiza os recibos e o contador da caixa de entrada na mesma transação. Atualizações de mensagens, recibos e reações também entram no fluxo Realtime.
- A Home usa banners de imagem e mantém o menu (+), sem player de destaque, botão de WhatsApp ou alternância de tema. A paleta padrão de cada rota é mantida. Miniaturas de descoberta de vídeos continuam acessíveis.
- Seguidores e seguindo abrem uma lista com abas, busca, paginação, avatares, acesso aos perfis e ações seguir/deixar de seguir. A resposta indica relações mútuas.
- Autores podem corrigir comentários de vídeos e mensagens. Curtidas são idempotentes, protegidas por conta/participação, com retorno do total confirmado. Mensagens de outras conversas e alterações de textos alheios são recusadas pelo servidor.
- O painel administrativo consulta os vídeos diretamente, incluindo os desativados, e usa o próprio vídeo como fallback da capa. Cada usuário oferece banir/desbanir, pausar/liberar novas publicações, desativar publicações e consultar os últimos 100 eventos. As ações são auditadas. Uma conta não pode liberar a própria pausa, retirar o próprio banimento ou reativar conteúdo moderado.
- O sino recebe somente registros ativos, dentro da validade, permitidos pelas preferências e com destinos existentes. Links externos, vídeos desativados, perfis indisponíveis e conversas de terceiros são excluídos da consulta.
- Recomendações usam categorias de produtos favoritos ou vistos nos últimos 30 dias. Apenas novidades reais dos últimos sete dias são elegíveis. Limites: uma em 24 horas, três em sete dias, uma pendente por vez e nenhuma repetição do mesmo produto. Contas sem histórico de interesse ou com promoções desabilitadas não recebem recomendações.
- Administradores aprovados em `user_roles` têm acesso às 20 molduras. Usuários desbloqueiam níveis com 0, 100, 500 e 1.500 XP. O servidor concede XP por acesso diário, reprodução, curtidas, seguidores, comentários, mensagens e publicações; o teto é 100 XP/dia. Descurtir e curtir novamente não duplica XP. XP cosmético não concede acesso a planos pagos.
- Após quatro dias sem acesso, a moldura fica oculta. O nível, o XP e a escolha são preservados. Voltar ao aplicativo restaura o benefício, e atividades continuam a progressão. Administradores permanecem liberados.

## Ativação do backend

Aplicar, em ordem, após validar em staging:

1. `20261003180000_native_social_interactions_and_moderation.sql`
2. `20261003181000_profile_frame_xp_and_activity.sql`
3. `20261003182000_active_and_balanced_notifications.sql`

Essas migrations não foram executadas no Supabase de produção por esta entrega. O novo cliente depende desses contratos. O antigo script opcional `supabase/sql/profile_frames.sql` foi substituído por uma indicação das migrations oficiais; a regra provisória por assinatura foi removida.

## Validação

- As cinco suítes existentes de testes Node passaram localmente.
- Testes PostgreSQL isolados cobrem recibos, edição por proprietário, sigilo de mensagens, curtidas idempotentes, moderação, XP, inatividade, restauração e limites/preferências das recomendações. O workflow `Native social 1.4.24 regression` executa a fixture sem se conectar ao Supabase da aplicação.
- Testes JUnit adicionais cobrem destinos de notificações e rejeição de links externos/malformados. O workflow Android existente compila, executa os testes e o lint.
- Compilação Android, execução PostgreSQL e teste em aparelho dependem dos ambientes de CI/staging. O workspace local não possui SDK Android, Gradle ou PostgreSQL. Não se declara validação em aparelho nem APK instalado.
