
## Refatoração da Área VIP — Fluxo guiado passo a passo

Toda a mudança fica **isolada em `src/components/VipAffiliateLinks.tsx`**. Nenhum servidor, tabela, migration, rota, hook ou outro componente é alterado. Todas as server functions atuais (`searchMLProducts`, `getMLProductDetail`, `fetchMLProduct`, `saveMLProduct`) continuam sendo usadas exatamente como estão.

### Backup
Antes de editar, crio uma cópia intacta em `src/components/VipAffiliateLinks.backup.tsx` (arquivo não importado por ninguém — serve apenas como snapshot para rollback rápido).

### Novo fluxo (dentro do mesmo card VIP)
A barra "Buscar por nome" e o card de listagem seguem iguais. O que muda é o **dialog do produto**: vira um wizard de 4 etapas com o design AfiliShop.

```text
[1] Detalhes
    fotos grandes + título + preço + parcelamento + avaliação + descrição
    → botão "Continuar"

[2] Copiar link de compartilhamento
    instrução clara + ilustração/diagrama do botão Compartilhar do ML
    campo "Cole aqui o link" + botão "Importar"
    (chama fetchMLProduct → preenche preview automaticamente)

[3] Produto importado com sucesso
    card resumo do produto salvo (foto, título, preço)
    botão "Abrir Mercado Livre" (tenta deep link mercadolibre:// e cai para permalink https)
    botão "Já gerei o link, continuar"

[4] Colar link de afiliado
    instrução + input do link + botão "Publicar"
    (chama saveMLProduct e finaliza — mesma lógica atual)
```

O caminho antigo (colar link direto no card externo) continua funcionando — o wizard é acionado só quando o usuário entra num resultado da busca.

### Detalhes técnicos
- Estado local `wizardStep: 'detail' | 'share' | 'imported' | 'affiliate'` dentro do dialog.
- Reaproveita `fetchML` e `saveML` já importados; nenhuma nova server function.
- Deep link: `window.location.href = 'mercadolibre://item/<MLB_ID>'` com fallback via `setTimeout` para `window.open(permalink)`. Se falhar, apenas abre o permalink.
- Arquitetura preparada para "retomar publicação": adiciono um `useEffect` que persiste `wizardStep`, `pendingShareLink`, `pendingProductId` em `localStorage` chave `afilishop:vip-wizard:<userId>` (leitura pronta, retomada automática **não** é habilitada agora — apenas o storage). Isso deixa a base para futura recuperação sem implementar UI.
- Skeleton loading, animações e tokens já usados no arquivo (`bg-[#FF6B00]`, `rounded-2xl`, `shadow-sm`) são mantidos.
- Nada fora do arquivo VIP é tocado. Chat, marketplace, feed, produtos afiliados atuais, admin — tudo intacto.

### Arquivos afetados
- `src/components/VipAffiliateLinks.backup.tsx` (novo, backup)
- `src/components/VipAffiliateLinks.tsx` (refatoração isolada do dialog de detalhe)

### Fora de escopo (conforme pedido)
- Sistema de recuperação de progresso ativo — só a arquitetura de storage fica preparada.
- Qualquer alteração fora da Área VIP.
