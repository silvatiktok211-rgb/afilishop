import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantSearch as baseAssistantSearch } from "@/lib/srv/assistant.functions";

const SHARE_LINK_HINT =
  "Se preferir, abra o produto no Mercado Livre, toque em Compartilhar, copie o link e cole aqui.";

type MlCaller = (path: string, init?: RequestInit) => Promise<Response>;

type PriceResult = {
  price: number;
  original_price: number | null;
};

function positive(value: unknown): number {
  const number = Number(value);
  return Number.isFinite(number) && number > 0 ? number : 0;
}

function firstPositive(...values: unknown[]): number {
  for (const value of values) {
    const number = positive(value);
    if (number > 0) return number;
  }
  return 0;
}

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  const match = raw.match(/MLB\d{6,15}/);
  return match?.[0] || "";
}

function normalizeMLBU(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  const match = raw.match(/MLBU\d{4,18}/);
  return match?.[0] || "";
}

function priceFromPayload(payload: any): PriceResult {
  if (!payload || typeof payload !== "object") {
    return { price: 0, original_price: null };
  }

  let price = firstPositive(
    payload?.amount,
    payload?.price,
    payload?.current_price,
    payload?.base_price,
  );
  let original =
    firstPositive(
      payload?.regular_amount,
      payload?.original_price,
      payload?.list_price,
    ) || null;

  const sale = payload?.sale_price;
  if (!price && sale) {
    price = firstPositive(sale?.amount, sale?.price, sale?.current_price);
  }
  if (!original && sale) {
    original = firstPositive(sale?.regular_amount, sale?.original_price) || null;
  }

  const prices = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];

  if (!price && prices.length) {
    const marketplace = prices.filter((entry: any) => {
      const restrictions = entry?.conditions?.context_restrictions;
      return (
        !Array.isArray(restrictions) ||
        restrictions.length === 0 ||
        restrictions.includes("channel_marketplace")
      );
    });
    const pool = marketplace.length ? marketplace : prices;
    const promotion = pool.find(
      (entry: any) => entry?.type === "promotion" && positive(entry?.amount),
    );
    const standard = pool.find(
      (entry: any) => entry?.type === "standard" && positive(entry?.amount),
    );
    const selected =
      promotion || standard || pool.find((entry: any) => positive(entry?.amount));
    if (selected) price = positive(selected.amount);
    const standardAmount = positive(standard?.amount);
    if (!original && promotion && standardAmount > price) original = standardAmount;
  }

  return {
    price,
    original_price: original && original > price ? original : null,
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

async function resolveItem(
  itemId: string,
  callML: MlCaller,
  seed: any = {},
): Promise<any | null> {
  const id = normalizeMLB(itemId);
  if (!id) return null;

  const [salePayload, itemPayload, pricesPayload] = await Promise.all([
    callML(`/items/${id}/sale_price?context=channel_marketplace`, {
      signal: AbortSignal.timeout(7000),
    })
      .then(readJson)
      .catch(() => null),
    callML(`/items/${id}`, { signal: AbortSignal.timeout(7000) })
      .then(readJson)
      .catch(() => null),
    callML(`/items/${id}/prices`, { signal: AbortSignal.timeout(7000) })
      .then(readJson)
      .catch(() => null),
  ]);

  const salePrice = priceFromPayload(salePayload);
  const pricesPrice = priceFromPayload(pricesPayload);
  const itemPrice = priceFromPayload(itemPayload);
  const seedPrice = priceFromPayload(seed);

  const price = firstPositive(
    salePrice.price,
    pricesPrice.price,
    itemPrice.price,
    seedPrice.price,
  );
  if (!price) return null;

  const originalCandidates = [
    salePrice.original_price,
    pricesPrice.original_price,
    itemPrice.original_price,
    seedPrice.original_price,
  ]
    .map(positive)
    .filter((value) => value > price);
  const originalPrice = originalCandidates.length
    ? Math.max(...originalCandidates)
    : null;

  const userProductId = normalizeMLBU(
    itemPayload?.user_product_id || seed?.user_product_id,
  );
  const catalogProductId = normalizeMLB(
    itemPayload?.catalog_product_id || seed?.catalog_product_id,
  );
  const thumbnail = String(
    itemPayload?.secure_thumbnail ||
      itemPayload?.thumbnail ||
      itemPayload?.pictures?.[0]?.secure_url ||
      itemPayload?.pictures?.[0]?.url ||
      seed?.thumbnail ||
      "",
  ).replace("http://", "https://");
  const permalink = String(
    itemPayload?.permalink ||
      seed?.permalink ||
      `https://produto.mercadolivre.com.br/${id.replace(/^MLB/, "MLB-")}`,
  ).replace("http://", "https://");

  return {
    ...seed,
    id,
    item_id: id,
    user_product_id: userProductId || null,
    catalog_product_id: catalogProductId || seed?.catalog_product_id || null,
    title: String(itemPayload?.title || seed?.title || "Produto Mercado Livre"),
    price,
    original_price: originalPrice,
    thumbnail,
    permalink,
    free_shipping: Boolean(
      itemPayload?.shipping?.free_shipping ?? seed?.shipping?.free_shipping ?? seed?.free_shipping,
    ),
    sold_quantity: Number(itemPayload?.sold_quantity ?? seed?.sold_quantity ?? 0),
    seller:
      itemPayload?.seller?.nickname ??
      seed?.seller?.nickname ??
      seed?.seller ??
      (itemPayload?.seller_id ? String(itemPayload.seller_id) : null),
    seller_id: itemPayload?.seller_id ?? seed?.seller_id ?? null,
  };
}

async function resolveUserProduct(
  userProductId: string,
  sellerId: unknown,
  callML: MlCaller,
  seed: any = {},
): Promise<any | null> {
  const upId = normalizeMLBU(userProductId);
  if (!upId) return null;

  const detail = await callML(`/user-products/${upId}`, {
    signal: AbortSignal.timeout(7000),
  })
    .then(readJson)
    .catch(() => null);

  const resolvedSellerId = String(
    sellerId || detail?.user_id || detail?.seller_id || "",
  ).replace(/\D/g, "");
  if (!resolvedSellerId) return null;

  const search = await callML(
    `/users/${resolvedSellerId}/items/search?user_product_id=${encodeURIComponent(upId)}&limit=20`,
    { signal: AbortSignal.timeout(8000) },
  )
    .then(readJson)
    .catch(() => null);

  const itemIds = Array.isArray(search?.results) ? search.results : [];
  const resolvedItems = await Promise.all(
    itemIds.slice(0, 5).map(async (entry: any) => {
      const itemId = normalizeMLB(
        typeof entry === "string" ? entry : entry?.id || entry?.item_id,
      );
      if (!itemId) return null;
      return resolveItem(itemId, callML, {
        ...seed,
        user_product_id: upId,
        seller_id: resolvedSellerId,
      });
    }),
  );

  const pricedItems = resolvedItems
    .filter((item): item is any => Boolean(item && positive(item.price) > 0))
    .sort((a, b) => positive(a.price) - positive(b.price));

  return pricedItems[0] || null;
}

async function resolveCatalog(
  catalogId: string,
  callML: MlCaller,
  seed: any = {},
): Promise<any | null> {
  const id = normalizeMLB(catalogId);
  if (!id) return null;

  const offers = await callML(`/products/${id}/items?limit=20`, {
    signal: AbortSignal.timeout(8000),
  })
    .then(readJson)
    .catch(() => null);

  const list = Array.isArray(offers)
    ? offers
    : Array.isArray(offers?.results)
      ? offers.results
      : Array.isArray(offers?.items)
        ? offers.items
        : [];

  // O catálogo pode ter várias ofertas. Preferimos as que já trazem preço e,
  // em seguida, confirmamos o preço oficial do item MLB em /sale_price.
  const ordered = list
    .slice(0, 20)
    // A API não garante a ordem das ofertas. Use primeiro a oferta ativa de
    // menor preço, em vez de escolher acidentalmente a mais cara do catálogo.
    .sort((a: any, b: any) => {
      const priceA = priceFromPayload(a).price || Number.POSITIVE_INFINITY;
      const priceB = priceFromPayload(b).price || Number.POSITIVE_INFINITY;
      return priceA - priceB;
    });

  const resolvedOffers = await Promise.all(
    ordered.slice(0, 6).map(async (offer: any) => {
      const itemId = normalizeMLB(
        typeof offer === "string" ? offer : offer?.item_id || offer?.id,
      );
      if (!itemId) return null;

      return resolveItem(itemId, callML, {
        ...seed,
        ...(typeof offer === "object" ? offer : {}),
        catalog_product_id: id,
        user_product_id: normalizeMLBU(offer?.user_product_id) || seed?.user_product_id,
        seller_id: offer?.seller_id ?? seed?.seller_id,
        price: priceFromPayload(offer).price || seed?.price,
        original_price:
          priceFromPayload(offer).original_price ?? seed?.original_price ?? null,
      });
    }),
  );

  const pricedOffers = resolvedOffers
    .filter((item): item is any => Boolean(item && positive(item.price) > 0))
    .sort((a, b) => positive(a.price) - positive(b.price));

  // O valor final é o preço confirmado do item MLB, não o preço-resumo do catálogo.
  return pricedOffers[0] || null;
}

async function resolveCandidate(candidate: any, callML: MlCaller): Promise<any | null> {
  const userProductId = normalizeMLBU(
    candidate?.user_product_id || candidate?.userProductId || candidate?.mlbu,
  );
  const explicitItemId = normalizeMLB(candidate?.item_id);
  const catalogId = normalizeMLB(candidate?.catalog_product_id);
  const id = normalizeMLB(candidate?.id);
  const catalogPermalink = /\/p\/MLB-?\d{6,15}/i.test(
    String(candidate?.permalink || ""),
  );

  if (explicitItemId) {
    const item = await resolveItem(explicitItemId, callML, candidate);
    if (item) return item;
  }

  if (userProductId && candidate?.seller_id) {
    const userProduct = await resolveUserProduct(
      userProductId,
      candidate.seller_id,
      callML,
      candidate,
    );
    if (userProduct) return userProduct;
  }

  if (catalogId || catalogPermalink) {
    const catalog = await resolveCatalog(catalogId || id, callML, candidate);
    if (catalog) return catalog;
  }

  if (id) {
    const item = await resolveItem(id, callML, candidate);
    if (item) return item;

    const catalog = await resolveCatalog(id, callML, candidate);
    if (catalog) return catalog;
  }

  if (userProductId) {
    const userProduct = await resolveUserProduct(
      userProductId,
      candidate?.seller_id || candidate?.seller?.id,
      callML,
      candidate,
    );
    if (userProduct) return userProduct;
  }

  return null;
}

/**
 * Busca VIP final:
 * - mantém interpretação/ranking do motor existente;
 * - converte produto de catálogo em oferta comprável;
 * - preserva catalog_product_id (MLB), item_id (MLB) e user_product_id (MLBU);
 * - devolve no máximo 3 resultados com preço confirmado.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) =>
    z
      .object({
        query: z.string().trim().min(2).max(1000),
        expand: z.boolean().optional(),
      })
      .parse(data),
  )
  .handler(async ({ data }) => {
    const base: any = await baseAssistantSearch({ data });
    if (!base?.ok || !Array.isArray(base.results) || !base.results.length) {
      if (base?.ok) {
        return {
          ...base,
          message: `${base.message || "Não encontrei uma oferta comprável com preço confirmado."} ${SHARE_LINK_HINT}`,
        };
      }
      return base;
    }

    const { callML } = await import("@/lib/srv/ml.functions");
    const resolved = await Promise.all(
      base.results.slice(0, 5).map((candidate: any) => resolveCandidate(candidate, callML)),
    );

    const seenItems = new Set<string>();
    const pricedResults = resolved
      .filter((product): product is any => Boolean(product && positive(product.price) > 0))
      .filter((product) => {
        const itemId = normalizeMLB(product.item_id || product.id);
        if (!itemId || seenItems.has(itemId)) return false;
        seenItems.add(itemId);
        return true;
      })
      .slice(0, 3);

    if (!pricedResults.length) {
      return {
        ...base,
        results: [],
        message:
          `Achei produtos compatíveis, mas não consegui confirmar uma oferta ativa com preço agora. ${SHARE_LINK_HINT}`,
      };
    }

    const message =
      pricedResults.length === 3
        ? "Encontrei 3 produtos com oferta ativa e preço confirmado no Mercado Livre. Escolha um deles abaixo."
        : `Encontrei ${pricedResults.length} produto(s) com preço confirmado. ${SHARE_LINK_HINT}`;

    return {
      ...base,
      results: pricedResults,
      message,
      priceResolution: {
        requested: Math.min(5, base.results.length),
        resolved: pricedResults.length,
        maxResults: 3,
        identifiers: "catalog_product_id + item_id + user_product_id",
      },
    };
  });
