import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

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
  refId: z.string().max(128).optional().nullable(),
});

function getAdmin() {
  return createClient<Database>(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export const awardPoints = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => inputSchema.parse(input))
  .handler(async ({ data, context }) => {
    const admin = getAdmin();
    const reason = data.reason as PointReason;
    const delta = POINT_RULES[reason];
    const refId = data.refId ?? null;
    const sinceIso = new Date(Date.now() - THROTTLE_SECONDS[reason] * 1000).toISOString();

    let query = admin
      .from("point_transactions")
      .select("id", { count: "exact", head: true })
      .eq("user_id", context.userId)
      .eq("reason", reason)
      .gte("created_at", sinceIso);

    if (refId) query = query.eq("ref_id", refId);

    const { count, error: countError } = await query;
    if (countError) return { ok: false as const, error: "Erro ao validar." };
    if ((count ?? 0) > 0) return { ok: false as const, error: "throttled" };

    const { error } = await admin.from("point_transactions").insert({
      user_id: context.userId,
      delta,
      reason,
      ref_id: refId,
    });

    if (error) return { ok: false as const, error: error.message };
    return { ok: true as const, delta };
  });