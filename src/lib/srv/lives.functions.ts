import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

const MIN_FOLLOWERS = 500;
const ROLE_PUBLISHER = 1;
const ROLE_SUBSCRIBER = 2;
const TOKEN_TTL_SECONDS = 60 * 60 * 4;

function rand(len = 8) {
  return Math.random().toString(36).slice(2, 2 + len);
}

export async function buildLiveToken(channel: string, uid: number, role: number) {
  const appId = process.env.AGORA_APP_ID;
  const appCertificate = process.env.AGORA_APP_CERTIFICATE;
  if (!appId) throw new Error("AGORA_APP_ID não configurado");
  if (!appCertificate) return { appId, token: null as string | null };
  const mod: any = await import("agora-token");
  const RtcTokenBuilder = mod.RtcTokenBuilder ?? mod.default?.RtcTokenBuilder;
  const RtcRole = mod.RtcRole ?? mod.default?.RtcRole ?? { PUBLISHER: 1, SUBSCRIBER: 2 };
  const now = Math.floor(Date.now() / 1000);
  const expireAt = now + TOKEN_TTL_SECONDS;
  const rtcRole = role === ROLE_PUBLISHER ? RtcRole.PUBLISHER : RtcRole.SUBSCRIBER;
  const token = RtcTokenBuilder.buildTokenWithUid(
    appId,
    appCertificate,
    channel,
    uid,
    rtcRole,
    expireAt,
    expireAt,
  );
  return { appId, token };
}

async function isAdmin(supabase: any, userId: string) {
  const { data } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  return data?.role === "admin";
}

export const startLive = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z
      .object({ title: z.string().max(120).optional(), coverUrl: z.string().max(500).optional() })
      .parse(input ?? {}),
  )
  .handler(async ({ context, data }) => {
    const { supabase, userId } = context;
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");

    const admin = await isAdmin(supabase, userId);
    let allowed = admin;
    if (!allowed) {
      const { data: prof } = await supabase
        .from("profiles")
        .select("live_permission")
        .eq("id", userId)
        .maybeSingle();
      if ((prof as any)?.live_permission) allowed = true;
    }
    if (!allowed) {
      const { count } = await supabase
        .from("user_follows")
        .select("*", { count: "exact", head: true })
        .eq("following_id", userId);
      if ((count || 0) < MIN_FOLLOWERS) {
        throw new Error(`Você precisa de ${MIN_FOLLOWERS} seguidores para iniciar uma live.`);
      }
    }

    await supabaseAdmin
      .from("lives")
      .update({ is_live: false, ended_at: new Date().toISOString() })
      .eq("host_id", userId)
      .eq("is_live", true);

    const channel = `live_${userId.slice(0, 8)}_${rand(6)}`;
    const { data: row, error } = await supabaseAdmin
      .from("lives")
      .insert({ host_id: userId, channel, title: data.title || "Live", cover_url: data.coverUrl ?? null })
      .select("*")
      .single();
    if (error) throw error;

    const uid = Math.floor(Math.random() * 1_000_000) + 1;
    const { appId, token } = await buildLiveToken(channel, uid, ROLE_PUBLISHER);
    return { live: row, appId, token, uid, channel };
  });

export const joinLive = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ liveId: z.string().uuid() }).parse(input))
  .handler(async ({ data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: live } = await supabaseAdmin.from("lives").select("*").eq("id", data.liveId).maybeSingle();
    if (!live || !live.is_live) throw new Error("Live não está mais no ar");
    const uid = Math.floor(Math.random() * 1_000_000) + 1;
    const { appId, token } = await buildLiveToken(live.channel, uid, ROLE_SUBSCRIBER);
    const newCount = (live.viewers_count || 0) + 1;
    await supabaseAdmin
      .from("lives")
      .update({ viewers_count: newCount, peak_viewers: Math.max(live.peak_viewers || 0, newCount) })
      .eq("id", live.id);
    return { live, appId, token, uid, channel: live.channel };
  });

export const leaveLive = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) => z.object({ liveId: z.string().uuid() }).parse(input))
  .handler(async ({ data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: live } = await supabaseAdmin
      .from("lives")
      .select("viewers_count")
      .eq("id", data.liveId)
      .maybeSingle();
    if (live) {
      await supabaseAdmin
        .from("lives")
        .update({ viewers_count: Math.max((live.viewers_count || 1) - 1, 0) })
        .eq("id", data.liveId);
    }
    return { ok: true };
  });

export const endLive = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ liveId: z.string().uuid() }).parse(input))
  .handler(async ({ context, data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { error } = await supabaseAdmin
      .from("lives")
      .update({ is_live: false, ended_at: new Date().toISOString() })
      .eq("id", data.liveId)
      .eq("host_id", context.userId);
    if (error) throw error;
    return { ok: true };
  });

export const listActiveLives = createServerFn({ method: "GET" }).handler(async () => {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const { data: lives } = await supabaseAdmin
    .from("lives")
    .select("*")
    .eq("is_live", true)
    .order("started_at", { ascending: false })
    .limit(40);
  const list = lives || [];
  if (!list.length) return { lives: [] as any[] };
  const ids = Array.from(new Set(list.map((l: any) => l.host_id)));
  const { data: profs } = await supabaseAdmin
    .from("profiles")
    .select("id,display_name,avatar_url")
    .in("id", ids);
  const map = new Map((profs || []).map((p: any) => [p.id, p]));
  return { lives: list.map((l: any) => ({ ...l, host: map.get(l.host_id) || null })) };
});

// ============ GIFTS ============

export const listGifts = createServerFn({ method: "GET" }).handler(async () => {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const { data } = await supabaseAdmin
    .from("live_gifts")
    .select("*")
    .order("sort_order", { ascending: true })
    .order("created_at", { ascending: true });
  return { gifts: data || [] };
});

export const listGiftsAdmin = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    if (!(await isAdmin(context.supabase, context.userId))) throw new Error("Forbidden");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data } = await supabaseAdmin
      .from("live_gifts")
      .select("*")
      .order("sort_order", { ascending: true });
    return { gifts: data || [] };
  });

const giftSchema = z.object({
  id: z.string().uuid().optional(),
  name: z.string().min(1).max(60),
  emoji: z.string().max(8).optional().nullable(),
  image_url: z.string().max(500).optional().nullable(),
  video_url: z.string().max(500).optional().nullable(),
  cost_points: z.number().int().min(0).max(1_000_000),
  sort_order: z.number().int().min(0).max(9999).default(0),
  is_active: z.boolean().default(true),
});

export const upsertGift = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => giftSchema.parse(input))
  .handler(async ({ context, data }) => {
    if (!(await isAdmin(context.supabase, context.userId))) throw new Error("Forbidden");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    if (data.id) {
      const { error } = await supabaseAdmin.from("live_gifts").update(data).eq("id", data.id);
      if (error) throw error;
    } else {
      const { error } = await supabaseAdmin.from("live_gifts").insert(data);
      if (error) throw error;
    }
    return { ok: true };
  });

export const deleteGift = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ id: z.string().uuid() }).parse(input))
  .handler(async ({ context, data }) => {
    if (!(await isAdmin(context.supabase, context.userId))) throw new Error("Forbidden");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { error } = await supabaseAdmin.from("live_gifts").delete().eq("id", data.id);
    if (error) throw error;
    return { ok: true };
  });

export const sendGift = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z.object({ liveId: z.string().uuid(), giftId: z.string().uuid(), quantity: z.number().int().min(1).max(99).default(1) }).parse(input),
  )
  .handler(async ({ context, data }) => {
    const { supabase, userId } = context;
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");

    const { data: gift } = await supabaseAdmin
      .from("live_gifts")
      .select("*")
      .eq("id", data.giftId)
      .eq("is_active", true)
      .maybeSingle();
    if (!gift) throw new Error("Presente indisponível");

    const totalCost = (gift.cost_points || 0) * data.quantity;
    if (totalCost > 0) {
      const { data: pts } = await supabase
        .from("user_points")
        .select("balance")
        .eq("user_id", userId)
        .maybeSingle();
      const bal = pts?.balance || 0;
      if (bal < totalCost) throw new Error(`Pontos insuficientes (necessário ${totalCost}, você tem ${bal}).`);
      const { error: txErr } = await (supabaseAdmin as any).from("point_transactions").insert({
        user_id: userId,
        delta: -totalCost,
        reason: "live_gift",
        ref_id: data.liveId,
      });
      if (txErr) throw txErr;
    }

    const { error } = await (supabaseAdmin as any).from("live_gift_sends").insert({
      live_id: data.liveId,
      sender_id: userId,
      gift_id: data.giftId,
      quantity: data.quantity,
    });
    if (error) throw error;
    return { ok: true };
  });
