import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { verifyGooglePlaySubscription } from "@/lib/srv/google-play.server";

const SKU_TO_PLAN: Record<string, string> = {
  empreendedor_monthly: "empreendedor",
  profissional_monthly: "professional",
  professional_monthly: "professional",
  dominante_monthly: "dominante",
};

export async function activatePlayBillingForUser(userId: string, sku: string, purchaseToken: string) {
  const planCode = SKU_TO_PLAN[sku];
  if (!planCode) throw new Error("invalid_sku");

  const { data: plan, error: planErr } = await supabaseAdmin
    .from("subscription_plans")
    .select("*")
    .eq("code", planCode)
    .maybeSingle();
  if (planErr || !plan) throw new Error("plan_not_found");

  const findTransaction = async () => {
    const { data, error } = await supabaseAdmin
      .from("subscription_transactions")
      .select("id,user_id,status")
      .eq("provider", "google_play")
      .eq("purchase_token", purchaseToken)
      .maybeSingle();
    if (error) throw new Error("billing_transaction_lookup_failed");
    return data;
  };

  const existingTx = await findTransaction();
  if (existingTx) {
    if (existingTx.user_id !== userId) throw new Error("purchase_token_already_claimed");
    if (existingTx.status === "active") {
      return { ok: true, alreadyProcessed: true, planName: plan.name, slots: plan.slots };
    }
  }

  // Google verification happens before claiming a previously unseen token, so
  // arbitrary unverified strings cannot reserve purchase tokens in our DB.
  const verifiedPurchase = await verifyGooglePlaySubscription(purchaseToken, sku);
  const now = new Date().toISOString();
  const expires = verifiedPurchase.expiresAt;

  if (!existingTx) {
    const { error: claimError } = await supabaseAdmin
      .from("subscription_transactions")
      .insert({
        user_id: userId,
        plan_id: plan.id,
        provider: "google_play",
        transaction_id: verifiedPurchase.orderId ?? purchaseToken.slice(0, 64),
        purchase_token: purchaseToken,
        amount_brl: plan.price_brl,
        currency: "BRL",
        status: "pending",
        auto_renewing: verifiedPurchase.autoRenewing,
        period_start: now,
        period_end: expires,
        last_validated_at: now,
        raw: { sku, verified: true },
      });

    if (claimError) {
      // A concurrent activation may have won the unique (provider,purchase_token)
      // race. Re-read the owner instead of upserting over another account.
      const winner = await findTransaction();
      if (!winner || winner.user_id !== userId) {
        throw new Error("purchase_token_already_claimed");
      }
      if (winner.status === "active") {
        return { ok: true, alreadyProcessed: true, planName: plan.name, slots: plan.slots };
      }
    }
  }

  const { data: currentSub, error: currentSubError } = await supabaseAdmin
    .from("user_subscriptions")
    .select("slots_used")
    .eq("user_id", userId)
    .maybeSingle();
  if (currentSubError) throw new Error("subscription_lookup_failed");

  const { error: subscriptionError } = await supabaseAdmin
    .from("user_subscriptions")
    .upsert(
      {
        user_id: userId,
        plan_id: plan.id,
        tier: plan.tier,
        slots_total: plan.slots,
        slots_used: currentSub?.slots_used ?? 0,
        status: "active",
        activated_at: now,
        expires_at: expires,
      },
      { onConflict: "user_id" },
    );
  if (subscriptionError) throw new Error("subscription_activation_failed");

  const { error: transactionError } = await supabaseAdmin
    .from("subscription_transactions")
    .update({
      plan_id: plan.id,
      transaction_id: verifiedPurchase.orderId ?? purchaseToken.slice(0, 64),
      amount_brl: plan.price_brl,
      currency: "BRL",
      status: "active",
      auto_renewing: verifiedPurchase.autoRenewing,
      period_start: now,
      period_end: expires,
      last_validated_at: now,
      raw: { sku, verified: true },
    })
    .eq("provider", "google_play")
    .eq("purchase_token", purchaseToken)
    .eq("user_id", userId);
  if (transactionError) throw new Error("billing_transaction_finalize_failed");

  const { error: notificationError } = await supabaseAdmin.from("notifications").insert({
    user_id: userId,
    title: "Plano ativado!",
    body: `Seu plano ${plan.name} está ativo. Aproveite seus ${plan.slots} slots!`,
    type: "admin",
  });
  if (notificationError) {
    console.warn("[billing] activation succeeded but notification insert failed");
  }

  return { ok: true, planName: plan.name, slots: plan.slots };
}
