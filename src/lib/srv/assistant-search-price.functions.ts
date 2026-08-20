import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantSearch as baseAssistantSearch } from "@/lib/srv/assistant.functions";

const PRODUCT_HELP_MESSAGE =
  "Não consegui identificar o produto. Vá ao Mercado Livre, copie o nome do produto e cole aqui que eu te ajudo.";

type MlCaller = (path: string, init?: RequestInit) => Promise<Response>;
type PriceResult = { price: number; original_price: number | null };

const EMPTY_PRICE: PriceResult = { price: 0, original_price: null };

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

function firstPositive(...values: unknown[]): number {
  for (const value of values) {
    const n = positive(value);
    if (n > 0) return n;
  }
  return 0;
}

function normalizeMlbId(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  const match = raw.match(/MLB\d{6,15}/);
  return match?.[0] || "";
}

function normalizeMlbuId(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  const match = raw.match(/MLBU\d{4,18}/);
  return match?.[0] || "";
}

function mlbIdFromUrl(value: unknown): string {
  const match = String(value || "").toUpperCase().match(/MLB-?(\d{6,15})/);
  return match ? `MLB${match[1]}` : "";
}

function isCatalogPermalink(value: unknown) {
  return /\/p\/MLB-?\d{6,15}/i.test(String(value || ""));
}

function isItemPermalink(value: unknown) {
  const url = String(value || "");
  return !isCatalogPermalink(url) && /MLB-?\d{6,15}/i.test(url);
}

function normalizeOriginal(original: number | null, price: number): number | null {
  if (!original || original <= 0) return null;
  return original > price ? original : null;
}

function priceFromPayload(payload: any): PriceResult {
  if (!payload || typeof payload !== "object") return { ...EMPTY_PRICE };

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

  const nestedCandidates = [
    payload?.buy_box_winner,
    payload?.winner,
    payload?.best_price,
    payload?.selected_offer,
    payload?.offer,
  ].filter(Boolean);

  for (const nested of nestedCandidates) {
    const nestedPrice = firstPositive(
      nested?.amount,
      nested?.price,
      nested?.current_price,
      nested?.base_price,
    );
    if (!price && nestedPrice) price = nestedPrice;
    if (!original) {
      original =
        firstPositive(
          nested?.regular_amount,
          nested?.original_price,
          nested?.base_price,
        ) || null;
    }
    if (price > 0) break;
  }

  const prices = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];

  if (!price && prices.length) {
    const marketplacePrices = prices.filter((p: any) => {
      const restrictions = p?.conditions?.context_restrictions;
      return (
        !Array.isArray(restrictions) ||
        restrictions.length === 0 ||
        restrictions.includes("channel_marketplace")
      );
    });
    const pool = marketplacePrices.length ? marketplacePrices : prices;
    const promo = pool.find(
      (p: any) => p?.type === "promotion" && positive(p?.amount),
    );
    const standard = pool.find(
      (p: any) => p?.type === "standard" && positive(p?.amount),
    );
    const chosen = promo || standard || pool.find((p: any) => positive(p?.amount));
    if (chosen) price = positive(chosen.amount);
    const standardAmount = positive(standard?.amount);
    if (!original && promo && standardAmount > price) original = standardAmount;
    if (!original) original = positive(chosen?.regular_amount) || null;
  }

  if (!price) {
    price = firstPositive(
      payload?.price_range?.min?.amount,
      payload?.price_range?.minimum_price,
      payload?.minimum_price,
    );
  }

  if (!price && Array.isArray(payload?.variations)) {
    const variationPrices = payload.variations
      .map((variation: any) =>
        firstPositive(
          variation?.price,
          variation?.sale_price?.amount,
          variation?.base_price,
        ),
      )
      .filter((value: number) => value > 0);
    if (variationPrices.length) price = Math.min(...variationPrices);
  }

  if (!price && payload?.installments) {
    const installment = positive(payload.installments.amount);
    const quantity = Number(payload.installments.quantity || 0);
    if (installment > 0 && quantity > 0) {
      price = Number((installment * quantity).toFixed(2));
    }
  }

  return {
    price,
    original_price: normalizeOriginal(original, price),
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

async function resolveItemPrice(itemId: string, callML: MlCaller): Promise<PriceResult> {
  const id = normalizeMlbId(itemId);
  if (!id) return { ...EMPTY_PRICE };

  const paths = [
    `/items/${id}/sale_price?context=channel_marketplace`,
    `/items/${id}/prices`,
    `/items/${id}/price_to_win?version=v2`,
    `/items/${id}`,
  ];

  for (const path of paths) {
    try {
      const payload = await readJson(
        await callML(path, { signal: AbortSignal.timeout(7000) }),
      );
      const resolved = priceFromPayload(payload);
      if (resolved.price > 0) return resolved;
    } catch {}
  }

  return { ...EMPTY_PRICE };
}

async function resolveCatalogPrice(
  catalogId: string,
  callML: MlCaller,
): Promise<PriceResult> {
  const id = normalizeMlbId(catalogId);
  if (!id) return { ...EMPTY_PRICE };

  try {
    const detail = await readJson(
      await callML(`/products/${id}`, { signal: AbortSignal.timeout(7000) }),
    );
    if (detail) {
      const direct = priceFromPayload(detail);
      if (direct.price > 0) return direct;

      const winnerId = normalizeMlbId(
        detail?.buy_box_winner?.item_id ||
          detail?.buy_box_winner?.id ||
          detail?.winner?.item_id ||
          detail?.winner?.id,
      );
      if (winnerId) {
        const winnerPrice = await resolveItemPrice(winnerId, callML);
        if (winnerPrice.price > 0) return winnerPrice;
      }
    }
  } catch {}

  try {
    const offers = await readJson(
      await callML(`/products/${id}/items?limit=20`, {
        signal: AbortSignal.timeout(8000),
      }),
    );
    const list = Array.isArray(offers)
      ? offers
      : Array.isArray(offers?.results)
        ? offers.results
        : Array.isArray(offers?.items)
          ? offers.items
          : [];

    for (const offer of list.slice(0, 20)) {
      const direct = priceFromPayload(offer);
      if (direct.price > 0) return direct;
    }

    for (const offer of list.slice(0, 5)) {
      const offerId = normalizeMlbId(
        typeof offer === "string" ? offer : offer?.item_id || offer?.id,
      );
      if (!offerId) continue;
      const itemPrice = await resolveItemPrice(offerId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  } catch {}

  return { ...EMPTY_PRICE };
}

async function resolveUserProductPrice(
  userProductId: string,
  sellerId: unknown,
  callML: MlCaller,
): Promise<PriceResult> {
  const upId = normalizeMlbuId(userProductId);
  if (!upId) return { ...EMPTY_PRICE };

  let resolvedSellerId = String(sellerId || "").replace(/\D/g, "");

  try {
    const detail = await readJson(
      await callML(`/user-products/${upId}`, {
        signal: AbortSignal.timeout(7000),
      }),
    );
    const direct = priceFromPayload(detail);
    if (direct.price > 0) return direct;
    if (!resolvedSellerId) {
      resolvedSellerId = String(detail?.seller_id || detail?.user_id || "").replace(
        /\D/g,
        "",
      );
    }

    const directItemId = normalizeMlbId(
      detail?.item_id ||
        detail?.buy_box_winner?.item_id ||
        detail?.winner?.item_id,
    );
    if (directItemId) {
      const itemPrice = await resolveItemPrice(directItemId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  } catch {}

  if (!resolvedSellerId) return { ...EMPTY_PRICE };

  try {
    const search = await readJson(
      await callML(
        `/users/${resolvedSellerId}/items/search?user_product_id=${encodeURIComponent(upId)}&limit=20`,
        { signal: AbortSignal.timeout(8000) },
      ),
    );
    const results = Array.isArray(search?.results) ? search.results : [];
    for (const entry of results.slice(0, 5)) {
      const itemId = normalizeMlbId(
        typeof entry === "string" ? entry : entry?.id || entry?.item_id,
      );
      if (!itemId) continue;
      const itemPrice = await resolveItemPrice(itemId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  } catch {}

  return { ...EMPTY_PRICE };
}

async function resolveProductPrice(product: any, callML: MlCaller): Promise<PriceResult> {
  const current = priceFromPayload(product);
  if (current.price > 0) return current;

  const rawPermalink = String(product?.permalink || "");
  const id = normalizeMlbId(product?.id);
  const explicitCatalogId = normalizeMlbId(product?.catalog_product_id);
  const explicitItemId = normalizeMlbId(product?.item_id);
  const winnerItemId = normalizeMlbId(
    product?.buy_box_winner?.item_id || product?.winner?.item_id,
  );
  const permalinkId = mlbIdFromUrl(rawPermalink);
  const userProductId = normalizeMlbuId(
    product?.user_product_id || product?.userProductId || product?.mlbu,
  );

  const catalogEvidence = Boolean(explicitCatalogId) || isCatalogPermalink(rawPermalink);
  const itemEvidence =
    Boolean(explicitItemId || winnerItemId) || isItemPermalink(rawPermalink);

  const catalogCandidates = Array.from(
    new Set(
      [explicitCatalogId, catalogEvidence && !explicitCatalogId ? id : ""].filter(
        Boolean,
      ),
    ),
  );

  const itemCandidates = Array.from(
    new Set(
      [
        explicitItemId,
        winnerItemId,
        itemEvidence ? permalinkId : "",
        !catalogEvidence ? id : "",
      ].filter(Boolean),
    ),
  );

  for (const itemId of itemCandidates) {
    const itemPrice = await resolveItemPrice(itemId, callML);
    if (itemPrice.price > 0) return itemPrice;
  }

  for (const catalogId of catalogCandidates) {
    const catalogPrice = await resolveCatalogPrice(catalogId, callML);
    if (catalogPrice.price > 0) return catalogPrice;
  }

  if (userProductId) {
    const upPrice = await resolveUserProductPrice(
      userProductId,
      product?.seller_id || product?.seller?.id,
      callML,
    );
    if (upPrice.price > 0) return upPrice;
  }

  if (id && !itemCandidates.includes(id)) {
    const itemPrice = await resolveItemPrice(id, callML);
    if (itemPrice.price > 0) return itemPrice;
  }
  if (id && !catalogCandidates.includes(id)) {
    const catalogPrice = await resolveCatalogPrice(id, callML);
    if (catalogPrice.price > 0) return catalogPrice;
  }

  return { ...EMPTY_PRICE };
}

/**
 * Mantém busca/ranking existentes e completa o preço dos resultados finais sem
 * consumir uma segunda busca. Entradas vagas são barradas antes do motor.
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
    if (!data.expand && isClearlyVagueProductQuery(data.query)) {
      return {
        ok: false as const,
        error: "product_not_identified" as const,
        message: PRODUCT_HELP_MESSAGE,
      };
    }

    const base: any = await baseAssistantSearch({ data });
    if (!base?.ok || !Array.isArray(base.results) || !base.results.length) return base;

    const { callML } = await import("@/lib/srv/ml.functions");
    const resolvedResults = await Promise.all(
      base.results.map(async (product: any) => {
        if (positive(product?.price) > 0) return product;

        const resolved = await resolveProductPrice(product, callML);
        if (resolved.price <= 0) return product;

        return {
          ...product,
          price: resolved.price,
          original_price:
            resolved.original_price ?? product.original_price ?? null,
        };
      }),
    );

    // Catálogo sem winner/oferta ativa não possui preço comprável. Não exibimos
    // card quebrado com R$ 0,00 nem inventamos preço: só seguem resultados com
    // preço confirmado pela API do Mercado Livre.
    const results = resolvedResults
      .filter((product: any) => positive(product?.price) > 0)
      .slice(0, 5);

    if (!results.length) {
      return {
        ...base,
        results,
        message:
          "Encontrei produtos compatíveis, mas eles estão sem oferta ativa e sem preço confirmado no Mercado Livre agora. Tente novamente ou use um termo mais específico.",
      };
    }

    if (results.length < resolvedResults.length) {
      return {
        ...base,
        results,
        message: `Encontrei ${results.length} opção(ões) com preço confirmado no Mercado Livre. Removi resultados de catálogo que estavam sem oferta ativa para não mostrar preço incorreto.`,
      };
    }

    return { ...base, results };
  });
