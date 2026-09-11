const ML_API = "https://api.mercadolibre.com";

const ML_HOST_RE =
  /(^|\.)(mercadolivre\.com|mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|mercadolibre\.com\.br|meli\.la|mercadolivre\.com\.[a-z]{2,3})$/i;

/** Extrai a primeira URL do Mercado Livre presente em um texto colado pelo usuário. */
export function extractMercadoLivreUrl(value: string): string {
  const text = String(value || "");
  const matches = text.match(/https?:\/\/[^\s<>"')]+/gi) || [];
  for (const raw of matches) {
    const cleaned = raw.replace(/[.,;:!?]+$/, "");
    if (isSafeMercadoLivreUrl(cleaned)) return cleaned;
  }
  return "";
}

export type VipResolvedProduct = {
  itemId: string;
  catalogProductId: string | null;
  userProductId: string | null;
  title: string;
  description: string;
  price: number;
  originalPrice: number | null;
  currency: string;
  thumbnail: string;
  images: string[];
  sourceUrl: string;
  categoryId: string | null;
  available: boolean;
  availableQuantity: number;
  freeShipping: boolean;
  soldQuantity: number;
  seller: string | null;
  sellerId: string | number | null;
  attributes: Array<{ id?: string; name: string; value: string }>;
  ratingAverage: number | null;
  ratingCount: number | null;
  priceVerified: boolean;
  resolvedAt: string;
};

type LinkResolution = {
  finalUrl: string;
  html: string;
  itemId: string;
  catalogId: string;
  userProductId: string;
  seed: Record<string, any>;
};

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

export function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

export function normalizeMLBU(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLBU\d{4,18}/)?.[0] || "";
}

export function isSafeMercadoLivreUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (url.protocol === "https:" || url.protocol === "http:") && ML_HOST_RE.test(url.hostname);
  } catch {
    return false;
  }
}

export function isDirectMercadoLivreInput(value: string): boolean {
  const input = value.trim();
  if (/^(?:MLB-?\d{6,15}|MLBU\d{4,18})$/i.test(input)) return true;
  if (isSafeMercadoLivreUrl(input)) return true;
  return Boolean(extractMercadoLivreUrl(input));
}

async function readJson(response: Response): Promise<any | null> {
  if (!response.ok) return null;
  try {
    return await response.json();
  } catch {
    return null;
  }
}

/**
 * Faz leitura pública primeiro. Se um endpoint exigir OAuth e o ambiente tiver
 * service role configurada, reutiliza o callML existente como fallback.
 * No Preview sem service role nunca tenta construir o client admin.
 */
async function mlRequest(path: string, init: RequestInit = {}): Promise<Response> {
  const requestInit: RequestInit = {
    ...init,
    signal: init.signal || AbortSignal.timeout(10_000),
    headers: { Accept: "application/json", ...(init.headers || {}) },
  };

  let publicResponse: Response;
  try {
    publicResponse = await fetch(`${ML_API}${path}`, requestInit);
  } catch {
    return new Response(null, { status: 599 });
  }

  if (publicResponse.ok || ![401, 403].includes(publicResponse.status)) {
    return publicResponse;
  }

  if (process.env.SUPABASE_URL && process.env.SUPABASE_SERVICE_ROLE_KEY) {
    try {
      const { callML } = await import("@/lib/srv/ml.functions");
      return await callML(path, init);
    } catch {
      // Mantém a resposta pública original quando OAuth/configuração não estiver disponível.
    }
  }

  return publicResponse;
}

async function mlJson(path: string): Promise<any | null> {
  return mlRequest(path).then(readJson).catch(() => null);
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

function metaContent(html: string, key: string): string {
  const escaped = key.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const patterns = [
    new RegExp(`<meta[^>]+(?:property|name)=["']${escaped}["'][^>]+content=["']([^"']+)["']`, "i"),
    new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${escaped}["']`, "i"),
  ];
  for (const pattern of patterns) {
    const match = html.match(pattern);
    if (match?.[1]) return decodeHtml(match[1]).trim();
  }
  return "";
}

function parseMoneyLabel(value: string): number {
  const text = decodeHtml(value).toLowerCase();
  const reais = text.match(/([0-9][0-9.]*)\s*reais?/i);
  if (!reais) return 0;
  const whole = Number(reais[1].replace(/\./g, ""));
  const cents = Number(text.match(/([0-9]{1,2})\s*centavos?/i)?.[1] || 0);
  return Number.isFinite(whole) ? whole + (Number.isFinite(cents) ? cents / 100 : 0) : 0;
}

function pageSeed(html: string, finalUrl: string): Record<string, any> {
  const title = metaContent(html, "og:title") || stripHtml(html.match(/<title[^>]*>([\s\S]*?)<\/title>/i)?.[1] || "");
  const description = metaContent(html, "og:description") || metaContent(html, "description");
  const image = metaContent(html, "og:image");
  const priceMeta = positive(metaContent(html, "product:price:amount"));
  const currentLabel = html.match(/aria-label=["']Agora:\s*([^"']+)["']/i)?.[1] || "";
  const previousLabel = html.match(/aria-label=["']Antes:\s*([^"']+)["']/i)?.[1] || "";
  const price = priceMeta || parseMoneyLabel(currentLabel);
  const originalPrice = parseMoneyLabel(previousLabel);
  return {
    title,
    description,
    thumbnail: image,
    images: image ? [image] : [],
    price,
    original_price: originalPrice > price && price > 0 ? originalPrice : null,
    permalink: finalUrl,
  };
}

function idsFromUrlAndHtml(value: string, html = "") {
  let itemId = "";
  let catalogId = "";
  let userProductId = "";

  try {
    const url = new URL(value);
    const candidates = [
      url.searchParams.get("wid"),
      url.searchParams.get("item_id"),
      url.searchParams.get("pdp_filters"),
    ];
    for (const candidate of candidates) {
      const id = normalizeMLB(candidate);
      if (id) { itemId = id; break; }
    }

    const path = decodeURIComponent(url.pathname);
    const direct = path.match(/\/MLB-?(\d{6,15})(?:-|\/|$)/i);
    if (!itemId && /produto\.mercadolivre\.com\.br$/i.test(url.hostname) && direct) {
      itemId = `MLB${direct[1]}`;
    }
    const catalog = path.match(/\/p\/MLB-?(\d{6,15})(?:\/|$)/i);
    if (catalog) catalogId = `MLB${catalog[1]}`;
    const mlbu = path.match(/\/up\/(MLBU\d{4,18})(?:\/|$)/i);
    if (mlbu) userProductId = normalizeMLBU(mlbu[1]);
  } catch {}

  if (!itemId && html) {
    const wid = html.match(/(?:"|&quot;)(?:item_id|itemId|wid)(?:"|&quot;)\s*[:=]\s*(?:"|&quot;)(MLB-?\d{6,15})/i)?.[1];
    itemId = normalizeMLB(wid);
  }
  if (!catalogId && html) {
    const catalog = html.match(/\/p\/(MLB-?\d{6,15})(?:[/?#"'])/i)?.[1];
    catalogId = normalizeMLB(catalog);
  }
  if (!userProductId && html) {
    const mlbu = html.match(/\b(MLBU\d{4,18})\b/i)?.[1];
    userProductId = normalizeMLBU(mlbu);
  }

  return { itemId, catalogId, userProductId };
}

/**
 * Links do Mercado Livre frequentemente passam por uma parede de verificação
 * (`/gz/account-verification?go=<url real>`). Quando isso acontece a URL real
 * do produto fica no parâmetro `go` e precisa ser recuperada, caso contrário o
 * link de compartilhamento perde completamente o ID do anúncio.
 */
export function unwrapVerificationUrl(value: string): string {
  try {
    const url = new URL(value);
    if (!/account-verification|\/gz\/|\/login|noindex/i.test(url.pathname)) return value;
    const go = url.searchParams.get("go") || url.searchParams.get("go_to") || url.searchParams.get("redirect");
    if (!go) return value;
    const target = new URL(go, value).toString();
    return isSafeMercadoLivreUrl(target) ? target : value;
  } catch {
    return value;
  }
}

function isVerificationUrl(value: string): boolean {
  try {
    return /account-verification|\/gz\//i.test(new URL(value).pathname);
  } catch {
    return false;
  }
}

/**
 * Segue os redirecionamentos de um link curto/compartilhado (`/sec/`, `meli.la`)
 * até a URL canônica do produto, sem depender de HTML (que o ML bloqueia).
 */
export async function resolveShareUrl(input: string): Promise<string> {
  let current = input.trim();
  if (!isSafeMercadoLivreUrl(current)) return "";
  let best = current;

  for (let hop = 0; hop < 6; hop++) {
    let response: Response;
    try {
      response = await fetch(current, {
        method: "GET",
        redirect: "manual",
        headers: {
          accept: "text/html,application/xhtml+xml",
          "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
        },
        signal: AbortSignal.timeout(10_000),
      });
    } catch {
      break;
    }

    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get("location");
      if (!location) break;
      let next: string;
      try { next = new URL(location, current).toString(); } catch { break; }
      const unwrapped = unwrapVerificationUrl(next);
      if (!isSafeMercadoLivreUrl(unwrapped)) break;
      current = unwrapped;
      if (!isVerificationUrl(current)) best = current;
      if (unwrapped !== next) break; // já recuperamos a URL real do produto
      continue;
    }
    break;
  }

  return isVerificationUrl(best) ? unwrapVerificationUrl(best) : best;
}

async function resolveLink(input: string): Promise<LinkResolution | null> {
  let current = input.trim();
  if (!isSafeMercadoLivreUrl(current)) return null;

  let html = "";
  for (let hop = 0; hop < 6; hop++) {
    let url: URL;
    try { url = new URL(current); } catch { return null; }
    if (!ML_HOST_RE.test(url.hostname)) return null;

    try {
      const response = await fetch(current, {
        method: "GET",
        redirect: "manual",
        headers: {
          accept: "text/html,application/xhtml+xml",
          "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
        },
        signal: AbortSignal.timeout(10_000),
      });

      if (response.status >= 300 && response.status < 400) {
        const location = response.headers.get("location");
        if (!location) break;
        const next = unwrapVerificationUrl(new URL(location, current).toString());
        if (!isSafeMercadoLivreUrl(next) || isVerificationUrl(next)) break;
        current = next;
        continue;
      }

      const type = response.headers.get("content-type") || "";
      if (response.ok && /text\/html|application\/xhtml/i.test(type)) {
        html = await response.text();
        if (response.url && !isVerificationUrl(response.url)) current = response.url;
      }
      break;
    } catch {
      break;
    }
  }

  const canonical = html.match(/<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']/i)?.[1];
  if (canonical && isSafeMercadoLivreUrl(decodeHtml(canonical))) current = decodeHtml(canonical);
  const ids = idsFromUrlAndHtml(current, html);
  return { finalUrl: current, html, ...ids, seed: pageSeed(html, current) };
}


function priceFromPayload(payload: any): { price: number; originalPrice: number | null; currency: string } {
  if (!payload || typeof payload !== "object") return { price: 0, originalPrice: null, currency: "BRL" };
  const price = positive(payload.amount ?? payload.price ?? payload.current_price ?? payload.sale_price?.amount);
  const original = positive(payload.regular_amount ?? payload.original_price ?? payload.sale_price?.regular_amount);
  return {
    price,
    originalPrice: original > price ? original : null,
    currency: String(payload.currency_id || payload.currency || "BRL"),
  };
}

function priceFromPrices(payload: any) {
  const list = Array.isArray(payload?.prices) ? payload.prices : Array.isArray(payload) ? payload : [];
  const marketplace = list.filter((entry: any) => {
    const restrictions = entry?.conditions?.context_restrictions;
    if (!Array.isArray(restrictions) || restrictions.length === 0) return true;
    return restrictions.includes("channel_marketplace") && !restrictions.some((x: string) => /^buyer_loyalty_/i.test(x));
  });
  const pool = marketplace.length ? marketplace : list;
  const rows = pool
    .map((entry: any) => ({
      type: String(entry?.type || ""),
      amount: positive(entry?.amount),
      regular: positive(entry?.regular_amount),
      currency: String(entry?.currency_id || "BRL"),
    }))
    .filter((entry: any) => entry.amount > 0);
  const promotion = rows.find((entry: any) => entry.type === "promotion");
  const standard = rows.find((entry: any) => entry.type === "standard");
  const selected = promotion || standard || rows.sort((a: any, b: any) => a.amount - b.amount)[0];
  if (!selected) return { price: 0, originalPrice: null as number | null, currency: "BRL" };
  const original = selected.regular > selected.amount
    ? selected.regular
    : standard && standard.amount > selected.amount
      ? standard.amount
      : null;
  return { price: selected.amount, originalPrice: original, currency: selected.currency };
}

function imageList(item: any, seed: any): string[] {
  const source = [
    ...(Array.isArray(item?.pictures) ? item.pictures.map((p: any) => p?.secure_url || p?.url) : []),
    ...(Array.isArray(seed?.images) ? seed.images : []),
    seed?.thumbnail,
  ];
  return Array.from(new Set(source.map((x) => String(x || "").replace("http://", "https://")).filter(Boolean))).slice(0, 12);
}

function attributeList(item: any): Array<{ id?: string; name: string; value: string }> {
  const attrs = Array.isArray(item?.attributes) ? item.attributes : [];
  return attrs
    .map((a: any) => ({ id: a?.id ? String(a.id) : undefined, name: String(a?.name || ""), value: String(a?.value_name ?? a?.value ?? "") }))
    .filter((a: any) => a.name && a.value)
    .slice(0, 30);
}

function descriptionFromAttributes(attrs: Array<{ name: string; value: string }>) {
  return attrs.slice(0, 12).map((a) => `${a.name}: ${a.value}`).join(" • ");
}

export async function resolveItem(itemId: string, seed: Record<string, any> = {}): Promise<VipResolvedProduct | null> {
  const id = normalizeMLB(itemId);
  if (!id) return null;

  const [sale, prices, item, descriptionPayload] = await Promise.all([
    mlJson(`/items/${id}/sale_price?context=channel_marketplace`),
    mlJson(`/items/${id}/prices`),
    mlJson(`/items/${id}`),
    mlJson(`/items/${id}/description`),
  ]);

  const salePrice = priceFromPayload(sale);
  const pricesPrice = priceFromPrices(prices);
  const seedPrice = priceFromPayload(seed);
  const itemPrice = priceFromPayload(item);

  const price = salePrice.price || pricesPrice.price || seedPrice.price || itemPrice.price;
  const originalPrice =
    (salePrice.originalPrice && salePrice.originalPrice > price ? salePrice.originalPrice : null) ||
    (pricesPrice.originalPrice && pricesPrice.originalPrice > price ? pricesPrice.originalPrice : null) ||
    (seedPrice.originalPrice && seedPrice.originalPrice > price ? seedPrice.originalPrice : null) ||
    (itemPrice.originalPrice && itemPrice.originalPrice > price ? itemPrice.originalPrice : null);

  const images = imageList(item, seed);
  const attrs = attributeList(item);
  const description = String(
    descriptionPayload?.plain_text || descriptionPayload?.text || seed?.description || descriptionFromAttributes(attrs) || "",
  ).slice(0, 5000);
  const title = String(item?.title || seed?.title || "").trim();

  if (!title || price <= 0 || images.length === 0) return null;

  const thumbnail = String(item?.secure_thumbnail || item?.thumbnail || seed?.thumbnail || images[0]).replace("http://", "https://");
  const availableQuantity = Math.max(0, Number(item?.available_quantity ?? seed?.available_quantity ?? 1));
  const status = String(item?.status || seed?.status || "active");

  return {
    itemId: id,
    catalogProductId: normalizeMLB(item?.catalog_product_id || seed?.catalog_product_id) || null,
    userProductId: normalizeMLBU(item?.user_product_id || seed?.user_product_id) || null,
    title,
    description,
    price,
    originalPrice,
    currency: salePrice.price ? salePrice.currency : pricesPrice.price ? pricesPrice.currency : seedPrice.price ? seedPrice.currency : itemPrice.currency,
    thumbnail,
    images,
    sourceUrl: String(item?.permalink || seed?.permalink || `https://produto.mercadolivre.com.br/${id.replace(/^MLB/, "MLB-")}`).replace("http://", "https://"),
    categoryId: item?.category_id ? String(item.category_id) : seed?.category_id ? String(seed.category_id) : null,
    available: status === "active" && availableQuantity > 0,
    availableQuantity,
    freeShipping: Boolean(item?.shipping?.free_shipping ?? seed?.free_shipping),
    soldQuantity: Math.max(0, Number(item?.sold_quantity ?? seed?.sold_quantity ?? 0)),
    seller: item?.seller?.nickname || seed?.seller?.nickname || seed?.seller || null,
    sellerId: item?.seller_id ?? seed?.seller_id ?? null,
    attributes: attrs,
    ratingAverage: positive(seed?.rating) || null,
    ratingCount: positive(seed?.rating_count) || null,
    priceVerified: Boolean(salePrice.price || pricesPrice.price),
    resolvedAt: new Date().toISOString(),
  };
}

/**
 * Constrói o produto usando apenas dados do catálogo (`/products/{id}` +
 * `/products/{id}/items`). Necessário porque `/items/{id}` pode ser bloqueado
 * (403 access_denied) pela aplicação conectada ao Mercado Livre.
 */
function productFromCatalogOffer(
  product: any,
  offer: any,
  catalogId: string,
  seed: Record<string, any>,
): VipResolvedProduct | null {
  const itemId = normalizeMLB(offer?.item_id || offer?.id);
  const price = positive(offer?.price);
  const title = String(product?.name || seed?.title || "").trim();
  const images = Array.from(
    new Set(
      [
        ...(Array.isArray(product?.pictures) ? product.pictures.map((p: any) => p?.secure_url || p?.url) : []),
        ...(Array.isArray(seed?.images) ? seed.images : []),
        seed?.thumbnail,
      ]
        .map((x) => String(x || "").replace("http://", "https://"))
        .filter(Boolean),
    ),
  ).slice(0, 12);

  if (!itemId || !title || price <= 0 || images.length === 0) return null;

  const attrs = attributeList(product);
  const original = positive(offer?.original_price);
  const description = String(
    product?.short_description?.content || seed?.description || descriptionFromAttributes(attrs) || "",
  ).slice(0, 5000);

  return {
    itemId,
    catalogProductId: catalogId,
    userProductId: normalizeMLBU(offer?.user_product_id) || null,
    title,
    description,
    price,
    originalPrice: original > price ? original : null,
    currency: String(offer?.currency_id || "BRL"),
    thumbnail: images[0],
    images,
    sourceUrl: String(
      seed?.permalink || product?.permalink || `https://produto.mercadolivre.com.br/${itemId.replace(/^MLB/, "MLB-")}`,
    ).replace("http://", "https://"),
    categoryId: offer?.category_id ? String(offer.category_id) : seed?.category_id ? String(seed.category_id) : null,
    available: true,
    availableQuantity: Math.max(1, Number(offer?.available_quantity ?? 1)),
    freeShipping: Boolean(offer?.shipping?.free_shipping),
    soldQuantity: Math.max(0, Number(offer?.sold_quantity ?? seed?.sold_quantity ?? 0)),
    seller: seed?.seller?.nickname || seed?.seller || null,
    sellerId: offer?.seller_id ?? seed?.seller_id ?? null,
    attributes: attrs,
    ratingAverage: positive(seed?.rating) || null,
    ratingCount: positive(seed?.rating_count) || null,
    priceVerified: true,
    resolvedAt: new Date().toISOString(),
  };
}

export async function resolveCatalog(catalogId: string, seed: Record<string, any> = {}): Promise<VipResolvedProduct | null> {
  const id = normalizeMLB(catalogId);
  if (!id) return null;
  const [product, offersPayload] = await Promise.all([
    mlJson(`/products/${id}`),
    mlJson(`/products/${id}/items?limit=20`),
  ]);
  const list = Array.isArray(offersPayload)
    ? offersPayload
    : Array.isArray(offersPayload?.results)
      ? offersPayload.results
      : Array.isArray(offersPayload?.items)
        ? offersPayload.items
        : [];

  const baseSeed = {
    ...seed,
    title: product?.name || seed?.title,
    description: product?.short_description?.content || seed?.description,
    thumbnail: product?.main_picture?.secure_url || product?.main_picture?.url || seed?.thumbnail,
    images: Array.isArray(product?.pictures) ? product.pictures.map((p: any) => p?.secure_url || p?.url).filter(Boolean) : seed?.images,
    catalog_product_id: id,
    category_id: product?.category_id || seed?.category_id,
  };

  const ids: Array<{ id: string; offer: any }> = [];
  const winner = normalizeMLB(product?.buy_box_winner?.item_id || product?.buy_box_winner?.id);
  if (winner) ids.push({ id: winner, offer: product?.buy_box_winner });
  for (const offer of list) {
    const itemId = normalizeMLB(typeof offer === "string" ? offer : offer?.item_id || offer?.id);
    if (itemId && !ids.some((x) => x.id === itemId)) ids.push({ id: itemId, offer });
    if (ids.length >= 8) break;
  }

  const resolved = await Promise.all(
    ids.map(({ id: itemId, offer }) => resolveItem(itemId, { ...baseSeed, ...(typeof offer === "object" ? offer : {}) })),
  );
  const valid = resolved.filter((p): p is VipResolvedProduct => Boolean(p && p.available && p.price > 0));
  valid.sort((a, b) => {
    if (a.priceVerified !== b.priceVerified) return a.priceVerified ? -1 : 1;
    return a.price - b.price;
  });
  if (valid[0]) return valid[0];

  // Fallback sem /items: usa as ofertas do próprio catálogo.
  const offers = list
    .filter((offer: any) => typeof offer === "object" && positive(offer?.price) > 0)
    .sort((a: any, b: any) => {
      const shipping = Number(Boolean(b?.shipping?.free_shipping)) - Number(Boolean(a?.shipping?.free_shipping));
      if (shipping !== 0) return shipping;
      return positive(a?.price) - positive(b?.price);
    });
  const preferred = winner
    ? offers.find((offer: any) => normalizeMLB(offer?.item_id || offer?.id) === winner) || offers[0]
    : offers[0];
  if (!preferred) return null;
  return productFromCatalogOffer(product, preferred, id, baseSeed);
}

/** Encontra o catálogo correspondente a um título de anúncio (usado quando `/items` é bloqueado). */
export async function resolveCatalogByTitle(
  title: string,
  seed: Record<string, any> = {},
  expectedItemId = "",
): Promise<VipResolvedProduct | null> {
  const query = String(title || "").trim().slice(0, 200);
  if (tokens(query).length < 2) return null;
  const wanted = normalizeMLB(expectedItemId);
  const data = await mlJson(`/products/search?status=active&site_id=MLB&q=${encodeURIComponent(query)}&limit=${wanted ? 20 : 10}`);
  const rows = Array.isArray(data?.results) ? data.results : [];
  const ranked = rows
    .map((row: any) => ({ row, score: relevance(String(row?.name || ""), query) }))
    .filter((x: any) => x.score >= (wanted ? 35 : 45))
    .sort((a: any, b: any) => b.score - a.score)
    .slice(0, wanted ? 14 : 3);

  console.log("DBG ranked",JSON.stringify(ranked.map((x:any)=>[x.row?.id,x.score])));
  if (wanted) {
    // Só aceita o catálogo que realmente contém o anúncio do link do usuário,
    // para nunca mostrar preço de outro produto.
    const candidates = await Promise.all(
      ranked.map(async ({ row }: any) => {
        const catalogId = normalizeMLB(row?.id || row?.catalog_product_id);
        if (!catalogId) return null;
        const offersPayload = await mlJson(`/products/${catalogId}/items?limit=50`);
        const list = Array.isArray(offersPayload?.results) ? offersPayload.results : [];
        console.log("DBG off",catalogId,list.length);
        const offer = list.find((entry: any) => normalizeMLB(entry?.item_id || entry?.id) === wanted);
        return offer ? { catalogId, offer } : null;
      }),
    );
    console.log("DBG cands",JSON.stringify(candidates.map(c=>c&&c.catalogId)));
    const hit = candidates.find(Boolean) as { catalogId: string; offer: any } | undefined;
    if (!hit) return null;
    const product = await mlJson(`/products/${hit.catalogId}`);
    return productFromCatalogOffer(product, hit.offer, hit.catalogId, {
      ...seed,
      images: Array.isArray(product?.pictures)
        ? product.pictures.map((p: any) => p?.secure_url || p?.url).filter(Boolean)
        : seed?.images,
    });
  }

  for (const { row } of ranked) {
    const catalogId = normalizeMLB(row?.id || row?.catalog_product_id);
    if (!catalogId) continue;
    const product = await resolveCatalog(catalogId, seed);
    if (product) return product;
  }
  return null;
}

/** Título aproximado a partir do slug da URL (`/MLB-123-fone-bluetooth-_JM`). */
function titleFromUrl(url: string): string {
  try {
    const path = decodeURIComponent(new URL(url).pathname);
    const slug = path
      .replace(/_JM.*$/i, "")
      .replace(/\/p\/MLB-?\d+/i, "")
      .replace(/MLB-?\d{6,15}/gi, "")
      .split("/")
      .filter(Boolean)
      .pop() || "";
    return slug.replace(/[-_]+/g, " ").trim();
  } catch {
    return "";
  }
}

export async function resolveUserProduct(userProductId: string, seed: Record<string, any> = {}): Promise<VipResolvedProduct | null> {
  const id = normalizeMLBU(userProductId);
  if (!id) return null;
  const detail = await mlJson(`/user-products/${id}`);
  const sellerId = String(detail?.seller_id || detail?.user_id || seed?.seller_id || "").replace(/\D/g, "");
  if (!sellerId) return null;
  const search = await mlJson(`/users/${sellerId}/items/search?user_product_id=${encodeURIComponent(id)}&limit=20`);
  const rows = Array.isArray(search?.results) ? search.results : [];
  const products = await Promise.all(
    rows.slice(0, 8).map((row: any) => resolveItem(typeof row === "string" ? row : row?.id || row?.item_id, {
      ...seed,
      title: detail?.name || detail?.family_name || seed?.title,
      user_product_id: id,
      seller_id: sellerId,
    })),
  );
  const valid = products.filter((p): p is VipResolvedProduct => Boolean(p && p.available && p.price > 0));
  valid.sort((a, b) => {
    if (a.priceVerified !== b.priceVerified) return a.priceVerified ? -1 : 1;
    return a.price - b.price;
  });
  return valid[0] || null;
}

function socialCards(html: string): string[] {
  const hrefs: string[] = [];
  for (const match of html.matchAll(/<a\b[^>]*class=["'][^"']*poly-component__title[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>/gi)) {
    const href = decodeHtml(match[1]);
    if (isSafeMercadoLivreUrl(href) && !hrefs.includes(href)) hrefs.push(href);
    if (hrefs.length >= 6) break;
  }
  if (!hrefs.length) {
    for (const match of html.matchAll(/href=["'](https?:\/\/[^"']*(?:produto\.mercadolivre\.com\.br|mercadolivre\.com\.br\/[^"']*\/p\/)[^"']*)["']/gi)) {
      const href = decodeHtml(match[1]);
      if (isSafeMercadoLivreUrl(href) && !hrefs.includes(href)) hrefs.push(href);
      if (hrefs.length >= 6) break;
    }
  }
  return hrefs;
}

export async function resolveDirectInput(input: string): Promise<VipResolvedProduct[]> {
  const value = input.trim();
  const mlbu = normalizeMLBU(value);
  if (mlbu && !/^https?:\/\//i.test(value)) {
    const product = await resolveUserProduct(mlbu);
    return product ? [product] : [];
  }

  const bareMlb = normalizeMLB(value);
  if (bareMlb && !/^https?:\/\//i.test(value)) {
    const item = await resolveItem(bareMlb);
    if (item) return [item];
    const catalog = await resolveCatalog(bareMlb);
    if (catalog) return [catalog];
    const byLink = await resolveDirectInput(`https://produto.mercadolivre.com.br/${bareMlb.replace(/^MLB/, "MLB-")}`);
    return byLink;
  }


  const link = await resolveLink(value);
  if (!link) return [];

  if (link.itemId) {
    const product = await resolveItem(link.itemId, link.seed);
    if (product) return [product];
  }
  if (link.userProductId) {
    const product = await resolveUserProduct(link.userProductId, link.seed);
    if (product) return [product];
  }
  if (link.catalogId) {
    const product = await resolveCatalog(link.catalogId, link.seed);
    if (product) return [product];
  }

  // `/items` bloqueado: recupera pelo título (página ou slug) via catálogo.
  const guessedTitle = String(link.seed?.title || "").trim() || titleFromUrl(link.finalUrl) || titleFromUrl(value);
  if (guessedTitle) {
    const seed = { ...link.seed, permalink: link.finalUrl };
    const exact = link.itemId
      ? await resolveCatalogByTitle(guessedTitle, seed, link.itemId)
      : null;
    if (exact) return [exact];
    if (!link.itemId) {
      const product = await resolveCatalogByTitle(guessedTitle, seed);
      if (product) return [product];
    }
  }


  if (/\/social\//i.test(link.finalUrl) || /affiliate[_-]profile/i.test(link.html)) {
    const cards = socialCards(link.html);
    const resolved = await Promise.all(cards.slice(0, 5).map(async (href) => {
      const nested = await resolveLink(href);
      if (!nested) return null;
      if (nested.itemId) return resolveItem(nested.itemId, nested.seed);
      if (nested.catalogId) return resolveCatalog(nested.catalogId, nested.seed);
      if (nested.userProductId) return resolveUserProduct(nested.userProductId, nested.seed);
      return null;
    }));
    const unique: VipResolvedProduct[] = [];
    const seen = new Set<string>();
    for (const product of resolved) {
      if (!product || seen.has(product.itemId)) continue;
      seen.add(product.itemId);
      unique.push(product);
      if (unique.length >= 3) break;
    }
    return unique;
  }

  return [];
}

function normalizeText(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

const STOP = new Set(["de", "da", "do", "das", "dos", "com", "para", "por", "e", "em", "um", "uma", "o", "a"]);

function tokens(value: string): string[] {
  return normalizeText(value).split(" ").filter((x) => x.length > 2 && !STOP.has(x));
}

function relevance(title: string, query: string): number {
  const t = normalizeText(title);
  const q = normalizeText(query);
  const qTokens = tokens(query);
  if (!qTokens.length) return 0;
  let hits = 0;
  for (const token of qTokens) if (t.includes(token)) hits++;
  const coverage = hits / qTokens.length;
  const exact = t.includes(q) ? 1 : 0;
  return coverage * 100 + exact * 40;
}

async function discoverDomain(query: string): Promise<string | null> {
  const data = await mlJson(`/sites/MLB/domain_discovery/search?q=${encodeURIComponent(query)}`);
  if (!Array.isArray(data)) return null;
  const row = data.find((x: any) => /^MLB-[A-Z0-9_]+$/i.test(String(x?.domain_id || "")));
  return row?.domain_id ? String(row.domain_id) : null;
}

export async function searchMercadoLivreByName(query: string): Promise<VipResolvedProduct[]> {
  const domain = await discoverDomain(query);
  let rows: any[] = [];

  if (domain) {
    const data = await mlJson(`/products/search?status=active&site_id=MLB&q=${encodeURIComponent(query)}&limit=40&domain_id=${encodeURIComponent(domain)}`);
    rows = Array.isArray(data?.results) ? data.results.map((row: any) => ({ ...row, __vip_source: "catalog" })) : [];
  }

  if (!rows.length) {
    const data = await mlJson(`/sites/MLB/search?q=${encodeURIComponent(query)}&limit=30`);
    rows = Array.isArray(data?.results) ? data.results.map((row: any) => ({ ...row, __vip_source: "item" })) : [];
  }

  const ranked = rows
    .map((row: any) => ({ row, score: relevance(String(row?.name || row?.title || ""), query) }))
    .filter((x: any) => x.score >= 35)
    .sort((a: any, b: any) => b.score - a.score)
    .slice(0, 10);

  const resolved = await Promise.all(ranked.map(async ({ row }) => {
    const itemId = normalizeMLB(row?.item_id || (row?.__vip_source === "item" ? row?.id : ""));
    const catalogId = normalizeMLB(row?.catalog_product_id || (row?.__vip_source === "catalog" ? row?.id : ""));
    const seed = {
      title: row?.name || row?.title,
      description: row?.short_description?.content,
      thumbnail: row?.thumbnail || row?.main_picture?.secure_url || row?.main_picture?.url,
      images: Array.isArray(row?.pictures) ? row.pictures.map((p: any) => p?.secure_url || p?.url).filter(Boolean) : [],
      price: row?.price,
      original_price: row?.original_price,
      permalink: row?.permalink,
      category_id: row?.category_id,
      sold_quantity: row?.sold_quantity,
      free_shipping: row?.shipping?.free_shipping,
      rating: row?.reviews?.rating_average,
      rating_count: row?.reviews?.total,
    };
    if (itemId) {
      const direct = await resolveItem(itemId, seed);
      if (direct) return direct;
    }
    if (catalogId) {
      const fromCatalog = await resolveCatalog(catalogId, seed);
      if (fromCatalog) return fromCatalog;
    }
    if (seed.title) return resolveCatalogByTitle(String(seed.title), seed);
    return null;
  }));

  const unique: VipResolvedProduct[] = [];
  const seen = new Set<string>();
  for (const product of resolved) {
    if (!product || !product.available || product.price <= 0 || seen.has(product.itemId)) continue;
    seen.add(product.itemId);
    unique.push(product);
    if (unique.length >= 3) break;
  }
  return unique;
}

export async function categoryPath(categoryId: string | null): Promise<string[]> {
  if (!categoryId) return [];
  const data = await mlJson(`/categories/${encodeURIComponent(categoryId)}`);
  return Array.isArray(data?.path_from_root)
    ? data.path_from_root.map((row: any) => String(row?.name || "")).filter(Boolean)
    : [];
}

export async function affiliateEvidence(url: string) {
  const input = url.trim();
  if (!isSafeMercadoLivreUrl(input)) return { safe: false, finalUrl: "", itemIds: [] as string[], catalogIds: [] as string[], inspected: false };
  const link = await resolveLink(input);
  if (!link) return { safe: true, finalUrl: input, itemIds: [] as string[], catalogIds: [] as string[], inspected: false };

  const itemIds = new Set<string>();
  const catalogIds = new Set<string>();
  if (link.itemId) itemIds.add(link.itemId);
  if (link.catalogId) catalogIds.add(link.catalogId);

  for (const match of link.html.matchAll(/\bMLB-?(\d{6,15})\b/gi)) {
    const id = normalizeMLB(match[0]);
    if (id) itemIds.add(id);
    if (itemIds.size >= 30) break;
  }
  for (const match of link.html.matchAll(/\/p\/(MLB-?\d{6,15})/gi)) {
    const id = normalizeMLB(match[1]);
    if (id) catalogIds.add(id);
    if (catalogIds.size >= 20) break;
  }

  return {
    safe: true,
    finalUrl: link.finalUrl,
    itemIds: Array.from(itemIds),
    catalogIds: Array.from(catalogIds),
    inspected: Boolean(link.html || link.finalUrl !== input),
  };
}
