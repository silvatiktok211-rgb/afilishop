import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { verifyGooglePlaySubscription } from "@/lib/srv/google-play.server";

export const COMMERCIAL_PLAY_SKU =
  process.env.COMMERCIAL_PLAY_SKU || "conta_comercial_monthly";

function numericSettingValue(value: unknown, fallback: number) {
  const raw =
    typeof value === "object" && value !== null && "value" in value
      ? (value as { value?: unknown }).value
      : value;
  const parsed = Number(raw);
  return Number.isFinite(parsed) ? parsed : fallback;
}

export async function activateCommercialPlayBillingForUser(
  userId: string,
  sku: string,
  purchaseToken: string,
) {
  if (sku !== COMMERCIAL_PLAY_SKU) throw new Error("invalid_commercial_sku");
  const db = supabaseAdmin as any;

  const { data: account, error: accountError } = await db
    .from("commercial_accounts")
    .select("user_id,status,billing_status,billing_expires_at")
    .eq("user_id", userId)
    .maybeSingle();
  if (accountError) throw new Error("commercial_account_lookup_failed");
  if (!account) throw new Error("commercial_account_not_found");
  if (account.status !== "approved") throw new Error("commercial_account_not_approved");

  const findTransaction = async () => {
    const { data, error } = await db
      .from("commercial_ad_transactions")
      .select("id,user_id,status,purchase_token,period_end")
      .eq("purchase_token", purchaseToken)
      .maybeSingle();
    if (error) throw new Error("commercial_transaction_lookup_failed");
    return data;
  };

  const existing = await findTransaction();
  if (existing) {
    if (existing.user_id !== userId) throw new Error("purchase_token_already_claimed");
    const stillActive =
      existing.status === "settled" &&
      (!existing.period_end || new Date(existing.period_end).getTime() > Date.now());
    if (stillActive) {
      return {
        ok: true,
        alreadyProcessed: true,
        billingExpiresAt: existing.period_end,
      };
    }
  }

  // A compra só libera a conta depois de validada pela Android Publisher API.
  const verified = await verifyGooglePlaySubscription(purchaseToken, sku);
  const now = new Date().toISOString();

  const { data: setting } = await supabaseAdmin
    .from("site_settings")
    .select("value")
    .eq("key", "commercial_monthly_price")
    .maybeSingle();
  const amountBrl = numericSettingValue(setting?.value, 19.9);

  if (!existing) {
    const { error: insertError } = await db
      .from("commercial_ad_transactions")
      .insert({
        user_id: userId,
        kind: "commercial_subscription",
        amount_brl: amountBrl,
        provider: "google_play",
        status: "settled",
        external_id: verified.orderId ?? purchaseToken.slice(0, 64),
        purchase_token: purchaseToken,
        description: "Assinatura mensal da conta comercial",
        period_end: verified.expiresAt,
        auto_renewing: verified.autoRenewing,
        raw: { sku, verified: true },
      });

    if (insertError) {
      const winner = await findTransaction();
      if (!winner || winner.user_id !== userId) {
        throw new Error("purchase_token_already_claimed");
      }
    }
  } else {
    const { error: transactionUpdateError } = await db
      .from("commercial_ad_transactions")
      .update({
        amount_brl: amountBrl,
        status: "settled",
        external_id: verified.orderId ?? purchaseToken.slice(0, 64),
        period_end: verified.expiresAt,
        auto_renewing: verified.autoRenewing,
        raw: { sku, verified: true },
        updated_at: now,
      })
      .eq("id", existing.id)
      .eq("user_id", userId);
    if (transactionUpdateError) throw new Error("commercial_transaction_finalize_failed");
  }

  const { error: activateError } = await db
    .from("commercial_accounts")
    .update({
      billing_status: "active",
      billing_expires_at: verified.expiresAt,
      billing_provider: "google_play",
      updated_at: now,
    })
    .eq("user_id", userId)
    .eq("status", "approved");
  if (activateError) throw new Error("commercial_billing_activation_failed");

  const { error: notificationError } = await supabaseAdmin
    .from("notifications")
    .insert({
      user_id: userId,
      title: "Conta comercial ativada",
      body: "Pagamento confirmado. Seu painel comercial e os recursos de anúncios já estão liberados.",
      type: "admin",
      link: "commercial-account",
      is_system_protected: true,
    });
  if (notificationError) {
    console.warn("[commercial-billing] activation notification failed", notificationError);
  }

  return {
    ok: true,
    billingExpiresAt: verified.expiresAt,
    autoRenewing: verified.autoRenewing,
  };
}
