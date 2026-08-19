import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

const POINT_RULES = {
  store_visit: 50,
  purchase: 50, // Legacy alias for older clients.
  ad_watched: 10,
} as const;

type PointReason = keyof typeof POINT_RULES;

const THROTTLE_SECONDS: Record<PointReason, number> = {
  store_visit: 60 * 60 * 24,
  purchase: 60 * 60 * 24,
  ad_watched: 60,
};

const inputSchema = z.object({
  reason: z.enum(["store_visit", "purchase", "ad_watched"]),
  refId: z.string().uuid().optional().nullable(),
});

export const awardPoints = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => inputSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const reason = data.reason as PointReason;
    const delta = POINT_RULES[reason];

    // O banco serializa solicitações concorrentes para o mesmo usuário/ação.
    // O cliente nunca escolhe o delta e nunca insere point_transactions direto.
    const { data: rpcData, error } = await (supabaseAdmin as any).rpc("award_points_guarded", {
      _user_id: context.userId,
      _reason: reason,
      _ref_id: data.refId ?? null,
      _delta: delta,
      _throttle_seconds: THROTTLE_SECONDS[reason],
    });

    if (error) return { ok: false as const, error: "Não foi possível creditar os pontos." };
    const row = Array.isArray(rpcData) ? rpcData[0] : rpcData;
    if (!row?.allowed) return { ok: false as const, error: "throttled" };

    return { ok: true as const, delta: Number(row.delta ?? delta) };
  });
