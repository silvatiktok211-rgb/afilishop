import { createServerFn } from "@tanstack/react-start";
import { requireSupabaseAuth } from "@/integrations/supabase/auth-middleware";

const MIN_FOLLOWERS = 500;
const ROLE_PUBLISHER = 1;
const ROLE_SUBSCRIBER = 2;
const TOKEN_TTL_SECONDS = 60 * 60 * 4; // 4h

function rand(len = 8) {
  return Math.random().toString(36).slice(2, 2 + len);
}

async function buildToken(channel: string, uid: number, role: number) {
  const appId = process.env.AGORA_APP_ID;
  const appCertificate = process.env.AGORA_APP_CERTIFICATE;
  if (!appId) throw new Error("AGORA_APP_ID não configurado");
  if (!appCertificate) {
    // Modo de teste (sem token) — só funciona se o projeto Agora estiver em App ID mode.
    return { appId, token: null as string | null };
  }
  const { RtcTokenBuilder, RtcRole } = await import("agora-token");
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

export const startLive = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input: { title?: string; coverUrl?: string }) => ({
    title: (input?.title || "").slice(0, 120),
    coverUrl: input?.coverUrl?.slice(0, 500) || null,
  }))
  .handler(async ({ context, data }) => {
    const { supabase, userId } = context;
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");

    // Eligibility: ≥500 followers
    const { count } = await supabase
      .from("user_follows")
      .select("*", { count: "exact", head: true })
      .eq("following_id", userId);
    if ((count || 0) < MIN_FOLLOWERS) {
      throw new Error(`Você precisa de ${MIN_FOLLOWERS} seguidores para iniciar uma live.`);
    }

    // Encerra lives anteriores do mesmo host
    await supabaseAdmin
      .from("lives")
      .update({ is_live: false, ended_at: new Date().toISOString() })
      .eq("host_id", userId)
      .eq("is_live", true);

    const channel = `live_${userId.slice(0, 8)}_${rand(6)}`;
    const { data: row, error } = await supabaseAdmin
      .from("lives")
      .insert({
        host_id: userId,
        channel,
        title: data.title || "Live",
        cover_url: data.coverUrl,
      })
      .select("*")
      .single();
    if (error) throw error;

    const uid = Math.floor(Math.random() * 1_000_000) + 1;
    const { appId, token } = await buildToken(channel, uid, ROLE_PUBLISHER);
    return { live: row, appId, token, uid, channel };
  });

export const joinLive = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input: { liveId: string }) => ({ liveId: String(input.liveId) }))
  .handler(async ({ context, data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: live, error } = await supabaseAdmin
      .from("lives")
      .select("*")
      .eq("id", data.liveId)
      .maybeSingle();
    if (error) throw error;
    if (!live || !live.is_live) throw new Error("Live não está mais no ar");

    const uid = Math.floor(Math.random() * 1_000_000) + 1;
    const { appId, token } = await buildToken(live.channel, uid, ROLE_SUBSCRIBER);

    // Incrementa viewers (best-effort)
    const newCount = (live.viewers_count || 0) + 1;
    await supabaseAdmin
      .from("lives")
      .update({
        viewers_count: newCount,
        peak_viewers: Math.max(live.peak_viewers || 0, newCount),
      })
      .eq("id", live.id);

    return { live, appId, token, uid, channel: live.channel };
  });

export const leaveLive = createServerFn({ method: "POST" })
  .inputValidator((input: { liveId: string }) => ({ liveId: String(input.liveId) }))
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
  .middleware([requireSupabaseAuth])
  .inputValidator((input: { liveId: string }) => ({ liveId: String(input.liveId) }))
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
