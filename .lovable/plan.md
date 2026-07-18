# Arquitetura IA AfiliShop V2.0 — Plano detalhado

Confirmado: usar **xAI Grok** como cérebro do Assistente VIP. A integração Groq Cloud (LLaMA) atual permanece intacta como fallback/legado.

## Preservar (não mexer)
- Fluxo manual de links ML, wizard de 4 etapas em `VipAffiliateLinks.tsx`
- Sistema de slots VIP, marketplace, seller_applications, stores
- Auth, RLS, migrações antigas, integração Supabase gerada
- Bottom navigation, home premium, perfil premium, feed de vídeos
- `src/lib/srv/ai.functions.ts` (Groq/Gemini para resolver URL ML) — mantém como está
- FCM base em `src/lib/srv/fcm.server.ts`
- Identidade visual e tokens de design

## Módulo 1 — Grok (xAI) como Assistente VIP oficial

**Alterações em `src/lib/srv/assistant.functions.ts`:**
- Trocar endpoint `api.groq.com` → `https://api.x.ai/v1/chat/completions`
- Trocar model `llama-3.3-70b-versatile` → `grok-4-latest` (configurável)
- Nova chave `xai_api_key` em `system_config.ai_keys` (mantém `groq_api_key` como fallback)
- Function calling nativo do Grok: expõe ferramentas `search_ml_products`, `validate_ml_link`, `check_vip_slots`, `suggest_title_description`
- Loop de tool-calls com `stopWhen` de 6 iterações
- Rate limit por usuário: reaproveita `vip_ai_search_usage`

**Frontend `src/components/vip/VipAssistant.tsx`:**
- Renderização de tool activity (buscando produto, validando link…)
- Botão "Publicar link" quando a IA retorna produto validado → chama `createAffiliateLink` existente
- Sem quebra visual; mesmo card já integrado em `/planos`

## Módulo 2 — Backend orquestrador

**Novas server functions (arquivo `src/lib/srv/assistant-tools.functions.ts`):**
- `toolSearchML(query)` → reusa `searchMLProducts` de `ml.functions.ts`
- `toolResolveMLLink(url)` → reusa `resolveMLB` + `fetchMLProduct`
- `toolCheckVipSlots(userId)` → conta `affiliate_links` vs tier
- `toolStagePublication(payload)` → grava em `vip_pending_publications` (tabela já criada)

Todas com `requireSupabaseAuth`. Logs em `ai_notification_dispatch` para auditoria.

## Módulo 3 — NVIDIA Nemotron (fallback de raciocínio pesado)

- `src/lib/srv/ai-nemotron.server.ts` já existe como esqueleto
- Ativar quando `NVIDIA_API_KEY` estiver presente
- Uso: fallback quando Grok retorna erro/timeout, ou tarefas de análise longa (resumo de descrição, sugestão SEO)
- Endpoint `https://integrate.api.nvidia.com/v1/chat/completions`, model `nvidia/llama-3.1-nemotron-70b-instruct`
- Wrapper unificado `callReasoningModel({provider: 'grok' | 'nemotron', …})`

## Módulo 4 — Firebase FCM inteligente

**Aproveita tabelas já criadas (`ai_notification_dispatch`, `ai_notification_feedback`):**
- Nova função `dispatchSmartNotification(userId, event)` em `fcm.server.ts`
- Grok decide: título, corpo, timing (agora vs agendar), agrupamento
- Feedback loop: quando usuário abre/ignora, grava em `ai_notification_feedback` para tuning
- Deduplicação por `event_hash` (resolve reclamação antiga de notificações duplicadas)

## Segredos necessários
- `XAI_API_KEY` (novo — via `add_secret`)
- `NVIDIA_API_KEY` (opcional, Módulo 3)
- `FIREBASE_SERVICE_ACCOUNT` (já configurado)

## Arquivos que serão criados
- `src/lib/srv/assistant-tools.functions.ts`
- `src/lib/srv/grok.server.ts` (cliente xAI com function calling)
- Migração: coluna `xai_api_key` em `system_config` (via update do JSON existente, sem nova tabela)

## Arquivos modificados
- `src/lib/srv/assistant.functions.ts` (Grok como default)
- `src/lib/srv/ai-nemotron.server.ts` (ativar wrapper)
- `src/lib/srv/fcm.server.ts` (adiciona `dispatchSmartNotification`)
- `src/components/vip/VipAssistant.tsx` (tool activity + ação publicar)
- `src/lib/server-functions.ts` (exportar novas server fns)

## Ordem de execução
1. Solicitar `XAI_API_KEY` via `add_secret`
2. Criar `grok.server.ts` + `assistant-tools.functions.ts`
3. Migrar assistant para Grok mantendo Groq como fallback
4. Adicionar tool activity no frontend
5. Wrapper Nemotron
6. Smart FCM + dedup

Aprova para eu executar?
