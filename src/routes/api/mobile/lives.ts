import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { buildLiveToken } from "@/lib/srv/lives.functions";

const MIN_FOLLOWERS = 500;
const ROLE_PUBLISHER = 1;
const ROLE_SUBSCRIBER = 2;

function randomUid() {
  return Math.floor(Math.random() * 1_000_000) + 1;
}

function randomChannel(userId: string) {
  return `live_${userId.slice(0, 8)}_${Math.random().toString(36).slice(2, 8)}`;
}

export const Route = createFileRoute("/api/mobile/lives")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authHeader = request.headers.get("authorization") || "";
        const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
        if (!accessToken) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        const supabase = createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY!, { auth: { persistSession: false, autoRefreshToken: false } });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        let payload: { action?: string; liveId?: string; title?: string; coverUrl?: string; giftId?: string; quantity?: number };
        try { payload = (await request.json()) as typeof payload; } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400 }); }
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const userId = userData.user.id;
        try {
          if (payload.action === "start") {
            const [{ data: role }, { data: profile }, { count }] = await Promise.all([
              supabase.from("user_roles").select("role").eq("user_id", userId).eq("role", "admin").maybeSingle(),
              supabase.from("profiles").select("live_permission").eq("id", userId).maybeSingle(),
              supabase.from("user_follows").select("*", { count: "exact", head: true }).eq("following_id", userId),
            ]);
            if (role?.role !== "admin" && !profile?.live_permission && (count || 0) < MIN_FOLLOWERS) return Response.json({ ok: false, error: `Você precisa de ${MIN_FOLLOWERS} seguidores para iniciar uma live.` }, { status: 403 });
            await supabaseAdmin.from("lives").update({ is_live: false, ended_at: new Date().toISOString() }).eq("host_id", userId).eq("is_live", true);
            const channel = randomChannel(userId);
            const { data: live, error } = await supabaseAdmin.from("lives").insert({ host_id: userId, channel, title: payload.title?.slice(0, 120) || "Live", cover_url: payload.coverUrl?.slice(0, 500) || null }).select("*").single();
            if (error) throw error;
            const uid = randomUid();
            const agora = await buildLiveToken(channel, uid, ROLE_PUBLISHER);
            return Response.json({ ok: true, live, ...agora, uid, channel });
          }
          if (payload.action === "join") {
            if (!payload.liveId) return Response.json({ ok: false, error: "liveId_required" }, { status: 400 });
            const { data: live } = await supabaseAdmin.from("lives").select("*").eq("id", payload.liveId).maybeSingle();
            if (!live || !live.is_live) return Response.json({ ok: false, error: "live_not_active" }, { status: 404 });
            const uid = randomUid();
            const agora = await buildLiveToken(live.channel, uid, ROLE_SUBSCRIBER);
            const viewers = (live.viewers_count || 0) + 1;
            await supabaseAdmin.from("lives").update({ viewers_count: viewers, peak_viewers: Math.max(live.peak_viewers || 0, viewers) }).eq("id", live.id);
            return Response.json({ ok: true, live, ...agora, uid, channel: live.channel });
          }
          if (payload.action === "leave") {
            if (!payload.liveId) return Response.json({ ok: false, error: "liveId_required" }, { status: 400 });
            const { data: live } = await supabaseAdmin.from("lives").select("viewers_count").eq("id", payload.liveId).maybeSingle();
            if (live) await supabaseAdmin.from("lives").update({ viewers_count: Math.max((live.viewers_count || 1) - 1, 0) }).eq("id", payload.liveId);
            return Response.json({ ok: true });
          }
          if (payload.action === "end") {
            if (!payload.liveId) return Response.json({ ok: false, error: "liveId_required" }, { status: 400 });
            const { error } = await supabaseAdmin.from("lives").update({ is_live: false, ended_at: new Date().toISOString() }).eq("id", payload.liveId).eq("host_id", userId);
            if (error) throw error;
            return Response.json({ ok: true });
          }
          if (payload.action === "send-gift") {
            if (!payload.liveId || !payload.giftId) return Response.json({ ok: false, error: "gift_required" }, { status: 400 });
            const quantity = Math.max(1, Math.min(99, Number(payload.quantity || 1)));
            const { data: gift } = await supabaseAdmin.from("live_gifts").select("id,cost_points,is_active").eq("id", payload.giftId).eq("is_active", true).maybeSingle();
            if (!gift) return Response.json({ ok: false, error: "gift_unavailable" }, { status: 404 });
            const total = (gift.cost_points || 0) * quantity;
            if (total > 0) {
              const { data: points } = await supabase.from("user_points").select("balance").eq("user_id", userId).maybeSingle();
              if ((points?.balance || 0) < total) return Response.json({ ok: false, error: "insufficient_points" }, { status: 400 });
              const { error: pointsError } = await supabaseAdmin.from("point_transactions").insert({ user_id: userId, delta: -total, reason: "live_gift", ref_id: payload.liveId });
              if (pointsError) throw pointsError;
            }
            const { error } = await supabaseAdmin.from("live_gift_sends").insert({ live_id: payload.liveId, sender_id: userId, gift_id: payload.giftId, quantity });
            if (error) throw error;
            return Response.json({ ok: true });
          }
          return Response.json({ ok: false, error: "unknown_action" }, { status: 400 });
        } catch (error: any) {
          return Response.json({ ok: false, error: error?.message || "live_action_failed" }, { status: 400 });
        }
      },
    },
  },
});
