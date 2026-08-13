import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

/**
 * Retorna o tier efetivo do usuário + catálogo de recursos + uso do período.
 * Toda a decisão é feita no banco (`effective_tier` / `plan_features`).
 */
export const getMyEntitlements = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;

    const { data: tierData, error: tierErr } = await supabase.rpc("effective_tier", {
      _user_id: userId,
    });
    if (tierErr) throw new Error(tierErr.message);
    const tier = Number(tierData ?? 0);

    const { data: features } = await supabase
      .from("plan_features")
      .select("key,name,description,min_tier,limit_value,limit_period,sort_order")
      .eq("is_active", true)
      .order("sort_order");

    const { data: usage } = await supabase
      .from("feature_usage")
      .select("feature_key,period_start,used_count")
      .eq("user_id", userId);

    return {
      tier,
      features: features ?? [],
      usage: usage ?? [],
    };
  });

/** Consome um benefício com limite por período (ex.: promoção semanal). */
export const consumeFeature = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ key: z.string().min(2).max(64), refId: z.string().uuid().optional() }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { supabase } = context;
    const { data: rows, error } = await supabase.rpc("consume_feature", {
      _feature_key: data.key,
      _ref_id: data.refId,
    });
    if (error) throw new Error(error.message);
    const row = Array.isArray(rows) ? rows[0] : rows;
    return { ok: true, ...(row as Record<string, unknown>) };
  });

/** Ativação manual: o banco deriva tier, slots e validade do catálogo selecionado. */
export const activateSubscriptionPlan = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ userId: z.string().uuid(), planId: z.string().uuid() }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { data: subscription, error } = await context.supabase.rpc("activate_subscription_plan" as any, {
      _user_id: data.userId,
      _plan_id: data.planId,
    });
    if (error) throw new Error(error.message);
    return { ok: true, subscription };
  });

export const boostProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        productId: z.string().uuid(),
        kind: z.enum(["auto", "weekly_promotion"]).default("auto"),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    const { supabase } = context;
    const { data: id, error } = await supabase.rpc("boost_product", {
      _product_id: data.productId,
      _kind: data.kind,
    });
    if (error) throw new Error(error.message);
    return { ok: true, boostId: id as string };
  });
