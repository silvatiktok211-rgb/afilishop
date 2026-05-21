# Plano — Padronização do fluxo ML + correções

## 1. Entrada universal de produto (admin + VIP)

Criar uma função utilitária no servidor `resolveMLInput(input)` que aceita 3 formatos e retorna sempre `{ mlbId, originalUrl }`:

- **Link curto** `https://meli.la/XXXX` → `fetch(url, { redirect: 'follow' })` para obter URL final, extrair `MLB\d+`.
- **Link direto** `https://produto.mercadolivre.com.br/MLB-XXXXXX` → regex.
- **ID puro** `MLB123456789` → usa direto.

O `originalUrl` (incluindo o `meli.la` curto) é **preservado** em `affiliate_url` para manter a comissão. A API ML é chamada **somente** com o MLB já resolvido.

## 2. Categoria automática via API ML

Estender o retorno da extração ML com:
- `ml_category_id` (vindo de `item.category_id`)
- `ml_category_path` (via `/categories/{id}` → array `path_from_root`)

Mapear para uma categoria local em `public.categories`:
- Match por nome (case-insensitive) usando o último nome do path; se não existir, tentar nomes superiores.
- Se nenhum match → deixar `category_id = null` e marcar campo como obrigatório no formulário.
- Usuário pode sempre sobrescrever manualmente antes de publicar.

## 3. Refatorar ProductForm para usar a nova extração

- O campo "Colar Link" passa a aceitar também `MLB...` puro (validador atualizado: aceita URL **ou** `^MLB\d+$`).
- Quando a extração retorna ML, preencher `category_id` automaticamente se o mapeamento encontrar.
- Mensagem clara quando categoria não foi detectada.
- Frete grátis continua opcional (checkbox manual + auto-preenchido se a API disser).

## 4. VipAffiliateLinks alinhado ao mesmo fluxo

- Mesmo input universal (link curto / direto / MLB ID).
- Preserva `meli.la` original no `affiliate_link` salvo em `ml_products`.
- Mostra categoria detectada no preview.

## 5. Backfill de produtos existentes

Server function `backfillMLProducts` (admin-only) que:
1. Lista `products` cujo `affiliate_url` contém `meli.la`, `mercadolivre`, `mercadolibre`, ou `source_url` tem `MLB`.
2. Para cada um, resolve MLB → chama ML API → atualiza `title`, `price`, `old_price`, `discount_percentage`, `image_url`, `images`, `description`, `free_shipping`, `category_id` (via mapeamento).
3. **Preserva** o `affiliate_url` original.
4. Botão "Sincronizar com Mercado Livre" na página admin (Integrações ML) para disparar.

## 6. Validação do link global de afiliado (admin)

Em `MLIntegrationCard` (ou onde está o campo), validar:
- Aceita apenas `https://meli.la/<código>` com código de 4+ chars.
- Rejeita URL base sem código (ex.: `https://meli.la/` ou `https://www.mercadolivre.com.br/` sem parâmetro de afiliado).
- Mostra erro inline.

## 7. Página de detalhes do produto enriquecida

Nova server function `getMLEnrichment(mlbId)` que retorna dados extras quando o produto for ML:
- `installments` (`item.installments`)
- `sold_quantity` / `available_quantity`
- `attributes` (cor, tamanho, especificações)
- `reviews` via `/reviews/item/{id}` (rating + comentários top)
- `visits` via `/visits/items?ids=...`
- `health` / `pictures` HD

Na rota `/_app/produto/$id`:
- Detectar se produto tem MLB (via regex em `affiliate_url`/`source_url`).
- Se sim, chamar `getMLEnrichment` e renderizar:
  - **Galeria swipe** (carousel touch já existente em `src/components/ui/carousel.tsx`).
  - **Preço + parcelas**.
  - **Tag de frete grátis** (já tem).
  - **Descrição completa** (já tem, mas usar HTML/plain do ML).
  - **Vendas**, **visualizações**, **curtidas** (curtidas locais = count de favoritos do produto).
  - **Atributos** (cor, tamanho, specs) em grid.
  - **Reviews ML** (estrelas + texto) numa seção acima/abaixo dos comentários locais.
  - **Botão "Comprar" fixo no rodapé** em mobile usando o `affiliate_url` preservado (mantém comissão).
- Aumentar tamanho/peso dos títulos de seção "Descrição", "Comentários", botão "Ver detalhes".
- **Não alterar** o design geral nem quebrar funcionalidades já existentes (favoritos, BuyButton, comentários locais).

## 8. Correção de contraste em /planos

Os cards usam `bg-gradient-to-br from-zinc-100 ...` com texto preto implícito — no tema escuro fica ilegível. Trocar para tokens semânticos:
- Gradientes condicionados por tema (`dark:from-...`).
- Textos: `text-foreground`, `text-muted-foreground`, `text-primary`.
- Caixa "Slots" em `bg-card/70 dark:bg-card/40` em vez de `bg-white/70`.
- Manter mesma estrutura visual; só ajustar cores para responder ao tema.

## Detalhes técnicos

**Arquivos editados/criados:**
- `src/server/ml.functions.ts` — novo helper `resolveMLInput`, estender `fetchMLProduct` com categoria, nova `getMLEnrichment`, nova `backfillMLProducts`, atualizar validador para aceitar MLB ID.
- `src/server/ml-category.ts` (novo) — mapeamento categoria ML → categoria local.
- `src/components/admin/ProductForm.tsx` — aceitar MLB puro, auto-preencher categoria, mensagens.
- `src/components/VipAffiliateLinks.tsx` — usar mesmo input universal, mostrar categoria.
- `src/components/admin/MLIntegrationCard.tsx` — validar link mali global, botão de backfill.
- `src/routes/_app/produto.$id.tsx` — seção de enriquecimento ML, botão fixo, textos maiores.
- `src/routes/_app/planos.tsx` — tokens de tema.

**Sem mudanças de schema** — `affiliate_url`, `source_url`, `category_id`, `images`, `description` já existem.

**Não quebra:** o caminho de extração genérica (`extractProductFromUrl`) continua sendo usado para lojas não-ML. ML é detectado primeiro e roteado para `fetchMLProduct`.

Próximo passo após aprovação: implementar nessa ordem (1-2-3-4 juntos, depois 5-6, depois 7, depois 8).