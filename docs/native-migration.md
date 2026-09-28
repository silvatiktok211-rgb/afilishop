# Migração nativa AfiliShop — estado da branch

Esta branch adiciona checkout Mercado Pago, webhook de pagamento, OAuth de
autorização de vendedores, URLs temporárias de R2 e DDL complementar. O build
usa plugins oficiais do TanStack/Cloudflare em vez do preset de build Lovable.
O login Google usa Supabase Auth. `.lovable/` não foi modificada.

## Preparação do ambiente

1. Crie um projeto Supabase próprio e restaure **todas** as migrações e dados
   existentes. A migração `20260928000000_native_commerce.sql` acrescenta as
   novas tabelas; as cinco tabelas solicitadas não substituem as dezenas de
   tabelas e funções já consumidas pelo app. Compare contagens, chaves e RLS.
2. Configure Google/Facebook no Supabase Auth e autorize o novo domínio e
   callbacks do app Android. Os usuários existentes precisam ser preservados
   no `auth.users`; sem exportação/importação do Auth, contas e sessões não
   migram automaticamente.
3. Configure as variáveis de `.env.example` no servidor e as `VITE_*` públicas
   no build. Cadastre `MERCADOPAGO_REDIRECT_URI` exatamente no aplicativo
   Mercado Pago e o webhook `/api/webhooks/mercadopago` para eventos `payment`.
4. Configure o bucket R2 com CORS para `PUT` do domínio web, um domínio público
   de leitura em `R2_PUBLIC_BASE_URL` e chaves restritas ao bucket. URLs de
   assinatura usam o endpoint S3 em `R2_ENDPOINT`, não o domínio público.
5. Exporte os objetos existentes dos buckets Supabase Storage e os dois assets
   `src/assets/*.asset.json` da antiga plataforma. Copie-os para R2 ou
   `public/`, atualize as URLs persistidas e confirme acessibilidade antes de
   desligar os endereços antigos. O arquivo de vídeo Nike também precisa estar
   em `public/videos/` ou ter sua URL substituída no componente.
6. Atualize domínio/callbacks nos clientes Android e TWA, SEO, assetlinks e
   parâmetros de publicação. A assinatura Google Play do Android continua
   usando o fluxo existente.

## Verificação antes da troca de tráfego

- `pnpm install --frozen-lockfile`, `pnpm exec tsc --noEmit`, `pnpm build`,
  `pnpm test`.
- Teste login Google, e-mail e retorno Android em domínio próprio.
- Compare telas em temas claro/escuro, logos, banners, vídeo e vitrine com o
  ambiente atual, usando as mesmas contas e dados. O CSS e tokens originais
  não foram alterados nesta branch.
- Faça pagamento aprovado e recusado com credenciais de teste, confira a
  assinatura do webhook, reentrega idempotente e `transactions`,
  `user_subscriptions`, `users.vip_status`, notificações e atualização VIP.
- Teste upload, download e leitura pública do R2. A rota presign já atende
  uploads novos de produtos, vídeos publicados e banners; outros pontos do
  app ainda usam buckets Supabase e precisam ser migrados após exportar seus
  objetos e validar as regras de acesso.

## Dependências ainda em transição

- A integração MCP e suas rotas utilizam `@lovable.dev/mcp-js`. Ela não é
  responsável pelo login nem pelo build, mas precisa ser substituída para a
  independência integral solicitada.
- URLs de marca em `*.asset.json` apontam para `/__l5e/assets-v1/...`.
  Os binários não estão no repositório; não é possível garantir a preservação
  visual sem exportá-los.
- `site_settings`, `banners`, `products`, `notifications` e os gatilhos FCM
  existentes seguem canônicos. `store_settings` guarda os campos pedidos,
  mas não altera cores até a equivalência HEX/RGB dos tokens OKLCH ser
  conferida visualmente.
- O webhook só ativa VIP para uma transação previamente criada pelo servidor
  e com valor igual ao plano. Não ative o fluxo em produção antes de validar
  a migração SQL e testar o Mercado Pago com a conta de destino.
