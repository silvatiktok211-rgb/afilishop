import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantSearch as previousAssistantSearch } from "@/lib/srv/assistant-search-v4.functions";
import { callML } from "@/lib/srv/ml.functions";
import { lexicalOverlap, norm } from "@/lib/srv/search-engine.server";

type SearchProduct = {
  id: string;
  item_id?: string | null;
  catalog_product_id?: string | null;
  user_product_id?: string | null;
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
  domain_id?: string | null;
  category_id?: string | null;
  attributes?: Array<{ id?: string; name?: string; value_name?: string | null }>;
};

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

function normalizeMLBU(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLBU\d{6,18}/)?.[0] || "";
}

function upgradeImage(value: unknown): string {
  return String(value || "")
    .replace("http://", "https://")
    .replace(/-I\.(jpg|jpeg|png|webp)$/i, "-O.$1");
}

function priceFromPayload(payload: any): { price: number; original_price: number | null } {
  if (!payload || typeof payload !== "object") return { price: 0, original_price: null };

  const direct = [
    payload?.amount,
    payload?.price,
    payload?.current_price,
    payload?.base_price,
    payload?.sale_price?.amount,
    payload?.sale_price?.price,
    payload?.price_range?.min?.amount,
    payload?.price_range?.minimum_price,
    payload?.minimum_price,
  ]
    .map(positive)
    .find((value) => value > 0) || 0;

  let price = direct;
  let original = positive(
    payload?.regular_amount ??
      payload?.original_price ??
      payload?.sale_price?.regular_amount,
  );

  const prices = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];

  if (!price && prices.length) {
    const valid = prices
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
    if (valid[0]) {
      price = valid[0].price;
      if (!original && valid[0].regular > price) original = valid[0].regular;
    }
  }

  return {
    price,
    original_price: original > price ? original : null,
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

function attributeText(product: any): string {
  const attrs = Array.isArray(product?.attributes) ? product.attributes : [];
  return attrs
    .map((attribute: any) => `${attribute?.name || ""} ${attribute?.value_name || ""}`)
    .join(" ");
}

async function discoverOfficialDomain(query: string): Promise<string | null> {
  try {
    const response = await callML(
      `/sites/MLB/domain_discovery/search?q=${encodeURIComponent(query)}`,
      { signal: AbortSignal.timeout(7000) },
    );
    const json = await readJson(response);
    if (!Array.isArray(json)) return null;
    const first = json.find((entry: any) => /^MLB-[A-Z0-9_]+$/i.test(String(entry?.domain_id || "")));
    return first?.domain_id ? String(first.domain_id) : null;
  } catch {
    return null;
  }
}

function normalizeCatalogProduct(product: any, expectedDomain: string): SearchProduct | null {
  const id = normalizeMLB(product?.catalog_product_id || product?.id);
  const title = String(product?.name || product?.title || "").trim();
  const pictures = Array.isArray(product?.pictures) ? product.pictures : [];
  const thumbnail = upgradeImage(
    product?.main_picture?.secure_url ||
      product?.main_picture?.url ||
      pictures[0]?.secure_url ||
      pictures[0]?.url,
  );
  const domainId = String(product?.domain_id || "");
  if (!id || !title || !thumbnail || domainId !== expectedDomain) return null;
  const priceInfo = priceFromPayload(product);

  return {
    id,
    item_id: null,
    catalog_product_id: id,
    user_product_id: normalizeMLBU(product?.user_product_id) || null,
    title,
    description: String(product?.short_description?.content || attributeText(product) || ""),
    price: priceInfo.price,
    original_price: priceInfo.original_price,
    thumbnail,
    permalink: `https://www.mercadolivre.com.br/p/${id}`,
    free_shipping: Boolean(product?.shipping?.free_shipping),
    sold_quantity: Number(product?.sold_quantity || 0),
    rating: product?.reviews?.rating_average ?? null,
    rating_count: product?.reviews?.total ?? null,
    seller: null,
    domain_id: domainId,
    category_id: product?.category_id ?? null,
    attributes: Array.isArray(product?.attributes) ? product.attributes : [],
  };
}

async function enrichCatalogOffer(product: SearchProduct): Promise<SearchProduct> {
  const catalogId = normalizeMLB(product.catalog_product_id || product.id);
  if (!catalogId) return product;

  try {
    const response = await callML(`/products/${catalogId}/items?limit=20`, {
      signal: AbortSignal.timeout(8000),
    });
    const payload = await readJson(response);
    const list = Array.isArray(payload)
      ? payload
      : Array.isArray(payload?.results)
        ? payload.results
        : Array.isArray(payload?.items)
          ? payload.items
          : [];

    const candidates = list
      .map((offer: any) => ({
        offer,
        itemId: normalizeMLB(typeof offer === "string" ? offer : offer?.item_id || offer?.id),
      }))
      .filter((entry: any) => Boolean(entry.itemId))
      .slice(0, 6);

    const resolved = await Promise.all(
      candidates.map(async ({ offer, itemId }: any) => {
        const [saleResponse, pricesResponse, itemResponse] = await Promise.all([
          callML(`/items/${itemId}/sale_price?context=channel_marketplace`, {
            signal: AbortSignal.timeout(7000),
          }).then(readJson).catch(() => null),
          callML(`/items/${itemId}/prices`, {
            signal: AbortSignal.timeout(7000),
          }).then(readJson).catch(() => null),
          callML(`/items/${itemId}`, {
            signal: AbortSignal.timeout(7000),
          }).then(readJson).catch(() => null),
        ]);

        const saleInfo = priceFromPayload(saleResponse);
        const pricesInfo = priceFromPayload(pricesResponse);
        const itemInfo = priceFromPayload(itemResponse);
        const offerInfo = priceFromPayload(offer);
        const info =
          saleInfo.price > 0
            ? saleInfo
            : pricesInfo.price > 0
              ? pricesInfo
              : itemInfo.price > 0
                ? itemInfo
                : offerInfo;

        if (info.price <= 0) return null;
        return { offer, itemId, itemResponse, info };
      }),
    );

    const best = resolved
      .filter((entry): entry is any => Boolean(entry && entry.info.price > 0))
      .sort((a, b) => a.info.price - b.info.price)[0];

    if (!best) return product;

    return {
      ...product,
      id: best.itemId,
      item_id: best.itemId,
      catalog_product_id: catalogId,
      user_product_id:
        normalizeMLBU(best.itemResponse?.user_product_id || best.offer?.user_product_id) ||
        product.user_product_id ||
        null,
      price: best.info.price,
      original_price: best.info.original_price ?? product.original_price,
      permalink: String(
        best.itemResponse?.permalink || best.offer?.permalink || product.permalink,
      ).replace("http://", "https://"),
      free_shipping: Boolean(
        best.itemResponse?.shipping?.free_shipping ??
          best.offer?.shipping?.free_shipping ??
          product.free_shipping,
      ),
      seller_id: best.itemResponse?.seller_id ?? best.offer?.seller_id ?? null,
      seller:
        best.itemResponse?.seller?.nickname ?? best.offer?.seller?.nickname ?? product.seller,
    };
  } catch {
    return product;
  }
}

async function officialDomainFallback(query: string): Promise<SearchProduct[]> {
  const domainId = await discoverOfficialDomain(query);
  if (!domainId) return [];

  try {
    const response = await callML(
      `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(query)}&limit=50&domain_id=${encodeURIComponent(domainId)}`,
      { signal: AbortSignal.timeout(12000) },
    );
    const json = await readJson(response);
    const rows = Array.isArray(json?.results) ? json.results : [];

    const ranked = rows
      .map((row: any) => {
        const product = normalizeCatalogProduct(row, domainId);
        if (!product) return null;
        const full = `${product.title} ${attributeText(row)}`;
        const overlap = lexicalOverlap(full, query);
        const titleNorm = norm(product.title);
        const queryFirst = norm(query).split(" ").find((token) => token.length > 2) || "";
        const headHit = queryFirst && titleNorm.includes(queryFirst) ? 1 : 0;
        return {
          product,
          score:
            overlap * 10000 +
            headHit * 2000 +
            Math.min(300, Math.log10(Math.max(1, product.sold_quantity)) * 90) +
            (product.rating ? Number(product.rating) * 40 : 0),
          overlap,
        };
      })
      .filter((entry: any) => entry && entry.overlap > 0)
      .sort((a: any, b: any) => b.score - a.score);

    const unique: SearchProduct[] = [];
    const seen = new Set<string>();
    for (const entry of ranked) {
      const product = entry.product as SearchProduct;
      const key = normalizeMLB(product.catalog_product_id || product.id);
      if (!key || seen.has(key)) continue;
      seen.add(key);
      unique.push(product);
      if (unique.length >= 8) break;
    }

    const enriched = await Promise.all(unique.map(enrichCatalogOffer));
    return enriched.filter((product) => product.price > 0).slice(0, 3);
  } catch {
    return [];
  }
}

/**
 * Busca VIP V5
 *
 * Mantém V4/V3/V2 como caminho principal. Só entra aqui quando uma busca textual
 * válida recebeu candidatos da API, mas o filtro rígido zerou o resultado.
 * Nesse caso usamos exclusivamente o domínio oficial descoberto pelo próprio ML,
 * ranqueamos por similaridade lexical e devolvemos até 3 produtos do domínio certo.
 * Não há nova cobrança de busca: o contador já foi consumido pelo caminho principal.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) =>
    z.object({
      query: z.string().trim().min(2).max(2048),
      expand: z.boolean().optional(),
    }).parse(data),
  )
  .handler(async ({ data }) => {
    const base: any = await previousAssistantSearch({ data });

    if (
      !base?.ok ||
      base?.directLink ||
      (Array.isArray(base?.results) && base.results.length > 0)
    ) {
      return base;
    }

    const fallback = await officialDomainFallback(data.query);
    if (!fallback.length) return base;

    const pricedCount = fallback.filter((product) => product.price > 0).length;
    const message =
      pricedCount === fallback.length
        ? `Encontrei ${fallback.length} produto(s) no domínio oficial do Mercado Livre e confirmei os preços disponíveis.`
        : `Encontrei ${fallback.length} produto(s) corretos no domínio oficial do Mercado Livre. ${pricedCount} já vieram com preço confirmado; os demais serão confirmados quando você escolher.`;

    return {
      ...base,
      results: fallback,
      message,
      precision: {
        ...(base?.precision || {}),
        matched: fallback.length,
        officialDomainFallback: true,
      },
      priceResolution: {
        requested: Math.min(8, fallback.length),
        resolved: pricedCount,
        maxResults: 3,
        strategy: "official_domain_rescue",
      },
    };
  });
