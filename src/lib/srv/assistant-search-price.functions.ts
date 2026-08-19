import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantSearch as baseAssistantSearch } from "@/lib/srv/assistant.functions";

const PRODUCT_HELP_MESSAGE =
  "Não consegui identificar o produto. Vá ao Mercado Livre, copie o nome do produto e cole aqui que eu te ajudo.";

function normalizeText(value: string) {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function isClearlyVagueProductQuery(value: string) {
  const query = normalizeText(value);
  if (query.length < 3) return true;

  const exactVague = new Set([
    "oi",
    "ola",
    "opa",
    "bom dia",
    "boa tarde",
    "boa noite",
    "tudo bem",
    "e ai",
    "me ajuda",
    "ajuda",
    "preciso de ajuda",
    "nao sei",
    "sei la",
    "qualquer coisa",
    "alguma coisa",
    "uma coisa",
    "algo",
    "produto",
    "um produto",
    "qualquer produto",
    "quero publicar",
    "quero vender",
    "o que eu publico",
    "o que vamos publicar",
  ]);

  if (exactVague.has(query)) return true;

  return /^(oi|ola|opa|bom dia|boa tarde|boa noite|me ajuda|ajuda|nao sei|sei la)[\s.!?]*$/i.test(query);
}

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function priceFromPayload(payload: any): { price: number; original_price: number | null } {
  let price = positive(payload?.amount ?? payload?.price);
  let original = positive(payload?.regular_amount ?? payload?.original_price) || null;

  const winner = payload?.buy_box_winner ?? payload?.winner ?? null;
  if (!price && winner) {
    price = positive(winner?.amount ?? winner?.price);
    original = positive(winner?.regular_amount ?? winner?.original_price) || original;
  }

  const prices = Array.isArray(payload?.prices) ? payload.prices : Array.isArray(payload?.prices?.prices) ? payload.prices.prices : [];
  if (!price && prices.length) {
    const promo = prices.find((p: any) => p?.type === "promotion" && positive(p?.amount));
    const standard = prices.find((p: any) => p?.type === "standard" && positive(p?.amount));
    const chosen = promo || standard || prices.find((p: any) => positive(p?.amount));
    if (chosen) price = positive(chosen.amount);
    const standardAmount = positive(standard?.amount);
    if (!original && promo && standardAmount > price) original = standardAmount;
    if (!original) original = positive(chosen?.regular_amount) || null;
  }

  return {
    price,
    original_price: original && original > price ? original : original || null,
  };
}

async function readJson(response: Response): Promise<any | null> {
  if (!response.ok) return null;
  try {
    return await response.json();
  } catch {
    return null;
  }
}

async function resolveItemPrice(itemId: string, callML: (path: string, init?: RequestInit) => Promise<Response>) {
  if (!/^MLB\d{6,15}$/i.test(itemId)) return { price: 0, original_price: null as number | null };

  try {
    // API oficial recomendada para o preço de venda atual.
    const sale = await readJson(
      await callML(`/items/${itemId}/sale_price`, { signal: AbortSignal.timeout(7000) }),
    );
    const salePrice = priceFromPayload(sale);
    if (salePrice.price > 0) return salePrice;
  } catch {}

  try {
    const prices = await readJson(
      await callML(`/items/${itemId}/prices`, { signal: AbortSignal.timeout(7000) }),
    );
    const pricesValue = priceFromPayload(prices);
    if (pricesValue.price > 0) return pricesValue;
  } catch {}

  try {
    const item = await readJson(
      await callML(`/items/${itemId}`, { signal: AbortSignal.timeout(7000) }),
    );
    return priceFromPayload(item);
  } catch {
    return { price: 0, original_price: null as number | null };
  }
}

async function resolveCatalogPrice(catalogId: string) {
  const { callML } = await import("@/lib/srv/ml.functions");

  try {
    const detail = await readJson(
      await callML(`/products/${catalogId}`, { signal: AbortSignal.timeout(7000) }),
    );
    if (detail) {
      const direct = priceFromPayload(detail);
      if (direct.price > 0) return direct;

      const winnerId = String(detail?.buy_box_winner?.item_id || detail?.buy_box_winner?.id || "");
      if (winnerId) {
        const winnerPrice = await resolveItemPrice(winnerId, callML);
        if (winnerPrice.price > 0) return winnerPrice;
      }
    }
  } catch {}

  // Produto-pai pode não ter buy_box_winner. Nesse caso buscamos as ofertas
  // associadas ao produto e resolvemos o preço pelo primeiro anúncio válido.
  try {
    const offers = await readJson(
      await callML(`/products/${catalogId}/items`, { signal: AbortSignal.timeout(8000) }),
    );
    const list = Array.isArray(offers)
      ? offers
      : Array.isArray(offers?.results)
        ? offers.results
        : Array.isArray(offers?.items)
          ? offers.items
          : [];

    for (const offer of list.slice(0, 5)) {
      const direct = priceFromPayload(offer);
      if (direct.price > 0) return direct;

      const itemId = String(offer?.item_id || offer?.id || "");
      if (!itemId) continue;
      const itemPrice = await resolveItemPrice(itemId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  } catch {}

  return { price: 0, original_price: null as number | null };
}

/**
 * Mantém toda a busca/ranking existente intacta e apenas completa preços
 * ausentes nos resultados finais. Entradas claramente vagas são barradas antes
 * do motor de busca para não consumir o limite diário do usuário.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) =>
    z.object({
      query: z.string().trim().min(2).max(1000),
      expand: z.boolean().optional(),
    }).parse(data),
  )
  .handler(async ({ data }) => {
    if (!data.expand && isClearlyVagueProductQuery(data.query)) {
      return {
        ok: false as const,
        error: "product_not_identified" as const,
        message: PRODUCT_HELP_MESSAGE,
      };
    }

    const base: any = await baseAssistantSearch({ data });
    if (!base?.ok || !Array.isArray(base.results) || !base.results.length) return base;

    const results = await Promise.all(
      base.results.map(async (product: any) => {
        if (positive(product?.price) > 0) return product;

        const catalogId = String(product?.catalog_product_id || product?.id || "");
        if (!/^MLB\d{6,15}$/i.test(catalogId)) return product;

        const resolved = await resolveCatalogPrice(catalogId);
        if (resolved.price <= 0) return product;

        return {
          ...product,
          price: resolved.price,
          original_price: resolved.original_price ?? product.original_price ?? null,
        };
      }),
    );

    return { ...base, results };
  });
