# Integração Mercado Livre — Plano de Implementação

Implementação completa da integração oficial do Mercado Livre, com painel admin, importação por VIPs e exibição na Home.

## Decisão de arquitetura importante

O projeto está em **TanStack Start** — a knowledge base é explícita: **não usar Supabase Edge Functions** para lógica interna do app. Vou usar **`createServerFn`** em vez de Edge Functions. Toda a lógica que você descreveu como "edge function" será implementada como server function (`src/lib/ml.functions.ts`), com o mesmo comportamento e a mesma segurança (tokens nunca chegam ao frontend).

## 1. Banco de dados (migration)

**Tabela `ml_config`** (singleton, só admin acessa):
- client_id, client_secret, access_token, refresh_token
- is_active, auto_sync
- last_tested_at, last_sync_at, token_expires_at, ml_user_name

**Tabela `ml_products`**:
- user_id, slot_number (único por usuário)
- ml_item_id, affiliate_link (link original do VIP preservado)
- title, description, current_price, original_price, discount_percentage
- images (jsonb), thumbnail, availability, quantity
- last_updated

**RLS**:
- `ml_config`: apenas admin (via `has_role`)
- `ml_products`: dono gerencia os seus / público vê disponíveis / admin vê tudo

## 2. Server Functions (`src/lib/ml.functions.ts`)

Todas leem tokens do banco via `supabaseAdmin`, nunca do cliente.

- **`testMLConnection`** (admin-only): GET `/users/me`, atualiza `last_tested_at` e `ml_user_name`.
- **`refreshMLToken`** (interno): POST `/oauth/token` com `grant_type=refresh_token`, persiste novos tokens.
- **`fetchMLProduct`** (auth + VIP check): extrai MLB ID do link (suporta `MLB123`, `/p/MLB123`, links encurtados via redirect HEAD), chama `/items/{id}` + `/items/{id}/description` em paralelo, substitui `-I.jpg`→`-O.jpg`. Em 401: chama `refreshMLToken` e tenta de novo.
- **`saveMLProduct`** (auth + VIP): grava em `ml_products` (upsert por `user_id+slot_number`).
- **`syncAllMLPrices`** (admin): itera produtos, 300ms entre chamadas, atualiza preços/estoque.
- **`getMLStats`** (admin): totais para o painel.

Helper compartilhado `callML(url)` faz retry automático em 401.

## 3. Painel Admin — `/admin/integracoes/ml`

Nova rota com:
- Card de credenciais (4 campos, secrets ocultos com toggle de visibilidade)
- Botão "Salvar credenciais"
- Botão "Testar conexão" + badge de status (🟢/🔴/🟡 conforme `token_expires_at`)
- Toggle "Ativar integração" e "Auto-sync 24h"
- Botão "Sincronizar agora"
- Card de estatísticas (total / disponíveis / esgotados / última sync)
- Instruções fixas de como obter credenciais

Link adicionado no dashboard admin.

## 4. Fluxo VIP — atualização em `VipAffiliateLinks.tsx`

Cada slot ganha:
- Input do link
- Botão "🔍 Buscar produto" → chama `fetchMLProduct`
- Preview card: foto, título, preço atual (laranja), preço original riscado, badge de desconto, status estoque
- Botões "✅ Salvar no slot" / "Cancelar"
- Estado loading com mensagem clara

Mantém os links de afiliado simples já existentes — só adiciona a opção ML.

## 5. Home — exibição

Componente `MLProductsSection` na Home busca `ml_products` com `availability=true`, renderiza cards no padrão visual (laranja #FF6B00, radius 16, sombra suave). Botão "Comprar" abre `affiliate_link` em nova aba. Slots vazios não aparecem.

## 6. Auto-sync 24h

Cron via `pg_cron` + `pg_net` chamando rota pública `/api/public/hooks/ml-sync` (que invoca `syncAllMLPrices` com header secret). Será criado mas o agendamento fica como SQL que o usuário pode ativar quando quiser (precisa habilitar `pg_cron`).

## Segurança

- Tokens só lidos no servidor via `supabaseAdmin`
- Server functions com `requireSupabaseAuth` + checagem explícita de admin/VIP
- Validação Zod em todos os inputs
- Link de afiliado original do VIP **preservado** (campo separado de `ml_item_id`)

## Arquivos a criar/editar

**Criar:**
- `supabase/migrations/<ts>_ml_integration.sql`
- `src/lib/ml.functions.ts`
- `src/routes/_app/admin/integracoes.ml.tsx`
- `src/components/home/MLProductsSection.tsx`
- `src/routes/api/public/hooks/ml-sync.ts`

**Editar:**
- `src/components/VipAffiliateLinks.tsx` — adicionar busca ML por slot
- `src/routes/_app/index.tsx` — incluir `<MLProductsSection />`
- `src/routes/_app/admin/index.tsx` — adicionar card "Integração ML"

Sem mexer em nada que já funciona. Posso prosseguir?
