
## Plano de melhorias na Home, Produto, Planos e Redirecionamento

### 1. Cronômetro "Oferta Relâmpago" dinâmico
- Criar uma nova chave em `content_settings` chamada `flash_deal_config` com `{ enabled, mode: 'daily' | 'until', until_iso, label }`.
- No admin (`/admin/conteudo`), adicionar seção para configurar:
  - Se está ativo
  - Modo: reinicia todo dia à meia-noite ou até uma data/hora específica
  - Rótulo customizável (ex.: "Termina em", "Começa em")
- Na home, o cronômetro passa a ler dessa config; se `enabled=false`, oculta a badge; se `mode=until` e a data expirou, oculta a seção.

### 2. Categorias com imagens circulares + upload no admin
- Trocar os quadrados de ícone por círculos com imagem cheia (fallback: ícone/inicial).
- Em `/admin/categorias`, adicionar botão de upload de imagem para cada categoria (bucket `banners` reaproveitado, pasta `categories/`), salvando URL em `categories.icon`.
- Ajustar `CategoryVisual` para estilo circular (`rounded-full aspect-square`).

### 3. Home: limpar topo
- Remover a barra preta "Brand Hero" (AFILESHOP com badge "Conexão Segura").
- Remover o widget de CEP (`MapPin`, `handleCepSubmit`, formulário).
- Remover a caixa de "Explorar ofertas..." (busca extra da home; a busca do header permanece).
- Manter a linha de tabs "Para você / Mais vendidos / Novidades / Casa".

### 4. Feed diversificado a cada acesso
- Buscar um pool maior (ex.: 120 produtos) e embaralhar client-side por sessão, com um seed que muda a cada visita (`sessionStorage`), de modo que o usuário não veja sempre a mesma ordem.
- Manter ordenação por `priority_tier` como peso, mas com jitter (produtos VIP continuam no topo, mas variam entre si).

### 5. Modal de detalhes do plano
- Ao clicar num card de plano em `/planos`, abrir `Dialog` com:
  - Nome, preço, badge
  - Descrição completa (`plan.description`)
  - Lista de benefícios (`plan.features` — já existente)
  - Botão "Assinar via WhatsApp" / Play Billing
- O clique direto no botão "Assinar" continua funcionando (não abre modal).

### 6. Cards de produto menores na home
- Reduzir grid: usar `grid-cols-3` no mobile e `grid-cols-4/5` em telas maiores (hoje é `grid-cols-2`).
- Ajustar `ProductCard` para um modo compacto (tipografia menor, botão menor) quando renderizado dentro da grid principal — via prop `compact` opcional.

### 7. Galeria de fotos/vídeos no produto
- Ao clicar na imagem principal em `/produto/$id`, abrir `Dialog` com galeria (swipe) usando `product.images` + `image_url` + qualquer vídeo associado (campo `video_url` se existir; senão só imagens).
- Miniaturas embaixo, seta esquerda/direita, contador (1/N).

### 8. Tela de redirecionamento intermediária + espaço de anúncio
- Criar componente `RedirectOverlay` que aparece ao clicar em "Comprar" (substitui/complementa `BuyButton`/`RedirectDialog`).
- Mensagem elegante: "Estamos criptografando sua conexão e levando você com segurança à loja oficial…" com barra de progresso animada (~2.5s) e ícone de cadeado.
- Área de anúncio abaixo da mensagem: renderiza só se `content_settings.redirect_ad` tiver `{ enabled: true, media_url, link_url }`; senão o espaço fica invisível (sem placeholder vazio).
- Depois do delay, `window.open(url, '_blank')`.
- Nova aba no admin em `/admin/conteudo` para configurar o anúncio (upload de imagem + link opcional).

### Detalhes técnicos
- Não há migração de schema: tudo é armazenado em `content_settings` (chave→JSON) e `categories.icon` já suporta URL.
- Bucket `banners` (público) será reutilizado para imagens de categoria e anúncio de redirect.
- Nenhuma alteração em tabelas ou policies.
- Componente novo: `src/components/RedirectOverlay.tsx`, `src/components/ProductGalleryDialog.tsx`, `src/components/PlanDetailDialog.tsx`.
- Alterações principais: `src/routes/_app/index.tsx`, `src/routes/_app/planos.tsx`, `src/routes/_app/produto.$id.tsx`, `src/routes/_app/admin/categorias.tsx`, `src/routes/_app/admin/conteudo.tsx`, `src/components/ProductCard.tsx`, `src/components/BuyButton.tsx`.

Confirma o plano para eu implementar tudo em sequência?
