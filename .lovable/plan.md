# Plano — 3 entregas

## 1. Perfil: vídeos/produtos reais (sem placeholder)

**Arquivo:** `src/routes/_app/conta.tsx`

- Substituir o array `[1,2,3,4]` ilustrativo das abas **Vídeos** e **Produtos** por consulta real:
  - **Vídeos:** `social_videos` filtrado por `user_id = user.id` e `is_active = true`. Mostrar thumbnail/vídeo real, views, likes. Vazio → CTA "Postar primeiro vídeo".
  - **Produtos:** `products` filtrado por `created_by = user.id`. Vazio → CTA "Adicionar produto" (apenas se admin/editor/VIP).
- Estatísticas no topo (Vídeos, Seguidores, Vendas) passam a contar registros reais (já feito para seguidores no perfil público, replicar aqui).

## 2. Sistema de mensagens (DM + solicitações)

**Banco (migração nova):**

```text
conversations
  id, user_a, user_b (sempre user_a < user_b para uniqueness),
  status: 'accepted' | 'pending',
  requested_by, last_message_at, created_at

messages
  id, conversation_id, sender_id, content, created_at, read_at

conversation_reports
  id, conversation_id, reporter_id, reason, created_at
```

- RLS: só participantes leem/enviam; `pending` só fica visível na aba "Solicitações" do destinatário.
- Função `start_conversation(target_user_id)` que decide:
  - se **ambos se seguem** → `status = 'accepted'` (DM direta)
  - senão → `status = 'pending'` (solicitação, requer aceitar)
- Realtime habilitado em `messages` para chat ao vivo.

**Frontend:**

- `/mensagens` — lista de conversas (aceitas) + tab "Solicitações".
- `/mensagens/$id` — tela de chat (bolhas, envio, realtime, botão "⋯" com **Denunciar** e **Bloquear/Sair**).
- Botão **Mensagem** no `perfil.$userId.tsx` ao lado de "Seguir".
- Ícone de envelope no header com badge de não lidas.

## 3. Mercado Livre — importar por link compartilhado + reconectar

**Erro atual:** "Acesso negado pela API do ML" = token revogado/expirado.

- Em `src/routes/_app/admin/integracoes.ml.tsx`: mensagem de erro mais clara + botão **"Reconectar conta ML"** que dispara OAuth de novo (já existe o fluxo, só reforçar UX e auto-redirect quando der 401).
- Novo helper `parseMlShareLink(url)`:
  - aceita formatos `mercadolivre.com/sec/...`, `mercadolivre.com.br/p/MLB...`, `produto.mercadolivre.com.br/MLB-...`, `mercadolibre.com/social/...`
  - resolve redirect (HEAD/GET) no servidor → extrai `MLB\d+`
  - chama `/items/{id}` com token do admin → preenche título, preço, imagem, descrição
- No formulário de criar produto: campo único **"Cole o link de compartilhamento do ML"** → puxa tudo automático; campo **"Link de afiliado"** fica abaixo, separado, igual hoje.
- Tudo em `createServerFn` (não edge function), usando `app_secrets` / `ml_integration` para token.

## Ordem de execução

1. Corrigir perfil (rápido, 1 arquivo).
2. Migração mensagens + telas.
3. ML reconectar + parser de link.

Posso começar?
