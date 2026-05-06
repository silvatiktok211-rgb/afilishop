# Plano de Evolução — Afilishop

Evolução incremental sobre a base existente. Nada é recriado: ajustamos schema, RLS, hooks e telas.

---

## 1. Sistema de Permissões (Admin / Editor / Usuário)

**Backend (migration):**
- Adicionar `'editor'` ao enum `app_role` (já existem `admin` e `user`).
- Criar função `has_any_role(_user_id, VARIADIC _roles app_role[])` (security definer).
- Atualizar policies de `products` e `categories`:
  - `SELECT` permanece público.
  - `INSERT` e `UPDATE`: `admin` OU `editor`.
  - `DELETE`: somente `admin`.
- `user_roles`: somente `admin` gerencia (mantém atual).

**Frontend:**
- `useAuth`: expor `isAdmin`, `isEditor`, `canManageProducts` (admin||editor).
- `_app/admin.tsx`: liberar para admin **e** editor; rota `/admin/usuarios` (gestão de roles) restrita a admin.
- Nova tela `src/routes/_app/admin/usuarios.tsx`: lista usuários (via `profiles`) com select de role; chamada via `createServerFn` com `requireSupabaseAuth` validando `has_role(uid,'admin')`.
- Botões de excluir produto só aparecem para admin.

---

## 2. Splash Screen Animada

- Novo componente `src/components/SplashScreen.tsx`:
  - Letra **A** entra com scale + fade (0–800ms).
  - Texto "filishop" desliza ao lado (800–1600ms).
  - Linha laranja por baixo (1600–2200ms).
  - Fade-out total ~2400ms.
- Integrar no `__root.tsx`: estado `showSplash` controlado por `sessionStorage` (mostra 1× por sessão). Animação via `framer-motion` (instalar).

---

## 3. Segurança Visual nos Produtos

- Novo componente `TrustBadges.tsx` com 3 selos (escudo): "Compra segura", "Loja verificada", "Redirecionamento oficial".
- Adicionar nos cards (`ProductCard`) versão compacta (1 ícone) e na página `produto.$id.tsx` versão completa.
- Botão "Comprar" abre `AlertDialog` (shadcn): "Você será redirecionado para o site oficial da loja" → confirma e abre `affiliate_url` em nova aba.
- Micro-animações: hover-scale no botão, pulse suave no escudo principal.

---

## 4. Refinamento de Design & UX

- Ajustar `styles.css`: espaçamentos consistentes, sombra premium em cards, gradiente sutil laranja no CTA principal.
- Skeletons de carregamento nas listas (Home, Busca, Categoria, Favoritos).
- Toast de feedback (sonner) em ações: favoritar, copiar link, salvar produto.
- Detector de offline: hook `useOnlineStatus` + banner amigável "Sem conexão — verifique sua internet".
- Botões: estado pressed/loading com spinner.

---

## 5. Sistema de Notificações

### 5.1 Schema (migration)
Tabelas:
- `notifications`: `id`, `user_id` (nullable = broadcast), `title`, `body`, `type` (`promo`|`product_back`|`price_drop`|`price_up`|`admin`|`new_product`), `product_id` (nullable), `read_at`, `created_at`.
- `product_views`: `user_id`, `product_id`, `viewed_at` (registra interesse).
- `price_history`: `product_id`, `price`, `recorded_at` (alimentado por trigger no `UPDATE` de `products.price`).
- `notification_preferences`: `user_id`, `allow_promo`, `allow_price_alerts` (defaults true).

RLS:
- `notifications`: usuário lê próprias **ou** broadcast (`user_id IS NULL`); admin insere qualquer; sistema (admin client) insere via server function.
- `product_views`: usuário insere/lê próprias.
- `price_history`: leitura pública; escrita apenas por trigger.

### 5.2 Notificações inteligentes (server functions)
- Trigger SQL em `products`: ao mudar `price`, grava em `price_history` e insere notificações para usuários que **favoritaram** ou **visualizaram** nos últimos 30 dias (com throttle: máx 1 alerta/produto/usuário/24h via verificação `NOT EXISTS`).
- `track-view` server function chamada em `produto.$id.tsx` (debounced).

### 5.3 Notificações do Admin
- Tela `src/routes/_app/admin/notificacoes.tsx`:
  - Form: título, mensagem, destino (todos / usuário específico via busca por email).
  - Server function `sendAdminNotification` (admin-gated) usa `supabaseAdmin` para inserir em massa.

### 5.4 UI do usuário
- Ícone de sino no `Layout` com badge de não-lidas (realtime via Supabase channel em `notifications`).
- Página `src/routes/_app/notificacoes.tsx`: lista com ícones por tipo, marcar como lida ao abrir, link para o produto.
- Toast in-app quando chega notificação nova com app aberto.

---

## 6. Detalhes Técnicos

```text
src/
├── components/
│   ├── SplashScreen.tsx          (novo)
│   ├── TrustBadges.tsx           (novo)
│   ├── BuyButton.tsx             (novo, com AlertDialog)
│   ├── NotificationBell.tsx      (novo)
│   └── OfflineBanner.tsx         (novo)
├── hooks/
│   ├── useOnlineStatus.tsx       (novo)
│   └── useNotifications.tsx      (novo, realtime)
├── server/
│   ├── notifications.functions.ts (novo)
│   └── tracking.functions.ts      (novo)
└── routes/_app/
    ├── notificacoes.tsx           (novo)
    └── admin/
        ├── usuarios.tsx           (novo)
        └── notificacoes.tsx       (novo)
```

Dependência nova: `framer-motion` (splash + micro-interações).

---

## 7. Ordem de Execução
1. Migration (enum editor + tabelas notif + trigger preço + RLS).
2. Hooks/auth (isEditor, canManageProducts).
3. Splash + framer-motion.
4. TrustBadges + BuyButton (modal de redirecionamento).
5. Skeletons + offline banner + toasts.
6. Notificações: server fns, sino realtime, páginas admin/usuário.
7. Gestão de usuários (admin).

Cada etapa reaproveita componentes existentes — nenhuma rota atual é removida.
