## Plano de Evolução — AfiliShop v2

Esta é uma evolução grande do app. Vou propor uma divisão em fases para entregar valor incrementalmente, sem recriar nada existente. Confirme quais fases priorizar.

### Fase 1 — Identidade, UX e Home (entrega rápida, alto impacto visual)
- **Splash**: remover ícone "A" estático antes do app; manter apenas a animação "A → AfiliShop" já existente, com timing mais suave.
- **Transições de tela**: fade/slide entre rotas com `framer-motion` + `AnimatePresence`.
- **Confiança visual**: badge fixo "Ambiente seguro" no header e ícones de escudo em pontos-chave (login, checkout externo).
- **Carrossel da Home gerenciável pelo Admin**:
  - Nova tabela `banners` (imagem/vídeo, título, link, ordem, ativo, datas).
  - Componente carrossel com autoplay, swipe, indicadores (bolinhas) e suporte a vídeo.
  - CRUD em `/admin/banners`.

### Fase 2 — Redirecionamento Inteligente
- Detector de loja por domínio do `affiliate_url` (Mercado Livre, Amazon, Shopee, TikTok Shop, Shein, AliExpress, Magalu, Americanas).
- Modal dinâmico: "Você está sendo redirecionado para nosso parceiro {Loja}" com logo da loja.
- Botões: "Abrir no navegador" e "Abrir no app" (deep link quando a loja suportar; fallback para web).

### Fase 3 — Comparador de Preços + Sinais Visuais
- Nova tabela `product_offers` (mesmo produto em múltiplas lojas: store, url, price).
- Badge de melhor oferta, cores 🟢🟡🔴 baseadas em histórico (`price_history` já existe).
- Animação leve de "PROMOÇÃO" e selo de "Melhor oferta encontrada" no card e na página de produto.
- Interface admin para adicionar ofertas concorrentes manualmente (API de scraping fica como evolução futura).

### Fase 4 — Notificações Inteligentes (expandir o que já existe)
- Já temos: alerta de queda de preço para favoritos/visualizados.
- Adicionar: notificação "produto voltou ao estoque" (novo campo `in_stock` em products + trigger).
- Painel admin já existe — adicionar segmentação "para usuários que viram produto X".

### Fase 5 — Conta de Usuário Profissional + Multi-idioma
- Editar nome, telefone, avatar (campos novos em `profiles`).
- Tela `/conta/configuracoes` com preferências de notificação.
- i18n com `react-i18next`: PT (default), EN, ES, IT. Estrutura modular para adicionar idiomas.

### Fase 6 — Permissões Avançadas + Painel Admin
- Já temos roles `admin`/`editor`/`user`. Adicionar:
  - Banir/suspender usuários (campo `status` em profiles + bloqueio no login).
  - Logs de ações administrativas (audit trail).
- Painel admin reorganizado com seções: Produtos, Banners, Campanhas, Usuários, Notificações.

### Fase 7 — Gamificação (Pontos)
- Tabela `user_points` + `point_transactions`.
- Triggers/server functions para creditar pontos em: clique em produto (+1), compra confirmada (+10, manual), favorito (+2, 1x por produto).
- Tela "Meus Pontos" na conta com extrato e (opcional) catálogo de recompensas.

### Fase 8 — Carrinho Inteligente (Abandono)
- Tabela `interest_signals` (produto que o usuário visitou múltiplas vezes ou favoritou e não clicou em comprar há X dias).
- Notificação: "Você esqueceu um item interessante" (1x por produto, throttle 7 dias).

### Fase 9 — Feedback Visual & Performance
- Loaders com ícone da marca (substituir Skeletons genéricos onde fizer sentido).
- Telas de erro amigáveis: offline, falha de carregamento, 500.
- Microinterações: botões com escala/ripple, toasts com ícones.

### Fase 10 — Segurança (revisão)
- Auditar todas as rotas `/admin` (já protegidas por `canManageProducts`).
- Garantir que server functions sensíveis exijam role apropriada.
- Rate limiting básico nas server functions de mutação.
- Habilitar HIBP (leaked password protection).

---

### Recomendação de execução

Sugiro começar pelas **Fases 1, 2 e 3** nesta primeira rodada — são as que mais transformam visualmente o app e entregam o "wow factor" pedido (carrossel admin, redirecionamento inteligente, comparador). As demais fases entrariam em rodadas seguintes para manter qualidade e evitar regressões.

### Detalhes técnicos (resumo)

```text
Novas tabelas:
  banners               (id, type 'image'|'video', media_url, title, subtitle,
                         link_url, sort_order, is_active, starts_at, ends_at)
  product_offers        (id, product_id, store, url, price, currency, last_checked_at)
  user_points           (user_id, balance)
  point_transactions    (id, user_id, delta, reason, ref_id, created_at)
  interest_signals      (id, user_id, product_id, score, last_seen_at)

Alterações:
  profiles    + phone, locale, avatar_url(*existe), status
  products    + in_stock (bool, default true)

Novos arquivos principais:
  src/components/Carousel.tsx
  src/components/RedirectDialog.tsx          (substitui BuyButton modal)
  src/components/PriceBadge.tsx
  src/lib/store-detector.ts                  (regex de domínios)
  src/lib/i18n.ts + locales/{pt,en,es,it}.json
  src/routes/_app/admin/banners.tsx
  src/routes/_app/conta/configuracoes.tsx
  src/server/banners.functions.ts
  src/server/offers.functions.ts
```

Confirme: **(a)** seguimos com Fases 1-3 agora, ou **(b)** prefere outra ordem / fazer tudo em fases ainda menores?
