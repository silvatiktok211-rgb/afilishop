import { createHash } from "node:crypto";
import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { supabaseAdmin as typedSupabaseAdmin } from "@/integrations/supabase/client.server";
import {
  consumeGooglePlayOneTimeProduct,
  refundGooglePlayOrder,
  verifyGooglePlayOneTimeProduct,
} from "@/lib/srv/google-play.server";

const noStoreHeaders = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

// As tabelas entram pelo migration deste mesmo commit. O tipo gerado do banco
// só passa a conhecê-las depois do próximo `supabase gen types`.
const supabaseAdmin: any = typedSupabaseAdmin;

const postSchema = z.object({
  action: z.enum(["create_checkout", "activate_purchase", "event", "admin"]),
  productSource: z.enum(["products", "ml_products"]).optional(),
  productId: z.string().min(1).max(160).optional(),
  planCode: z.string().min(1).max(32).optional(),
  scheduledAt: z.string().datetime().optional(),
  idempotencyKey: z.string().uuid().optional(),
  campaignId: z.string().uuid().optional(),
  purchaseToken: z.string().min(10).max(4096).optional(),
  purchaseProductId: z.string().min(1).max(128).optional(),
  eventType: z.enum(["impression", "click"]).optional(),
  sessionKey: z.string().min(8).max(160).optional(),
  adminAction: z.enum([
    "update_settings", "update_plan", "approve", "pause", "cancel",
    "reject", "extend", "refund", "block_product",
  ]).optional(),
  maxActive: z.number().int().min(1).max(5).optional(),
  rotationSeconds: z.number().int().min(3).max(60).optional(),
  priceBrl: z.number().min(0).max(100000).optional(),
  durationMinutes: z.number().int().min(60).max(525600).optional(),
  extendMinutes: z.number().int().min(1).max(525600).optional(),
  reason: z.string().max(500).optional(),
});

type AuthenticatedUser = { id: string };

async function authenticatedUser(request: Request): Promise<AuthenticatedUser | null> {
  const header = request.headers.get("authorization") || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token) return null;
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
  if (!url || !key) return null;
  const supabase = createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data, error } = await supabase.auth.getUser(token);
  return error || !data.user ? null : { id: data.user.id };
}

async function isAdmin(userId: string) {
  const { data } = await supabaseAdmin
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  return data?.role === "admin";
}

async function effectiveTier(userId: string) {
  const { data, error } = await supabaseAdmin.rpc("effective_tier", { _user_id: userId });
  if (error) throw error;
  return Number(data || 0);
}

const mapPlan = (plan: any) => ({
  id: plan.id,
  code: plan.code,
  name: plan.name,
  durationMinutes: Number(plan.duration_minutes),
  priceBrl: Number(plan.price_brl),
  googlePlaySku: plan.google_play_sku,
  badge: plan.badge,
  isActive: Boolean(plan.is_active),
  sortOrder: Number(plan.sort_order || 0),
});

async function loadPlans() {
  const { data, error } = await supabaseAdmin
    .from("sponsored_ad_plans")
    .select("id,code,name,duration_minutes,price_brl,google_play_sku,badge,is_active,sort_order")
    .order("sort_order", { ascending: true });
  if (error) throw error;
  return (data || []).map(mapPlan);
}

async function loadSettings() {
  const { data, error } = await supabaseAdmin
    .from("sponsored_ad_settings")
    .select("max_active,rotation_seconds")
    .eq("singleton", true)
    .maybeSingle();
  if (error) throw error;
  return { maxActive: Number(data?.max_active || 5), rotationSeconds: Number(data?.rotation_seconds || 8) };
}

const campaignColumns = [
  "id", "advertiser_id", "product_source", "product_id", "plan_code",
  "duration_minutes", "amount_brl", "status", "scheduled_at", "starts_at",
  "ends_at", "payment_status", "payment_provider", "payment_reference",
  "impressions", "clicks", "created_at", "updated_at",
].join(",");

async function hydrateCampaigns(rows: any[], plans: any[]) {
  if (!rows.length) return [];
  const catalogIds = rows.filter((row) => row.product_source === "products").map((row) => row.product_id);
  const premiumIds = rows.filter((row) => row.product_source === "ml_products").map((row) => row.product_id);
  const advertiserIds = [...new Set(rows.map((row) => row.advertiser_id))];
  const [catalog, premium, profiles] = await Promise.all([
    catalogIds.length
      ? supabaseAdmin.from("products").select("id,title,price,image_url,affiliate_url,original_affiliate_url,discount_percentage").in("id", catalogIds)
      : Promise.resolve({ data: [], error: null }),
    premiumIds.length
      ? supabaseAdmin.from("ml_products").select("id,title,current_price,thumbnail,images,affiliate_link,original_affiliate_url,discount_percentage").in("id", premiumIds)
      : Promise.resolve({ data: [], error: null }),
    advertiserIds.length
      ? supabaseAdmin.from("profiles").select("id,display_name,avatar_url").in("id", advertiserIds)
      : Promise.resolve({ data: [], error: null }),
  ]);
  const profileById = new Map((profiles.data || []).map((profile: any) => [profile.id, profile]));
  const productByKey = new Map<string, any>();
  (catalog.data || []).forEach((product: any) => productByKey.set(`products:${product.id}`, {
    id: String(product.id),
    source: "products",
    title: product.title,
    price: product.price == null ? null : Number(product.price),
    imageUrl: product.image_url,
    affiliateUrl: product.affiliate_url,
    originalAffiliateUrl: product.original_affiliate_url,
    discountPercentage: product.discount_percentage == null ? null : Number(product.discount_percentage),
  }));
  (premium.data || []).forEach((product: any) => productByKey.set(`ml_products:${product.id}`, {
    id: String(product.id),
    source: "ml_products",
    title: product.title,
    price: product.current_price == null ? null : Number(product.current_price),
    imageUrl: product.thumbnail || product.images?.[0] || null,
    affiliateUrl: product.affiliate_link,
    originalAffiliateUrl: product.original_affiliate_url,
    discountPercentage: product.discount_percentage == null ? null : Number(product.discount_percentage),
  }));
  const planByCode = new Map(plans.map((plan: any) => [plan.code, plan]));
  return rows.map((row) => {
    const profile: any = profileById.get(row.advertiser_id);
    const product = productByKey.get(`${row.product_source}:${row.product_id}`);
    return {
      id: row.id,
      advertiserId: row.advertiser_id,
      productSource: row.product_source,
      productId: row.product_id,
      planCode: row.plan_code,
      planName: planByCode.get(row.plan_code)?.name || row.plan_code,
      durationMinutes: Number(row.duration_minutes),
      amountBrl: Number(row.amount_brl),
      status: row.status,
      scheduledAt: row.scheduled_at,
      startsAt: row.starts_at,
      endsAt: row.ends_at,
      paymentStatus: row.payment_status,
      paymentProvider: row.payment_provider,
      paymentReference: row.payment_reference,
      impressions: Number(row.impressions || 0),
      clicks: Number(row.clicks || 0),
      createdAt: row.created_at,
      updatedAt: row.updated_at,
      product: product ? {
        ...product,
        sellerName: profile?.display_name || "Afiliado VIP",
        sellerAvatarUrl: profile?.avatar_url || null,
      } : null,
    };
  });
}

async function ownProducts(userId: string) {
  const [{ data: catalog }, { data: premium }, { data: profile }, { data: blocked }] = await Promise.all([
    supabaseAdmin.from("products")
      .select("id,title,price,image_url,affiliate_url,original_affiliate_url,discount_percentage,created_by")
      .eq("created_by", userId).order("created_at", { ascending: false }).limit(100),
    supabaseAdmin.from("ml_products")
      .select("id,title,current_price,thumbnail,images,affiliate_link,original_affiliate_url,discount_percentage,user_id,availability")
      .eq("user_id", userId).eq("availability", true).order("created_at", { ascending: false }).limit(100),
    supabaseAdmin.from("profiles").select("display_name,avatar_url").eq("id", userId).maybeSingle(),
    supabaseAdmin.from("sponsored_blocked_products").select("product_source,product_id"),
  ]);
  const blockedKeys = new Set((blocked || []).map((item: any) => `${item.product_source}:${item.product_id}`));
  const seller = profile || {};
  const products = [
    ...(premium || []).map((product: any) => ({
      id: String(product.id), source: "ml_products", title: product.title,
      price: product.current_price == null ? null : Number(product.current_price),
      imageUrl: product.thumbnail || product.images?.[0] || null,
      affiliateUrl: product.affiliate_link,
      originalAffiliateUrl: product.original_affiliate_url,
      discountPercentage: product.discount_percentage == null ? null : Number(product.discount_percentage),
      sellerName: seller.display_name || "Afiliado VIP", sellerAvatarUrl: seller.avatar_url || null,
    })),
    ...(catalog || []).map((product: any) => ({
      id: String(product.id), source: "products", title: product.title,
      price: product.price == null ? null : Number(product.price), imageUrl: product.image_url,
      affiliateUrl: product.affiliate_url, originalAffiliateUrl: product.original_affiliate_url,
      discountPercentage: product.discount_percentage == null ? null : Number(product.discount_percentage),
      sellerName: seller.display_name || "Afiliado VIP", sellerAvatarUrl: seller.avatar_url || null,
    })),
  ];
  return products.filter((product: any) =>
    !blockedKeys.has(`${product.source}:${product.id}`) &&
    Boolean(product.affiliateUrl || product.originalAffiliateUrl),
  );
}

async function refreshCampaigns() {
  const { error } = await supabaseAdmin.rpc("sponsored_refresh_campaigns");
  if (error) throw error;
}

async function readCampaign(campaignId: string, plans: any[]) {
  const { data, error } = await supabaseAdmin
    .from("sponsored_campaigns")
    .select(campaignColumns)
    .eq("id", campaignId)
    .maybeSingle();
  if (error || !data) throw error || new Error("campaign_not_found");
  return (await hydrateCampaigns([data], plans))[0];
}

function databaseError(error: any) {
  const message = String(error?.message || error || "sponsored_ads_failed");
  if (message.includes("slots_full:")) {
    const next = message.split("slots_full:")[1]?.split(/[\s,]/)[0];
    return { status: 409, error: "slots_full", message: `Os cinco espaços estão ocupados. Próxima disponibilidade: ${next || "consulte novamente"}.` };
  }
  const known: Record<string, string> = {
    vip_required: "Somente afiliados VIP podem contratar o destaque.",
    invalid_plan: "O plano selecionado não está disponível.",
    invalid_or_foreign_product: "Selecione um produto ativo pertencente à sua conta.",
    product_blocked: "Este produto foi bloqueado para anúncios.",
    campaign_not_found: "Campanha não encontrada.",
    purchase_token_reused: "Esta compra já foi usada em outra campanha.",
  };
  const key = Object.keys(known).find((item) => message.includes(item));
  return { status: key === "vip_required" ? 403 : 400, error: key || "sponsored_ads_failed", message: key ? known[key] : message };
}

async function handleGet(request: Request) {
  try {
    await refreshCampaigns();
    const url = new URL(request.url);
    const scope = url.searchParams.get("scope") || "rotation";
    const [plans, settings] = await Promise.all([loadPlans(), loadSettings()]);
    if (scope === "rotation") {
      const now = new Date().toISOString();
      const { data, error } = await supabaseAdmin.from("sponsored_campaigns")
        .select(campaignColumns)
        .eq("status", "active").eq("payment_status", "paid")
        .lte("starts_at", now).gt("ends_at", now)
        .order("starts_at", { ascending: true }).order("id", { ascending: true })
        .limit(settings.maxActive);
      if (error) throw error;
      const hydrated = await hydrateCampaigns(data || [], plans);
      const offset = hydrated.length
        ? Math.floor(Date.now() / (settings.rotationSeconds * 1000)) % hydrated.length
        : 0;
      const campaigns = [...hydrated.slice(offset), ...hydrated.slice(0, offset)];
      return Response.json({ ok: true, plans: plans.filter((plan: any) => plan.isActive), settings, campaigns }, { headers: noStoreHeaders });
    }

    const user = await authenticatedUser(request);
    if (!user) return Response.json({ ok: false, error: "unauthorized", message: "Entre para continuar." }, { status: 401, headers: noStoreHeaders });
    if (scope === "admin") {
      if (!await isAdmin(user.id)) return Response.json({ ok: false, error: "forbidden" }, { status: 403, headers: noStoreHeaders });
      const { data, error } = await supabaseAdmin.from("sponsored_campaigns")
        .select(campaignColumns).order("created_at", { ascending: false }).limit(500);
      if (error) throw error;
      return Response.json({ ok: true, plans, settings, campaigns: await hydrateCampaigns(data || [], plans) }, { headers: noStoreHeaders });
    }

    const { data, error } = await supabaseAdmin.from("sponsored_campaigns")
      .select(campaignColumns).eq("advertiser_id", user.id)
      .order("created_at", { ascending: false }).limit(100);
    if (error) throw error;
    const products = await ownProducts(user.id);
    return Response.json({ ok: true, plans: plans.filter((plan: any) => plan.isActive), settings, products, campaigns: await hydrateCampaigns(data || [], plans) }, { headers: noStoreHeaders });
  } catch (error) {
    const detail = databaseError(error);
    const notConfigured = String((error as any)?.message || "").includes("sponsored_") && String((error as any)?.code || "") === "PGRST202";
    return Response.json({ ok: false, error: notConfigured ? "database_not_migrated" : detail.error, message: notConfigured ? "A migração dos anúncios ainda não foi aplicada no Supabase." : detail.message }, { status: notConfigured ? 503 : detail.status, headers: noStoreHeaders });
  }
}

async function handlePost(request: Request) {
  let raw: unknown;
  try { raw = await request.json(); } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400, headers: noStoreHeaders }); }
  const parsed = postSchema.safeParse(raw);
  if (!parsed.success) return Response.json({ ok: false, error: "invalid_payload", message: "Dados da campanha inválidos." }, { status: 400, headers: noStoreHeaders });
  const payload = parsed.data;
  try {
    if (payload.action === "event") {
      if (!payload.campaignId || !payload.eventType || !payload.sessionKey) throw new Error("invalid_event");
      const userAgent = request.headers.get("user-agent") || "unknown";
      if (/bot|crawler|spider|headless/i.test(userAgent)) return Response.json({ ok: true, ignored: true }, { headers: noStoreHeaders });
      const ip = request.headers.get("cf-connecting-ip") || request.headers.get("x-forwarded-for")?.split(",")[0] || "unknown";
      const secret = process.env.SPONSORED_METRICS_SALT || process.env.SUPABASE_SERVICE_ROLE_KEY;
      if (!secret) throw new Error("metrics_salt_not_configured");
      const bucketSeconds = payload.eventType === "impression" ? 30 : 5;
      const bucket = Math.floor(Date.now() / (bucketSeconds * 1000));
      const dedupeKey = createHash("sha256").update(`${secret}|${ip}|${userAgent}|${payload.sessionKey}|${bucket}`).digest("hex");
      const now = new Date().toISOString();
      const { data: campaign } = await supabaseAdmin.from("sponsored_campaigns")
        .select("id").eq("id", payload.campaignId).eq("status", "active")
        .eq("payment_status", "paid").lte("starts_at", now).gt("ends_at", now).maybeSingle();
      if (!campaign) return Response.json({ ok: true, ignored: true }, { headers: noStoreHeaders });
      const actor = await authenticatedUser(request);
      const { error } = await supabaseAdmin.from("sponsored_ad_events").upsert({
        campaign_id: payload.campaignId,
        event_type: payload.eventType,
        actor_id: actor?.id || null,
        dedupe_key: dedupeKey,
      }, { onConflict: "campaign_id,event_type,dedupe_key", ignoreDuplicates: true });
      if (error) throw error;
      return Response.json({ ok: true }, { headers: noStoreHeaders });
    }

    const user = await authenticatedUser(request);
    if (!user) return Response.json({ ok: false, error: "unauthorized", message: "Entre para continuar." }, { status: 401, headers: noStoreHeaders });
    await refreshCampaigns();
    const plans = await loadPlans();

    if (payload.action === "create_checkout") {
      if (!payload.productSource || !payload.productId || !payload.planCode || !payload.scheduledAt || !payload.idempotencyKey) throw new Error("invalid_checkout");
      const { data: campaignId, error } = await supabaseAdmin.rpc("sponsored_create_checkout", {
        p_user_id: user.id,
        p_product_source: payload.productSource,
        p_product_id: payload.productId,
        p_plan_code: payload.planCode,
        p_scheduled_at: payload.scheduledAt,
        p_idempotency_key: payload.idempotencyKey,
      });
      if (error) throw error;
      const campaign = await readCampaign(String(campaignId), plans);
      const plan = plans.find((item: any) => item.code === campaign.planCode);
      return Response.json({
        ok: true,
        message: "Espaço reservado. Conclua o pagamento no Google Play.",
        checkoutCampaign: campaign,
        paymentRequired: true,
        paymentProvider: "google_play",
        paymentProductId: plan?.googlePlaySku,
      }, { headers: noStoreHeaders });
    }

    if (payload.action === "activate_purchase") {
      if (!payload.campaignId || !payload.purchaseToken || !payload.purchaseProductId) throw new Error("invalid_purchase");
      const tokenHash = createHash("sha256").update(payload.purchaseToken).digest("hex");
      const { data: campaignRow } = await supabaseAdmin.from("sponsored_campaigns")
        .select(`${campaignColumns},payment_order_id`).eq("id", payload.campaignId).eq("advertiser_id", user.id).maybeSingle();
      if (!campaignRow) throw new Error("campaign_not_found");
      const plan = plans.find((item: any) => item.code === campaignRow.plan_code);
      if (!plan || plan.googlePlaySku !== payload.purchaseProductId) throw new Error("purchase_product_mismatch");
      const { data: processed } = await supabaseAdmin.from("sponsored_payment_events")
        .select("campaign_id,raw").eq("provider", "google_play").eq("purchase_token_hash", tokenHash).maybeSingle();
      if (processed && processed.campaign_id !== payload.campaignId) throw new Error("purchase_token_reused");
      const verified = await verifyGooglePlayOneTimeProduct(payload.purchaseToken, plan.googlePlaySku, user.id, payload.campaignId);
      if (!processed) {
        const reference = verified.orderId || `GP-${tokenHash.slice(0, 16)}`;
        const { error } = await supabaseAdmin.rpc("sponsored_activate_campaign", {
          p_campaign_id: payload.campaignId,
          p_user_id: user.id,
          p_provider: "google_play",
          p_reference: reference,
          p_token_hash: tokenHash,
          p_order_id: verified.orderId,
          p_raw: { ...verified.raw, serverVerified: true, consumed: verified.alreadyConsumed },
        });
        if (error) throw error;
      }
      if (!verified.alreadyConsumed) await consumeGooglePlayOneTimeProduct(payload.purchaseToken, plan.googlePlaySku);
      await supabaseAdmin.from("sponsored_payment_events").update({
        raw: { ...verified.raw, serverVerified: true, consumed: true },
      }).eq("provider", "google_play").eq("purchase_token_hash", tokenHash);
      return Response.json({ ok: true, message: "Pagamento confirmado pelo Google Play. Campanha ativada.", checkoutCampaign: await readCampaign(payload.campaignId, plans) }, { headers: noStoreHeaders });
    }

    if (!await isAdmin(user.id)) return Response.json({ ok: false, error: "forbidden" }, { status: 403, headers: noStoreHeaders });
    if (!payload.adminAction) throw new Error("invalid_admin_action");
    if (payload.adminAction === "update_settings") {
      if (payload.maxActive == null || payload.rotationSeconds == null) throw new Error("invalid_settings");
      const { error } = await supabaseAdmin.from("sponsored_ad_settings").update({
        max_active: payload.maxActive, rotation_seconds: payload.rotationSeconds,
        updated_at: new Date().toISOString(), updated_by: user.id,
      }).eq("singleton", true);
      if (error) throw error;
      return Response.json({ ok: true, message: "Configuração da rotação atualizada." }, { headers: noStoreHeaders });
    }
    if (payload.adminAction === "update_plan") {
      if (!payload.planCode || payload.priceBrl == null) throw new Error("invalid_plan_update");
      const update: any = { price_brl: payload.priceBrl };
      if (payload.durationMinutes != null) update.duration_minutes = payload.durationMinutes;
      const { error } = await supabaseAdmin.from("sponsored_ad_plans").update(update).eq("code", payload.planCode);
      if (error) throw error;
      return Response.json({ ok: true, message: "Preço salvo. Mantenha o mesmo valor no Google Play Console." }, { headers: noStoreHeaders });
    }
    if (!payload.campaignId) throw new Error("campaign_required");
    const { data: campaign } = await supabaseAdmin.from("sponsored_campaigns").select("*").eq("id", payload.campaignId).maybeSingle();
    if (!campaign) throw new Error("campaign_not_found");
    if (payload.adminAction === "block_product") {
      await supabaseAdmin.from("sponsored_blocked_products").upsert({
        product_source: campaign.product_source, product_id: campaign.product_id,
        reason: payload.reason || "Produto inadequado", blocked_by: user.id,
      }, { onConflict: "product_source,product_id" });
      await supabaseAdmin.from("sponsored_campaigns").update({ status: "rejected", moderation_reason: payload.reason || "Produto bloqueado" })
        .eq("product_source", campaign.product_source).eq("product_id", campaign.product_id)
        .in("status", ["active", "scheduled", "paused", "pending_payment"]);
      return Response.json({ ok: true, message: "Produto bloqueado da vitrine patrocinada." }, { headers: noStoreHeaders });
    }
    if (payload.adminAction === "refund") {
      if (campaign.payment_status !== "paid" || !campaign.payment_order_id) throw new Error("payment_not_refundable");
      await refundGooglePlayOrder(campaign.payment_order_id);
      await supabaseAdmin.from("sponsored_campaigns").update({ status: "cancelled", payment_status: "refunded", moderation_reason: payload.reason || "Reembolsado pela administração" }).eq("id", campaign.id);
      await supabaseAdmin.from("sponsored_payment_events").update({ status: "refunded" }).eq("campaign_id", campaign.id);
      return Response.json({ ok: true, message: "Reembolso confirmado pelo Google Play e campanha cancelada." }, { headers: noStoreHeaders });
    }
    const update: any = { approved_by: user.id };
    if (payload.adminAction === "pause") update.status = "paused";
    if (payload.adminAction === "cancel") update.status = "cancelled";
    if (payload.adminAction === "reject") { update.status = "rejected"; update.moderation_reason = payload.reason || "Rejeitado pela administração"; }
    if (payload.adminAction === "approve") {
      if (campaign.payment_status !== "paid") throw new Error("payment_not_confirmed");
      if (await effectiveTier(campaign.advertiser_id) < 1) throw new Error("vip_required");
      update.status = new Date(campaign.starts_at || campaign.scheduled_at).getTime() <= Date.now() ? "active" : "scheduled";
      update.approved_at = new Date().toISOString();
      update.moderation_reason = null;
    }
    if (payload.adminAction === "extend") {
      if (!payload.extendMinutes || !campaign.ends_at) throw new Error("invalid_extension");
      update.ends_at = new Date(new Date(campaign.ends_at).getTime() + payload.extendMinutes * 60_000).toISOString();
      if (campaign.status === "completed") update.status = "active";
    }
    const { error } = await supabaseAdmin.from("sponsored_campaigns").update(update).eq("id", campaign.id);
    if (error) throw error;
    return Response.json({ ok: true, message: "Campanha atualizada." }, { headers: noStoreHeaders });
  } catch (error) {
    const detail = databaseError(error);
    return Response.json({ ok: false, error: detail.error, message: detail.message }, { status: detail.status, headers: noStoreHeaders });
  }
}

// The Vite route generator adds this literal to routeTree.gen.ts during build.
// @ts-expect-error Generated route types are one build behind this new file.
export const Route = createFileRoute("/api/mobile/sponsored-ads")({
  server: { handlers: { GET: ({ request }) => handleGet(request), POST: ({ request }) => handlePost(request) } },
});
