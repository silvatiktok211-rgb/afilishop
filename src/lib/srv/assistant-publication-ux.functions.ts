import { createServerFn } from "@tanstack/react-start";
import { createClient } from "@supabase/supabase-js";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import {
  assistantPublish as baseAssistantPublish,
  assistantValidateAffiliate as baseAssistantValidateAffiliate,
} from "@/lib/srv/assistant.functions";
import { callML, deleteMLProduct as baseDeleteMLProduct } from "@/lib/srv/ml.functions";
import { mapMLCategoryToLocal } from "@/lib/srv/ml-category";

const affiliateSchema = z.object({
  pendingId: z.string().uuid(),
  affiliateUrl: z.string().trim().min(5).max(2048),
});

const ML_HOST_RE = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i;

function getAdmin() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) throw new Error("Servidor sem configuração para publicação VIP.");
  return createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });
}

function normalizeMlb(value: unknown): string {
  const match = String(value || "").toUpperCase().match(/MLB-?(\d{6,15})/);
  return match ? `MLB${match[1]}` : "";
}

function isSafeMlUrl(value: string) {
  try {
    const url = new URL(value);
    return (url.protocol === "https:" || url.protocol === "http:") && ML_HOST_RE.test(url.hostname);
  } catch {
    return false;
  }
}

async function resolveAffiliateUrlSafely(input: string) {
  let current = input.trim();
  if (!isSafeMlUrl(current)) return { finalUrl: "", ids: [] as string[] };

  for (let i = 0; i < 5; i++) {
    const ids = extractMlbIds(current);
    try {
      const response = await fetch(current, {
        method: "GET",
        redirect: "manual",
        headers: { "user-agent": "Mozilla/5.0 AfiliShop/1.0" },
        signal: AbortSignal.timeout(8000),
      });
      if (response.status < 300 || response.status >= 400) {
        return { finalUrl: current, ids: Array.from(new Set([...ids, ...extractMlbIds(response.url)])) };
      }
      const location = response.headers.get("location");
      if (!location) return { finalUrl: current, ids };
      const next = new URL(location, current).toString();
      if (!isSafeMlUrl(next)) return { finalUrl: "", ids: [] as string[] };
      current = next;
    } catch {
      return { finalUrl: current, ids };
    }
  }

  return { finalUrl: current, ids: extractMlbIds(current) };
}

function extractMlbIds(value: string): string[] {
  let decoded = value;
  try { decoded = decodeURIComponent(value); } catch {}
  const ids: string[] = [];
  const add = (raw?: string | null) => {
    const id = normalizeMlb(raw);
    if (id && !ids.includes(id)) ids.push(id);
  };

  try {
    const url = new URL(decoded);
    add(url.searchParams.get("wid"));
    add(url.searchParams.get("item_id"));
    add(url.searchParams.get("productId"));
    add(url.searchParams.get("pdp_filters"));
  } catch {}

  for (const match of decoded.matchAll(/MLB-?\d{6,15}/gi)) add(match[0]);
  return ids;
}

async function readMl(path: string): Promise<any | null> {
  try {
    const response = await callML(path, { signal: AbortSignal.timeout(7000) });
    if (!response.ok) return null;
    return await response.json();
  } catch {
    return null;
  }
}

function offerIds(payload: any): string[] {
  const list = Array.isArray(payload)
    ? payload
    : Array.isArray(payload?.results)
      ? payload.results
      : Array.isArray(payload?.items)
        ? payload.items
        : [];
  return Array.from(new Set(list.map((row: any) => normalizeMlb(row?.item_id || row?.id)).filter(Boolean)));
}

async function relationWithSelected(selectedId: string, affiliateIds: string[]) {
  const selected = normalizeMlb(selectedId);
  const candidates = Array.from(new Set(affiliateIds.map(normalizeMlb).filter(Boolean)));
  if (!selected || !candidates.length) return { same: false, itemId: "" };
  if (candidates.includes(selected)) return { same: true, itemId: selected };

  const selectedItem = await readMl(`/items/${selected}`);
  const selectedCatalog = normalizeMlb(selectedItem?.catalog_product_id);

  for (const candidate of candidates) {
    const candidateItem = await readMl(`/items/${candidate}`);
    const candidateCatalog = normalizeMlb(candidateItem?.catalog_product_id);

    if (candidateItem?.id) {
      if (candidateCatalog && (candidateCatalog === selected || candidateCatalog === selectedCatalog)) {
        return { same: true, itemId: normalizeMlb(candidateItem.id) || candidate };
      }
      if (selectedCatalog && candidate === selectedCatalog) {
        return { same: true, itemId: normalizeMlb(selectedItem?.id) || selected };
      }
    }

    const selectedOffers = await readMl(`/products/${selected}/items`);
    if (offerIds(selectedOffers).includes(candidate)) return { same: true, itemId: candidate };

    const candidateOffers = await readMl(`/products/${candidate}/items`);
    if (offerIds(candidateOffers).includes(selected)) {
      return { same: true, itemId: normalizeMlb(selectedItem?.id) || selected };
    }
  }

  return { same: false, itemId: "" };
}

async function repairPendingAffiliate(userId: string, pendingId: string, affiliateUrl: string) {
  const admin = getAdmin();
  const { data: pending } = await admin
    .from("vip_pending_publications")
    .select("id,user_id,ml_product_id,permalink")
    .eq("id", pendingId)
    .eq("user_id", userId)
    .maybeSingle();
  if (!pending) return false;

  const resolved = await resolveAffiliateUrlSafely(affiliateUrl);
  if (!resolved.finalUrl) return false;

  const relation = await relationWithSelected(String((pending as any).ml_product_id || ""), resolved.ids);
  if (!relation.same || !relation.itemId) return false;

  const { error } = await admin
    .from("vip_pending_publications")
    .update({ ml_product_id: relation.itemId, permalink: resolved.finalUrl })
    .eq("id", pendingId)
    .eq("user_id", userId);
  return !error;
}

async function getLocalCategoryId(admin: ReturnType<typeof getAdmin>, mlItemId: string) {
  let item = await readMl(`/items/${mlItemId}`);
  if (!item?.id) {
    const product = await readMl(`/products/${mlItemId}`);
    const offers = await readMl(`/products/${mlItemId}/items`);
    const firstOfferId = offerIds(offers)[0];
    if (firstOfferId) item = await readMl(`/items/${firstOfferId}`);
    if (!item?.id && product) item = product;
  }

  const categoryId = String(item?.category_id || "");
  let path: string[] = [];
  if (categoryId) {
    const category = await readMl(`/categories/${categoryId}`);
    path = Array.isArray(category?.path_from_root)
      ? category.path_from_root.map((row: any) => String(row?.name || "")).filter(Boolean)
      : [];
  }

  let localCategoryId = await mapMLCategoryToLocal(admin as any, path);
  if (!localCategoryId) {
    const { data: fallback } = await admin.from("categories").select("id").eq("slug", "outros").maybeSingle();
    localCategoryId = (fallback as any)?.id ?? null;
  }

  return { localCategoryId, item };
}

async function ensurePlanHasHomeSlot(admin: ReturnType<typeof getAdmin>, userId: string) {
  const { data: sub } = await admin
    .from("user_subscriptions")
    .select("slots_total,slots_used,extra_slots,status,expires_at")
    .eq("user_id", userId)
    .maybeSingle();
  if (!sub || (sub as any).status !== "active") return false;
  if ((sub as any).expires_at && new Date((sub as any).expires_at).getTime() <= Date.now()) return false;
  const capacity = Math.max(0, Number((sub as any).slots_total || 0) + Number((sub as any).extra_slots || 0));
  return Number((sub as any).slots_used || 0) < capacity;
}

async function mirrorVipPublicationToHome(userId: string, slot: number) {
  const admin = getAdmin();
  const { data: mlProduct, error: mlError } = await admin
    .from("ml_products")
    .select("*")
    .eq("user_id", userId)
    .eq("slot_number", slot)
    .maybeSingle();
  if (mlError || !mlProduct) throw new Error(mlError?.message || "Publicação VIP não encontrada.");

  const ml: any = mlProduct;
  const { localCategoryId, item } = await getLocalCategoryId(admin, String(ml.ml_item_id || ""));
  if (!localCategoryId) throw new Error("Não foi possível identificar a categoria do produto.");

  const images = Array.isArray(ml.images) ? ml.images : [];
  const payload: any = {
    title: ml.title,
    description: ml.description || "",
    price: Number(ml.current_price || 0),
    currency: item?.currency_id || "BRL",
    image_url: ml.thumbnail || images[0] || "",
    affiliate_url: ml.affiliate_link,
    source_url: item?.permalink || ml.original_affiliate_url || ml.affiliate_link,
    category_id: localCategoryId,
    created_by: userId,
    old_price: ml.original_price == null ? null : Number(ml.original_price),
    discount_percentage: Number(ml.discount_percentage || 0) || null,
    images,
    free_shipping: Boolean(item?.shipping?.free_shipping),
  };

  const { data: existing, error: existingError } = await admin
    .from("products")
    .select("id")
    .eq("created_by", userId)
    .eq("affiliate_url", ml.affiliate_link)
    .limit(1)
    .maybeSingle();
  if (existingError) throw new Error(existingError.message);

  if (existing) {
    const { error } = await admin.from("products").update(payload).eq("id", (existing as any).id);
    if (error) throw new Error(error.message);
    return (existing as any).id as string;
  }

  const { data: created, error } = await admin.from("products").insert(payload).select("id").single();
  if (error) throw new Error(error.message);
  return (created as any).id as string;
}

export const assistantValidateAffiliate = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => affiliateSchema.parse(data))
  .handler(async ({ data, context }) => {
    const first: any = await baseAssistantValidateAffiliate({ data });
    if (first?.ok || first?.error !== "product_mismatch") return first;

    const repaired = await repairPendingAffiliate(context.userId, data.pendingId, data.affiliateUrl);
    if (!repaired) return first;
    return baseAssistantValidateAffiliate({ data });
  });

export const assistantPublish = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => affiliateSchema.parse(data))
  .handler(async ({ data, context }) => {
    const admin = getAdmin();

    // Repara catálogo↔anúncio antes da publicação. Se não houver relação, a
    // validação original continua sendo a autoridade e recusará o link.
    await repairPendingAffiliate(context.userId, data.pendingId, data.affiliateUrl).catch(() => false);

    if (!(await ensurePlanHasHomeSlot(admin, context.userId))) {
      return {
        ok: false as const,
        error: "slot_limit_reached" as const,
        message: "Você atingiu o limite de produtos do seu plano. Faça upgrade para publicar mais.",
      };
    }

    const published: any = await baseAssistantPublish({ data });
    if (!published?.ok) return published;

    try {
      const homeProductId = await mirrorVipPublicationToHome(context.userId, Number(published.slot));
      return { ...published, homeProductId, homePublished: true as const };
    } catch (error: any) {
      return {
        ok: false as const,
        error: "home_publish_failed" as const,
        message: error?.message || "O produto foi salvo no VIP, mas não foi possível colocá-lo na Home.",
        slot: published.slot,
      };
    }
  });

export const deleteMLProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => z.object({ slot_number: z.number().int().min(1).max(100) }).parse(data))
  .handler(async ({ data, context }) => {
    const admin = getAdmin();
    const { data: mlProduct } = await admin
      .from("ml_products")
      .select("affiliate_link")
      .eq("user_id", context.userId)
      .eq("slot_number", data.slot_number)
      .maybeSingle();

    const result: any = await baseDeleteMLProduct({ data });
    if (!result?.ok) return result;

    const affiliateLink = String((mlProduct as any)?.affiliate_link || "");
    if (affiliateLink) {
      await admin
        .from("products")
        .delete()
        .eq("created_by", context.userId)
        .eq("affiliate_url", affiliateLink);
    }
    return result;
  });
