import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

const createSchema = z.object({
  action: z.literal("create"),
  requestId: z.string().uuid(),
  videoId: z.string().uuid(),
  objective: z.enum(["views", "profile", "product"]),
  durationDays: z.union([z.literal(1), z.literal(3), z.literal(7)]),
  costPoints: z.union([z.literal(50), z.literal(150), z.literal(300), z.literal(600)]),
});

const rewardSchema = z.object({
  action: z.literal("reward_view"),
  videoId: z.string().uuid(),
});

const eventSchema = z.object({
  action: z.literal("event"),
  campaignId: z.string().uuid(),
  viewerKey: z.string().uuid(),
  event: z.enum(["impression", "qualified_view", "profile_visit", "product_click"]),
});

const postSchema = z.discriminatedUnion("action", [createSchema, rewardSchema, eventSchema]);
const noStore = { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" };

async function authenticatedUserId(request: Request) {
  const auth = request.headers.get("authorization") ?? "";
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
  if (!url || !key || !auth.startsWith("Bearer ")) throw new Error("unauthorized");

  const client = createClient(url, key, {
    global: { headers: { Authorization: auth } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data, error } = await client.auth.getUser(auth.slice(7));
  if (error || !data.user) throw new Error("unauthorized");
  return data.user.id;
}

function messageFor(code: string) {
  const messages: Record<string, string> = {
    promotion_invalid_request: "Pedido de impulsionamento inválido.",
    promotion_invalid_objective: "Escolha um objetivo válido.",
    promotion_invalid_budget: "Escolha uma opção de moedas válida.",
    promotion_video_not_owned: "Só é possível impulsionar um vídeo seu e ativo.",
    promotion_product_required: "Este objetivo exige um produto vinculado ao vídeo.",
    promotion_already_active: "Este vídeo já tem um impulsionamento ativo.",
    promotion_insufficient_points: "Você ainda não tem moedas suficientes.",
    promotion_first_offer_unavailable: "A oferta de estreia já foi utilizada.",
  };
  return messages[code] ?? "Não foi possível concluir esta ação agora.";
}

async function ownerPayload(userId: string) {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const db = supabaseAdmin as any;
  const [campaignsResult, pointsResult, countResult] = await Promise.all([
    db
      .from("video_point_promotion_campaigns")
      .select("id,video_id,objective,duration_days,cost_points,status,starts_at,ends_at,impressions,qualified_views,profile_visits,product_clicks,created_at")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(30),
    db.from("user_points").select("balance").eq("user_id", userId).maybeSingle(),
    db
      .from("video_point_promotion_campaigns")
      .select("id", { count: "exact", head: true })
      .eq("user_id", userId),
  ]);

  if (campaignsResult.error || pointsResult.error || countResult.error) {
    throw new Error("promotion_storage_unavailable");
  }

  const now = Date.now();
  return {
    ok: true,
    pointsBalance: Number(pointsResult.data?.balance ?? 0),
    firstBoostOfferAvailable: Number(countResult.count ?? 0) === 0,
    campaigns: (campaignsResult.data ?? []).map((row: any) => ({
      campaignId: row.id,
      videoId: row.video_id,
      objective: row.objective,
      durationDays: row.duration_days,
      costPoints: row.cost_points,
      status: row.status === "active" && Date.parse(row.ends_at) <= now ? "completed" : row.status,
      startsAt: row.starts_at,
      endsAt: row.ends_at,
      impressions: Number(row.impressions ?? 0),
      qualifiedViews: Number(row.qualified_views ?? 0),
      profileVisits: Number(row.profile_visits ?? 0),
      productClicks: Number(row.product_clicks ?? 0),
      createdAt: row.created_at,
    })),
  };
}

async function feedPayload() {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const { data, error } = await (supabaseAdmin as any).rpc("native_active_point_video_promotions", {
    _limit: 8,
  });
  if (error) throw error;
  return {
    ok: true,
    items: (data ?? []).map((row: any) => ({
      campaignId: row.campaign_id,
      videoId: row.video_id,
      objective: row.objective,
      endsAt: row.ends_at,
    })),
  };
}

export const Route = createFileRoute("/api/mobile/promotions")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        try {
          const params = new URL(request.url).searchParams;
          if (params.get("feed") === "true") {
            return Response.json(await feedPayload(), { headers: noStore });
          }
          const userId = await authenticatedUserId(request);
          return Response.json(await ownerPayload(userId), { headers: noStore });
        } catch (error) {
          const code = error instanceof Error ? error.message : "promotion_storage_unavailable";
          if (code === "unauthorized") {
            return Response.json(
              { ok: false, retryable: true, message: "Entre novamente para ver seus impulsionamentos." },
              { status: 401, headers: noStore },
            );
          }
          return Response.json(
            { ok: false, retryable: true, message: messageFor(code) },
            { status: 503, headers: noStore },
          );
        }
      },

      POST: async ({ request }) => {
        let parsedBody: unknown;
        try {
          parsedBody = await request.json();
        } catch {
          return Response.json(
            { ok: false, retryable: false, message: "Pedido inválido." },
            { status: 400, headers: noStore },
          );
        }

        const parsed = postSchema.safeParse(parsedBody);
        if (!parsed.success) {
          return Response.json(
            { ok: false, retryable: false, message: "Pedido inválido." },
            { status: 400, headers: noStore },
          );
        }

        try {
          const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
          const db = supabaseAdmin as any;

          if (parsed.data.action === "event") {
            const { data, error } = await db.rpc("native_record_point_promotion_event", {
              _campaign_id: parsed.data.campaignId,
              _viewer_key: parsed.data.viewerKey,
              _event_type: parsed.data.event,
            });
            if (error) throw error;
            return Response.json({ ok: true, counted: data === true }, { headers: noStore });
          }

          const userId = await authenticatedUserId(request);

          if (parsed.data.action === "reward_view") {
            const { data, error } = await db.rpc("native_reward_video_watch", {
              _user_id: userId,
              _video_id: parsed.data.videoId,
            });
            if (error) throw error;
            return Response.json(
              {
                ok: true,
                credited: data?.credited === true,
                delta: Number(data?.delta ?? 0),
                pointsBalance: Number(data?.pointsBalance ?? 0),
                dailyRemaining: Number(data?.dailyRemaining ?? 0),
              },
              { headers: noStore },
            );
          }

          const { data, error } = await db.rpc("native_create_point_video_promotion", {
            _user_id: userId,
            _request_id: parsed.data.requestId,
            _video_id: parsed.data.videoId,
            _objective: parsed.data.objective,
            _duration_days: parsed.data.durationDays,
            _cost_points: parsed.data.costPoints,
          });
          if (error) {
            const known = [
              "promotion_invalid_request",
              "promotion_invalid_objective",
              "promotion_invalid_budget",
              "promotion_video_not_owned",
              "promotion_product_required",
              "promotion_already_active",
              "promotion_insufficient_points",
              "promotion_first_offer_unavailable",
            ].find((code) => error.message.includes(code));
            throw new Error(known ?? "promotion_storage_unavailable");
          }
          return Response.json({ ok: true, campaign: data }, { headers: noStore });
        } catch (error) {
          const code = error instanceof Error ? error.message : "promotion_storage_unavailable";
          if (code === "unauthorized") {
            return Response.json(
              { ok: false, retryable: true, message: "Entre novamente para continuar." },
              { status: 401, headers: noStore },
            );
          }
          const retryable = code === "promotion_storage_unavailable";
          return Response.json(
            { ok: false, retryable, message: messageFor(code) },
            { status: retryable ? 503 : 409, headers: noStore },
          );
        }
      },
    },
  },
});
