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
  if (!planCode) throw new Error(`Unknown SKU: ${sku}`);

  const { data: plan, error: planErr } = await supabaseAdmin.from("subscription_plans").select("*").eq("code", planCode).maybeSingle();
  if (planErr || !plan) throw new Error("Plano não encontrado");

  const { data: existingTx } = await supabaseAdmin
    .from("subscription_transactions")
    .select("id, status")
    .eq("provider", "google_play")
    .eq("purchase_token", purchaseToken)
    .maybeSingle();
  if (existingTx?.status === "active") return { ok: true, alreadyProcessed: true };

  const verifiedPurchase = await verifyGooglePlaySubscription(purchaseToken, sku);
  const { data: currentSub } = await supabaseAdmin.from("user_subscriptions").select("slots_used").eq("user_id", userId).maybeSingle();
  const expires = verifiedPurchase.expiresAt;
  const { error: upsertErr } = await supabaseAdmin.from("user_subscriptions").upsert(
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

  await supabaseAdmin.from("subscription_transactions").upsert(
    {
      user_id: userId,
      plan_id: plan.id,
      provider: "google_play",
      transaction_id: verifiedPurchase.orderId ?? purchaseToken.slice(0, 64),
      purchase_token: purchaseToken,
      amount_brl: plan.price_brl,
      currency: "BRL",
      status: "active",
      auto_renewing: verifiedPurchase.autoRenewing,
      period_start: new Date().toISOString(),
      period_end: expires,
      last_validated_at: new Date().toISOString(),
      raw: { sku, verified: true },
    },
    { onConflict: "provider,purchase_token" },
  );
  await supabaseAdmin.from("notifications").insert({ user_id: userId, title: "Plano ativado!", body: `Seu plano ${plan.name} está ativo. Aproveite seus ${plan.slots} slots!`, type: "admin" });
  return { ok: true, planName: plan.name, slots: plan.slots };
}
