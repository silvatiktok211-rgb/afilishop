import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantFetchProductDetail as baseAssistantFetchProductDetail } from "@/lib/srv/assistant.functions";
import { callML } from "@/lib/srv/ml.functions";

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

async function readJson(response: Response): Promise<any | null> {
  if (!response.ok) return null;
  try {
    return await response.json();
  } catch {
    return null;
  }
}

function priceFromPricesPayload(payload: any) {
  const list = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];
  const marketplace = list.filter((entry: any) => {
    const restrictions = entry?.conditions?.context_restrictions;
    return !Array.isArray(restrictions) || restrictions.length === 0 || restrictions.includes("channel_marketplace");
  });
  const pool = marketplace.length ? marketplace : list;
  const valid = pool
    .map((entry: any) => ({
      price: positive(entry?.amount),
      regular: positive(entry?.regular_amount),
      type: String(entry?.type || ""),
    }))
    .filter((entry: any) => entry.price > 0)
    .sort((a: any, b: any) => {
      if (a.type === "promotion" && b.type !== "promotion") return -1;
      if (b.type === "promotion" && a.type !== "promotion") return 1;
      return a.price - b.price;
    });
  const first = valid[0];
  return {
    price: first?.price || 0,
    original_price: first && first.regular > first.price ? first.regular : null as number | null,
  };
}

async function resolveOfficialPrice(productId: string) {
  const itemId = normalizeMLB(productId);
  if (!itemId) return { price: 0, original_price: null as number | null };

  const [salePayload, pricesPayload] = await Promise.all([
    callML(`/items/${itemId}/sale_price?context=channel_marketplace`, {
      signal: AbortSignal.timeout(8000),
    }).then(readJson).catch(() => null),
    callML(`/items/${itemId}/prices`, {
      signal: AbortSignal.timeout(8000),
    }).then(readJson).catch(() => null),
  ]);

  const salePrice = positive(salePayload?.amount ?? salePayload?.price);
  const saleOriginal = positive(salePayload?.regular_amount);
  if (salePrice > 0) {
    return {
      price: salePrice,
      original_price: saleOriginal > salePrice ? saleOriginal : null,
    };
  }
  return priceFromPricesPayload(pricesPayload);
}

/** Card, detalhe e publicação usam o mesmo item MLB e o mesmo preço oficial. */
export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      productId: z.string().trim().min(3).max(64),
      pendingId: z.string().uuid().optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    let preservedPrice = 0;
    if (data.pendingId) {
      const { data: pending } = await context.supabase
        .from("vip_pending_publications" as any)
        .select("price")
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId)
        .maybeSingle();
      preservedPrice = positive((pending as any)?.price);
    }

    const [detail, official] = await Promise.all([
      baseAssistantFetchProductDetail({ data }) as Promise<any>,
      resolveOfficialPrice(data.productId),
    ]);
    if (!detail?.ok) return detail;

    const finalPrice = positive(official.price) || positive(detail.price) || preservedPrice;
    const originalCandidates = [positive(official.original_price), positive(detail.original_price)]
      .filter((value) => value > finalPrice);
    const finalOriginal = originalCandidates.length ? Math.max(...originalCandidates) : null;
    const discount = finalOriginal && finalPrice > 0
      ? Math.round(((finalOriginal - finalPrice) / finalOriginal) * 100)
      : 0;

    const merged = {
      ...detail,
      price: finalPrice,
      original_price: finalOriginal,
      discount,
    };

    if (data.pendingId && finalPrice > 0) {
      await context.supabase
        .from("vip_pending_publications" as any)
        .update({ price: finalPrice, product_snapshot: merged as any } as any)
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId);
    }
    return merged;
  });
