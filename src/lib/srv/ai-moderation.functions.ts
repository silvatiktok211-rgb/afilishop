import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

async function requireAdmin(context: any) {
  const { data } = await context.supabase.rpc("has_role", { _user_id: context.userId, _role: "admin" });
  if (!data) throw new Error("Apenas administradores");
}

export const getAiModerationDashboard = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ filter: z.string().max(30).default("pending_review") }).parse(d ?? {}))
  .handler(async ({ data, context }) => {
    await requireAdmin(context);
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const db = supabaseAdmin as any;
    const count = async (f: (q: any) => any) => {
      const { count } = await f(db.from("ai_moderation_events").select("id", { count: "exact", head: true }));
      return count ?? 0;
    };
    const [comments, messages, approved, blocked, pending, released, errors] = await Promise.all([
      count((q) => q.in("content_type", ["product_comment", "video_comment"]).eq("status", "ok")),
      count((q) => q.eq("content_type", "message").eq("status", "ok")),
      count((q) => q.eq("action", "approved").eq("status", "ok")),
      count((q) => q.in("action", ["removed", "blocked"])),
      count((q) => q.eq("action", "pending_review")),
      count((q) => q.eq("action", "released")),
      count((q) => q.eq("status", "error")),
    ]);
    const monthStart = new Date(); monthStart.setUTCDate(1); monthStart.setUTCHours(0, 0, 0, 0);
    const { data: usageRows } = await db.from("ai_moderation_events").select("input_tokens,output_tokens,cost_usd,reused_from,created_at").gte("created_at", monthStart.toISOString()).limit(10000);
    const usage = (usageRows ?? []).reduce((a: any, r: any) => ({
      calls: a.calls + (r.reused_from ? 0 : 1), reused: a.reused + (r.reused_from ? 1 : 0),
      input: a.input + r.input_tokens, output: a.output + r.output_tokens, cost: a.cost + Number(r.cost_usd),
    }), { calls: 0, reused: 0, input: 0, output: 0, cost: 0 });

    let q = db.from("ai_moderation_events").select("*").order("created_at", { ascending: false }).limit(100);
    if (data.filter === "pending_review") q = q.eq("action", "pending_review");
    else if (data.filter === "high") q = q.in("risk_level", ["high", "critical"]);
    else if (data.filter === "error") q = q.eq("status", "error");
    const { data: events } = await q;

    const { data: flaggedRows } = await db.from("ai_moderation_events").select("author_id,risk_level").in("risk_level", ["medium", "high", "critical"]).neq("action", "released").limit(5000);
    const byUser: Record<string, { medium: number; high: number; critical: number }> = {};
    for (const r of flaggedRows ?? []) {
      if (!r.author_id) continue;
      byUser[r.author_id] ??= { medium: 0, high: 0, critical: 0 };
      (byUser[r.author_id] as any)[r.risk_level]++;
    }
    const ids = [...new Set([...Object.keys(byUser), ...(events ?? []).map((e: any) => e.author_id).filter(Boolean)])];
    const { data: profs } = ids.length ? await db.from("profiles").select("id,display_name,is_banned,posting_paused").in("id", ids) : { data: [] };
    const profiles = Object.fromEntries((profs ?? []).map((p: any) => [p.id, p]));
    const flaggedUsers = Object.entries(byUser)
      .map(([id, c]) => ({ id, ...c, score: c.medium + c.high * 3 + c.critical * 10, profile: profiles[id] ?? null }))
      .sort((a, b) => b.score - a.score).slice(0, 30);

    const { data: settings } = await db.from("ai_moderation_settings").select("*").eq("id", 1).single();
    return {
      stats: { comments, messages, approved, blocked, pending, released, errors, flaggedUsers: flaggedUsers.length },
      usage, events: (events ?? []).map((e: any) => ({ ...e, profile: profiles[e.author_id] ?? null })),
      flaggedUsers, settings, hasOpenAiKey: Boolean(process.env["OPENAI_API_KEY"]),
    };
  });

const SettingsInput = z.object({
  enabled: z.boolean(), provider: z.enum(["openai", "lovable"]), model: z.string().min(2).max(80),
  analyze_comments: z.boolean(), analyze_messages: z.boolean(),
  hide_from_level: z.enum(["medium", "high", "critical"]), alert_from_level: z.enum(["medium", "high", "critical"]),
  daily_request_limit: z.number().int().min(0).max(100000),
  price_input_per_mtok: z.number().min(0).max(1000), price_output_per_mtok: z.number().min(0).max(1000),
  retention_days: z.number().int().min(7).max(365), abuse_threshold: z.number().int().min(0).max(100),
});

export const saveAiModerationSettings = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => SettingsInput.parse(d))
  .handler(async ({ data, context }) => {
    await requireAdmin(context);
    const { error } = await context.supabase.from("ai_moderation_settings" as any)
      .update({ ...data, paused_reason: null, updated_at: new Date().toISOString() } as any).eq("id", 1);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const testAiModeration = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ text: z.string().min(1).max(2000) }).parse(d))
  .handler(async ({ data, context }) => {
    await requireAdmin(context);
    const { callModel, getSettings, ModelError } = await import("./ai-moderation.server");
    const s = await getSettings();
    try {
      const r = await callModel(s, `COMENTÁRIO PÚBLICO a analisar:\n"""${data.text}"""`);
      return { ok: true as const, ...r };
    } catch (e) {
      return { ok: false as const, status: (e as InstanceType<typeof ModelError>).status ?? 500, error: (e as Error).message };
    }
  });

const TABLE: Record<string, string> = { product_comment: "product_comments", video_comment: "video_comments", message: "messages" };

export const reviewAiModerationEvent = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ eventId: z.string().uuid(), action: z.enum(["release", "remove", "reanalyze"]) }).parse(d))
  .handler(async ({ data, context }) => {
    await requireAdmin(context);
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const db = supabaseAdmin as any;
    const { data: ev } = await db.from("ai_moderation_events").select("*").eq("id", data.eventId).single();
    if (!ev) throw new Error("Registro não encontrado");
    const table = TABLE[ev.content_type]!;
    if (data.action === "reanalyze") {
      const { analyzeContent } = await import("./ai-moderation.server");
      return await analyzeContent(ev.content_type, ev.content_id, { force: true });
    }
    if (data.action === "release") {
      if (ev.content_type === "message") {
        await db.from("messages").update({ is_flagged: false, flag_reason: null, flag_severity: null }).eq("id", ev.content_id);
        await db.from("message_flags").update({ reviewed: true }).eq("message_id", ev.content_id);
      } else await db.from(table).update({ ai_hidden: false }).eq("id", ev.content_id);
    } else {
      if (ev.content_type === "message") {
        await db.from("messages").update({ deleted_at: new Date().toISOString(), content: "Mensagem removida pela moderação" }).eq("id", ev.content_id);
        await db.from("message_flags").update({ reviewed: true }).eq("message_id", ev.content_id);
      } else await db.from(table).delete().eq("id", ev.content_id);
    }
    await db.from("ai_moderation_events").update({ action: data.action === "release" ? "released" : "removed", reviewed_by: context.userId, reviewed_at: new Date().toISOString() }).eq("id", ev.id);
    if (ev.author_id) await db.from("moderation_audit").insert({ actor_id: context.userId, user_id: ev.author_id, action: `ai_${data.action}`, reason: (ev.reason ?? "").slice(0, 500) });
    return { ok: true };
  });

export const moderateFlaggedUser = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ userId: z.string().uuid(), action: z.enum(["pause", "resume", "ban", "unban"]), reason: z.string().max(500).default("Moderação IA revisada pelo admin") }).parse(d))
  .handler(async ({ data, context }) => {
    await requireAdmin(context);
    const { error } = await context.supabase.rpc("admin_moderate_user", { _user_id: data.userId, _action: data.action, _reason: data.reason });
    if (error) throw new Error(error.message);
    return { ok: true };
  });

/** Called by the post screen before uploading: blocks adult videos automatically. */
export const checkVideoBeforePublish = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      text: z.string().max(5000).default(""),
      image: z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/).nullable().default(null),
      images: z.array(z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/)).max(3).default([]),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { checkVideoAdultContent, signVideoTopics } = await import("./ai-moderation.server");
    const result = await checkVideoAdultContent(data.text, data.image ?? data.images[0] ?? null, data.image ? data.images : data.images.slice(1));
    const topics = "topics" in result && Array.isArray(result.topics) ? result.topics : [];
    return { ...result, topics, topicsSignature: result.adult ? "" : await signVideoTopics(context.userId, topics) };
  });
