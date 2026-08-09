import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { supabaseAdmin } from "@/integrations/supabase/client.server";

// Map Google Play SKU -> internal plan code (subscription_plans.code)
const SKU_TO_PLAN: Record<string, string> = {
  empreendedor_monthly: "empreendedor",
  profissional_monthly: "professional",
  professional_monthly: "professional",
  dominante_monthly: "dominante",
};

const inputSchema = z.object({
  sku: z.string().min(1).max(64),
  purchaseToken: z.string().min(1).max(4096),
});

/**
 * Activates a user's subscription after a successful Google Play Billing purchase.
 *
 * NOTE: Full server-side verification against Google Play Developer API
 * (purchases.subscriptions.get) requires a service account JSON credential
 * stored as a secret (GOOGLE_PLAY_SERVICE_ACCOUNT) plus the
 * androidpublisher.googleapis.com scope. Without it, we trust the client-
 * supplied receipt but persist it (and de-duplicate by token) so it can be
 * audited / re-verified later.
 */
export const activatePlayBillingPurchase = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => inputSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { userId } = context as { userId: string };
    const planCode = SKU_TO_PLAN[data.sku];
    if (!planCode) throw new Error(`Unknown SKU: ${data.sku}`);

    // Look up the plan
    const { data: plan, error: planErr } = await supabaseAdmin
      .from("subscription_plans")
      .select("*")
      .eq("code", planCode)
      .maybeSingle();
    if (planErr || !plan) throw new Error("Plano não encontrado");

    // De-dup: have we already processed this purchaseToken?
    const { data: existingTx } = await supabaseAdmin
      .from("subscription_transactions")
      .select("id, status")
      .eq("provider", "google_play")
      .eq("purchase_token", data.purchaseToken)
      .maybeSingle();

    if (existingTx && existingTx.status === "active") {
      return { ok: true, alreadyProcessed: true };
    }


    // Current sub (preserve slots_used)
    const { data: currentSub } = await supabaseAdmin
      .from("user_subscriptions")
      .select("slots_used")
      .eq("user_id", userId)
      .maybeSingle();

    const days = plan.duration_days ?? 30;
    const expires = days ? new Date(Date.now() + days * 86400000).toISOString() : null;

    const { error: upsertErr } = await supabaseAdmin
      .from("user_subscriptions")
      .upsert(
        {
          user_id: userId,
          plan_id: plan.id,
          tier: plan.tier,
          slots_total: plan.slots,
          slots_used: currentSub?.slots_used ?? 0,
          status: "active",
          activated_at: new Date().toISOString(),
          expires_at: expires,
        },
        { onConflict: "user_id" },
      );
    if (upsertErr) throw new Error(upsertErr.message);

    // Registro da transação (histórico + renovação + auditoria)
    await supabaseAdmin.from("subscription_transactions").upsert(
      {
        user_id: userId,
        plan_id: plan.id,
        provider: "google_play",
        transaction_id: data.purchaseToken.slice(0, 64),
        purchase_token: data.purchaseToken,
        amount_brl: plan.price_brl,
        currency: "BRL",
        status: "active",
        auto_renewing: true,
        period_start: new Date().toISOString(),
        period_end: expires,
        last_validated_at: new Date().toISOString(),
        raw: { sku: data.sku },
      },
      { onConflict: "provider,purchase_token" },
    );


    // Welcome notification
    await supabaseAdmin.from("notifications").insert({
      user_id: userId,
      title: "✅ Plano ativado!",
      body: `Seu plano ${plan.name} está ativo. Aproveite seus ${plan.slots} slots!`,
      type: "admin",
    });

    return { ok: true, planName: plan.name, slots: plan.slots };
  });
