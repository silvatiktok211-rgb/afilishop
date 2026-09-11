import {
  extractMercadoLivreUrl,
  isSafeMercadoLivreUrl,
  normalizeMLB,
  normalizeMLBU,
  resolveCatalogByTitle,
  resolveDirectInput,
  resolveItem,
  resolveShareUrl,
  searchMercadoLivreByName,

  type VipResolvedProduct,
} from "@/lib/srv/vip-ml.server";


type SupabaseLike = { rpc: (fn: string, args?: any) => Promise<{ data: any; error: any }> };

const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

async function proxyOnce(db: SupabaseLike, path: string): Promise<{ status: number; json: any | null }> {
  const { data: requestId, error: requestError } = await db.rpc("vip_ml_proxy_request", { _path: path });
  if (requestError || !requestId) return { status: 0, json: null };

  // O lado SQL usa timeout de 12s. Esperar menos que isso descartava respostas
  // válidas do Mercado Livre e fazia a IA parecer que "não achou nada".
  const deadline = Date.now() + 13_000;
  for (let attempt = 0; Date.now() < deadline; attempt++) {
    if (attempt) await sleep(Math.min(120 + attempt * 40, 600));
    const { data, error } = await db.rpc("vip_ml_proxy_response", { _request_id: Number(requestId) });
    if (error) return { status: 0, json: null };
    const row = Array.isArray(data) ? data[0] : data;
    if (!row?.ready) continue;
    const status = Number(row.status_code) || 0;
    if (status < 200 || status >= 300) return { status, json: null };
    try { return { status, json: JSON.parse(String(row.content || "null")) }; } catch { return { status, json: null }; }
  }
  return { status: 0, json: null };
}


async function proxyJson(db: SupabaseLike, path: string): Promise<any | null> {
  // Sem token válido a API do ML responde 401/403 em tudo (busca por nome e preço).
  try {
    const { ensureMLTokenFresh } = await import("@/lib/srv/ml-token-guard.server");
    await ensureMLTokenFresh();
  } catch {}

  const first = await proxyOnce(db, path);
  if (first.json !== null || (first.status !== 401 && first.status !== 403)) return first.json;

  // Token aceito pelo banco mas recusado pelo Mercado Livre: força renovação e tenta de novo.
  try {
    const { ensureMLTokenFresh } = await import("@/lib/srv/ml-token-guard.server");
    await ensureMLTokenFresh(true);
  } catch {
    return null;
  }
  return (await proxyOnce(db, path)).json;
}


function parseDirectInput(input: string) {
  let itemId = "";
  let catalogId = "";
  let userProductId = "";
  let queryHint = "";

  const raw = input.trim();
  if (!/^https?:\/\//i.test(raw)) {
    return {
      itemId: normalizeMLB(raw),
      catalogId: "",
      userProductId: normalizeMLBU(raw),
      queryHint: "",
    };
  }

  try {
    const url = new URL(raw);
    if (!isSafeMercadoLivreUrl(raw)) return { itemId: "", catalogId: "", userProductId: "", queryHint: "" };

    const params = new URLSearchParams(url.search);
    const hash = new URLSearchParams(url.hash.replace(/^#/, ""));
    const candidates = [
      params.get("wid"), hash.get("wid"),
      params.get("item_id"), hash.get("item_id"),
      params.get("pdp_filters"), hash.get("pdp_filters"),
    ];
    for (const value of candidates) {
      const id = normalizeMLB(value);
      if (id) { itemId = id; break; }
    }

    const decodedPath = decodeURIComponent(url.pathname);
    const catalogMatch = decodedPath.match(/\/p\/MLB-?(\d{6,15})(?:\/|$)/i);
    if (catalogMatch) catalogId = `MLB${catalogMatch[1]}`;

    const directMatch = decodedPath.match(/\/MLB-?(\d{6,15})(?:-|\/|$)/i);
    if (!itemId && /produto\.mercadolivre\.com\.br$/i.test(url.hostname) && directMatch) {
      itemId = `MLB${directMatch[1]}`;
    }

    const mlbuMatch = decodedPath.match(/\b(MLBU\d{4,18})\b/i);
    if (mlbuMatch) userProductId = normalizeMLBU(mlbuMatch[1]);

    queryHint = decodedPath
      .replace(/^\//, "")
      .replace(/MLB-?\d{6,15}/gi, " ")
      .replace(/[_-]+/g, " ")
      .replace(/\bp\b/gi, " ")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, 180);
  } catch {}

  return { itemId, catalogId, userProductId, queryHint };
}

function catalogImages(product: any): string[] {
  const pictures = Array.isArray(product?.pictures) ? product.pictures : [];
  return Array.from(new Set<string>(
    pictures
      .map((p: any) => String(p?.secure_url || p?.url || "").replace("http://", "https://"))
      .filter(Boolean),
  )).slice(0, 12);
}

function catalogAttributes(product: any) {
  const attrs = Array.isArray(product?.attributes) ? product.attributes : [];
  return attrs
    .map((a: any) => ({ id: a?.id ? String(a.id) : undefined, name: String(a?.name || ""), value: String(a?.value_name ?? a?.value ?? "") }))
    .filter((a: any) => a.name && a.value)
    .slice(0, 30);
}

function catalogDescription(product: any) {
  const short = String(product?.short_description?.content || "").trim();
  if (short) return short.slice(0, 5000);
  const features = Array.isArray(product?.main_features)
    ? product.main_features.map((x: any) => String(x?.text || "").trim()).filter(Boolean)
    : [];
  return features.join("\n").slice(0, 5000);
}

function offerList(payload: any): any[] {
  return Array.isArray(payload)
    ? payload
    : Array.isArray(payload?.results)
      ? payload.results
      : Array.isArray(payload?.items)
        ? payload.items
        : [];
}

function chooseOffer(payload: any, preferredItemId = "") {
  const list = offerList(payload).filter((o: any) => normalizeMLB(o?.item_id || o?.id));
  if (!list.length) return null;
  if (preferredItemId) {
    const exact = list.find((o: any) => normalizeMLB(o?.item_id || o?.id) === preferredItemId);
    if (exact) return exact;
  }
  // Sem vencedor de buy box conhecido, prefira a oferta marcada como vencedora
  // pelo próprio Mercado Livre; só depois caia no menor preço ativo.
  const flagged = list.find((o: any) => o?.winner === true || o?.is_buybox === true || o?.buy_box_winner === true);
  if (flagged) return flagged;
  return list
    .filter((o: any) => positive(o?.price) > 0)
    .sort((a: any, b: any) => positive(a.price) - positive(b.price))[0] || list[0];
}


function productFromCatalogOffer(product: any, offer: any, sourceUrl = ""): VipResolvedProduct | null {
  const itemId = normalizeMLB(offer?.item_id || offer?.id);
  const catalogId = normalizeMLB(product?.catalog_product_id || product?.id);
  const price = positive(offer?.price);
  const original = positive(offer?.original_price);
  const images = catalogImages(product);
  const title = String(product?.name || product?.family_name || "").trim();
  if (!itemId || !catalogId || !title || !price || !images.length) return null;

  const permalink = sourceUrl && isSafeMercadoLivreUrl(sourceUrl)
    ? sourceUrl
    : `https://www.mercadolivre.com.br/p/${catalogId}?pdp_filters=item_id%3A${itemId}&wid=${itemId}`;

  return {
    itemId,
    catalogProductId: catalogId,
    userProductId: normalizeMLBU(offer?.user_product_id) || null,
    title,
    description: catalogDescription(product),
    price,
    originalPrice: original > price ? original : null,
    currency: String(offer?.currency_id || "BRL"),
    thumbnail: images[0],
    images,
    sourceUrl: permalink,
    categoryId: offer?.category_id ? String(offer.category_id) : product?.category_id ? String(product.category_id) : null,
    available: true,
    availableQuantity: Math.max(1, Number(offer?.available_quantity || 1)),
    freeShipping: Boolean(offer?.shipping?.free_shipping),
    soldQuantity: Math.max(0, Number(offer?.sold_quantity || 0)),
    seller: offer?.seller?.nickname || null,
    sellerId: offer?.seller_id ?? null,
    attributes: catalogAttributes(product),
    ratingAverage: product?.reviews?.rating_average == null ? null : Number(product.reviews.rating_average),
    ratingCount: product?.reviews?.total == null ? null : Number(product.reviews.total),
    priceVerified: true,
    resolvedAt: new Date().toISOString(),
  };
}

async function resolveCatalogWithPreferredItem(db: SupabaseLike, catalogId: string, preferredItemId = "", sourceUrl = "") {
  const id = normalizeMLB(catalogId);
  if (!id) return null;
  const [product, offers] = await Promise.all([
    proxyJson(db, `/products/${id}`),
    proxyJson(db, `/products/${id}/items?limit=20`),
  ]);
  if (!product || !offers) return null;
  // Sem item preferido, o preço correto é o da oferta vencedora (buy box),
  // que é a que o comprador realmente vê na página do produto.
  const offer = chooseOffer(offers, preferredItemId || normalizeMLB(product?.buy_box_winner?.item_id || product?.buy_box_winner?.id));
  return offer ? productFromCatalogOffer(product, offer, sourceUrl) : null;
}

async function discoverDomain(db: SupabaseLike, query: string): Promise<string | null> {
  const data = await proxyJson(db, `/sites/MLB/domain_discovery/search?q=${encodeURIComponent(query)}`);
  if (!Array.isArray(data)) return null;
  const first = data.find((row: any) => /^MLB-[A-Z0-9_]+$/i.test(String(row?.domain_id || "")));
  return first?.domain_id ? String(first.domain_id) : null;
}

async function findCatalogForItem(db: SupabaseLike, itemId: string, queryHint: string, sourceUrl = "") {
  if (!itemId || !queryHint) return null;
  const domain = await discoverDomain(db, queryHint);
  const domainFilter = domain ? `&domain_id=${encodeURIComponent(domain)}` : "";
  const search = await proxyJson(db, `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(queryHint)}&limit=20${domainFilter}`);
  const rows = Array.isArray(search?.results) ? search.results : [];

  let fallback: VipResolvedProduct | null = null;
  let fallbackScore = 0;

  for (const row of rows.slice(0, 10)) {
    const catalogId = normalizeMLB(row?.catalog_product_id || row?.id);
    if (!catalogId) continue;
    const offers = await proxyJson(db, `/products/${catalogId}/items?limit=20`);
    const list = offerList(offers);
    const exact = list.find((o: any) => normalizeMLB(o?.item_id || o?.id) === itemId);
    const product = row?.pictures ? row : await proxyJson(db, `/products/${catalogId}`);
    if (!product) continue;

    if (exact) return productFromCatalogOffer(product, exact, sourceUrl);

    // O ML bloqueia /items/{id} para apps parceiros, então quando o anúncio
    // exato não aparece no catálogo usamos a melhor correspondência de título
    // do próprio link (slug) para não deixar o usuário sem resultado.
    const score = relevance(String(product?.name || row?.name || ""), queryHint);
    if (score > fallbackScore && score >= 0.7) {
      const offer = chooseOffer(offers, normalizeMLB(product?.buy_box_winner?.item_id || product?.buy_box_winner?.id));
      const candidate = offer ? productFromCatalogOffer(product, offer, sourceUrl) : null;
      if (candidate) { fallback = candidate; fallbackScore = score; }
    }
  }

  return fallback;
}

export async function resolveDirectInputAuthenticated(db: SupabaseLike, input: string): Promise<VipResolvedProduct[]> {
  const raw = input.trim();
  const url = extractMercadoLivreUrl(raw);
  let canonical = url;

  // Links curtos de compartilhamento (/sec/, meli.la) e links que caem na
  // parede de verificação só revelam o produto após seguir os redirecionamentos.
  if (url) {
    try {
      const resolved = await resolveShareUrl(url);
      if (resolved) canonical = resolved;
    } catch {}
  }

  const primary = parseDirectInput(canonical || raw);
  const secondary = url && canonical !== url ? parseDirectInput(url) : null;
  const parsed = {
    itemId: primary.itemId || secondary?.itemId || (url ? "" : normalizeMLB(raw)),
    catalogId: primary.catalogId || secondary?.catalogId || "",
    userProductId: primary.userProductId || secondary?.userProductId || (url ? "" : normalizeMLBU(raw)),
    queryHint: primary.queryHint || secondary?.queryHint || "",
  };
  const sourceUrl = canonical || raw;

  // Links /p/ trazem catálogo + item. O catálogo fornece fotos/descrição e
  // /products/{catalog}/items escolhe exatamente a oferta indicada por wid/item_id.
  if (parsed.catalogId) {
    const product = await resolveCatalogWithPreferredItem(db, parsed.catalogId, parsed.itemId, sourceUrl);
    if (product) return [product];
  }

  if (parsed.userProductId) {
    const detail = await proxyJson(db, `/user-products/${parsed.userProductId}`);
    const sellerId = String(detail?.seller_id || detail?.user_id || "").replace(/\D/g, "");
    const hint = String(detail?.name || detail?.family_name || parsed.queryHint || "");
    if (sellerId) {
      const search = await proxyJson(db, `/users/${sellerId}/items/search?user_product_id=${encodeURIComponent(parsed.userProductId)}&limit=20`);
      const ids = Array.isArray(search?.results) ? search.results.map((x: any) => normalizeMLB(typeof x === "string" ? x : x?.id || x?.item_id)).filter(Boolean) : [];
      for (const itemId of ids.slice(0, 5)) {
        const found = await findCatalogForItem(db, itemId, hint, sourceUrl);
        if (found) return [found];
      }
    }
    if (hint) {
      const byName = await searchMercadoLivreByNameAuthenticated(db, hint);
      if (byName.length) return byName.slice(0, 1);
    }
  }

  if (parsed.itemId) {
    const found = await findCatalogForItem(db, parsed.itemId, parsed.queryHint, sourceUrl);
    if (found) return [found];

    // Anúncio fora de catálogo (vendedor individual): resolve direto pelo ID.
    try {
      const direct = await resolveItem(parsed.itemId, { permalink: sourceUrl });
      if (direct) return [direct];
    } catch {}

    // `/items` bloqueado: procura o catálogo que contém exatamente este anúncio,
    // garantindo o preço real da oferta enviada pelo usuário.
    if (parsed.queryHint) {
      try {
        const exact = await resolveCatalogByTitle(parsed.queryHint, { permalink: sourceUrl }, parsed.itemId);
        if (exact) return [exact];
      } catch {}
    }
  }

  // Último recurso: o slug do link costuma conter o título do anúncio.
  if (parsed.queryHint && parsed.queryHint.split(" ").length >= 2) {
    const byHint = await searchMercadoLivreByNameAuthenticated(db, parsed.queryHint);
    if (byHint.length) return byHint.slice(0, 3);
  }

  try {
    const publicResult = await resolveDirectInput(sourceUrl);
    if (publicResult.length) return publicResult;
  } catch {}


  return [];
}


function normalizeText(value: string): string {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();
}

const STOP_WORDS = new Set(["de", "da", "do", "das", "dos", "com", "para", "por", "em", "uma", "uns", "umas", "que", "e", "o", "a"]);

function relevance(title: string, query: string): number {
  const wanted = normalizeText(query).split(" ").filter((x) => x.length > 2 && !STOP_WORDS.has(x));
  if (!wanted.length) return 0;
  const titleNorm = normalizeText(title);
  const hits = wanted.filter((token) => titleNorm.includes(token)).length;
  return hits / wanted.length;
}

/**
 * Títulos exatos do Mercado Livre são longos e o catálogo costuma não casar
 * com a frase inteira. Geramos variações progressivamente mais curtas até
 * obter resultados.
 */
function queryVariants(query: string): string[] {
  const clean = query.replace(/\s+/g, " ").trim();
  const tokens = clean.split(" ");
  const variants = [clean];
  for (const size of [10, 7, 5, 3]) {
    if (tokens.length > size) variants.push(tokens.slice(0, size).join(" "));
  }
  return Array.from(new Set(variants.filter((v) => v.length >= 3)));
}

export async function searchMercadoLivreByNameAuthenticated(db: SupabaseLike, query: string): Promise<VipResolvedProduct[]> {
  const domain = await discoverDomain(db, query);
  const domainFilter = domain ? `&domain_id=${encodeURIComponent(domain)}` : "";

  let rows: any[] = [];
  for (const variant of queryVariants(query)) {
    const search = await proxyJson(db, `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(variant)}&limit=40${domainFilter}`);
    rows = Array.isArray(search?.results) ? search.results : [];
    if (rows.length) break;
    if (domainFilter) {
      const plain = await proxyJson(db, `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(variant)}&limit=40`);
      rows = Array.isArray(plain?.results) ? plain.results : [];
      if (rows.length) break;
    }
  }

  let ranked = rows
    .filter((row: any) => !domain || !row?.domain_id || String(row.domain_id) === domain)
    .map((row: any) => ({ row, score: relevance(String(row?.name || row?.title || ""), query) }))
    .filter((x: any) => x.score >= (domain ? 0.15 : 0.25))
    .sort((a: any, b: any) => b.score - a.score)
    .slice(0, 10);

  if (!ranked.length && rows.length) {
    ranked = rows
      .map((row: any) => ({ row, score: relevance(String(row?.name || row?.title || ""), query) }))
      .sort((a: any, b: any) => b.score - a.score)
      .slice(0, 6);
  }


  const resolved = await Promise.all(ranked.map(async ({ row }: { row: any }) => {
    const catalogId = normalizeMLB(row?.catalog_product_id || row?.id);
    if (!catalogId) return null;
    const offers = await proxyJson(db, `/products/${catalogId}/items?limit=20`);
    if (!offers) return null;
    const product = row?.pictures ? row : await proxyJson(db, `/products/${catalogId}`);
    if (!product) return null;
    const offer = chooseOffer(offers, normalizeMLB(product?.buy_box_winner?.item_id || product?.buy_box_winner?.id));
    if (!offer) return null;
    return productFromCatalogOffer(product, offer);
  }));

  const unique: VipResolvedProduct[] = [];
  const seen = new Set<string>();
  for (const product of resolved) {
    if (!product || seen.has(product.itemId)) continue;
    seen.add(product.itemId);
    unique.push(product);
    if (unique.length >= 3) break;
  }

  if (!unique.length) {
    try {
      const fallback = await searchMercadoLivreByName(query);
      return fallback.slice(0, 3);
    } catch {
      return [];
    }
  }
  return unique;
}


export async function categoryPathAuthenticated(db: SupabaseLike, categoryId: string | null): Promise<string[]> {
  if (!categoryId) return [];
  const data = await proxyJson(db, `/categories/${encodeURIComponent(categoryId)}`);
  return Array.isArray(data?.path_from_root)
    ? data.path_from_root.map((row: any) => String(row?.name || "")).filter(Boolean)
    : [];
}
