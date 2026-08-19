import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantSearch as baseAssistantSearch } from "@/lib/srv/assistant.functions";

const PRODUCT_HELP_MESSAGE =
  "Não consegui identificar o produto. Vá ao Mercado Livre, copie o nome do produto e cole aqui que eu te ajudo.";

type MlCaller = (path: string, init?: RequestInit) => Promise<Response>;
type PriceResult = { price: number; original_price: number | null };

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

function normalizeMlbId(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  const match = raw.match(/MLB\d{6,15}/);
  return match?.[0] || "";
}

function mlbIdFromUrl(value: unknown): string {
  const match = String(value || "").toUpperCase().match(/MLB-?(\d{6,15})/);
  return match ? `MLB${match[1]}` : "";
}

function priceFromPayload(payload: any): PriceResult {
  let price = positive(payload?.amount ?? payload?.price);
  let original = positive(payload?.regular_amount ?? payload?.original_price) || null;

  const sale = payload?.sale_price;
  if (!price && sale) price = positive(sale?.amount ?? sale?.price);
  if (!original && sale) original = positive(sale?.regular_amount) || null;

  const winner = payload?.buy_box_winner ?? payload?.winner ?? null;
  if (!price && winner) {
    price = positive(winner?.amount ?? winner?.price);
    original = positive(winner?.regular_amount ?? winner?.original_price) || original;
  }

  const prices = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];
  if (!price && prices.length) {
    const promo = prices.find((p: any) => p?.type === "promotion" && positive(p?.amount));
    const standard = prices.find((p: any) => p?.type === "standard" && positive(p?.amount));
    const chosen = promo || standard || prices.find((p: any) => positive(p?.amount));
    if (chosen) price = positive(chosen.amount);
    const standardAmount = positive(standard?.amount);
    if (!original && promo && standardAmount > price) original = standardAmount;
    if (!original) original = positive(chosen?.regular_amount) || null;
  }

  if (!price && payload?.installments) {
    const installment = positive(payload.installments.amount);
    const quantity = Number(payload.installments.quantity || 0);
    if (installment > 0 && quantity > 0) price = Number((installment * quantity).toFixed(2));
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

async function resolveItemPrice(itemId: string, callML: MlCaller): Promise<PriceResult> {
  const id = normalizeMlbId(itemId);
  if (!id) return { price: 0, original_price: null };

  for (const path of [`/items/${id}/sale_price`, `/items/${id}/prices`, `/items/${id}`]) {
    try {
      const payload = await readJson(await callML(path, { signal: AbortSignal.timeout(7000) }));
      const resolved = priceFromPayload(payload);
      if (resolved.price > 0) return resolved;
    } catch {}
  }

  return { price: 0, original_price: null };
}

async function resolveCatalogPrice(catalogId: string, callML: MlCaller): Promise<PriceResult> {
  const id = normalizeMlbId(catalogId);
  if (!id) return { price: 0, original_price: null };

  try {
    const detail = await readJson(
      await callML(`/products/${id}`, { signal: AbortSignal.timeout(7000) }),
    );
    if (detail) {
      const direct = priceFromPayload(detail);
      if (direct.price > 0) return direct;

      const winnerId = normalizeMlbId(detail?.buy_box_winner?.item_id || detail?.buy_box_winner?.id);
      if (winnerId) {
        const winnerPrice = await resolveItemPrice(winnerId, callML);
        if (winnerPrice.price > 0) return winnerPrice;
      }
    }
  } catch {}

  try {
    const offers = await readJson(
      await callML(`/products/${id}/items`, { signal: AbortSignal.timeout(8000) }),
    );
    const list = Array.isArray(offers)
      ? offers
      : Array.isArray(offers?.results)
        ? offers.results
        : Array.isArray(offers?.items)
          ? offers.items
          : [];

    for (const offer of list.slice(0, 8)) {
      const direct = priceFromPayload(offer);
      if (direct.price > 0) return direct;

      const offerId = normalizeMlbId(offer?.item_id || offer?.id);
      if (!offerId) continue;
      const itemPrice = await resolveItemPrice(offerId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  } catch {}

  return { price: 0, original_price: null };
}

async function resolveProductPrice(product: any, callML: MlCaller): Promise<PriceResult> {
  const current = priceFromPayload(product);
  if (current.price > 0) return current;

  const id = normalizeMlbId(product?.id);
  const catalogId = normalizeMlbId(product?.catalog_product_id);
  const permalinkId = mlbIdFromUrl(product?.permalink);
  const itemCandidates = Array.from(new Set([permalinkId, id].filter(Boolean)));

  // Se o resultado tem um id diferente do catalog_product_id, ele representa
  // um anúncio/oferta específica. O preço desse anúncio é mais fiel ao card que
  // o usuário escolheu e deve vir antes do preço genérico/buy-box do catálogo.
  if (id && (!catalogId || id !== catalogId)) {
    for (const itemId of itemCandidates) {
      const itemPrice = await resolveItemPrice(itemId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  }

  // Produto-pai de catálogo ou fallback quando o anúncio não devolveu preço.
  if (catalogId) {
    const catalogPrice = await resolveCatalogPrice(catalogId, callML);
    if (catalogPrice.price > 0) return catalogPrice;
  }

  // Alguns retornos não informam catalog_product_id; ainda tentamos o id como
  // anúncio antes de assumir que ele é um produto-pai.
  if (!catalogId || id === catalogId) {
    for (const itemId of itemCandidates) {
      const itemPrice = await resolveItemPrice(itemId, callML);
      if (itemPrice.price > 0) return itemPrice;
    }
  }

  if (id && id !== catalogId) {
    const catalogPrice = await resolveCatalogPrice(id, callML);
    if (catalogPrice.price > 0) return catalogPrice;
  }

  return { price: 0, original_price: null };
}

/**
 * Mantém busca/ranking existentes e completa o preço dos resultados finais sem
 * consumir uma segunda busca. Entradas vagas são barradas antes do motor.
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

    const { callML } = await import("@/lib/srv/ml.functions");
    const results = await Promise.all(
      base.results.map(async (product: any) => {
        if (positive(product?.price) > 0) return product;

        const resolved = await resolveProductPrice(product, callML);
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
