import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { buildLiveToken } from "@/lib/srv/lives.functions";

const MIN_FOLLOWERS = 500;
const ROLE_PUBLISHER = 1;
const ROLE_SUBSCRIBER = 2;

function secureUid() {
  const values = new Uint32Array(1);
  crypto.getRandomValues(values);
  return (values[0] % 1_000_000) + 1;
}

function secureChannel(userId: string) {
  return `live_${userId.slice(0, 8)}_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`;
}

const payloadSchema = z.discriminatedUnion("action", [
  z.object({ action: z.literal("start"), title: z.string().max(120).optional(), coverUrl: z.string().max(500).optional() }),
  z.object({ action: z.literal("join"), liveId: z.string().uuid() }),
  z.object({ action: z.literal("leave"), liveId: z.string().uuid() }),
  z.object({ action: z.literal("end"), liveId: z.string().uuid() }),
  z.object({ action: z.literal("send-gift"), liveId: z.string().uuid(), giftId: z.string().uuid(), quantity: z.number().int().min(1).max(99).default(1) }),
]);

export const Route = createFileRoute("/api/mobile/lives")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authHeader = request.headers.get("authorization") || "";
        const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
        if (!accessToken) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
        if (!url || !key) return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });

        // getUser(token) validates identity but does not establish a session for PostgREST.
        // Forward the same validated caller JWT so profile and role RLS can see auth.uid().
        const supabase = createClient(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
          global: { headers: { Authorization: `Bearer ${accessToken}` } },
        });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });

        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }
        const parsed = payloadSchema.safeParse(raw);
        if (!parsed.success) return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });

        const payload = parsed.data;
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const userId = userData.user.id;

        try {
          if (payload.action === "start") {
            const [roleResult, profileResult] = await Promise.all([
              supabase.from("user_roles").select("role").eq("user_id", userId).eq("role", "admin").maybeSingle(),
              supabase.from("profiles").select("live_permission").eq("id", userId).maybeSingle(),
            ]);
            const manuallyAllowed = profileResult.data?.live_permission === true;
            const adminAllowed = roleResult.data?.role === "admin";
            if (!adminAllowed && !manuallyAllowed) {
              if (roleResult.error || profileResult.error) {
                return Response.json({ ok: false, error: "live_eligibility_unavailable" }, { status: 503 });
              }
              const { count, error: countError } = await supabase.from("user_follows")
                .select("id", { count: "exact", head: true }).eq("following_id", userId);
              if (countError || count == null) {
                return Response.json({ ok: false, error: "live_eligibility_unavailable" }, { status: 503 });
              }
              if (count < MIN_FOLLOWERS) {
                return Response.json({ ok: false, error: "live_permission_required" }, { status: 403 });
              }
            }

            await supabaseAdmin.from("lives").delete().eq("host_id", userId);
            const channel = secureChannel(userId);
            const { data: live, error } = await supabaseAdmin
              .from("lives")
              .insert({ host_id: userId, channel, title: payload.title || "Live", cover_url: payload.coverUrl || null })
              .select("*")
              .single();
            if (error) throw error;

            const uid = secureUid();
            const agora = await buildLiveToken(channel, uid, ROLE_PUBLISHER);
            return Response.json({ ok: true, live, ...agora, uid, channel });
          }

          if (payload.action === "join") {
            const { data: live } = await supabaseAdmin.from("lives").select("*").eq("id", payload.liveId).maybeSingle();
            if (!live || !live.is_live || Date.parse(live.started_at) < Date.now() - 4 * 3600 * 1000) return Response.json({ ok: false, error: "live_not_active" }, { status: 404 });
            const uid = secureUid();
            const agora = await buildLiveToken(live.channel, uid, ROLE_SUBSCRIBER);
            const { data: membership } = await supabaseAdmin
              .from("live_viewers")
              .insert({ live_id: live.id, user_id: userId })
              .select("live_id")
              .maybeSingle();
            if (membership) {
              const viewers = (live.viewers_count || 0) + 1;
              await supabaseAdmin.from("lives").update({ viewers_count: viewers, peak_viewers: Math.max(live.peak_viewers || 0, viewers) }).eq("id", live.id);
            }
            return Response.json({ ok: true, live, ...agora, uid, channel: live.channel });
          }

          if (payload.action === "leave") {
            const { data: membership } = await supabaseAdmin
              .from("live_viewers")
              .delete()
              .eq("live_id", payload.liveId)
              .eq("user_id", userId)
              .select("live_id")
              .maybeSingle();
            if (membership) {
              const { data: live } = await supabaseAdmin.from("lives").select("viewers_count").eq("id", payload.liveId).maybeSingle();
              if (live) await supabaseAdmin.from("lives").update({ viewers_count: Math.max((live.viewers_count || 1) - 1, 0) }).eq("id", payload.liveId);
            }
            return Response.json({ ok: true });
          }

          if (payload.action === "end") {
            const { data: adminRole } = await supabase.from("user_roles").select("role").eq("user_id", userId).eq("role", "admin").maybeSingle();
            let del = supabaseAdmin.from("lives").delete().eq("id", payload.liveId);
            if (adminRole?.role !== "admin") del = del.eq("host_id", userId);
            const { error } = await del;
            if (error) throw error;
            return Response.json({ ok: true });
          }

          const keyHeader = request.headers.get("Idempotency-Key");
          const priceHeader = request.headers.get("X-Gift-Price");
          if ((keyHeader !== null && !z.string().uuid().safeParse(keyHeader).success) ||
              (priceHeader !== null && (!/^\d{1,10}$/.test(priceHeader) || Number(priceHeader) > 2147483647))) {
            return Response.json({ ok: false, error: "invalid_request" }, { status: 400 });
          }
          const { data: result, error } = await (supabaseAdmin as any).rpc("send_live_gift_guarded", {
            _user_id: userId,
            _live_id: payload.liveId,
            _gift_id: payload.giftId,
            _quantity: payload.quantity,
            _request_id: keyHeader,
            _expected_price: priceHeader === null ? null : Number(priceHeader),
          });
          if (error) {
            console.error("live.gift.rpc", { code: error.code, requestId: keyHeader });
            const reason = ["PGRST202", "42883"].includes(error.code) ? "gift_service_unavailable" : "gift_processing_failed";
            return Response.json({ ok: false, error: reason }, { status: 503 });
          }
          if (!result?.ok) {
            const status = result?.error === "insufficient_points" ? 400 : result?.error === "live_not_active" ? 404 : 400;
            return Response.json({ ok: false, error: result?.error || "gift_failed" }, { status });
          }
          return Response.json({ ok: true, sendId: result.sendId, replayed: result.replayed });
        } catch {
          if (payload.action === "send-gift") {
            return Response.json({ ok: false, error: "gift_processing_failed" }, { status: 503 });
          }
          return Response.json({ ok: false, error: "live_action_failed" }, { status: 400 });
        }
      },
    },
  },
});
