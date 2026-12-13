import { hasVerifiedAdultAccess } from "@/lib/srv/age-assurance.server";
import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

const MIN_FOLLOWERS = 500;
const ROLE_PUBLISHER = 1;
const ROLE_SUBSCRIBER = 2;
const TOKEN_TTL_SECONDS = 60 * 60 * 4;

function secureUid() {
  const values = new Uint32Array(1);
  crypto.getRandomValues(values);
  return (values[0] % 1_000_000) + 1;
}

function secureChannel(userId: string) {
  return `live_${userId.slice(0, 8)}_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`;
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
    if (!(await hasVerifiedAdultAccess(supabase,userId))) throw new Error("Este recurso exige 18 anos ou mais.");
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

    await supabaseAdmin.from("lives").delete().eq("host_id", userId);

    const channel = secureChannel(userId);
    const { data: row, error } = await supabaseAdmin
      .from("lives")
      .insert({ host_id: userId, channel, title: data.title || "Live", cover_url: data.coverUrl ?? null })
      .select("*")
      .single();
    if (error) throw error;

    const uid = secureUid();
    const { appId, token } = await buildLiveToken(channel, uid, ROLE_PUBLISHER);
    return { live: row, appId, token, uid, channel };
  });

export const joinLive = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ liveId: z.string().uuid() }).parse(input))
  .handler(async ({ context, data }) => {
    if (!(await hasVerifiedAdultAccess(context.supabase,context.userId))) throw new Error("Este recurso exige 18 anos ou mais.");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: live } = await supabaseAdmin.from("lives").select("*").eq("id", data.liveId).maybeSingle();
    if (!live || !live.is_live || Date.parse(live.started_at) < Date.now() - 4 * 3600 * 1000) throw new Error("Live não está mais no ar");
    const uid = secureUid();
    const { appId, token } = await buildLiveToken(live.channel, uid, ROLE_SUBSCRIBER);
    const newCount = (live.viewers_count || 0) + 1;
    await supabaseAdmin
      .from("lives")
      .update({ viewers_count: newCount, peak_viewers: Math.max(live.peak_viewers || 0, newCount) })
      .eq("id", live.id);
    return { live, appId, token, uid, channel: live.channel };
  });

export const leaveLive = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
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
    // Ended lives leave no history; admins may end anyone's live.
    let q = supabaseAdmin.from("lives").delete().eq("id", data.liveId);
    if (!(await isAdmin(context.supabase, context.userId))) q = q.eq("host_id", context.userId);
    const { error } = await q;
    if (error) throw error;
    return { ok: true };
  });

export const listActiveLives = createServerFn({ method: "GET" }).handler(async () => {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const { data: lives } = await supabaseAdmin
    .from("lives")
    .select("*")
    .eq("is_live", true)
    .gte("started_at", new Date(Date.now() - TOKEN_TTL_SECONDS * 1000).toISOString())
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
    z.object({ liveId: z.string().uuid(), giftId: z.string().uuid(), requestId: z.string().uuid().optional(), expectedPrice: z.number().int().nonnegative().optional(), quantity: z.number().int().min(1).max(99).default(1) }).parse(input),
  )
  .handler(async ({ context, data }) => {
    if (!(await hasVerifiedAdultAccess(context.supabase,context.userId))) throw new Error("Este recurso exige 18 anos ou mais.");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: result, error } = await (supabaseAdmin as any).rpc("send_live_gift_guarded", {
      _user_id: context.userId,
      _live_id: data.liveId,
      _gift_id: data.giftId,
      _quantity: data.quantity,
      _request_id: data.requestId ?? null,
      _expected_price: data.expectedPrice ?? null,
    });

    if (error) throw new Error("Não foi possível enviar o presente.");
    if (!result?.ok) {
      if (result?.error === "insufficient_points") {
        throw new Error(`Pontos insuficientes (necessário ${result.required}, você tem ${result.balance}).`);
      }
      if (result?.error === "live_not_active") throw new Error("Live não está mais no ar");
      if (result?.error === "gift_price_changed") throw new Error("Preço atualizado. Abra o catálogo novamente.");
      if (result?.error === "gift_not_joined") throw new Error("Entre novamente na live.");
      if (result?.error === "gift_unavailable") throw new Error("Presente indisponível");
      throw new Error("Não foi possível enviar o presente.");
    }

    return { ok: true };
  });

