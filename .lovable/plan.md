# AfiliShop — PWA de Vitrine de Afiliados

App web instalável (PWA) que funciona como vitrine de produtos com links de afiliado. Mesma base roda em Android, iOS e desktop. Visual estilo e‑commerce moderno (inspiração Amazon/Mercado Livre), com paleta neutra e CTA de compra em destaque.

## Telas e fluxo do usuário

**Público (sem login):**
- `/` — Home com banner, busca, categorias em destaque e grid de produtos
- `/produto/:id` — Detalhes (galeria, preço, descrição, botão "Comprar" que abre o link de afiliado em nova aba)
- `/categoria/:slug` — Lista filtrada por categoria
- `/busca?q=` — Resultados de busca por nome
- `/login`, `/cadastro`, `/recuperar-senha`, `/reset-password`

**Usuário logado:**
- `/favoritos` — Produtos salvos
- `/conta` — Perfil e logout

**Admin (usuários com role `admin`):**
- `/admin` — Dashboard com lista de produtos e busca
- `/admin/novo` — Colar link → extração automática → revisar → salvar
- `/admin/produto/:id` — Editar / remover
- `/admin/categorias` — CRUD de categorias
- `/admin/usuarios` — Promover/remover admins

## Funcionalidades principais

1. **Extração automática de links** — Server function recebe a URL, busca a página e lê metadados Open Graph / Twitter Cards / JSON‑LD para preencher: título, imagem, descrição e (quando presente) preço. Campos voltam num formulário pré‑preenchido para o admin revisar antes de salvar. Se algum dado faltar, o admin completa manualmente. Suporta encurtadores (segue redirecionamentos) — útil para Amazon/Mercado Livre/Shopee.
2. **Vitrine** — Grid responsivo de cards (imagem, nome, preço, badge de categoria, botão favoritar). Skeleton loading, paginação infinita.
3. **Detalhes do produto** — Imagem grande, preço destacado, descrição, categoria, botão "Comprar agora" (CTA principal) que abre o link de afiliado em nova aba com `rel="noopener noreferrer sponsored"`.
4. **Categorias** — CRUD pelo admin, filtro na home, navegação por chips horizontais no mobile.
5. **Favoritos** — Coração no card e na tela de detalhes; lista pessoal em `/favoritos`.
6. **Busca** — Campo no header, busca por nome (case‑insensitive, ilike no Postgres).
7. **Auth** — Email/senha + Google. Recuperação de senha com página `/reset-password`.
8. **Roles** — Tabela `user_roles` separada (admin/user) com função `has_role` security definer; primeiro usuário cadastrado vira admin automaticamente.
9. **PWA instalável** — Manifest com ícones, `display: standalone`, tema de cor. Permite "Adicionar à tela inicial" no Android e iOS, sem service worker (evita problemas de cache no preview).

## Design

- Estilo limpo, cards com cantos arredondados e sombras suaves
- Paleta neutra (branco/cinza) com **laranja** como cor de destaque para o botão "Comprar" e preço
- Tipografia sans‑serif, hierarquia clara
- Mobile‑first, header fixo com busca, bottom nav no mobile (Home, Categorias, Favoritos, Conta)
- Dark mode opcional seguindo preferência do sistema

## Detalhes técnicos

- **Stack:** TanStack Start (React 19) + Tailwind v4 + shadcn/ui
- **Backend:** Lovable Cloud (Supabase) — Postgres + Auth (email/senha + Google) + RLS
- **Tabelas:**
  - `categories` (id, name, slug, created_at)
  - `products` (id, title, description, price, currency, image_url, affiliate_url, source_url, category_id, created_by, created_at, updated_at)
  - `favorites` (user_id, product_id, created_at) — PK composta
  - `user_roles` (id, user_id, role enum: admin/user) + função `has_role`
- **RLS:**
  - `products` / `categories`: SELECT público, INSERT/UPDATE/DELETE só admin
  - `favorites`: usuário só vê/edita os próprios
  - `user_roles`: leitura via `has_role`, escrita só admin
- **Trigger:** ao criar primeiro usuário, atribui role `admin`; demais entram como `user`
- **Extração de OG tags:** server function (`createServerFn`) com `fetch` + parser HTML simples (regex/cheerio leve) lendo `og:title`, `og:image`, `og:description`, `product:price:amount`, JSON‑LD `Product`. Sem APIs oficiais nesta v1 (pode ser adicionado depois).
- **Validação:** Zod em todos os formulários e server functions (URL válida, limites de tamanho)
- **Rotas:** páginas separadas por arquivo em `src/routes/` (não hash anchors), cada uma com `head()` próprio para SEO
- **PWA:** apenas `manifest.webmanifest` + ícones + meta tags iOS — sem service worker

## O que fica de fora desta primeira versão

- Notificações push (mencionado como opcional) — pode ser adicionado depois
- Integração com APIs oficiais de cada marketplace — começamos com OG scraping; APIs oficiais entram quando você fornecer credenciais
- Apps nativos empacotados (.apk/.ipa) — o PWA cobre instalação no celular; se quiser binário nativo depois, dá pra empacotar com Capacitor
