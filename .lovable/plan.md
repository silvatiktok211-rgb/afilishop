# Arquitetura IA AffiliShop V2.0 — Plano

## Premissa

Nada do que já existe é removido. A nova experiência é uma **camada adicional** ativada na Área VIP, ao lado do fluxo atual de "colar link direto" (que continua intocado como fallback / modo manual).

## Observação importante antes de começar

O prompt diz "A API do Grok já está integrada". No código atual (`src/lib/srv/ai.functions.ts`) o que está integrado é a **Groq Cloud** (Llama/Mixtral via `api.groq.com`), não a **Grok (xAI)**. São coisas diferentes.

**Assumo** que "Grok" no prompt = a IA que já está funcionando (Groq), e vou reutilizá-la como cérebro conversacional do Assistente VIP. Se você quiser realmente Grok (xAI), me avise antes de implementar — troco só o cliente HTTP, o resto do plano não muda.

## O que já existe e será preservado

- Fluxo atual da Área VIP (`src/components/VipAffiliateLinks.tsx`) com busca, wizard de 4 etapas e colar link — continua funcionando.
- `searchMLProducts`, `fetchMLProduct`, `saveMLProduct`, `getMLProductDetail` em `src/lib/srv/ml.functions.ts` — reaproveitados como tools do backend.
- `extractWithAI`, `aiStrategyChat`, `saveAiKeys`, `getAiKeys` em `src/lib/srv/ai.functions.ts` — reaproveitados.
- Sistema de slots/planos (`useSubscription`), autenticação, RLS, Firebase FCM, notificações, layout, tokens de design (`#FF6B00`, `rounded-2xl`).
- Publicação manual (colar link direto) — nunca bloqueada, mesmo sem slots de busca IA.

## Módulo 1 — Assistente VIP (Groq como conversador)

Novo componente `src/components/vip/VipAssistant.tsx` renderizado **acima** do bloco atual "Meus Links de Afiliado", dentro da mesma aba VIP. O bloco atual continua abaixo como "modo manual".

Fluxo conversacional em chat (bolha usuário laranja claro à direita, bolha assistente cinza à esquerda com avatar robô + badge VIP):

1. Estado inicial: "👋 Olá! O que vamos publicar hoje?" + input "Digite o nome do produto".
2. Usuário envia nome → chama `assistantSearch({ query })` no backend. O Groq **não** pesquisa; só interpreta a intenção e devolve mensagem curta. Backend executa `searchMLProducts` (já existente) e devolve até 5 cards.
3. Cards renderizados no chat com imagem, título, preço, avaliação, vendas, loja, botão "Selecionar". Nada é publicado ainda. Ao selecionar, salvamos `pending_product_id` + `permalink` numa nova tabela `vip_pending_publications` (server-side, oculto do UI).
4. Assistente responde: "Agora cole o link de afiliado que você gerou para esse produto no Mercado Livre." Campo com ícone de corrente + botão colar + aviso de segurança.
5. Ao colar → `assistantValidateAffiliate({ pendingId, affiliateUrl })`: backend resolve o link (segue redirect de `mercadolivre.com/sec/...`, extrai MLB), compara com `pending_product_id`/permalink salvo. Se não bate: bloqueia, mensagem clara, **não consome slot**, **não publica**.
6. Validado → backend chama `fetchMLProduct` (já existente) com o ID salvo para obter dados frescos, depois `saveMLProduct` com o link de afiliado. Checklist vertical vai marcando verde: Produto encontrado → Categoria identificada → Dados preparados → Pronto para publicar. Botão final "🚀 Publicar produto" confirma.

Limites diários de busca IA (não afetam publicação manual):

| Plano | Buscas/dia |
|---|---|
| Gratuito | 3 |
| Empreendedor | 10 |
| Professional | 30 |
| Dominante | 100 |

Contador em nova tabela `vip_ai_search_usage(user_id, day, count)`. Ao atingir: mensagem "Limite diário atingido. Você ainda pode publicar colando o link direto abaixo." e o bloco manual continua ativo.

## Módulo 2 — Backend / Tools

Novo arquivo `src/lib/srv/assistant.functions.ts` com as tools que o assistente chama. **Toda** a lógica crítica fica aqui, nunca no LLM:

- `assistantSearch({ query })` — valida slot diário, chama `searchMLProducts`, retorna cards.
- `assistantSelectProduct({ productId, permalink })` — cria linha em `vip_pending_publications`.
- `assistantValidateAffiliate({ pendingId, affiliateUrl })` — resolve redirect, compara IDs, retorna ok/erro.
- `assistantPublish({ pendingId, affiliateUrl })` — chama `fetchMLProduct` + `saveMLProduct`, apaga pending.
- `assistantChat({ messages })` — thin wrapper sobre Groq com system prompt curto ("objetivo, poucos tokens, conduza para próxima etapa, nunca invente, nunca pesquise direto") e **sem** acesso a DB/APIs. Só devolve texto para transição de etapa.

O componente controla o estado da máquina de etapas no cliente; o LLM só produz texto de UX. Isso mantém o consumo de tokens mínimo e evita alucinação.

## Módulo 3 — NVIDIA Nemotron (estrutura preparada, não ativa)

- Novo arquivo `src/lib/srv/ai-nemotron.server.ts` com cliente HTTP para `integrate.api.nvidia.com` lendo `NVIDIA_API_KEY` (usar `secrets--set_secret` quando você fornecer a chave; **não crio agora** — fica pronto para receber).
- Funções esqueleto exportadas mas ainda não chamadas em nenhuma UI:
  - `nemotronRecommendHome(userId)` — recebe features (histórico, cliques, favoritos, categorias) e devolve ranking sugerido.
  - `nemotronRecommendNotification(userId)` — devolve `{ title, body, priority, reason, action }` estruturado.
- Fluxo sempre **NVIDIA → Backend decide → FCM** (nunca IA envia direto). Backend aplica frequência anti-spam e aprende com abertura/clique (nova tabela `ai_notification_feedback`).
- Nada muda visualmente até você ativar a chave e pedir para plugar em rotas específicas.

## Módulo 4 — Firebase FCM

Já existe integração (`src/routes/api/public/send-push.ts`, `src/lib/srv/fcm.server.ts`). Adiciono só:

- `sendSmartNotification({ userId, payload, reason })` que registra em `ai_notification_dispatch` (para análise de abertura) e chama o pipeline FCM existente.
- Nada de novo no client.

## Banco de dados (nova migration)

```text
vip_pending_publications(id, user_id, ml_product_id, permalink, created_at)
vip_ai_search_usage(user_id, day date, count int, PK(user_id, day))
ai_notification_dispatch(id, user_id, payload jsonb, reason, sent_at, opened_at, clicked_at)
ai_notification_feedback(id, user_id, dispatch_id, event, at)
```

Todas com RLS `auth.uid() = user_id`, GRANTs para `authenticated` + `service_role`, service_role escreve via server functions.

## UX / UI da Área VIP

Segue exatamente a referência:

- Cabeçalho "Área VIP" com ícone de coroa laranja (já existe, mantém).
- Dois cards de status lado a lado no topo (slots X/Y, plano válido até) — novo bloco visual, dados já vêm de `useSubscription`.
- Bloco "Assistente VIP" com avatar robô + badge VIP laranja.
- Chat com bolhas (usuário laranja claro à direita / assistente cinza à esquerda + avatar).
- Cards de produto no chat com botão laranja "Selecionar" (borda laranja + check quando escolhido).
- Campo "Cole seu link de afiliado" com ícone corrente + botão colar + aviso.
- Checklist vertical de progresso com bolinhas verdes.
- Botão final laranja full-width "🚀 Publicar produto" + aviso pequeno.
- Bloco antigo "Meus Links de Afiliado" continua **abaixo** como modo manual.

Tudo mobile-first, animações suaves, skeleton loading, tokens atuais.

## Arquivos afetados

Criados:
- `src/components/vip/VipAssistant.tsx`
- `src/components/vip/AssistantChat.tsx`, `ProductCard.tsx`, `AffiliateInput.tsx`, `ProgressChecklist.tsx`
- `src/lib/srv/assistant.functions.ts`
- `src/lib/srv/ai-nemotron.server.ts` (esqueleto)
- Migration SQL com as 4 tabelas acima
- Entradas em `src/lib/server-functions.ts` re-exportando as novas tools

Modificados minimamente:
- `src/routes/_app/planos.tsx` (renderizar `<VipAssistant/>` acima do bloco atual quando VIP)
- `src/lib/srv/ai.functions.ts` (adicionar `assistantChat` reutilizando cliente Groq existente — não altero as funções atuais)

Não tocados:
- `VipAffiliateLinks.tsx`, `ml.functions.ts`, autenticação, layout global, feed, marketplace, admin, notificações existentes.

## Fora de escopo desta etapa

- Ativação real do Nemotron (só esqueleto até você fornecer `NVIDIA_API_KEY`).
- Reorganização automática da home por IA.
- Notificações inteligentes disparadas — só a estrutura de dispatch/feedback fica pronta.
- Troca de Groq por Grok (xAI) — só se você confirmar.

Aguardando aprovação para implementar.
