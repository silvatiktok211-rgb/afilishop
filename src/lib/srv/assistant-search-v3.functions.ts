import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantGetUsage } from "@/lib/srv/assistant.functions";
import { assistantSearch as textAssistantSearch } from "@/lib/srv/assistant-search-v2.functions";
import { callML, fetchMLProduct, parseMLUrl } from "@/lib/srv/ml.functions";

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
  affiliate_url?: string;
  source_affiliate_url?: string;
  free_shipping: boolean;
  sold_quantity: number;
  rating: number | null;
  rating_count: number | null;
  seller: string | null;
  seller_id?: string | number | null;
};

type AffiliateLandingCandidate = {
  item_id: string;
  catalog_product_id: string;
  user_product_id: string;
  title: string;
  price: number;
  original_price: number | null;
  thumbnail: string;
  affiliate_url: string;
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

function shouldInspectAffiliateLanding(value: string): boolean {
  try {
    const url = new URL(value);
    if (!isMercadoLivreHost(url.hostname)) return false;
    return url.hostname.toLowerCase() === "meli.la" || /^\/social\//i.test(url.pathname);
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

function decodeHtml(value: string): string {
  return value
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#x27;|&#39;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">");
}

function stripHtml(value: string): string {
  return decodeHtml(value.replace(/<[^>]+>/g, " ")).replace(/\s+/g, " ").trim();
}

function parseMoneyLabel(value: string): number {
  const text = decodeHtml(value).toLowerCase();
  const reais = text.match(/([0-9][0-9.]*)\s*reais?/i);
  if (!reais) return 0;
  const whole = Number(reais[1].replace(/\./g, ""));
  const cents = Number(text.match(/([0-9]{1,2})\s*centavos?/i)?.[1] || 0);
  return Number.isFinite(whole) ? whole + (Number.isFinite(cents) ? cents / 100 : 0) : 0;
}

function identifiersFromAffiliateHref(href: string) {
  let itemId = "";
  let catalogId = "";
  let userProductId = "";
  const decodedHref = decodeHtml(href);

  try {
    const url = new URL(decodedHref);
    const queryCandidates = [
      url.searchParams.get("wid"),
      url.searchParams.get("item_id"),
      url.searchParams.get("pdp_filters"),
    ];
    for (const candidate of queryCandidates) {
      const normalized = normalizeMLB(candidate);
      if (normalized) {
        itemId = normalized;
        break;
      }
    }

    const path = decodeURIComponent(url.pathname);
    const directItem = path.match(/\/MLB-?(\d{6,15})(?:-|\/|$)/i);
    if (!itemId && /produto\.mercadolivre\.com\.br$/i.test(url.hostname) && directItem) {
      itemId = `MLB${directItem[1]}`;
    }

    const catalog = path.match(/\/p\/MLB-?(\d{6,15})(?:\/|$)/i);
    if (catalog) catalogId = `MLB${catalog[1]}`;

    const mlbu = path.match(/\/up\/(MLBU\d{6,18})(?:\/|$)/i);
    if (mlbu) userProductId = normalizeMLBU(mlbu[1]);
  } catch {
    // O href veio de HTML do próprio Mercado Livre; sem URL válida, ignore.
  }

  return { itemId, catalogId, userProductId };
}

async function fetchSafeMercadoLivreHtml(input: string) {
  let current = input.trim();

  for (let hop = 0; hop < 6; hop++) {
    let currentUrl: URL;
    try {
      currentUrl = new URL(current);
    } catch {
      return null;
    }
    if (!isMercadoLivreHost(currentUrl.hostname)) return null;

    const response = await fetch(current, {
      method: "GET",
      redirect: "manual",
      headers: {
        "user-agent": "Mozilla/5.0 AfiliShop/1.0",
        accept: "text/html,application/xhtml+xml",
      },
      signal: AbortSignal.timeout(9000),
    });

    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get("location");
      if (!location) return null;
      const next = new URL(location, current).toString();
      if (!isMercadoLivreHost(new URL(next).hostname)) return null;
      current = next;
      continue;
    }

    const contentType = response.headers.get("content-type") || "";
    if (!response.ok || !/text\/html|application\/xhtml/i.test(contentType)) return null;
    const html = await response.text();
    return { finalUrl: response.url || current, html };
  }

  return null;
}

function parseAffiliateLandingCandidates(html: string): AffiliateLandingCandidate[] {
  const chunks = html
    .split(/<div[^>]+class="[^"]*\bpoly-card\b[^"]*"/i)
    .slice(1);
  const found: AffiliateLandingCandidate[] = [];
  const seen = new Set<string>();

  for (const chunk of chunks) {
    const anchor = chunk.match(
      /<a\b([^>]*)class="[^"]*poly-component__title[^"]*"([^>]*)>([\s\S]*?)<\/a>/i,
    );
    if (!anchor) continue;
    const attrs = `${anchor[1]} ${anchor[2]}`;
    const rawHref = attrs.match(/\bhref="([^"]+)"/i)?.[1] || "";
    const affiliateUrl = decodeHtml(rawHref);
    if (!affiliateUrl || !/^https?:\/\//i.test(affiliateUrl)) continue;

    try {
      if (!isMercadoLivreHost(new URL(affiliateUrl).hostname)) continue;
    } catch {
      continue;
    }

    const title = stripHtml(anchor[3]);
    if (!title) continue;

    const imageTag = chunk.match(
      /<img\b([^>]*)class="[^"]*poly-component__picture[^"]*"([^>]*)\/?>/i,
    );
    const imageAttrs = imageTag ? `${imageTag[1]} ${imageTag[2]}` : "";
    const thumbnail = decodeHtml(imageAttrs.match(/\bsrc="([^"]+)"/i)?.[1] || "").replace(
      "http://",
      "https://",
    );

    const currentLabel =
      chunk.match(/aria-label="Agora:\s*([^"]+)"/i)?.[1] ||
      chunk.match(/poly-price__current[\s\S]{0,1200}?aria-label="([^"]+)"/i)?.[1] ||
      "";
    const previousLabel = chunk.match(/aria-label="Antes:\s*([^"]+)"/i)?.[1] || "";
    const price = parseMoneyLabel(currentLabel);
    const previous = parseMoneyLabel(previousLabel);
    const ids = identifiersFromAffiliateHref(affiliateUrl);
    const key = ids.itemId || ids.userProductId || ids.catalogId || affiliateUrl;
    if (!key || seen.has(key)) continue;
    seen.add(key);

    found.push({
      item_id: ids.itemId,
      catalog_product_id: ids.catalogId,
      user_product_id: ids.userProductId,
      title,
      price,
      original_price: previous > price && price > 0 ? previous : null,
      thumbnail,
      affiliate_url: affiliateUrl,
    });

    if (found.length >= 8) break;
  }

  return found;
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
  const priceFromList =
    pricesList
      .map((entry: any) => positive(entry?.amount))
      .filter((amount: number) => amount > 0)
      .sort((a: number, b: number) => a - b)[0] || 0;

  const price = firstPositive(salePrice.price, itemPrice.price, priceFromList, seedPrice.price);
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
    catalog_product_id: normalizeMLB(item?.catalog_product_id || seed?.catalog_product_id) || null,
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
    affiliate_url: seed?.affiliate_url || seed?.affiliate_link || undefined,
    source_affiliate_url: seed?.source_affiliate_url || undefined,
    free_shipping: Boolean(item?.shipping?.free_shipping ?? seed?.free_shipping),
    sold_quantity: Number(item?.sold_quantity ?? 0),
    rating: null,
    rating_count: null,
    seller: item?.seller?.nickname || (item?.seller_id ? String(item.seller_id) : null),
    seller_id: item?.seller_id ?? null,
  };
}

async function resolveBareMLBU(mlbu: string, call: MlCaller): Promise<DirectProduct | null> {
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
    const itemId = normalizeMLB(typeof entry === "string" ? entry : entry?.id || entry?.item_id);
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
    affiliate_url: /^https?:\/\//i.test(input) ? input : imported?.affiliate_link,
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
    affiliate_url: /^https?:\/\//i.test(input) ? input : imported?.affiliate_link,
    free_shipping: Boolean(imported?.free_shipping),
    sold_quantity: 0,
    rating: null,
    rating_count: null,
    seller: null,
  };
}

async function productsFromAffiliateLanding(input: string): Promise<DirectProduct[] | null> {
  if (!shouldInspectAffiliateLanding(input)) return null;

  const page = await fetchSafeMercadoLivreHtml(input).catch(() => null);
  if (!page) return null;
  if (!/\/social\//i.test(page.finalUrl) && !/home_affiliate[_-]profile/i.test(page.html)) {
    return null;
  }

  const cards = parseAffiliateLandingCandidates(page.html);
  if (!cards.length) return [];

  const resolved = await Promise.all(
    cards.slice(0, 6).map(async (card) => {
      const product = await directProductFromInput(card.affiliate_url).catch(() => null);
      if (product) {
        return {
          ...product,
          title: product.title || card.title,
          thumbnail: product.thumbnail || card.thumbnail,
          price: product.price || card.price,
          original_price: product.original_price ?? card.original_price,
          affiliate_url: card.affiliate_url,
          source_affiliate_url: input,
        } satisfies DirectProduct;
      }

      const fallbackId = card.item_id || card.catalog_product_id;
      if (!fallbackId || !card.title || !card.thumbnail || card.price <= 0) return null;
      return {
        id: fallbackId,
        item_id: card.item_id,
        user_product_id: card.user_product_id || null,
        catalog_product_id: card.catalog_product_id || null,
        title: card.title,
        price: card.price,
        original_price: card.original_price,
        thumbnail: card.thumbnail,
        permalink: card.affiliate_url,
        affiliate_url: card.affiliate_url,
        source_affiliate_url: input,
        free_shipping: false,
        sold_quantity: 0,
        rating: null,
        rating_count: null,
        seller: null,
      } satisfies DirectProduct;
    }),
  );

  const unique: DirectProduct[] = [];
  const seen = new Set<string>();
  for (const product of resolved) {
    if (!product) continue;
    const key = product.item_id || product.user_product_id || product.catalog_product_id || product.id;
    if (!key || seen.has(key)) continue;
    seen.add(key);
    unique.push(product);
    if (unique.length >= 3) break;
  }
  return unique;
}

/**
 * Busca VIP V3:
 * 1) Link/ID do Mercado Livre é resolvido diretamente, sem passar pela IA textual.
 * 2) meli.la que abre uma vitrine social extrai até 3 produtos afiliados da própria página.
 * 3) O item MLB confirma o preço em /sale_price e preserva MLBU/catalog_product_id.
 * 4) Texto comum continua no motor V2, que retorna até 3 ofertas com preço.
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
      const landingProducts = await productsFromAffiliateLanding(data.query);
      if (landingProducts) {
        if (!landingProducts.length) {
          return {
            ok: true as const,
            results: [],
            usage,
            message:
              "Reconheci sua vitrine de afiliado do Mercado Livre, mas não consegui extrair um produto publicável agora. Abra o produto desejado dentro dessa vitrine e copie o link dele.",
            directLink: true,
            affiliateLanding: true,
          };
        }

        return {
          ok: true as const,
          results: landingProducts,
          usage,
          precision: {
            pool: landingProducts.length,
            matched: landingProducts.length,
            relaxed: false,
            relaxLevel: 0,
            filters: {},
          },
          message:
            "Esse link abre uma vitrine de afiliado. Encontrei estas opções nela; escolha o produto certo e o link afiliado específico será usado no botão Comprar.",
          directLink: true,
          affiliateLanding: true,
          sourceAffiliateUrl: data.query,
          priceResolution: {
            requested: landingProducts.length,
            resolved: landingProducts.filter((product) => product.price > 0).length,
            maxResults: 3,
          },
        };
      }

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
          "Produto identificado pelo link do Mercado Livre. O mesmo link afiliado será reaproveitado na publicação.",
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
