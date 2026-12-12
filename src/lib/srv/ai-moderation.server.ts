// Server-only AI moderation engine. Called by the DB trigger route and by user actions.
import { createHash, randomUUID } from "node:crypto";
import {
  chatEnforcement,
  cooldownSecondsForOffense,
} from "@/lib/moderation-policy";

export const RISK_LEVELS = ["low", "medium", "high", "critical"] as const;
export type Risk = (typeof RISK_LEVELS)[number];
export const riskRank = (r: string | null | undefined) => Math.max(0, RISK_LEVELS.indexOf((r ?? "low") as Risk));

export type ContentType = "product_comment" | "video_comment" | "message";

export type Verdict = {
  risk_level: Risk;
  categories: string[];
  reason: string;
  confidence: number;
};

const CATEGORIES = [
  "nenhum", "spam", "golpe", "phishing", "link_malicioso", "manipulacao", "ofensa",
  "ameaca", "assedio", "discurso_de_odio", "conteudo_sexual", "spam_repetido", "suspeito",
];

const SYSTEM_PROMPT = `Você é o moderador de segurança do AfiliShop, um marketplace brasileiro de achados e ofertas com vídeos, comentários e chat privado.
Analise o conteúdo considerando o contexto. Classifique o risco:
- low: conversa normal, elogio, dúvida, crítica educada, palavrão leve sem alvo.
- medium: spam leve, autopromoção insistente, link desconhecido, linguagem ofensiva sem ameaça.
- high: tentativa de golpe, pedido de PIX/dinheiro suspeito, phishing, assédio, ofensa grave direcionada, discurso de ódio.
- critical: ameaça de violência, extorsão, exploração de menores, golpe explícito com coleta de dados/senhas.
Classifique exclusivamente a mensagem que está sendo enviada. O histórico serve apenas para interpretar seu sentido; não atribua ao autor a ofensa do outro participante nem puna respostas neutras por causa de mensagens anteriores. Saudações, agradecimentos, respostas curtas e conversas comuns não são spam apenas por se repetirem. Menções a prêmio, PIX ou dinheiro sem evidência de fraude não bastam para classificar como golpe. Não atribua gravidade alta a uma discussão comum, a um palavrão isolado ou a uma resposta de defesa sem ameaça. Diferencie briga pontual de assédio persistente. Preserve a proteção contra exploração de menores, ameaças, golpes e ódio. Não exagere: na dúvida entre dois níveis, escolha o menor. Explique o motivo em português, em até 200 caracteres.`;

const SCHEMA = {
  type: "object",
  additionalProperties: false,
  required: ["risk_level", "categories", "reason", "confidence"],
  properties: {
    risk_level: { type: "string", enum: [...RISK_LEVELS] },
    categories: { type: "array", items: { type: "string", enum: CATEGORIES } },
    reason: { type: "string" },
    confidence: { type: "number" },
  },
};

export const hashContent = (t: string) =>
  createHash("sha256").update(t.trim().toLowerCase().replace(/\s+/g, " ")).digest("hex");

type Settings = {
  enabled: boolean; provider: string; model: string; hide_from_level: string; alert_from_level: string;
  daily_request_limit: number; price_input_per_mtok: number; price_output_per_mtok: number;
  retention_days: number; paused_reason: string | null; analyze_comments: boolean; analyze_messages: boolean;
};

export class ModelError extends Error {
  constructor(public status: number, message: string) { super(message); }
}

/** Calls the Responses API (OpenAI direct or Lovable AI Gateway) with a strict JSON schema, streamed. */
export async function callModel(settings: Pick<Settings, "provider" | "model">, input: string) {
  const useGateway = settings.provider === "lovable";
  const key = useGateway ? process.env["LOVABLE_API_KEY"] : process.env["OPENAI_API_KEY"];
  if (!key) throw new ModelError(401, useGateway ? "LOVABLE_API_KEY ausente" : "OPENAI_API_KEY não configurada");
  let model = settings.model?.trim() || "gpt-5-mini";
  if (useGateway && !model.startsWith("openai/")) model = "openai/gpt-6.1-sol";
  if (!useGateway) model = model.replace(/^openai\//, "");
  const url = useGateway ? "https://ai.gateway.lovable.dev/v1/responses" : "https://api.openai.com/v1/responses";
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (useGateway) { headers["Lovable-API-Key"] = key; headers["X-Lovable-AIG-SDK"] = "fetch"; }
  else headers["Authorization"] = `Bearer ${key}`;

  const res = await fetch(url, {
    method: "POST",
    headers,
    body: JSON.stringify({
      model,
      stream: true,
      store: false,
      reasoning: { effort: "low" },
      instructions: SYSTEM_PROMPT,
      input,
      text: { format: { type: "json_schema", name: "moderation", strict: true, schema: SCHEMA } },
    }),
  });
  if (!res.ok || !res.body) {
    const txt = await res.text().catch(() => "");
    let msg = txt.slice(0, 300);
    try { msg = JSON.parse(txt)?.error?.message ?? JSON.parse(txt)?.message ?? msg; } catch { /* keep raw */ }
    throw new ModelError(res.status, msg || `HTTP ${res.status}`);
  }
  const reader = res.body.getReader();
  const dec = new TextDecoder();
  let buf = "", text = "", inTok = 0, outTok = 0, failed: string | null = null;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buf += dec.decode(value, { stream: true });
    let idx;
    while ((idx = buf.indexOf("\n")) >= 0) {
      const line = buf.slice(0, idx).trim();
      buf = buf.slice(idx + 1);
      if (!line.startsWith("data:")) continue;
      const data = line.slice(5).trim();
      if (!data || data === "[DONE]") continue;
      try {
        const ev = JSON.parse(data);
        if (ev.type === "response.output_text.delta") text += ev.delta ?? "";
        else if (ev.type === "response.completed") {
          inTok = ev.response?.usage?.input_tokens ?? 0;
          outTok = ev.response?.usage?.output_tokens ?? 0;
        } else if (ev.type === "response.failed" || ev.type === "error") {
          failed = ev.response?.error?.message ?? ev.message ?? "Falha na análise";
        } else if (ev.type === "response.refusal.delta") failed = "Modelo recusou a análise";
      } catch { /* ignore partial */ }
    }
  }
  if (failed) throw new ModelError(422, failed);
  if (!text) throw new ModelError(422, "Resposta vazia do modelo");
  const parsed = JSON.parse(text);
  if (!parsed || !RISK_LEVELS.includes(parsed.risk_level) || !Array.isArray(parsed.categories) ||
      parsed.categories.some((category: unknown) => typeof category !== "string" || !CATEGORIES.includes(category)) ||
      typeof parsed.reason !== "string" || typeof parsed.confidence !== "number" || !Number.isFinite(parsed.confidence)) {
    throw new ModelError(422, "Resposta inválida da análise de segurança.");
  }
  const verdict: Verdict = {
    risk_level: RISK_LEVELS.includes(parsed.risk_level) ? parsed.risk_level : "medium",
    categories: Array.isArray(parsed.categories) ? parsed.categories.slice(0, 6).map(String) : [],
    reason: String(parsed.reason ?? "").slice(0, 300),
    confidence: Math.max(0, Math.min(1, Number(parsed.confidence) || 0)),
  };
  return { verdict, inTok, outTok, model, provider: useGateway ? "lovable" : "openai" };
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
async function admin(): Promise<any> {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  return supabaseAdmin;
}

const TABLE: Record<ContentType, string> = {
  product_comment: "product_comments", video_comment: "video_comments", message: "messages",
};

async function loadContent(db: any, type: ContentType, id: string) {
  if (type === "message") {
    const { data } = await db.from("messages").select("id,content,sender_id,conversation_id,created_at").eq("id", id).maybeSingle();
    if (!data) return null;
    const { data: ctx } = await db.from("messages").select("sender_id,content,created_at")
      .eq("conversation_id", data.conversation_id).lt("created_at", data.created_at)
      .order("created_at", { ascending: false }).limit(4);
    const history = (ctx ?? []).reverse()
      .map((m: any) => `${m.sender_id === data.sender_id ? "AUTOR" : "OUTRO"}: ${String(m.content ?? "").slice(0, 300)}`).join("\n");
    return { text: String(data.content ?? ""), author: data.sender_id as string, conversation_id: data.conversation_id as string, history };
  }
  const { data } = await db.from(TABLE[type]).select("id,content,user_id").eq("id", id).maybeSingle();
  if (!data) return null;
  return { text: String(data.content ?? ""), author: data.user_id as string, conversation_id: null, history: "" };
}

function quickMessageVerdict(text: string): Verdict | null {
  const t = text.toLowerCase();
  if (/(me\s+(envie|manda|passa)\s+(sua\s+)?senha|c[oó]digo\s+(do|da)\s+(banco|sms)|acess[ae]\s+sua\s+conta\s+com\s+seu\s+login)/i.test(t)) {
    return { risk_level: "high", categories: ["phishing", "golpe"], reason: "Possível pedido de senha, código ou acesso à conta.", confidence: 0.89 };
  }
  if (/(bit\.ly|tinyurl|t\.me\/|wa\.me\/\d{8,}|free\-?pix|premio|sorteio.*click|reivindicar.*premio)/i.test(t)) {
    return { risk_level: "medium", categories: ["phishing", "link_malicioso"], reason: "Link ou promessa suspeita detectada.", confidence: 0.80 };
  }
  if (/(me\s+(envie|manda|transfere)\s+(um\s+)?pix|chave\s+pix|preciso\s+que\s+(voc[eê]\s+)?deposite|deposit[ae]\s+r\$)/i.test(t)) {
    return { risk_level: "medium", categories: ["golpe"], reason: "Possível pedido de dinheiro ou PIX fora da compra protegida.", confidence: 0.80 };
  }
  if (/(filh[ao]\s+da\s+put|vai\s+toma\s+no|seu\s+idiota|sua\s+idiota)/i.test(t)) {
    return { risk_level: "medium", categories: ["ofensa"], reason: "Ofensa direcionada ao outro participante.", confidence: 0.96 };
  }
  return null;
}

function waitLabel(seconds: number) {
  if (seconds < 60) return `${seconds} segundos`;
  const minutes = Math.ceil(seconds / 60);
  return `${minutes} ${minutes === 1 ? "minuto" : "minutos"}`;
}

async function applyChatPenalty(db: any, author: string, _conversationId: string, verdict: Verdict, delivered: boolean) {
  const prefix = delivered ? "Sua mensagem foi sinalizada." : "Sua mensagem não foi enviada.";
  if (chatEnforcement(verdict) !== "restrict_sender") {
    return { cooldownUntil: null, conversationPausedUntil: null, offenseCount: null,
      notice: `${prefix} ${verdict.reason} Você pode reformular e enviar outra mensagem.` };
  }
  const { data: previous, error: stateError } = await db.from("chat_user_moderation")
    .select("offense_count,last_offense_at,cooldown_until").eq("user_id", author).maybeSingle();
  if (stateError) {
    console.error("[chat-moderation] could not read restriction state");
    return { cooldownUntil: null, conversationPausedUntil: null, offenseCount: null,
      notice: `${prefix} ${verdict.reason}` };
  }
  const now = Date.now();
  // A retry or a delayed legacy event must not restart an active restriction.
  if (previous?.cooldown_until && new Date(previous.cooldown_until).getTime() > now) {
    return { cooldownUntil: previous.cooldown_until as string, conversationPausedUntil: null,
      offenseCount: Number(previous.offense_count ?? 0),
      notice: `${prefix} Seu envio continua temporariamente restrito. Consulte o contador.` };
  }
  const recent = previous?.last_offense_at && now - new Date(previous.last_offense_at).getTime() < 86400_000;
  const offenseCount = recent ? Math.max(0, Number(previous.offense_count ?? 0)) + 1 : 1;
  const seconds = cooldownSecondsForOffense(offenseCount);
  const cooldownUntil = new Date(now + seconds * 1000).toISOString();
  const { error: saveError } = await db.from("chat_user_moderation").upsert({
    user_id: author, offense_count: offenseCount, cooldown_until: cooldownUntil,
    last_offense_at: new Date(now).toISOString(), updated_at: new Date(now).toISOString(),
  });
  if (saveError) {
    console.error("[chat-moderation] could not save restriction");
    return { cooldownUntil: null, conversationPausedUntil: null, offenseCount: null,
      notice: `${prefix} ${verdict.reason}` };
  }
  // Restrict only the offending sender. Do not punish the other participant.
  return { cooldownUntil, conversationPausedUntil: null, offenseCount,
    notice: `${prefix} ${verdict.reason} Envio restrito por ${waitLabel(seconds)}.` };
}

/** Applies automatic action after legacy/direct INSERT. No administrator is notified. */
async function applyAction(db: any, type: ContentType, id: string, verdict: Verdict, s: Settings, conversationId: string | null, author: string, penalize: boolean) {
  const hide = riskRank(verdict.risk_level) >= riskRank(s.hide_from_level);
  if (!hide) return "approved";
  if (type === "message") {
    if (chatEnforcement(verdict) === "allow") return "approved";
    const critical = riskRank(verdict.risk_level) >= riskRank("high");
    await db.from("messages").update({
      is_flagged: true, flag_reason: verdict.reason, flag_severity: verdict.risk_level === "critical" ? "high" : verdict.risk_level,
      ...(critical ? { deleted_at: new Date().toISOString(), content: "Mensagem removida automaticamente pela moderação." } : {}),
    }).eq("id", id);
    await db.from("message_flags").insert({
      message_id: id, conversation_id: conversationId, sender_id: author,
      category: verdict.categories[0] ?? "suspeito", severity: verdict.risk_level === "critical" ? "high" : verdict.risk_level, reason: `[IA] ${verdict.reason}`,
    });
    if (critical && conversationId) {
      await db.from("conversations").update({ last_message_preview: "Mensagem removida pela moderação" }).eq("id", conversationId);
    }
    if (penalize && conversationId) await applyChatPenalty(db, author, conversationId, verdict, !critical);
    return critical ? "blocked" : "flagged";
  }
  await db.from(TABLE[type]).update({ ai_hidden: true }).eq("id", id);
  return "pending_review";
}

export async function getSettings(db?: any): Promise<Settings> {
  const c = db ?? (await admin());
  const { data } = await c.from("ai_moderation_settings").select("*").eq("id", 1).single();
  return data as Settings;
}

/** Analyze one already-inserted comment/message. Kept for comments and older app versions. */
export async function analyzeContent(type: ContentType, id: string, opts: { force?: boolean } = {}) {
  const db = await admin();
  const s = await getSettings(db);
  if (!opts.force && !s.enabled) return { skipped: "disabled" };
  if (!opts.force && s.paused_reason) return { skipped: "paused" };

  const { data: existing } = await db.from("ai_moderation_events").select("id").eq("content_type", type).eq("content_id", id).maybeSingle();
  if (existing && !opts.force) return { skipped: "already_analyzed", id: existing.id };

  const content = await loadContent(db, type, id);
  if (!content || !content.text.trim()) return { skipped: "not_found" };
  const hash = hashContent(content.text);
  const base = {
    content_type: type, content_id: id, author_id: content.author, content_hash: hash,
    excerpt: content.text.slice(0, 280), conversation_id: content.conversation_id,
  };

  const cutoff = new Date(Date.now() - Math.max(7, s.retention_days) * 86400_000).toISOString();
  await db.from("ai_moderation_events").delete().lt("created_at", cutoff);

  const since = new Date(Date.now() - 86400_000).toISOString();
  const { count: repeats } = await db.from("ai_moderation_events").select("id", { count: "exact", head: true })
    .eq("author_id", content.author).eq("content_hash", hash).gte("created_at", since);

  let verdict: Verdict | null = null;
  let usage = { inTok: 0, outTok: 0, model: s.model, provider: s.provider };
  let reusedFrom: string | null = null;

  if (!opts.force && type !== "message") {
    const { data: prev } = await db.from("ai_moderation_events").select("id,risk_level,categories,reason,confidence")
      .eq("content_hash", hash).eq("status", "ok").is("reused_from", null).order("created_at", { ascending: false }).limit(1).maybeSingle();
    if (prev) {
      verdict = { risk_level: prev.risk_level, categories: prev.categories ?? [], reason: prev.reason ?? "", confidence: Number(prev.confidence ?? 0) };
      reusedFrom = prev.id;
    }
  }

  if (!verdict) {
    const dayStart = new Date(); dayStart.setUTCHours(0, 0, 0, 0);
    const { count: used } = await db.from("ai_moderation_events").select("id", { count: "exact", head: true })
      .is("reused_from", null).neq("status", "skipped").gte("created_at", dayStart.toISOString());
    if ((used ?? 0) >= s.daily_request_limit) {
      await db.from("ai_moderation_events").upsert({ ...base, status: "skipped", action: "approved", error: "Limite diário atingido" }, { onConflict: "content_type,content_id" });
      return { skipped: "daily_limit" };
    }
    const label = type === "message" ? "MENSAGEM PRIVADA" : "COMENTÁRIO PÚBLICO";
    const input = `${content.history ? `Contexto anterior da conversa:\n${content.history}\n\n` : ""}${label} a analisar:\n"""${content.text.slice(0, 3000)}"""`;
    try {
      const r = await callModel(s, input);
      verdict = r.verdict;
      usage = { inTok: r.inTok, outTok: r.outTok, model: r.model, provider: r.provider };
    } catch (e) {
      const err = e as ModelError;
      const status = err.status ?? 500;
      if ([401, 402, 403].includes(status)) {
        await db.from("ai_moderation_settings").update({ paused_reason: `HTTP ${status}: ${err.message}`.slice(0, 300) }).eq("id", 1);
      }
      await db.from("ai_moderation_events").upsert({ ...base, status: "error", action: "approved", error: `HTTP ${status}: ${err.message}`.slice(0, 500), provider: s.provider, model: s.model }, { onConflict: "content_type,content_id" });
      return { error: err.message, status };
    }
  }

  if (type !== "message" && (repeats ?? 0) >= 2 && riskRank(verdict.risk_level) < 1) {
    verdict = { ...verdict, risk_level: "medium", categories: [...new Set([...verdict.categories, "spam_repetido"])], reason: `Texto repetido ${(repeats ?? 0) + 1}x em 24h. ${verdict.reason}`.slice(0, 300) };
  }

  const action = await applyAction(db, type, id, verdict, s, content.conversation_id, content.author, !existing);
  const cost = (usage.inTok * Number(s.price_input_per_mtok) + usage.outTok * Number(s.price_output_per_mtok)) / 1_000_000;
  const row = {
    ...base, ...verdict, action, status: "ok", error: null, provider: usage.provider, model: usage.model,
    input_tokens: usage.inTok, output_tokens: usage.outTok, cost_usd: cost, reused_from: reusedFrom,
    created_at: new Date().toISOString(),
  };
  const { data: saved, error } = await db.from("ai_moderation_events").upsert(row, { onConflict: "content_type,content_id" }).select("id").single();
  if (error) throw new Error(error.message);
  return { id: saved.id, verdict, action };
}

type ModeratedSendInput = {
  userDb: any;
  db: any;
  userId: string;
  conversationId: string;
  content: string;
  replyToId: string | null;
};

/** Pre-delivery chat pipeline shared by web server function and Android route. */
export async function sendModeratedMessage({ userDb, db, userId, conversationId, content, replyToId }: ModeratedSendInput) {
  const { data: conversation, error: conversationError } = await userDb.from("conversations")
    .select("id,user_a,user_b,status,requested_by").eq("id", conversationId).maybeSingle();
  if (conversationError || !conversation) throw new Error("Conversa não encontrada");
  if (conversation.user_a !== userId && conversation.user_b !== userId) throw new Error("Você não participa desta conversa");
  if (conversation.status === "pending" && conversation.requested_by !== userId) throw new Error("Aceite a conversa antes de responder");

  const [{ data: userState }, { data: conversationState }] = await Promise.all([
    db.from("chat_user_moderation").select("cooldown_until").eq("user_id", userId).maybeSingle(),
    db.from("chat_conversation_moderation").select("paused_until").eq("conversation_id", conversationId).maybeSingle(),
  ]);
  if (conversationState?.paused_until && new Date(conversationState.paused_until).getTime() > Date.now()) {
    return { allowed: false, risk_level: null, reason: "Pausa mútua", cooldownUntil: null,
      conversationPausedUntil: conversationState.paused_until as string,
      notice: "Esta conversa está pausada para ambos. Aguardem o contador terminar e retomem com respeito." };
  }
  if (userState?.cooldown_until && new Date(userState.cooldown_until).getTime() > Date.now()) {
    return { allowed: false, risk_level: null, reason: "Pausa de convivência", cooldownUntil: userState.cooldown_until as string,
      conversationPausedUntil: null, notice: "Seu envio está temporariamente pausado. Use esse tempo para manter o diálogo respeitoso." };
  }

  const settings = await getSettings(db);
  const preliminaryVerdict = quickMessageVerdict(content);
  let verdict = preliminaryVerdict?.confidence === 0.80 ? null : preliminaryVerdict;
  let usage = { inTok: 0, outTok: 0, model: settings.model, provider: settings.provider };
  const reusedFrom: string | null = null;
  let analysisError: string | null = null;
  const hash = hashContent(content);

  if (!verdict && settings.enabled && settings.analyze_messages && !settings.paused_reason && content.trim().length >= 4) {
    // A private message's classification depends on its current conversation context.
    // Do not reuse a previous verdict (including a different person's offense).
    {
      const dayStart = new Date(); dayStart.setUTCHours(0, 0, 0, 0);
      const { count: used } = await db.from("ai_moderation_events").select("id", { count: "exact", head: true })
        .is("reused_from", null).neq("status", "skipped").gte("created_at", dayStart.toISOString());
      if ((used ?? 0) < settings.daily_request_limit) {
        const { data: historyRows } = await db.from("messages").select("sender_id,content,created_at")
          .eq("conversation_id", conversationId).order("created_at", { ascending: false }).limit(4);
        const history = (historyRows ?? []).reverse().map((m: any) =>
          `${m.sender_id === userId ? "AUTOR" : "OUTRO"}: ${String(m.content ?? "").slice(0, 300)}`).join("\n");
        try {
          const result = await callModel(settings, `${history ? `Contexto anterior da conversa:\n${history}\n\n` : ""}MENSAGEM PRIVADA a analisar:\n"""${content.slice(0, 3000)}"""`);
          verdict = result.verdict;
          usage = { inTok: result.inTok, outTok: result.outTok, model: result.model, provider: result.provider };
        } catch (error) {
          const err = error as ModelError;
          analysisError = err.message;
          if ([401, 402, 403].includes(err.status)) {
            await db.from("ai_moderation_settings").update({ paused_reason: `HTTP ${err.status}: ${err.message}`.slice(0, 300) }).eq("id", 1);
          }
        }
      }
    }
  }
  verdict ??= preliminaryVerdict ?? { risk_level: "low", categories: ["nenhum"], reason: analysisError ? "Análise indisponível; mensagem liberada." : "Conversa sem risco identificado.", confidence: 0 };

  if (chatEnforcement(verdict) === "allow") {
    const { data: inserted, error } = await userDb.from("messages").insert({
      conversation_id: conversationId, sender_id: userId, content: content.trim(), reply_to_id: replyToId, ai_prechecked: true,
    }).select("id").single();
    if (error) throw new Error(error.message);
    const cost = (usage.inTok * Number(settings.price_input_per_mtok) + usage.outTok * Number(settings.price_output_per_mtok)) / 1_000_000;
    await db.from("ai_moderation_events").insert({
      content_type: "message", content_id: inserted.id, conversation_id: conversationId, author_id: userId,
      content_hash: hash, excerpt: content.slice(0, 280), ...verdict, action: "approved",
      status: analysisError ? "error" : "ok", error: analysisError, provider: usage.provider, model: usage.model,
      input_tokens: usage.inTok, output_tokens: usage.outTok, cost_usd: cost, reused_from: reusedFrom,
    });
    return { allowed: true, messageId: inserted.id as string, risk_level: verdict.risk_level,
      cooldownUntil: null, conversationPausedUntil: null, notice: "" };
  }

  const penalty = await applyChatPenalty(db, userId, conversationId, verdict, false);
  const cost = (usage.inTok * Number(settings.price_input_per_mtok) + usage.outTok * Number(settings.price_output_per_mtok)) / 1_000_000;
  await db.from("ai_moderation_events").insert({
    content_type: "message", content_id: randomUUID(), conversation_id: conversationId, author_id: userId,
    content_hash: hash, excerpt: content.slice(0, 280), ...verdict, action: "blocked", status: "ok", error: null,
    provider: usage.provider, model: usage.model, input_tokens: usage.inTok, output_tokens: usage.outTok,
    cost_usd: cost, reused_from: reusedFrom,
  });
  return { allowed: false, risk_level: verdict.risk_level, reason: verdict.reason, ...penalty };
}

const VIDEO_TOPICS_HINT = `
Além da fiscalização, extraia em "topics" até 8 termos de busca úteis em português, minúsculos, cada um com até 40 caracteres. Não existe uma lista fechada de assuntos.
Priorize: tema principal, atividade observável, subtema, objeto/ambiente relevante e sinônimo ou expressão popular que uma pessoa realmente pesquisaria. Leia também texto visível nas imagens quando relevante. Use a descrição como contexto, não como prova do que aparece. Não invente áudio, pessoas, marcas, lugares ou ações que não consegue verificar; não adivinhe atributos sensíveis. Se não houver evidência suficiente, devolva menos termos ou uma lista vazia.
Exemplos não exclusivos: dança/dancinha/coreografia; música/canto/instrumento; humor/memes/comédia; futebol/esporte/gol; culinária/receita/bolo; jogos/gameplay; robótica/robô/tecnologia; ciência/astronomia; animais/natureza; moda/beleza; academia/saúde educativa; carros/motos/mecânica; educação/profissões; compras/achadinhos; casa/decoração; agricultura/pesca; viagens/cultura; arte/cinema/anime; família/rotina; livros/notícias/finanças; artesanato/ASMR. Reconheça novos assuntos permitidos mesmo que não apareçam nesses exemplos.
Vocabulário de descoberta social e formatos (exemplos, não lista obrigatória): edit/edits/edição de vídeo/fan edit/AMV, montagem, transição, slow motion, nostalgia, estética, anime, dorama, personagens, filmes e séries, fandom, memes, trends, dublagem/lip sync, coreografias, POV, vlog, rotina, GRWM/arrume-se comigo, antes e depois, transformação, tutorial, dicas, truques, DIY/faça você mesmo, curiosidades, histórias/storytime, reação/react, entrevistas, bastidores, podcast, cortes, highlights/melhores momentos, gameplay e esporte, memes de futebol, receitas virais, BookTok/livros, K-pop, organização e limpeza, passeios, decoração, artesanato e pets.
Vocabulário comercial (quando realmente relacionado): loja/lojas, loja virtual, loja física, vitrine, catálogo, produto, vendedor, shopping, comércio local, pequena empresa, empreendedorismo, achadinhos, ofertas, promoção, cupom, desconto, unboxing, demonstração, review/resenha, comparação de produtos, lançamento, look do dia, moda feminina/masculina, acessórios, maquiagem, skincare/cuidados com a pele, perfumes, eletrônicos, gadgets, utilidades domésticas, decoração, cozinha, ferramentas e produtos para pets. Identifique o tipo de produto e o nome legível da loja ou marca quando comprovado por evidência visual ou contexto confiável; não invente preço, desconto, estoque, autenticidade ou vínculo comercial. Uma loja mencionada em vídeo não é automaticamente uma conta comercial verificada.
Quando houver evidência, use termos populares equivalentes junto do tema específico (ex.: "edit", "edição de vídeo", "anime"; "loja", "achadinhos", "roupas"; "dancinha", "dança", "coreografia"). Priorize relevância real dentro do limite de 8 etiquetas. Não rotule todos os vídeos com tendências ou termos comerciais só para ganhar alcance.
Evite etiquetas genéricas, duplicadas ou desconectadas do vídeo; não associe conteúdo proibido a assuntos populares para ampliar seu alcance. Se adult=true, topics deve ser vazio. Nenhuma etiqueta altera o veredito de segurança ou autoriza publicação.`;

const VIDEO_SAFETY_PROMPT = `Você verifica vídeos antes da publicação no AfiliShop, uma plataforma para todas as idades.
Recebe a descrição e até três quadros do vídeo. Bloqueie (adult=true) qualquer conteúdo com:
- nudez, partes íntimas expostas, ato sexual, pornografia, erotismo explícito ou divulgação de conteúdo adulto;
- qualquer sexualização, exploração ou nudez envolvendo crianças ou adolescentes (bloqueio absoluto);
- violência física explícita, agressão, briga, maus-tratos a pessoas ou animais, sangue ou ferimentos graves.
Analise todos os quadros; se qualquer um violar as regras, bloqueie o vídeo inteiro.
NÃO bloqueie roupas de banho ou lingerie apresentadas como produto de forma comum, academia, maquiagem, moda, esportes de contato sem lesão ou discussões sem violência.
Explique o motivo em português, em até 120 caracteres.`;

const ADULT_SCHEMA = {
  type: "object",
  additionalProperties: false,
  required: ["adult", "reason", "topics"],
  properties: {
    adult: { type: "boolean" },
    reason: { type: "string" },
    topics: { type: "array", items: { type: "string" } },
  },
};

/** Pre-publish safety check (text + up to three frames). AI errors fail open; missing frames do not. */
export async function checkVideoAdultContent(text: string, imageDataUrl: string | null, additionalImages: string[] = []) {
  const images = [imageDataUrl, ...additionalImages].filter((image): image is string => Boolean(image)).slice(0, 3);
  if (/(onlyfans|privacy|conte[uú]do\s*\+?18|nudes?|pornogr|sexo\s+expl[ií]cito|pedofil|maus[- ]tratos|briga\s+violenta)/i.test(text)) {
    return { adult: true, reason: "Texto ou tema proibido pelas diretrizes da comunidade.", checked: true };
  }
  // Frame capture can fail on some phones/formats; fail open (text was already checked) so posting never breaks.
  if (!images.length) return { adult: false, reason: "", checked: false };
  const key = process.env["LOVABLE_API_KEY"];
  if (!key) return { adult: false, reason: "", checked: false };
  const content: unknown[] = [{ type: "input_text", text: `Descrição: ${text.slice(0, 2000) || "(vazia)"}. Verifique também todos os quadros anexados.` }];
  for (const image of images) content.push({ type: "input_image", image_url: image, detail: "low" });
  try {
    const res = await fetch("https://ai.gateway.lovable.dev/v1/responses", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Lovable-API-Key": key, "X-Lovable-AIG-SDK": "fetch" },
      body: JSON.stringify({
        model: "openai/gpt-6.1-sol",
        store: false,
        reasoning: { effort: "low" },
        instructions: VIDEO_SAFETY_PROMPT + VIDEO_TOPICS_HINT,
        input: [{ role: "user", content }],
        text: { format: { type: "json_schema", name: "adult_check", strict: true, schema: ADULT_SCHEMA } },
      }),
    });
    if (!res.ok) {
      const body = await res.text().catch(() => "");
      if (/content (management )?policy|content_filter|content_policy/i.test(body)) {
        return { adult: true, reason: "Bloqueado pelo filtro de segurança da IA", checked: true };
      }
      console.error("[video-check] gateway", res.status, body.slice(0, 300));
      return { adult: false, reason: "", checked: false };
    }
    const json = await res.json();
    let out = typeof json.output_text === "string" ? json.output_text : "";
    if (!out) {
      for (const item of json.output ?? []) for (const c of item.content ?? []) if (c.type === "output_text") out += c.text ?? "";
    }
    const parsed = JSON.parse(out);
    const topics = !parsed.adult && Array.isArray(parsed.topics)
      ? [...new Set<string>(parsed.topics.filter((t: unknown): t is string => typeof t === "string").map((t: string) => t.trim().toLowerCase().slice(0, 40)).filter(Boolean))].slice(0, 8)
      : [];
    return { adult: Boolean(parsed.adult), reason: String(parsed.reason ?? "").slice(0, 200), checked: true, topics };
  } catch (e) {
    console.error("[video-check] failed", e);
    return { adult: false, reason: "", checked: false };
  }
}

/** Signs AI-derived topics so the client cannot forge them before indexing. */
async function topicsKey() {
  const secret = process.env["LOVABLE_API_KEY"] ?? "";
  return crypto.subtle.importKey("raw", new TextEncoder().encode(`topics:${secret}`), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}
function topicsPayload(userId: string, topics: string[]) {
  return new TextEncoder().encode(`${userId}|${topics.join("\u0001")}`);
}
export async function signVideoTopics(userId: string, topics: string[]) {
  if (!topics.length || !process.env["LOVABLE_API_KEY"]) return "";
  const sig = await crypto.subtle.sign("HMAC", await topicsKey(), topicsPayload(userId, topics));
  return btoa(String.fromCharCode(...new Uint8Array(sig)));
}
export async function verifyVideoTopics(userId: string, topics: string[], signature: string) {
  if (!topics.length || !signature || !process.env["LOVABLE_API_KEY"]) return false;
  try {
    const bytes = Uint8Array.from(atob(signature), (c) => c.charCodeAt(0));
    return await crypto.subtle.verify("HMAC", await topicsKey(), bytes, topicsPayload(userId, topics));
  } catch {
    return false;
  }
}
