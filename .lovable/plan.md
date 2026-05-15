## Sistema de Slots Premium AfiliShop

Sistema completo de monetização via planos pagos com ativação manual por WhatsApp.

### 1. Banco de dados (migration)

**Novas tabelas:**
- `subscription_plans` — catálogo dos 4 planos (free, empreendedor, professional, dominante) com preço, slots, benefícios JSON
- `user_subscriptions` — plano ativo de cada usuário (user_id, plan_id, slots_total, slots_used, status, activated_at, expires_at, activated_by_admin)
- `plan_purchase_requests` — solicitações de compra abertas via WhatsApp (user_id, plan_id, status: pending/approved/rejected, requested_at)

**Alterações em `products`:**
- `priority_tier` int (0-3) — copiado do plano do criador no momento da publicação
- `category_id` torna-se obrigatório (validação client + trigger)
- index para ordenação por priority_tier DESC, created_at DESC

**Site settings:**
- chave `whatsapp_config` → `{ number: "", enabled: true }`

**Seed:**
- 4 planos
- 20 categorias da lista
- Plano FREE atribuído automaticamente a novos usuários (trigger em handle_new_user)

**RLS:** plans públicos read; subscriptions o próprio user lê + admin tudo; purchase_requests user cria/lê próprio + admin tudo.

### 2. Backend (server functions)

- `getMyPlan` — plano + slots disponíveis do user atual
- `requestPlanPurchase` — registra purchase_request e devolve URL do WhatsApp pré-preenchida
- `adminActivatePlan` — admin ativa plano para um user (libera slots, marca request como approved)
- `adminListPurchaseRequests` — lista pendentes
- `adminSearchUser` — busca por email/ID
- Trigger/check em insert de `products`: valida slots disponíveis, incrementa slots_used, copia priority_tier

### 3. Frontend — usuário

- **`/planos`** — página pública com os 4 cards de planos, botão "Comprar Plano" abre WhatsApp com mensagem montada
- **Publicação de produto** — categoria obrigatória (dropdown), valida slots antes; se 0 slots → modal premium → CTA `/planos`
- **Cards de produto** — badge VIP/Premium/Verified conforme `priority_tier`, glow e borda diferenciados
- **Home/categoria/busca** — order by priority_tier DESC, created_at DESC

### 4. Painel admin

- **`/admin/planos`** — lista de purchase_requests pendentes; busca user por email/ID; ativar plano (escolhe nível, slots, duração); editar/suspender/renovar; mover produto entre categorias
- **`/admin/configuracoes`** — adicionar campo "WhatsApp do Admin" (number + toggle ativo)
- **Tile** "Planos Premium" no `/admin`

### 5. Visual

- Selos: `Verified` (nv1), `Pro` (nv2), `VIP` (nv3) com cores e glow distintos
- Cards premium ganham borda gradiente e sombra colorida

### O que NÃO muda
- Lógica de cliques, redirecionamento para afiliado, navegação de produto, favoritos, busca permanecem idênticas
- Produtos free continuam aparecendo na home, só com prioridade menor

### Ordem de execução
1. Migration (planos + categorias + slots + whatsapp settings)
2. Server functions
3. Página `/planos` + integração WhatsApp
4. Validação de slots na publicação + categoria obrigatória
5. Ordenação por prioridade nos feeds
6. Painel admin de planos + config WhatsApp
7. Selos visuais nos ProductCards
