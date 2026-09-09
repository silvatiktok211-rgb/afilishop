import { createHash } from "node:crypto";
import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { verifyGooglePlayProduct } from "@/lib/srv/google-play.server";

export async function activateVideoBoostPurchase(
  userId: string,
  campaignId: string,
  sku: string,
  purchaseToken: string,
) {
  const db = supabaseAdmin as any;

  const { data: campaign, error: campaignError } = await db
    .from("video_boost_campaigns")
    .select("id,advertiser_id,plan_id,status,payment_status")
    .eq("id", campaignId)
    .maybeSingle();

  if (campaignError || !campaign || campaign.advertiser_id !== userId) {
    throw new Error("Campanha não encontrada.");
  }

  if (campaign.status === "active" && campaign.payment_status === "paid") {
    return { ok: true, campaignId: campaign.id, alreadyProcessed: true };
  }

  if (campaign.status !== "pending_payment" || campaign.payment_status !== "pending") {
    throw new Error("Campanha não está aguardando pagamento.");
  }

  const { data: plan, error: planError } = await db
    .from("video_boost_plans")
    .select("google_play_sku")
    .eq("id", campaign.plan_id)
    .maybeSingle();

  if (planError || !plan || plan.google_play_sku !== sku) {
    throw new Error("Produto de pagamento não corresponde ao pacote selecionado.");
  }

  const verified = await verifyGooglePlayProduct(purchaseToken, sku);
  const tokenHash = createHash("sha256").update(purchaseToken).digest("hex");

  const { data: activatedCampaignId, error: activationError } = await db.rpc(
    "video_boost_activate_campaign",
    {
      _campaign_id: campaign.id,
      _advertiser_id: userId,
      _provider: "google_play",
      _purchase_token_hash: tokenHash,
      _order_id: verified.orderId,
    },
  );

  if (activationError || !activatedCampaignId) {
    throw new Error(activationError?.message || "Não foi possível ativar o impulsionamento.");
  }

  return {
    ok: true,
    campaignId: String(activatedCampaignId),
    orderId: verified.orderId,
    alreadyProcessed: false,
  };
}
