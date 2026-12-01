// Server-only AI moderation engine. Called by the DB trigger route and by admin actions.
import { createHash } from "node:crypto";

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
Não exagere: na dúvida entre dois níveis, escolha o menor. Explique o motivo em português, em até 200 caracteres.`;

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

/** Applies the decision to the content. Comments above the threshold are hidden pending review; messages are only flagged. */
async function applyAction(db: any, type: ContentType, id: string, verdict: Verdict, s: Settings, conversationId: string | null, author: string) {
  const hide = riskRank(verdict.risk_level) >= riskRank(s.hide_from_level);
  if (!hide) return "approved";
  if (type === "message") {
    await db.from("messages").update({ is_flagged: true, flag_reason: verdict.reason, flag_severity: verdict.risk_level === "critical" ? "high" : verdict.risk_level }).eq("id", id);
    await db.from("message_flags").insert({
      message_id: id, conversation_id: conversationId, sender_id: author,
      category: verdict.categories[0] ?? "suspeito", severity: verdict.risk_level === "critical" ? "high" : verdict.risk_level, reason: `[IA] ${verdict.reason}`,
    });
  } else {
    await db.from(TABLE[type]).update({ ai_hidden: true }).eq("id", id);
  }
  return "pending_review";
}

async function alertAdmins(db: any, type: ContentType, verdict: Verdict) {
  const { data: admins } = await db.from("user_roles").select("user_id").eq("role", "admin");
  if (!admins?.length) return;
  const label = type === "message" ? "Mensagem" : "Comentário";
  await db.from("notifications").insert(admins.map((a: any) => ({
    user_id: a.user_id, type: "admin",
    title: `🚨 ${label} de risco ${verdict.risk_level === "critical" ? "CRÍTICO" : "alto"}`,
    body: verdict.reason.slice(0, 180), link: "/admin/moderacao-ia",
  })));
}

export async function getSettings(db?: any): Promise<Settings> {
  const c = db ?? (await admin());
  const { data } = await c.from("ai_moderation_settings").select("*").eq("id", 1).single();
  return data as Settings;
}

/** Analyze one piece of content. Idempotent: already-analyzed content is skipped unless force=true. */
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
    excerpt: content.text.slice(0, 280),
  };

  // Retention cleanup (cheap, indexed).
  const cutoff = new Date(Date.now() - Math.max(7, s.retention_days) * 86400_000).toISOString();
  await db.from("ai_moderation_events").delete().lt("created_at", cutoff);

  // Repetition by same author in 24h.
  const since = new Date(Date.now() - 86400_000).toISOString();
  const { count: repeats } = await db.from("ai_moderation_events").select("id", { count: "exact", head: true })
    .eq("author_id", content.author).eq("content_hash", hash).gte("created_at", since);

  let verdict: Verdict | null = null;
  let usage = { inTok: 0, outTok: 0, model: s.model, provider: s.provider };
  let reusedFrom: string | null = null;

  // Reuse a previous successful analysis of identical text (no new API call).
  if (!opts.force) {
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

  if ((repeats ?? 0) >= 2 && riskRank(verdict.risk_level) < 1) {
    verdict = { ...verdict, risk_level: "medium", categories: [...new Set([...verdict.categories, "spam_repetido"])], reason: `Texto repetido ${(repeats ?? 0) + 1}x em 24h. ${verdict.reason}`.slice(0, 300) };
  }

  const action = await applyAction(db, type, id, verdict, s, content.conversation_id, content.author);
  const cost = (usage.inTok * Number(s.price_input_per_mtok) + usage.outTok * Number(s.price_output_per_mtok)) / 1_000_000;
  const row = {
    ...base, ...verdict, action, status: "ok", error: null, provider: usage.provider, model: usage.model,
    input_tokens: usage.inTok, output_tokens: usage.outTok, cost_usd: cost, reused_from: reusedFrom,
    created_at: new Date().toISOString(),
  };
  const { data: saved, error } = await db.from("ai_moderation_events").upsert(row, { onConflict: "content_type,content_id" }).select("id").single();
  if (error) throw new Error(error.message);
  if (riskRank(verdict.risk_level) >= riskRank(s.alert_from_level)) await alertAdmins(db, type, verdict);
  return { id: saved.id, verdict, action };
}

const ADULT_PROMPT = `Você verifica vídeos antes de serem publicados no AfiliShop, uma loja de achados para todas as idades.
Recebe a descrição/hashtags e um quadro do vídeo. Bloqueie (adult=true) se houver: nudez, partes íntimas expostas, ato sexual, pornografia, erotismo explícito, poses sexuais, ou texto que divulgue conteúdo adulto (OnlyFans, Privacy, "conteúdo +18", "nudes", etc.).
NÃO bloqueie roupas de banho, lingerie mostrada como produto de forma comum, academia, maquiagem ou moda normal.
Explique o motivo em português, em até 120 caracteres.`;

const ADULT_SCHEMA = {
  type: "object",
  additionalProperties: false,
  required: ["adult", "reason"],
  properties: { adult: { type: "boolean" }, reason: { type: "string" } },
};

/** Pre-publish adult-content check (description + one frame). Fails open on AI errors so posting never breaks. */
export async function checkVideoAdultContent(text: string, imageDataUrl: string | null) {
  const key = process.env["LOVABLE_API_KEY"];
  if (!key) return { adult: false, reason: "", checked: false };
  const content: unknown[] = [{ type: "input_text", text: `Descrição: ${text.slice(0, 2000) || "(vazia)"}` }];
  if (imageDataUrl) content.push({ type: "input_image", image_url: imageDataUrl, detail: "low" });
  try {
    const res = await fetch("https://ai.gateway.lovable.dev/v1/responses", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Lovable-API-Key": key, "X-Lovable-AIG-SDK": "fetch" },
      body: JSON.stringify({
        model: "openai/gpt-6.1-sol",
        store: false,
        reasoning: { effort: "low" },
        instructions: ADULT_PROMPT,
        input: [{ role: "user", content }],
        text: { format: { type: "json_schema", name: "adult_check", strict: true, schema: ADULT_SCHEMA } },
      }),
    });
    if (!res.ok) {
      const body = await res.text().catch(() => "");
      // The provider's own safety filter rejecting the input is itself a strong adult-content signal.
      if (/content (management )?policy|content_filter|content_policy/i.test(body)) {
        return { adult: true, reason: "Bloqueado pelo filtro de segurança da IA", checked: true };
      }
      console.error("[adult-check] gateway", res.status, body.slice(0, 300));
      return { adult: false, reason: "", checked: false };
    }
    const json = await res.json();
    let out = typeof json.output_text === "string" ? json.output_text : "";
    if (!out) {
      for (const item of json.output ?? []) for (const c of item.content ?? []) if (c.type === "output_text") out += c.text ?? "";
    }
    const parsed = JSON.parse(out);
    return { adult: Boolean(parsed.adult), reason: String(parsed.reason ?? "").slice(0, 200), checked: true };
  } catch (e) {
    console.error("[adult-check] failed", e);
    return { adult: false, reason: "", checked: false };
  }
}
