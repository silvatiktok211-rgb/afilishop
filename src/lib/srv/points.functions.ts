import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { supabaseAdmin } from "@/integrations/supabase/client.server";

// Server-authoritative point rules. Frontend cannot influence the delta.
const POINT_RULES = {
  purchase: 50,
  ad_watched: 10,
} as const;

type PointReason = keyof typeof POINT_RULES;

const inputSchema = z.object({
  reason: z.enum(["purchase", "ad_watched"]),
  refId: z.string().max(128).optional().nullable(),
});

// Throttle window per (user, reason, refId)
const THROTTLE_SECONDS: Record<PointReason, number> = {
  purchase: 60 * 60 * 24, // once per day per refId
  ad_watched: 60, // 1 minute between ad rewards
};

export const awardPoints = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => inputSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { userId } = context;
    const reason = data.reason as PointReason;
    const delta = POINT_RULES[reason];
    const refId = data.refId ?? null;
    const windowSec = THROTTLE_SECONDS[reason];

    // Check recent transactions to enforce server-side throttle.
    const sinceIso = new Date(Date.now() - windowSec * 1000).toISOString();
    let q = supabaseAdmin
      .from("point_transactions")
      .select("id", { count: "exact", head: true })
      .eq("user_id", userId)
      .eq("reason", reason)
      .gte("created_at", sinceIso);
    if (refId) q = q.eq("ref_id", refId);

    const { count, error: cErr } = await q;
    if (cErr) return { ok: false as const, error: "Erro ao validar." };
    if ((count ?? 0) > 0) return { ok: false as const, error: "throttled" };

    const { error } = await supabaseAdmin
      .from("point_transactions")
      .insert({ user_id: userId, delta, reason, ref_id: refId });
    if (error) return { ok: false as const, error: error.message };

    return { ok: true as const, delta };
  });
