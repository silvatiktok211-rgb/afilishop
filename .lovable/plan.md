# Plano: Extração confiável do Mercado Livre + Chave de API no admin

## 1. Corrigir erros de build (bloqueando deploy)

Há referências a colunas que não existem no schema:

- `vip_affiliate_links.affiliate_url` → a coluna correta é `url`. Remover `affiliate_url` em `src/components/VipAffiliateLinks.tsx` (linha ~79).
- `products.original_affiliate_url` → coluna não existe. Em `src/components/admin/ProductForm.tsx` (linhas 226–227), `src/routes/_app/produto.$id.tsx` (linhas 348, 505) e `src/server/ml.functions.ts` (linha 609 — insert em `ml_products`), remover o campo.
- Manter apenas `affiliate_url` (em `products`) e `affiliate_link` (em `ml_products`) como já existem.

Alternativa: adicionar coluna `original_affiliate_url` via migração se quisermos preservar a URL original do afiliado separada da URL "limpa". Recomendo NÃO criar agora — usar só `affiliate_url` que já guarda o link de afiliado original.

## 2. Normalização robusta de URLs ML

Reescrever `resolveMLB` em `src/server/ml.functions.ts` para tratar todos os formatos:

1. **ID puro**: `MLB-?(\d+)` → normalizar para `MLB\d+`.
2. **Anúncio direto**: `produto.mercadolivre.com.br/MLB-XXXX`.
3. **Catálogo `/p/MLBxxxx`**: chamar `https://api.mercadolivre.com/products/{catalog_id}` e pegar `buy_box_winner.item_id`, ou usar `?pdp_filters=item_id:MLBxxxx` quando presente na URL final.
4. **Shortlink `meli.la/xxx`**: seguir redirect com `User-Agent` de browser; extrair MLB da URL final OU do HTML (priorizar `item_id:` e URLs `produto.mercadolivre.com.br`, ignorar IDs em imagens `D_NQ_NP`).
5. **URLs com tracking** (`_trkparms`, `tracking_id`, `c_id`, etc.): descartar query string antes de extrair.

Retornar `{ mlb: string, cleanUrl: string }`.

## 3. Usar API oficial autenticada

Hoje algumas chamadas vão sem token. Padronizar:

- `GET https://api.mercadolivre.com/items/{MLB}` sempre com `Authorization: Bearer <access_token>` da tabela `ml_integration` (já temos OAuth).
- Em 401 → tentar refresh automático (já existe em `ml-oauth.functions.ts`) e repetir 1x.
- Em 403/404 → mensagem clara: "Anúncio não encontrado ou bloqueado. Verifique o link ou a conexão com o Mercado Livre."
- Buscar também `/items/{MLB}/description` para descrição completa, e `/categories/{cat}` para path da categoria.

## 4. Painel admin — chave de API

A tabela `ml_integration` já guarda OAuth tokens (recomendado pelo ML). Há também `ml_config` com `client_id`/`client_secret`.

Plano:
- Em `src/routes/_app/admin/integracoes.ml.tsx`, garantir UI para:
  - Conectar via OAuth (já existe) — caminho preferido.
  - Campo opcional **"Access Token manual"** (tipo password, mascarado) salvo em `ml_config.access_token` para casos sem OAuth.
- `resolveMLB`/`fetchMLProduct` usam token nessa ordem: `ml_integration` válido → refresh → `ml_config.access_token` manual → sem token (fallback público).

## 5. Fluxo de extração no ProductForm

Em `src/components/admin/ProductForm.tsx`:
1. Usuário cola URL/ID e clica "Extrair".
2. Frontend chama `fetchMLProduct({ input })`.
3. Server: normaliza → resolve MLB → API ML autenticada → retorna `{ title, price, original_price, images[], description, category_path, permalink, condition, attributes }`.
4. Form preenche todos os campos; mostra preview da categoria mapeada localmente.
5. Em erro: toast com motivo (link inválido / API negou / sem conexão ML).

## 6. Testes manuais

- `MLB-4279108359` (ID direto)
- `https://produto.mercadolivre.com.br/MLB-4279108359-...`
- `https://www.mercadolivre.com.br/.../p/MLB61862927` (catálogo)
- `https://meli.la/2kNKWsb` (shortlink afiliado)
- URL com `?_trkparms=...&tracking_id=...`

## Arquivos afetados

- `src/server/ml.functions.ts` — `resolveMLB`, `fetchMLProduct`, remoção de `original_affiliate_url`, uso autenticado da API.
- `src/components/admin/ProductForm.tsx` — remoção de `original_affiliate_url`.
- `src/components/VipAffiliateLinks.tsx` — remoção de `affiliate_url` no insert.
- `src/routes/_app/produto.$id.tsx` — remoção de `original_affiliate_url`.
- `src/routes/_app/admin/integracoes.ml.tsx` — campo opcional de access token manual.

## Pergunta antes de implementar

Você quer que eu adicione o campo manual de "Access Token" no admin (item 4), ou prefere usar apenas a conexão OAuth já existente (mais segura, com refresh automático)?
