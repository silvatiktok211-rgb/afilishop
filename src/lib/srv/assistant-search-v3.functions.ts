import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import {
  assistantGetUsage,
} from "@/lib/srv/assistant.functions";
import { assistantSearch as textAssistantSearch } from "@/lib/srv/assistant-search-v2.functions";
import {
  callML,
  fetchMLProduct,
  parseMLUrl,
} from "@/lib/srv/ml.functions";

type MlCaller = (path: string, init?: RequestInit) => Promise<Response>;

type DirectProduct = {
  id: string;
  item_id: string;
  user_product_id: string | null;
  catalog_product_id: string | null;
  title: string;
  description?: string;
  price: number;
  original_price: number | null;
  thumbnail: string;
  permalink: string;
  free_shipping: boolean;
  sold_quantity: number;
  rating: number | null;
  rating_count: number | null;
  seller: string | null;
  seller_id?: string | number | null;
};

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

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

function normalizeMLBU(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLBU\d{6,18}/)?.[0] || "";
}

function isMercadoLivreHost(hostname: string): boolean {
  return /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i.test(
    hostname,
  );
}

function isDirectMercadoLivreInput(value: string): boolean {
  const input = value.trim();
  if (/^(?:MLB-?\d{6,15}|MLBU\d{6,18}|\d{6,15})$/i.test(input)) return true;
  if (!/^https?:\/\//i.test(input)) return false;
  try {
    return isMercadoLivreHost(new URL(input).hostname);
  } catch {
    return false;
  }
}

async function readJson(response: Response): Promise<any | null> {
  if (!response.ok) return null;
  try {
    return await response.json();
  } catch {
    return null;
  }
}

function priceFromPayload(payload: any) {
  if (!payload || typeof payload !== "object") {
    return { price: 0, original_price: null as number | null };
  }
  const price = firstPositive(
    payload?.amount,
    payload?.price,
    payload?.current_price,
    payload?.sale_price?.amount,
    payload?.sale_price?.price,
    payload?.base_price,
  );
  const original = firstPositive(
    payload?.regular_amount,
    payload?.original_price,
    payload?.sale_price?.regular_amount,
  );
  return {
    price,
    original_price: original > price ? original : null,
  };
}

async function resolveDirectItem(
  itemId: string,
  call: MlCaller,
  seed: any = {},
): Promise<DirectProduct | null> {
  const id = normalizeMLB(itemId);
  if (!id) return null;

  const [item, sale, prices] = await Promise.all([
    call(`/items/${id}`, { signal: AbortSignal.timeout(8000) }).then(readJson).catch(() => null),
    call(`/items/${id}/sale_price?context=channel_marketplace`, {
      signal: AbortSignal.timeout(8000),
    })
      .then(readJson)
      .catch(() => null),
    call(`/items/${id}/prices`, { signal: AbortSignal.timeout(8000) })
      .then(readJson)
      .catch(() => null),
  ]);

  const salePrice = priceFromPayload(sale);
  const itemPrice = priceFromPayload(item);
  const seedPrice = priceFromPayload(seed);
  const pricesList = Array.isArray(prices?.prices) ? prices.prices : [];
  const priceFromList = pricesList
    .map((entry: any) => positive(entry?.amount))
    .filter((amount: number) => amount > 0)
    .sort((a: number, b: number) => a - b)[0] || 0;

  const price = firstPositive(
    salePrice.price,
    itemPrice.price,
    priceFromList,
    seedPrice.price,
  );
  if (!price) return null;

  const originalCandidates = [
    salePrice.original_price,
    itemPrice.original_price,
    seedPrice.original_price,
    ...pricesList.map((entry: any) => positive(entry?.regular_amount)),
  ]
    .map(positive)
    .filter((amount) => amount > price);

  const thumbnail = String(
    item?.secure_thumbnail ||
      item?.thumbnail ||
      item?.pictures?.[0]?.secure_url ||
      item?.pictures?.[0]?.url ||
      seed?.thumbnail ||
      seed?.images?.[0] ||
      "",
  ).replace("http://", "https://");

  return {
    id,
    item_id: id,
    user_product_id: normalizeMLBU(item?.user_product_id || seed?.user_product_id) || null,
    catalog_product_id:
      normalizeMLB(item?.catalog_product_id || seed?.catalog_product_id) || null,
    title: String(item?.title || seed?.title || "Produto Mercado Livre"),
    description: String(seed?.description || ""),
    price,
    original_price: originalCandidates.length ? Math.max(...originalCandidates) : null,
    thumbnail,
    permalink: String(
      item?.permalink ||
        seed?.permalink ||
        seed?.affiliate_link ||
        `https://produto.mercadolivre.com.br/${id.replace(/^MLB/, "MLB-")}`,
    ).replace("http://", "https://"),
    free_shipping: Boolean(item?.shipping?.free_shipping ?? seed?.free_shipping),
    sold_quantity: Number(item?.sold_quantity ?? 0),
    rating: null,
    rating_count: null,
    seller:
      item?.seller?.nickname ||
      (item?.seller_id ? String(item.seller_id) : null),
    seller_id: item?.seller_id ?? null,
  };
}

async function resolveBareMLBU(
  mlbu: string,
  call: MlCaller,
): Promise<DirectProduct | null> {
  const id = normalizeMLBU(mlbu);
  if (!id) return null;

  const detail = await call(`/user-products/${id}`, {
    signal: AbortSignal.timeout(8000),
  })
    .then(readJson)
    .catch(() => null);

  const sellerId = String(detail?.seller_id || detail?.user_id || "").replace(/\D/g, "");
  if (!sellerId) return null;

  const search = await call(
    `/users/${sellerId}/items/search?user_product_id=${encodeURIComponent(id)}&limit=20`,
    { signal: AbortSignal.timeout(8000) },
  )
    .then(readJson)
    .catch(() => null);

  const itemIds = Array.isArray(search?.results) ? search.results : [];
  const candidates: DirectProduct[] = [];

  for (const entry of itemIds.slice(0, 5)) {
    const itemId = normalizeMLB(
      typeof entry === "string" ? entry : entry?.id || entry?.item_id,
    );
    if (!itemId) continue;
    const resolved = await resolveDirectItem(itemId, call, {
      user_product_id: id,
      title: detail?.name || detail?.family_name,
      thumbnail: detail?.thumbnail?.secure_url || detail?.thumbnail?.url,
    });
    if (resolved) candidates.push(resolved);
  }

  candidates.sort((a, b) => a.price - b.price);
  return candidates[0] || null;
}

async function directProductFromInput(input: string): Promise<DirectProduct | null> {
  const parsed = parseMLUrl(input);
  const bareMlbu = normalizeMLBU(input);

  if (bareMlbu && !/^https?:\/\//i.test(input)) {
    return resolveBareMLBU(bareMlbu, callML);
  }

  const imported: any = await fetchMLProduct({ data: { url: input } });
  const itemId = normalizeMLB(imported?.ml_item_id || parsed.itemId || parsed.mlb);
  if (!itemId) return null;

  const resolved = await resolveDirectItem(itemId, callML, {
    ...imported,
    price: imported?.current_price,
    original_price: imported?.original_price,
    permalink: imported?.permalink || imported?.affiliate_link || input,
  });
  if (resolved) return resolved;

  const fallbackPrice = positive(imported?.current_price);
  if (!fallbackPrice) return null;

  return {
    id: itemId,
    item_id: itemId,
    user_product_id: null,
    catalog_product_id: parsed.mlb && parsed.mlb !== itemId ? parsed.mlb : null,
    title: String(imported?.title || "Produto Mercado Livre"),
    description: String(imported?.description || ""),
    price: fallbackPrice,
    original_price: positive(imported?.original_price) || null,
    thumbnail: String(imported?.thumbnail || imported?.images?.[0] || ""),
    permalink: String(imported?.permalink || imported?.affiliate_link || input),
    free_shipping: Boolean(imported?.free_shipping),
    sold_quantity: 0,
    rating: null,
    rating_count: null,
    seller: null,
  };
}

/**
 * Busca VIP V3:
 * 1) Link/ID do Mercado Livre é resolvido diretamente, sem passar pela IA textual.
 * 2) O item MLB confirma o preço em /sale_price e também preserva MLBU/catalog_product_id.
 * 3) Texto comum continua no motor V2, que retorna até 3 ofertas com preço.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) =>
    z
      .object({
        query: z.string().trim().min(2).max(2048),
        expand: z.boolean().optional(),
      })
      .parse(data),
  )
  .handler(async ({ data }) => {
    if (!isDirectMercadoLivreInput(data.query)) {
      return textAssistantSearch({ data });
    }

    let usage: any = undefined;
    try {
      usage = await assistantGetUsage();
    } catch {
      // A importação por link não deve falhar só porque o contador não carregou.
    }

    try {
      const product = await directProductFromInput(data.query);
      if (!product) {
        return {
          ok: true as const,
          results: [],
          usage,
          message:
            "Reconheci o link do Mercado Livre, mas não consegui confirmar uma oferta ativa com preço. Tente copiar novamente pelo botão Compartilhar do próprio anúncio.",
          directLink: true,
        };
      }

      return {
        ok: true as const,
        results: [product],
        usage,
        precision: {
          pool: 1,
          matched: 1,
          relaxed: false,
          relaxLevel: 0,
          filters: {},
        },
        message:
          "Produto identificado pelo link de compartilhamento do Mercado Livre. Confirme os dados abaixo e escolha o produto para continuar.",
        directLink: true,
        priceResolution: {
          requested: 1,
          resolved: 1,
          maxResults: 1,
          identifiers: {
            item_id: product.item_id,
            catalog_product_id: product.catalog_product_id,
            user_product_id: product.user_product_id,
          },
        },
      };
    } catch (error) {
      return {
        ok: true as const,
        results: [],
        usage,
        message:
          error instanceof Error
            ? `Reconheci o link do Mercado Livre, mas não consegui carregar o anúncio: ${error.message}`
            : "Reconheci o link do Mercado Livre, mas não consegui carregar o anúncio agora.",
        directLink: true,
      };
    }
  });
