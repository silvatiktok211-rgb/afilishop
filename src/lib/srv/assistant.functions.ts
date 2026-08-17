/**
 * assistant.functions.ts
 *
 * Backend "tools" for the VIP Assistant (conversational product publishing).
 * The LLM never touches the DB or ML API — it only produces UX text.
 * All critical logic (search, validation, persistence) lives here.
 */

import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

type MlSearchErrorCode =
  | "AUTH_EXPIRED"
  | "AUTH_MISSING"
  | "AUTH_INVALID"
  | "RATE_LIMIT"
  | "NETWORK_ERROR"
  | "ML_API_ERROR"
  | "SEARCH_EMPTY";

type MlSearchFailure = {
  ok: false;
  code: MlSearchErrorCode;
  status?: number;
  summary: string;
};

function classifyMlSearchFailure(status?: number, body = ""): MlSearchFailure {
  const normalized = body.toLowerCase();
  if (!status) return { ok: false, code: "NETWORK_ERROR", summary: "Falha de rede ao consultar o catálogo." };
  if (status === 429) return { ok: false, code: "RATE_LIMIT", status, summary: "O catálogo limitou temporariamente novas consultas." };
  if (status === 401) {
    return { ok: false, code: "AUTH_EXPIRED", status, summary: "A credencial de acesso expirou ou foi revogada." };
  }
  if (status === 403 && /(token|oauth|credential|unauthori[sz]ed|access[_ ]?denied)/.test(normalized)) {
    return { ok: false, code: "AUTH_INVALID", status, summary: "A credencial não tem autorização para esta operação." };
  }
  return { ok: false, code: "ML_API_ERROR", status, summary: `O catálogo respondeu com HTTP ${status}.` };
}

function messageForMlSearchError(error: MlSearchFailure): string {
  switch (error.code) {
    case "AUTH_EXPIRED":
    case "AUTH_MISSING":
    case "AUTH_INVALID":
      return "A autenticação do Mercado Livre precisa de atenção do administrador. Tente novamente após a reconexão.";
    case "RATE_LIMIT":
      return "O Mercado Livre limitou temporariamente as buscas. Aguarde alguns instantes e tente novamente.";
    case "NETWORK_ERROR":
      return "Não foi possível alcançar o Mercado Livre agora. Verifique sua conexão e tente novamente.";
    case "SEARCH_EMPTY":
      return "Não encontrei produtos para esse termo. Tente informar marca, modelo ou outra característica.";
    default:
      return "O catálogo do Mercado Livre apresentou uma falha temporária. Tente novamente em alguns instantes.";
  }
}

type AssistantSearchProduct = {
  id: string;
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
  /** Dados usados pela engine universal de relevância (opcionais). */
  category_id?: string | null;
  domain_id?: string | null;
  catalog_product_id?: string | null;
  attributes?: Array<{ id?: string; name?: string; value_name?: string | null }>;
  logistic_type?: string | null;
  seller_reputation?: string | null;
  power_seller_status?: string | null;
};


function summarizeCatalogAttributes(product: any): string {
  const short = product?.short_description?.content || product?.description || "";
  if (short) return String(short).slice(0, 220);
  const attrs = Array.isArray(product?.attributes) ? product.attributes : [];
  return attrs
    .map((attr: any) => {
      const name = attr?.name;
      const value = attr?.value_name ?? (Array.isArray(attr?.values) ? attr.values.map((v: any) => v?.name).filter(Boolean).join(", ") : "");
      return name && value ? `${name}: ${value}` : null;
    })
    .filter(Boolean)
    .slice(0, 4)
    .join(" • ");
}

function getAdmin() {
  const url = process.env.SUPABASE_URL!;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY!;
  return createClient<Database>(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

// Limites diários de IA por plano (0=Free, 1=Empreendedor, 2=Professional, 3=Dominante)
const DAILY_LIMIT_BY_TIER: Record<number, number> = { 0: 5, 1: 30, 2: 100, 3: 300 };

/** Tier efetivo validado pelo banco (considera expiração e cargos). */
async function getUserTier(userId: string): Promise<number> {
  const admin = getAdmin();
  const { data } = await admin.rpc("effective_tier" as any, { _user_id: userId } as any);
  return Number((data as any) ?? 0);
}


function todayUTC(): string {
  return new Date().toISOString().slice(0, 10);
}

async function getSearchUsage(userId: string) {
  const admin = getAdmin();
  const day = todayUTC();
  const { data } = await admin
    .from("vip_ai_search_usage" as any)
    .select("count")
    .eq("user_id", userId)
    .eq("day", day)
    .maybeSingle();
  const tier = await getUserTier(userId);
  const limit = DAILY_LIMIT_BY_TIER[tier] ?? 3;
  const used = Number((data as any)?.count ?? 0);
  return { used, limit, remaining: Math.max(0, limit - used), tier };
}

async function consumeSearchUsage(userId: string, limit: number) {
  const admin = getAdmin();
  const { data, error } = await admin.rpc(
    "consume_vip_ai_search" as any,
    { _user_id: userId, _day: todayUTC(), _limit: limit } as any,
  );
  if (error) throw new Error(error.message);
  const row = Array.isArray(data) ? data[0] : data;
  return {
    allowed: Boolean((row as any)?.allowed),
    used: Number((row as any)?.used ?? 0),
  };
}

type VipSearchAudit = {
  requestId: string;
  userId: string;
  originalQuery: string;
  intent?: Record<string, unknown> | null;
  productHead?: string | null;
  filters?: Record<string, unknown>;
  strategy?: string;
  apiCandidates?: number;
  hardFiltered?: number;
  rankedCandidates?: number;
  finalResults?: number;
  rejectionStats?: Record<string, number>;
  durationMs?: number;
  errorCode?: string | null;
  errorSummary?: string | null;
};

async function recordVipSearchAudit(event: VipSearchAudit) {
  try {
    const { error } = await getAdmin().from("vip_ai_search_events" as any).insert({
      request_id: event.requestId,
      user_id: event.userId,
      original_query: event.originalQuery,
      intent: event.intent ?? null,
      product_head: event.productHead ?? null,
      filters: event.filters ?? {},
      strategy: event.strategy ?? "strict",
      api_candidates: event.apiCandidates ?? 0,
      hard_filtered: event.hardFiltered ?? 0,
      ranked_candidates: event.rankedCandidates ?? 0,
      final_results: event.finalResults ?? 0,
      rejection_stats: event.rejectionStats ?? {},
      duration_ms: event.durationMs ?? null,
      error_code: event.errorCode ?? null,
      error_summary: event.errorSummary ?? null,
    } as any);
    if (error) console.error("[vip-search-audit] database write failed", { code: error.code, message: error.message });
  } catch (error) {
    console.error("[vip-search-audit] unexpected write failure", { message: error instanceof Error ? error.message : "unknown" });
  }
}

async function isAdminUser(userId: string) {
  const { data } = await getAdmin()
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  return Boolean(data);
}

/** O assistente de importação é exclusivo de Professional/Dominante ou staff. */
async function requireAssistantVip(userId: string): Promise<void> {
  const admin = getAdmin();
  const { data: role, error: roleError } = await admin
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .in("role", ["admin", "editor"])
    .maybeSingle();
  if (roleError) throw new Error("Não foi possível validar o acesso VIP.");
  if (role) return;

  const { data: tier, error: tierError } = await admin.rpc("effective_tier" as any, { _user_id: userId } as any);
  if (tierError) throw new Error("Não foi possível validar o plano do usuário.");
  if (Number(tier ?? 0) < 2) throw new Error("Recurso exclusivo para usuários Professional ou Dominante.");
}

/**
 * Extrai o preço atual de um item do Mercado Livre.
 * A API pode retornar preço em:
 *  - it.price (formato antigo)
 *  - it.prices.prices[] com type=standard/promotion (formato novo)
 *  - it.buy_box_winner.price (produtos de catálogo)
 *  - it.price_from_installments (fallback)
 */
function extractMLPrice(it: any): { price: number; original_price: number | null } {
  const toNumber = (value: any) => {
    const n = Number(value);
    return Number.isFinite(n) && n > 0 ? n : 0;
  };

  let price = toNumber(it?.price);
  let original = toNumber(it?.original_price) || null;

  const saleAmount = toNumber(it?.sale_price?.amount ?? it?.sale_price?.price);
  if (!price && saleAmount) price = saleAmount;
  const regularAmount = toNumber(it?.sale_price?.regular_amount ?? it?.regular_amount);
  if (!original && regularAmount && regularAmount > price) original = regularAmount;

  if ((!price || price <= 0) && Array.isArray(it?.prices?.prices)) {
    const arr = it.prices.prices as any[];
    const promo = arr.find((p) => p?.type === "promotion" && toNumber(p?.amount));
    const std = arr.find((p) => p?.type === "standard" && toNumber(p?.amount));
    const anyP = arr.find((p) => toNumber(p?.amount));
    const chosen = promo || std || anyP;
    if (chosen) {
      price = toNumber(chosen.amount);
      const stdAmount = toNumber(std?.amount);
      if (promo && stdAmount > price) original = stdAmount;
    }
  }

  const winner = it?.buy_box_winner ?? it?.winner ?? it?.best_price;
  if ((!price || price <= 0) && winner) {
    const winnerPrice = extractMLPrice({
      price: winner.price,
      original_price: winner.original_price,
      sale_price: winner.sale_price,
      prices: winner.prices,
      installments: winner.installments,
    });
    price = winnerPrice.price;
    if (!original) original = winnerPrice.original_price;
  }

  const minPrice = toNumber(it?.price_range?.min?.amount ?? it?.price_range?.minimum_price ?? it?.minimum_price);
  if (!price && minPrice) price = minPrice;

  if (!price && it?.installments) {
    const amount = toNumber(it.installments.amount);
    const quantity = Number(it.installments.quantity ?? 0);
    if (amount && quantity > 1) price = Number((amount * quantity).toFixed(2));
  }

  return { price: price > 0 ? price : 0, original_price: original && original > 0 ? original : null };
}

function upgradeMLImage(url: string | null | undefined): string {
  return String(url || "")
    .replace("http://", "https://")
    .replace(/-I\.(jpg|jpeg|png|webp)$/i, "-O.$1");
}

function normalizeSearchProduct(it: any): AssistantSearchProduct {
  const thumbnail = upgradeMLImage(it.thumbnail || it.secure_thumbnail || it.pictures?.[0]?.secure_url || it.pictures?.[0]?.url);
  const id = String(it.id ?? "");
  const rawPermalink = String(it.permalink ?? "").replace("http://", "https://");
  const permalink = rawPermalink || (id ? `https://produto.mercadolivre.com.br/${id.replace(/^MLB/, "MLB-")}` : "");
  const { price, original_price } = extractMLPrice(it);
  return {
    id,
    title: String(it.title ?? ""),
    price,
    original_price,
    thumbnail,
    permalink,
    free_shipping: Boolean(it.shipping?.free_shipping ?? it.free_shipping),
    sold_quantity: Number(it.sold_quantity ?? 0),
    rating: it.reviews?.rating_average ?? it.rating ?? null,
    rating_count: it.reviews?.total ?? it.rating_count ?? null,
    seller: it.seller?.nickname ?? it.seller ?? null,
    category_id: it.category_id ?? null,
    domain_id: it.domain_id ?? null,
    catalog_product_id: it.catalog_product_id ?? null,
    attributes: Array.isArray(it.attributes) ? it.attributes : [],
    logistic_type: it.shipping?.logistic_type ?? null,
    seller_reputation: it.seller?.seller_reputation?.level_id ?? null,
    power_seller_status: it.seller?.power_seller_status ?? null,
  };
}

function normalizeCatalogSearchProduct(product: any): AssistantSearchProduct {
  const id = String(product.catalog_product_id || product.id || "");
  const pictures = Array.isArray(product.pictures) ? product.pictures : [];
  const thumbnail = upgradeMLImage(product.main_picture?.secure_url || product.main_picture?.url || pictures[0]?.secure_url || pictures[0]?.url);
  const { price, original_price } = extractMLPrice(product);
  return {
    id,
    title: String(product.name || product.title || "Produto Mercado Livre"),
    description: summarizeCatalogAttributes(product),
    price,
    original_price,
    thumbnail,
    permalink: id ? `https://www.mercadolivre.com.br/p/${id}` : "",
    free_shipping: Boolean(product.shipping?.free_shipping),
    sold_quantity: Number(product.sold_quantity ?? 0),
    rating: product.reviews?.rating_average ?? null,
    rating_count: product.reviews?.total ?? null,
    seller: null,
    category_id: product.category_id ?? null,
    domain_id: product.domain_id ?? null,
    catalog_product_id: product.catalog_product_id ?? product.id ?? null,
    attributes: Array.isArray(product.attributes) ? product.attributes : [],
    logistic_type: product.shipping?.logistic_type ?? null,
  };
}

function stripDiacritics(s: string): string {
  return s.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
}

function filterByExcludeTerms(
  items: AssistantSearchProduct[],
  excludeTerms: string[],
): AssistantSearchProduct[] {
  if (!excludeTerms.length) return items;
  const norm = excludeTerms.map((t) => stripDiacritics(String(t).trim())).filter(Boolean);
  return items.filter((it) => {
    const title = stripDiacritics(it.title || "");
    return !norm.some((term) => term && title.includes(term));
  });
}

function scoreSearchProduct(product: any) {
  let score = 0;
  if (product.price > 0) score += 1000;
  if (product.thumbnail) score += 500;
  if (product.free_shipping) score += 120;
  
  // Mercado Livre Specialist: Full Shipping is a huge trust/conversion signal
  if (product.logistic_type === "fulfillment") score += 500;
  else if (product.logistic_type === "cross_docking") score += 150;

  // Mercado Livre Specialist: Seller Reputation
  const reputation = String(product.seller_reputation || "").toLowerCase();
  if (reputation === "5_green") score += 300;
  else if (reputation === "4_yellow") score += 100;
  else if (reputation === "1_red") score -= 500;

  if (product.power_seller_status === "platinum") score += 400;
  else if (product.power_seller_status === "gold") score += 250;
  else if (product.power_seller_status === "silver") score += 150;

  // Sales weight (high potential of conversion): up to 400 points
  score += Math.min(400, Math.log10(Math.max(1, product.sold_quantity || 0)) * 100);
  // Rating average: strong signal
  if (product.rating) score += Math.round(product.rating * 60);
  // Number of reviews: trust signal, capped
  if (product.rating_count) score += Math.min(300, Math.log10(product.rating_count) * 90);
  // Slight penalty for very low review counts (baixa confiabilidade)
  if ((product.rating_count ?? 0) < 5) score -= 80;
  
  return score;
}

/**
 * Fetch the last N product IDs already shown to this user across all searches
 * (last 30 days). Used to avoid repetition and enable rotation between users.
 */
async function getRecentlyShown(userId: string, limit = 300): Promise<Set<string>> {
  try {
    const admin = getAdmin();
    const since = new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString();
    const { data } = await admin
      .from("vip_ai_search_history" as any)
      .select("ml_product_id")
      .eq("user_id", userId)
      .gte("shown_at", since)
      .order("shown_at", { ascending: false })
      .limit(limit);
    return new Set(((data as any[]) || []).map((r) => String(r.ml_product_id)));
  } catch {
    return new Set();
  }
}

async function recordShownProducts(userId: string, productIds: string[]) {
  if (!productIds.length) return;
  try {
    const admin = getAdmin();
    const now = new Date().toISOString();
    const rows = productIds.map((id) => ({ user_id: userId, ml_product_id: id, shown_at: now }));
    await admin.from("vip_ai_search_history" as any).insert(rows);
    await admin.rpc(
      "prune_vip_ai_search_history" as any,
      { _user_id: userId, _retention_days: 30, _max_rows: 300 } as any,
    );
  } catch {
    /* ignore */
  }
}

// Permutação determinística para desempatar itens já aprovados. A rotação vem
// do histórico do usuário e de novas ofertas qualificadas, não de aleatoriedade temporal.
function seededShuffle<T>(arr: T[], seed: string): T[] {
  const out = arr.slice();
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (Math.imul(31, h) + seed.charCodeAt(i)) | 0;
  h >>>= 0;
  const rnd = () => {
    h = (Math.imul(1664525, h) + 1013904223) >>> 0;
    return h / 4294967296;
  };
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(rnd() * (i + 1));
    [out[i], out[j]] = [out[j], out[i]];
  }
  return out;
}

/**
 * Enforce brand/seller diversity: no more than 2 products from the same seller
 * in the top 5. Shuffle within score tiers so equally-good products rotate.
 */
function diversifyTopResults(
  products: AssistantSearchProduct[],
  userId: string,
  desiredCount = 5,
): AssistantSearchProduct[] {
  // Group into score tiers (buckets of 150 pts) so we can shuffle equals
  // A engine universal já calculou relevância semântica em `_score`. Ela deve
  // sempre vencer sinais comerciais (vendas/frete/avaliação). Antes, esta
  // função descartava essa ordem e produtos populares porém errados subiam.
  const relevanceScore = (p: AssistantSearchProduct) =>
    Number((p as AssistantSearchProduct & { _score?: number })._score ?? 0);
  const sorted = products.slice().sort((a, b) => {
    const relevance = relevanceScore(b) - relevanceScore(a);
    return relevance || scoreSearchProduct(b) - scoreSearchProduct(a);
  });
  // Diversidade só opera no conjunto já aprovado e melhor ranqueado; nunca
  // recupera resultados fracos apenas para preencher posições.
  const qualified = sorted.slice(0, 30);
  const tiers: AssistantSearchProduct[][] = [];
  let currentTier: AssistantSearchProduct[] = [];
  let currentBase = Infinity;
  for (const p of qualified) {
    const s = relevanceScore(p) * 10 + scoreSearchProduct(p);
    if (currentBase - s > 150) {
      if (currentTier.length) tiers.push(currentTier);
      currentTier = [p];
      currentBase = s;
    } else {
      currentTier.push(p);
    }
  }
  if (currentTier.length) tiers.push(currentTier);

  const shuffled = tiers.flatMap((tier) => seededShuffle(tier, userId));

  const perSeller = new Map<string, number>();
  const perBrand = new Map<string, number>();
  // Marca só é usada quando o catálogo a declarou em atributo oficial. Nunca
  // inferimos marca pela primeira palavra do título.
  const brandOf = (p: AssistantSearchProduct) => {
    const brand = p.attributes?.find((attribute) =>
      String(attribute.id || "").toUpperCase() === "BRAND" ||
      stripDiacritics(String(attribute.name || "")) === "marca",
    )?.value_name;
    return brand ? stripDiacritics(String(brand)) : null;
  };

  const result: AssistantSearchProduct[] = [];
  const overflow: AssistantSearchProduct[] = [];
  for (const p of shuffled) {
    const key = p.seller ? p.seller.toLowerCase() : null;
    const brand = brandOf(p);
    const count = key ? (perSeller.get(key) ?? 0) : 0;
    const brandCount = brand ? (perBrand.get(brand) ?? 0) : 0;
    if ((count >= 2 || brandCount >= 2) && result.length < desiredCount) {
      overflow.push(p);
      continue;
    }
    result.push(p);
    if (key) perSeller.set(key, count + 1);
    if (brand) perBrand.set(brand, brandCount + 1);
    if (result.length >= desiredCount) break;
  }
  // Fill up if the diversity rule left us short
  if (result.length < desiredCount) {
    for (const p of overflow) {
      if (result.length >= desiredCount) break;
      result.push(p);
    }
  }
  return result.slice(0, desiredCount);

}

/**
 * O endpoint legado `/sites/MLB/search` foi restringido pelo Mercado Livre e
 * responde 403 mesmo com token válido. Quando isso acontece, memorizamos por
 * 30 minutos para não gastar uma requisição (e um refresh de token) inútil em
 * cada busca do VIP. O catálogo `/products/search` continua liberado.
 */
let siteSearchBlockedUntil = 0;

async function searchMercadoLivreProducts(
  query: string,
  limit = 50,
  offset = 0,
  domainId?: string | null,
): Promise<{ ok: true; results: AssistantSearchProduct[]; source: "items" | "catalog" } | MlSearchFailure> {
  const { callML } = await import("@/lib/srv/ml.functions");
  let primaryFailure: MlSearchFailure | null = null;

  // 1) Catálogo oficial — fonte principal e estável.
  const catalogEndpoint =
    `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(query)}` +
    `&limit=${limit}${offset ? `&offset=${offset}` : ""}` +
    (domainId ? `&domain_id=${encodeURIComponent(domainId)}` : "");
  try {
    const catalogRes = await callML(catalogEndpoint, { signal: AbortSignal.timeout(12_000) });
    const catalogBody = await catalogRes.text().catch(() => "");
    if (catalogRes.ok) {
      let catalogJson: any = null;
      try { catalogJson = catalogBody ? JSON.parse(catalogBody) : null; } catch { catalogJson = null; }
      const results = Array.isArray(catalogJson?.results) ? catalogJson.results.map(normalizeCatalogSearchProduct) : [];
      if (results.length) return { ok: true, results, source: "catalog" };
      primaryFailure = { ok: false, code: "SEARCH_EMPTY", status: catalogRes.status, summary: "O catálogo não retornou candidatos." };
    } else {
      primaryFailure = classifyMlSearchFailure(catalogRes.status, catalogBody);
      // Rate limit e credencial não melhoram tentando outro endpoint com a
      // mesma credencial; insistir só prolonga o bloqueio.
      if (["RATE_LIMIT", "AUTH_EXPIRED", "AUTH_INVALID"].includes(primaryFailure.code)) return primaryFailure;
    }
  } catch {
    primaryFailure = classifyMlSearchFailure();
  }

  // 2) Busca de anúncios (legada). Só é tentada enquanto não estiver bloqueada.
  if (Date.now() < siteSearchBlockedUntil) return primaryFailure ?? classifyMlSearchFailure();
  const endpoint = 
    `/sites/MLB/search?q=${encodeURIComponent(query)}&limit=${limit}${offset ? `&offset=${offset}` : ""}` +
    (domainId ? `&domain_id=${encodeURIComponent(domainId)}` : "") +
    "&sort=relevance";
  try {
    const res = await callML(endpoint, { signal: AbortSignal.timeout(12_000) });
    const body = await res.text().catch(() => "");
    if (res.ok) {
      let json: any = null;
      try { json = body ? JSON.parse(body) : null; } catch { json = null; }
      const results = Array.isArray(json?.results) ? json.results.map(normalizeSearchProduct) : [];
      if (results.length) return { ok: true, results, source: "items" };
      return primaryFailure ?? { ok: false, code: "SEARCH_EMPTY", status: res.status, summary: "A busca de itens não retornou candidatos." };
    }
    // 403 aqui é restrição de escopo do endpoint, não credencial inválida.
    if (res.status === 403) siteSearchBlockedUntil = Date.now() + 30 * 60 * 1000;
    return primaryFailure ?? classifyMlSearchFailure(res.status, body);
  } catch {
    return primaryFailure ?? classifyMlSearchFailure();
  }
}


type MLDiscovery = { domain_id?: string; category_id?: string; domain_name?: string };

/**
 * Usa o classificador oficial do Mercado Livre para ancorar a intenção no
 * domínio correto. É público e continua disponível mesmo quando /sites/search
 * é bloqueado pela PolicyAgent do ML.
 */
async function discoverMercadoLivreDomains(query: string): Promise<MLDiscovery[]> {
  try {
    const { callML } = await import("@/lib/srv/ml.functions");
    const res = await callML(`/sites/MLB/domain_discovery/search?q=${encodeURIComponent(query)}`);
    if (!res.ok) return [];
    const json: unknown = await res.json();
    return Array.isArray(json) ? (json as MLDiscovery[]).slice(0, 8) : [];
  } catch {
    return [];
  }
}

// Forward declaration wrapper to avoid TDZ issue if resolveLLMProvider is used before defined
async function resolveLLMProviderSafe() {
  try {
    return await resolveLLMProvider();
  } catch {
    return null;
  }
}

/** Get remaining daily searches for the current user. */
export const assistantGetUsage = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAssistantVip(context.userId);
    return getSearchUsage(context.userId);
  });

/** Dados de depuração restritos a administradores; nunca inclui tokens ou payloads brutos. */
export const assistantGetSearchDebug = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ requestId: z.string().uuid() }).parse(d))
  .handler(async ({ data, context }) => {
    if (!(await isAdminUser(context.userId))) throw new Error("Acesso restrito a administradores.");
    const { data: event, error } = await getAdmin()
      .from("vip_ai_search_events" as any)
      .select("request_id,original_query,intent,product_head,filters,strategy,api_candidates,hard_filtered,ranked_candidates,final_results,rejection_stats,duration_ms,error_code,error_summary,created_at")
      .eq("request_id", data.requestId)
      .maybeSingle();
    if (error) throw new Error(error.message);
    return event ?? null;
  });

/** Generic JSON-mode LLM call used by the universal relevance engine. */
async function llmJson(system: string, user: string): Promise<string | null> {
  const provider = await resolveLLMProviderSafe();
  if (!provider) return null;
  try {
    const res = await fetch(provider.url, {
      method: "POST",
      headers: provider.headers,
      body: JSON.stringify({
        model: provider.model,
        messages: [
          { role: "system", content: system },
          { role: "user", content: user },
        ],
        response_format: { type: "json_object" },
        max_tokens: 500,
        temperature: 0.1,
      }),
      signal: AbortSignal.timeout(10000),
    });
    if (!res.ok) return null;
    const json: any = await res.json();
    return json.choices?.[0]?.message?.content?.trim() ?? null;
  } catch {
    return null;
  }
}

/**
 * BUSCA UNIVERSAL DE PRODUTOS — Mercado Livre.
 * Funciona para qualquer categoria: a IA interpreta a intenção, o catálogo real
 * do ML é consultado e cada candidato é validado pela engine de relevância.
 * Precisão > quantidade: melhor devolver 2 corretos do que 50 aleatórios.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        query: z.string().trim().min(2).max(120),
        /** Quando true, relaxa modelo/atributos secundários (usuário autorizou ampliar). */
        expand: z.boolean().optional(),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const searchRequestId = crypto.randomUUID();
    const startedAt = Date.now();
    const usage = await getSearchUsage(context.userId);
    if (usage.remaining <= 0) {
      await recordVipSearchAudit({
        requestId: searchRequestId,
        userId: context.userId,
        originalQuery: data.query,
        strategy: data.expand ? "expanded" : "strict",
        durationMs: Date.now() - startedAt,
        errorCode: "DAILY_LIMIT_REACHED",
        errorSummary: "O limite diário já estava esgotado antes da busca.",
      });
      return {
        ok: false as const,
        error: "daily_limit_reached",
        message: `Você atingiu o limite diário de ${usage.limit} buscas com IA. Você ainda pode publicar colando o link direto abaixo.`,
        usage,
        searchRequestId,
      };
    }

    const engine = await import("@/lib/srv/search-engine.server");

    // 1) Interpretação universal da intenção (sem regras por categoria).
    // A intenção original permanece íntegra; qualquer relaxamento só acontece
    // quando o usuário seleciona explicitamente a ação de ampliar a busca.
    const intent = await engine.interpretUniversalIntent(data.query, llmJson);

    // O próprio ML informa os domínios/categorias compatíveis com a intenção.
    // Isso impede, por exemplo, "roupa masculina" de retornar fantasia pet.
    const discovery = await discoverMercadoLivreDomains(intent.optimizedQuery || data.query);
    const expectedDomains = new Set(
      discovery.map((d) => d.domain_id).filter((value): value is string => Boolean(value)),
    );
    const expectedCategories = new Set(
      discovery.map((d) => d.category_id).filter((value): value is string => Boolean(value)),
    );

    const recentlyShown = await getRecentlyShown(context.userId);

    // 2) Consulta o catálogo REAL do ML (nada é inventado) — multi-query + paginação
    const pool: AssistantSearchProduct[] = [];
    let lastError: MlSearchFailure | null = null;
    const seen = new Set<string>();
    // Cada pesquisa inicia com uma página de 50 resultados, volume suficiente
    // para o ranking de até cinco itens sem pressionar o rate limit do ML.
    const pages = [0];
    // O domínio oficial identificado pelo ML é enviado à própria API, o que
    // restringe a consulta à classe de produto pedida (TV é TV, perfume é
    // perfume) antes mesmo de qualquer filtro local.
    const primaryDomain = discovery[0]?.domain_id ?? null;
    const queries = engine.buildUniversalQueries(data.query, intent);
    outer: for (let queryIndex = 0; queryIndex < queries.length; queryIndex++) {
      const q = queries[queryIndex];
      // A primeira tentativa usa a âncora oficial; as demais preservam recall
      // para sinônimos, nomes populares e categorias novas do catálogo.
      const domainForQuery = queryIndex === 0 ? primaryDomain : null;
      for (const offset of pages) {
        let r = await searchMercadoLivreProducts(q, 50, offset, domainForQuery);
        // Se a âncora de domínio for restritiva demais, repetimos sem ela.
        if ((!r.ok && r.code === "SEARCH_EMPTY") && domainForQuery) {
          r = await searchMercadoLivreProducts(q, 50, offset);
        }
        if (!r.ok) {
          lastError = r;
          // 429 e falhas de credencial não são resolvidos trocando consulta ou
          // página; insistir multiplica as requisições e prolonga o bloqueio.
          if (["RATE_LIMIT", "AUTH_EXPIRED", "AUTH_INVALID"].includes(r.code)) break outer;
          continue;
        }
        let candidates = r.results;
        if (expectedDomains.size || expectedCategories.size) {
          const anchored = candidates.filter(
            (it) =>
              (!!it.domain_id && expectedDomains.has(it.domain_id)) ||
              (!!it.category_id && expectedCategories.has(it.category_id)),
          );
          // Só ancora quando o classificador oficial encontra candidatos; um
          // discovery genérico/imperfeito nunca pode zerar a busca.
          if (anchored.length >= 3) candidates = anchored;
        }
        const uniq = candidates.filter((it) => it.id && !seen.has(it.id));
        uniq.forEach((it) => seen.add(it.id));
        // Resultados de catálogo podem chegar sem preço (ele vive na oferta
        // vencedora). O resumo entra no ranking; os dados completos são
        // confirmados uma única vez quando o usuário escolhe o produto.
        pool.push(...uniq.filter((it) => it.id && it.title));

        if (!uniq.length) break; // não há mais páginas úteis para esta query
        if (pool.length >= 100) break outer;
      }
      // Paginação só é necessária enquanto o conjunto de candidatos for pequeno
      if (pool.length >= 60) break;
    }

    if (!pool.length) {
      const failure = lastError ?? { ok: false as const, code: "SEARCH_EMPTY" as const, summary: "Nenhum candidato válido foi retornado." };
      await recordVipSearchAudit({
        requestId: searchRequestId,
        userId: context.userId,
        originalQuery: data.query,
        intent: intent as unknown as Record<string, unknown>,
        productHead: intent.productHead,
        filters: { brand: intent.brand, model: intent.model, attributes: intent.attributes.map((a) => a.value), priceMin: intent.priceMin, priceMax: intent.priceMax },
        strategy: data.expand ? "expanded" : "strict",
        apiCandidates: 0,
        finalResults: 0,
        durationMs: Date.now() - startedAt,
        errorCode: failure.code,
        errorSummary: failure.summary,
      });
      return {
        ok: false as const,
        error: failure.code,
        message: messageForMlSearchError(failure),
        usage,
        searchRequestId,
      };
    }

    // 3) Hard filter e ranking estritos. A busca não troca o produto pedido
    // por acessórios ou resultados apenas lexicalmente parecidos.
    let activeIntent = intent;
    let engineOut = engine.runRelevanceEngine(pool, activeIntent, "strict");
    let usedBroadCategoryFallback = false;
    let relaxed = false;
    let relaxLevel = 0;

    // Consultas amplas podem retornar anúncios cujo título começa pela marca.
    // Só quando o ML confirmou o domínio/categoria, usamos essa âncora oficial
    // para recuperar o produto principal sem aceitar acessórios.
    if (!engineOut.accepted.length) {
      const broadCandidates = engine.selectBroadCategoryCandidates(
        pool,
        activeIntent,
        expectedDomains,
        expectedCategories,
      );
      if (broadCandidates.length) {
        engineOut = {
          ...engineOut,
          accepted: broadCandidates,
          rejected: Math.max(0, pool.length - broadCandidates.length),
          stats: { ...engineOut.stats, categoria_ampla_oficial: broadCandidates.length },
        };
        usedBroadCategoryFallback = true;
      }
    }

    // Se a busca estrita falhou completamente, tentamos um modo "loose" (tolerante) 
    // antes de desistir, mesmo sem o flag de expansão, para evitar busca vazia.
    if (!engineOut.accepted.length) {
      const looseOut = engine.runRelevanceEngine(pool, activeIntent, "loose");
      if (looseOut.accepted.length) {
        engineOut = looseOut;
        relaxed = true;
        relaxLevel = 0.5; // Marcador interno para modo loose
      }
    }

    // A expansão é voluntária na interface. Mesmo ampliada, productHead, marca
    // e faixa de preço permanecem rígidos; somente modelo/atributos secundários
    // são relaxados, gradualmente.
    if (data.expand && engineOut.accepted.length < 5) {
      const ladder = engine.relaxationLadder(intent);
      for (let level = 1; level < ladder.length; level++) {
        const candidateIntent = ladder[level];
        const retry = engine.runRelevanceEngine(pool, candidateIntent, "strict");
        if (retry.accepted.length > engineOut.accepted.length) {
          activeIntent = candidateIntent;
          engineOut = retry;
          relaxed = true;
          relaxLevel = level;
        }
        if (engineOut.accepted.length >= 5) break;
      }
    }

    const filters = {
      brand: activeIntent.brand,
      model: activeIntent.model,
      attributes: activeIntent.attributes.map((a) => a.value),
      priceMin: activeIntent.priceMin,
      priceMax: activeIntent.priceMax,
    };
    const priceBlocked = (engineOut.stats["acima_do_preco"] ?? 0) + (engineOut.stats["abaixo_do_preco"] ?? 0);

    if (!engineOut.accepted.length) {
      const consumed = await consumeSearchUsage(context.userId, usage.limit);
      if (!consumed.allowed) {
        await recordVipSearchAudit({
          requestId: searchRequestId, userId: context.userId, originalQuery: data.query,
          intent: activeIntent as unknown as Record<string, unknown>, productHead: activeIntent.productHead,
          filters, strategy: data.expand ? "expanded" : "strict", apiCandidates: pool.length,
          hardFiltered: Math.max(0, pool.length - engineOut.accepted.length), rankedCandidates: engineOut.accepted.length,
          finalResults: 0, rejectionStats: engineOut.stats, durationMs: Date.now() - startedAt,
          errorCode: "DAILY_LIMIT_REACHED", errorSummary: "O limite foi atingido enquanto a busca estava em andamento.",
        });
        return {
          ok: false as const,
          error: "daily_limit_reached",
          message: `Você atingiu o limite diário de ${usage.limit} buscas com IA. Você ainda pode publicar colando o link direto abaixo.`,
          usage: { ...usage, used: consumed.used, remaining: 0 },
          searchRequestId,
        };
      }
      const nextUsage = { ...usage, used: consumed.used, remaining: Math.max(0, usage.limit - consumed.used) };
      await recordVipSearchAudit({
        requestId: searchRequestId, userId: context.userId, originalQuery: data.query,
        intent: activeIntent as unknown as Record<string, unknown>, productHead: activeIntent.productHead,
        filters, strategy: data.expand ? "expanded" : "strict", apiCandidates: pool.length,
        hardFiltered: Math.max(0, pool.length - engineOut.accepted.length), rankedCandidates: 0,
        finalResults: 0, rejectionStats: engineOut.stats, durationMs: Date.now() - startedAt,
      });
      return {
        ok: true as const,
        results: [] as AssistantSearchProduct[],
        precision: { pool: pool.length, matched: 0, relaxed, relaxLevel, broadCategoryFallback: usedBroadCategoryFallback, filters, domain: engineOut.domain },
        message:
                      priceBlocked > 0 && activeIntent.priceMax
            ? `Encontrei ${activeIntent.productHead} no catálogo, mas nenhum dentro de R$ ${activeIntent.priceMax}. Quer aumentar o valor ou tentar outro termo?`

            : `Não encontrei nenhum produto que corresponda exatamente a "${data.query}" no catálogo do Mercado Livre. ` +
              "Quer que eu amplie a busca (sem modelo/variação específica) ou prefere tentar outro termo?",
        intent: {
          productHead: activeIntent.productHead,
          optimizedQuery: activeIntent.optimizedQuery,
          intentType: activeIntent.intentType,
        },
        usage: nextUsage,
        searchRequestId,
      };
    }

    // 4) Rotação: evita repetir o que o usuário já viu, sem sacrificar precisão.
    // A busca retorna somente o resumo leve do catálogo. Fotos, descrição,
    // preço final e avaliações são buscados na publicação do item escolhido.
    const fresh = engineOut.accepted.filter((it) => !recentlyShown.has(it.id));
    const workingPool = fresh.length >= 3 ? fresh : engineOut.accepted;

    // 5) Máximo 5 — precisão acima de quantidade
    const results = diversifyTopResults(workingPool, context.userId, 5).slice(0, 5);

    const consumed = await consumeSearchUsage(context.userId, usage.limit);
    if (!consumed.allowed) {
      await recordVipSearchAudit({
        requestId: searchRequestId, userId: context.userId, originalQuery: data.query,
        intent: activeIntent as unknown as Record<string, unknown>, productHead: activeIntent.productHead,
        filters, strategy: data.expand ? "expanded" : "strict", apiCandidates: pool.length,
        hardFiltered: Math.max(0, pool.length - engineOut.accepted.length), rankedCandidates: engineOut.accepted.length,
        finalResults: 0, rejectionStats: engineOut.stats, durationMs: Date.now() - startedAt,
        errorCode: "DAILY_LIMIT_REACHED", errorSummary: "O limite foi atingido enquanto a busca estava em andamento.",
      });
      return {
        ok: false as const,
        error: "daily_limit_reached",
        message: `Você atingiu o limite diário de ${usage.limit} buscas com IA. Você ainda pode publicar colando o link direto abaixo.`,
        usage: { ...usage, used: consumed.used, remaining: 0 },
        searchRequestId,
      };
    }
    await recordShownProducts(context.userId, results.map((r) => r.id));
    const nextUsage = { ...usage, used: consumed.used, remaining: Math.max(0, usage.limit - consumed.used) };
    await recordVipSearchAudit({
      requestId: searchRequestId, userId: context.userId, originalQuery: data.query,
      intent: activeIntent as unknown as Record<string, unknown>, productHead: activeIntent.productHead,
      filters, strategy: data.expand ? "expanded" : "strict", apiCandidates: pool.length,
      hardFiltered: Math.max(0, pool.length - engineOut.accepted.length), rankedCandidates: engineOut.accepted.length,
      finalResults: results.length, rejectionStats: engineOut.stats, durationMs: Date.now() - startedAt,
    });
    return {
      ok: true as const,
      results,
      precision: {
        pool: pool.length,
        matched: engineOut.accepted.length,
        relaxed,
        relaxLevel,
        broadCategoryFallback: usedBroadCategoryFallback,
        filters,
        domain: engineOut.domain,
        officialDomains: Array.from(expectedDomains),
      },

      message:
        results.length < 3
          ? `Encontrei ${results.length} produto(s) que realmente correspondem à sua busca. Prefiro te mostrar poucos e certos. Quer que eu amplie?`
          : undefined,
      intent: {
        productHead: activeIntent.productHead,
        optimizedQuery: activeIntent.optimizedQuery,
        intentType: activeIntent.intentType,
      },
      usage: nextUsage,
      searchRequestId,
    };
  });


/** Save the chosen product as pending; returns the pending row id. */
export const assistantSelectProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      productId: z.string().trim().min(3).max(64),
      permalink: z.string().trim().max(2048).optional(),
      title: z.string().trim().max(500).optional(),
      thumbnail: z.string().trim().max(2048).optional(),
      price: z.number().nonnegative().optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const admin = getAdmin();
    // Clean up old pendings for this user (keep only latest)
    await admin
      .from("vip_pending_publications" as any)
      .delete()
      .eq("user_id", context.userId);
    const { data: row, error } = await admin
      .from("vip_pending_publications" as any)
      .insert({
        user_id: context.userId,
        ml_product_id: data.productId,
        permalink: data.permalink ?? null,
        title: data.title ?? null,
        thumbnail: data.thumbnail ?? null,
        price: data.price ?? null,
      })
      .select("id")
      .single();
    if (error) throw new Error(error.message);
    return { ok: true as const, pendingId: (row as any).id as string };
  });

/**
 * Importa uma URL oficial compartilhada pelo Mercado Livre antes do link de
 * afiliado. A resolução e os dados vêm da API; o cliente nunca escolhe título,
 * foto ou preço por conta própria.
 */
export const assistantImportProductFromLink = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ sourceUrl: z.string().trim().min(12).max(2048) }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const sourceUrl = data.sourceUrl.trim();
    let decoded = sourceUrl;
    for (let i = 0; i < 2; i++) {
      try {
        const next = decodeURIComponent(decoded);
        if (next === decoded) break;
        decoded = next;
      } catch {
        break;
      }
    }

    try {
      const parsed = new URL(sourceUrl);
      if (!/^https?:$/.test(parsed.protocol) || !ML_AFFILIATE_HOST.test(parsed.hostname)) {
        return {
          ok: false as const,
          error: "invalid_url",
          message: "Cole uma URL oficial do Mercado Livre com MLB ou MLBU.",
        };
      }
    } catch {
      return {
        ok: false as const,
        error: "invalid_url",
        message: "Cole uma URL oficial do Mercado Livre com MLB ou MLBU.",
      };
    }

    if (!/(?:MLB|MLBU)-?\d{6,15}/i.test(decoded)) {
      return {
        ok: false as const,
        error: "missing_id",
        message: "A URL precisa conter o identificador oficial MLB ou MLBU do produto.",
      };
    }

    try {
      const { fetchMLProduct } = await import("@/lib/srv/ml.functions");
      const product: any = await fetchMLProduct({ data: { url: sourceUrl } });
      const productId = String(product?.ml_item_id ?? "").toUpperCase();
      if (!/^MLB\d{6,15}$/.test(productId) || !String(product?.title ?? "").trim()) {
        return {
          ok: false as const,
          error: "not_found",
          message: "A API do Mercado Livre não retornou um produto ativo para essa URL.",
        };
      }
      return {
        ok: true as const,
        sourceUrl,
        productId,
        title: String(product.title),
        description: String(product.description ?? ""),
        price: Number(product.current_price ?? 0),
        original_price: product.original_price == null ? null : Number(product.original_price),
        discount: Number(product.discount_percentage ?? 0),
        thumbnail: String(product.thumbnail ?? ""),
        images: Array.isArray(product.images) ? product.images.map(String).filter(Boolean).slice(0, 30) : [],
        free_shipping: Boolean(product.free_shipping),
        permalink: String(product.permalink || sourceUrl),
      };
    } catch (error) {
      console.error("[assistantImportProductFromLink] Mercado Livre API failure", {
        message: error instanceof Error ? error.message : "unknown",
      });
      return {
        ok: false as const,
        error: "api_failed",
        message: "Não foi possível carregar esse produto agora. Verifique a URL e tente novamente.",
      };
    }
  });

/**
 * Fetch full ML product detail (pictures, description, price, reviews) for the
 * rich preview shown in the assistant BEFORE the user pastes the affiliate link.
 * Uses the authenticated ML integration; falls back to /products for catalog IDs.
 */
export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      productId: z.string().trim().min(3).max(64),
      pendingId: z.string().uuid().optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const { callML } = await import("@/lib/srv/ml.functions");
    const id = data.productId;
    const isCatalog = /^MLB\d{6,15}$/i.test(id) && id.length <= 12;
    // Try item endpoint first (works for item IDs)
    const [itemRes, descRes, pricesRes] = await Promise.all([
      callML(`/items/${id}`, { signal: AbortSignal.timeout(12000) }),
      callML(`/items/${id}/description`, { signal: AbortSignal.timeout(10000) }),
      callML(`/items/${id}/prices`, { signal: AbortSignal.timeout(8000) }),
    ]);
    let item: any | null = null;
    let description = "";
    let attributes: Array<{ name: string; value: string }> = [];
    if (itemRes.ok) {
      item = await itemRes.json();
      if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
      if (descRes.ok) {
        const d = await descRes.json();
        description = String(d?.plain_text || d?.text || "").slice(0, 5000);
      }
    } else if (isCatalog) {
      const catRes = await callML(`/products/${id}`);
      if (catRes.ok) {
        const product: any = await catRes.json();
        item = {
          id,
          title: product.name || "Produto Mercado Livre",
          price: Number(product.buy_box_winner?.price ?? product.price ?? 0),
          original_price: product.buy_box_winner?.original_price ?? null,
          pictures: Array.isArray(product.pictures) ? product.pictures : [],
          secure_thumbnail: product.main_picture?.secure_url || product.main_picture?.url,
          thumbnail: product.main_picture?.secure_url || product.main_picture?.url,
          shipping: { free_shipping: false },
          available_quantity: 1,
          status: "active",
          attributes: product.attributes,
        };
        description = String(product?.short_description?.content || "").slice(0, 5000);
      }
    }
    if (!item) {
      return { ok: false as const, error: "not_found", message: "Não foi possível carregar o produto." };
    }

    const images: string[] = Array.isArray(item.pictures)
      ? item.pictures
          .map((pic: any) => String(pic.secure_url || pic.url || "").replace("http://", "https://"))
          .filter(Boolean)
      : [];
    const thumbnail = String(item.secure_thumbnail || item.thumbnail || images[0] || "").replace("http://", "https://");
    if (Array.isArray(item.attributes)) {
      attributes = item.attributes
        .map((a: any) => ({ name: String(a?.name ?? ""), value: String(a?.value_name ?? "") }))
        .filter((a: any) => a.name && a.value)
        .slice(0, 12);
    }
    if (!description && attributes.length) {
      description = attributes.map((a) => `${a.name}: ${a.value}`).join(" • ");
    }

    // Try to fetch reviews (comments-like). Endpoint sometimes 404s.
    let reviews: Array<{
      id: string;
      title: string;
      content: string;
      rating: number;
      likes: number;
      dislikes: number;
      date: string;
      reviewer: string | null;
    }> = [];
    let ratingAvg: number | null = null;
    let ratingCount: number | null = null;
    try {
      const rRes = await callML(`/reviews/item/${id}?limit=20`, { signal: AbortSignal.timeout(8000) });
      if (rRes.ok) {
        const rJson: any = await rRes.json();
        ratingAvg = rJson?.rating_average ?? null;
        ratingCount = rJson?.paging?.total ?? null;
        const list = Array.isArray(rJson?.reviews) ? rJson.reviews : [];
        reviews = list.slice(0, 20).map((r: any) => ({
          id: String(r?.id ?? Math.random()),
          title: String(r?.title ?? ""),
          content: String(r?.content ?? "").slice(0, 1000),
          rating: Number(r?.rate ?? 0),
          likes: Number(r?.likes ?? 0),
          dislikes: Number(r?.dislikes ?? 0),
          date: String(r?.date_created ?? ""),
          reviewer: r?.reviewer_id ? String(r.reviewer_id) : null,
        }));
      }
    } catch {}

    const priceInfo = extractMLPrice(item);
    const current = priceInfo.price;
    const original = priceInfo.original_price;
    const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;

    const snapshot = {
      ok: true as const,
      productId: id,
      title: String(item.title ?? ""),
      price: current,
      original_price: original,
      discount,
      free_shipping: Boolean(item.shipping?.free_shipping),
      available_quantity: Number(item.available_quantity ?? 0),
      thumbnail,
      images,
      description,
      attributes,
      reviews,
      rating_average: ratingAvg,
      rating_count: ratingCount,
      sold_quantity: Number(item.sold_quantity ?? 0),
      fetched_at: new Date().toISOString(),
    };

    // A captura pertence ao usuário autenticado e fica vinculada à seleção.
    // A publicação reaproveita esses dados, evitando uma segunda rodada de
    // chamadas para fotos, descrição, preços e avaliações.
    if (data.pendingId) {
      await getAdmin()
        .from("vip_pending_publications" as any)
        .update({
          product_snapshot: snapshot as any,
          title: snapshot.title,
          thumbnail: snapshot.thumbnail,
          price: snapshot.price,
        } as any)
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId);
    }

    return snapshot;
  });

/**
 * Resolve any ML share/affiliate URL to a canonical URL and try to extract MLB ID.
 * Follows redirects (up to 3 hops) manually so we can inspect Location headers,
 * including short links like mercadolivre.com/sec/... and mercadolivre.com/social/....
 */
const ML_AFFILIATE_HOST = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i;

function isAllowedAffiliateUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (url.protocol === "https:" || url.protocol === "http:") && ML_AFFILIATE_HOST.test(url.hostname);
  } catch {
    return false;
  }
}

async function resolveAffiliateUrl(input: string): Promise<{ finalUrl: string; mlbId: string | null }> {
  let current = input.trim();
  if (!isAllowedAffiliateUrl(current)) return { finalUrl: "", mlbId: null };
  for (let i = 0; i < 4; i++) {
    try {
      const res = await fetch(current, {
        method: "GET",
        redirect: "manual",
        signal: AbortSignal.timeout(10000),
        headers: { "User-Agent": "Mozilla/5.0 AfilishopBot/1.0" },
      });
      const loc = res.headers.get("location");
      if (loc && res.status >= 300 && res.status < 400) {
        try {
          const next = new URL(loc, current).toString();
          if (!isAllowedAffiliateUrl(next)) return { finalUrl: "", mlbId: null };
          current = next;
          continue;
        } catch {
          break;
        }
      }
      break;
    } catch {
      break;
    }
  }
  // Try to find MLB id in the resolved URL
  const patterns = [
    /[?&]wid=(MLB\d+)/i,
    /[?&]item_id=(MLB\d+)/i,
    /pdp_filters=item_id:(MLB\d+)/i,
    /\/(MLB-?\d{6,15})/i,
  ];
  for (const p of patterns) {
    const m = current.match(p);
    if (m) return { finalUrl: current, mlbId: m[1].replace("-", "") };
  }
  return { finalUrl: current, mlbId: null };
}

/** Validate that the pasted affiliate link points to the previously selected product. */
export const assistantValidateAffiliate = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      pendingId: z.string().uuid(),
      affiliateUrl: z.string().trim().min(5).max(2048),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const admin = getAdmin();
    const { data: pending } = await admin
      .from("vip_pending_publications" as any)
      .select("*")
      .eq("id", data.pendingId)
      .eq("user_id", context.userId)
      .maybeSingle();
    if (!pending) {
      return { ok: false as const, error: "pending_not_found", message: "Seleção expirada. Escolha o produto novamente." };
    }
    const p: any = pending;
    if (!isAllowedAffiliateUrl(data.affiliateUrl)) {
      return { ok: false as const, error: "invalid_domain", message: "O link precisa pertencer ao domínio oficial do Mercado Livre." };
    }
    const { finalUrl, mlbId } = await resolveAffiliateUrl(data.affiliateUrl);
    if (!finalUrl) {
      return { ok: false as const, error: "invalid_domain", message: "Não foi possível validar o redirecionamento do link do Mercado Livre." };
    }
    if (mlbId && mlbId !== p.ml_product_id) {
      // Allow catalog match (/p/MLB...) — permalink may share the item base
      const looksLikeSame =
        p.permalink && (finalUrl.includes(p.ml_product_id) || (p.permalink as string).includes(mlbId));
      if (!looksLikeSame) {
        return {
          ok: false as const,
          error: "product_mismatch",
          message: `Este link aponta para ${mlbId}, mas você selecionou ${p.ml_product_id}. Gere o link do produto correto.`,
        };
      }
    }
    return { ok: true as const, finalUrl, mlbId: mlbId ?? p.ml_product_id };
  });

/**
 * Publish the selected snapshot in the next free slot. Normally no extra ML
 * request is needed: the full snapshot was captured once after selection.
 * A direct ML capture remains only as a contingency for missing/expired data.
 */
export const assistantPublish = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      pendingId: z.string().uuid(),
      affiliateUrl: z.string().trim().min(5).max(2048),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const admin = getAdmin();
    const { data: pending } = await admin
      .from("vip_pending_publications" as any)
      .select("*")
      .eq("id", data.pendingId)
      .eq("user_id", context.userId)
      .maybeSingle();
    if (!pending) {
      return { ok: false as const, error: "pending_not_found", message: "Seleção expirada." };
    }
    const p: any = pending;
    if (!isAllowedAffiliateUrl(data.affiliateUrl)) {
      return { ok: false as const, error: "invalid_domain", message: "O link precisa pertencer ao domínio oficial do Mercado Livre." };
    }

    // Fetch ML item details through the configured Mercado Livre integration.
    // Direct public calls now return 403 for many endpoints, so keep this on
    // the same authenticated path used by the search routine.
    const affiliateResolved = await resolveAffiliateUrl(data.affiliateUrl);
    if (!affiliateResolved.finalUrl) {
      return { ok: false as const, error: "invalid_domain", message: "Não foi possível validar o redirecionamento do link do Mercado Livre." };
    }
    if (affiliateResolved.mlbId && affiliateResolved.mlbId !== String(p.ml_product_id)) {
      const matchesSelected = Boolean(
        p.permalink &&
        (affiliateResolved.finalUrl.includes(String(p.ml_product_id)) || String(p.permalink).includes(affiliateResolved.mlbId)),
      );
      if (!matchesSelected) {
        return {
          ok: false as const,
          error: "product_mismatch",
          message: "O link de afiliado não corresponde ao produto selecionado. Gere um link para o item correto.",
        };
      }
    }
    const mlbId = affiliateResolved.mlbId || String(p.ml_product_id);
    const snapshot: any = p.product_snapshot;
    const snapshotAge = Date.now() - Date.parse(String(snapshot?.fetched_at || ""));
    const hasFreshSnapshot = Boolean(
      snapshot?.ok &&
      snapshot?.productId === String(p.ml_product_id) &&
      Number(snapshot?.price) > 0 &&
      Boolean(snapshot?.thumbnail) &&
      Number.isFinite(snapshotAge) &&
      snapshotAge >= 0 &&
      snapshotAge <= 30 * 60 * 1000,
    );

    let item: any | null = null;
    let desc: any | null = null;
    let reviewsPayload: any | null = null;

    if (hasFreshSnapshot) {
      item = {
        id: mlbId,
        title: snapshot.title,
        price: snapshot.price,
        original_price: snapshot.original_price,
        pictures: (Array.isArray(snapshot.images) ? snapshot.images : []).map((url: string) => ({ secure_url: url })),
        secure_thumbnail: snapshot.thumbnail,
        thumbnail: snapshot.thumbnail,
        shipping: { free_shipping: Boolean(snapshot.free_shipping) },
        status: "active",
        available_quantity: Number(snapshot.available_quantity ?? 0),
        sold_quantity: Number(snapshot.sold_quantity ?? 0),
        attributes: (Array.isArray(snapshot.attributes) ? snapshot.attributes : []).map((attribute: any) => ({
          name: attribute.name,
          value_name: attribute.value,
        })),
      };
      desc = { plain_text: String(snapshot.description || "") };
      reviewsPayload = {
        rating_average: snapshot.rating_average,
        paging: { total: snapshot.rating_count },
        reviews: Array.isArray(snapshot.reviews) ? snapshot.reviews : [],
      };
    } else {
      // Contingência: se a prévia expirou ou falhou, a publicação ainda faz
      // uma única captura completa e persiste o resultado para a Home.
      const { callML } = await import("@/lib/srv/ml.functions");
      const [itemRes, descRes, pricesRes, reviewsRes] = await Promise.all([
        callML(`/items/${mlbId}`, { signal: AbortSignal.timeout(15000) }),
        callML(`/items/${mlbId}/description`, { signal: AbortSignal.timeout(10000) }),
        callML(`/items/${mlbId}/prices`, { signal: AbortSignal.timeout(8000) }),
        callML(`/reviews/item/${mlbId}?limit=20`, { signal: AbortSignal.timeout(8000) }),
      ]);
      desc = descRes.ok ? await descRes.json().catch(() => null) : null;
      reviewsPayload = reviewsRes.ok ? await reviewsRes.json().catch(() => null) : null;
      if (itemRes.ok) {
        item = await itemRes.json();
        if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
      } else {
        const body = await itemRes.text().catch(() => "");
        console.log("[assistantPublish] ML_ITEM_ERROR", JSON.stringify({ mlbId, status: itemRes.status, body: body.slice(0, 2000) }));
        const catalogId = String(p.ml_product_id || "");
        const catalogRes = /^MLB\d{6,15}$/i.test(catalogId) ? await callML(`/products/${catalogId}`) : null;
        if (catalogRes?.ok) {
          const product: any = await catalogRes.json();
          const pictures = Array.isArray(product.pictures)
            ? product.pictures.map((pic: any) => ({ secure_url: pic.secure_url || pic.url })).filter((pic: any) => pic.secure_url)
            : [];
          const catPrice = extractMLPrice(product);
          item = {
            id: catalogId,
            title: product.name || p.title || "Produto Mercado Livre",
            description: summarizeCatalogAttributes(product),
            price: catPrice.price || Number(p.price ?? 0),
            original_price: catPrice.original_price,
            pictures,
            secure_thumbnail: product.main_picture?.secure_url || product.main_picture?.url || p.thumbnail,
            thumbnail: product.main_picture?.secure_url || product.main_picture?.url || p.thumbnail,
            shipping: { free_shipping: false },
            status: "active",
            available_quantity: 1,
            sold_quantity: Number(product.sold_quantity ?? 0),
            attributes: product.attributes,
          };
        } else {
          return { ok: false as const, error: "ml_fetch_failed", message: `Não foi possível carregar o produto (${itemRes.status}).` };
        }
      }
    }
    const images: string[] = Array.isArray(item.pictures)
      ? item.pictures
          .map((pic: any) => String(pic.secure_url || pic.url || "").replace("http://", "https://"))
          .filter(Boolean)
      : [];
    const thumbnail = String(item.secure_thumbnail || item.thumbnail || images[0] || "").replace("http://", "https://");
    const priceInfo = extractMLPrice(item);
    let current = priceInfo.price;
    let original = priceInfo.original_price;
    // Fallback final: preço da seleção pendente se a API não devolveu nada
    if (!current || current <= 0) current = Number(p.price ?? 0);
    if (!current || current <= 0) {
      return {
        ok: false as const,
        error: "price_missing",
        message: "Não consegui confirmar o preço desse produto na API do Mercado Livre. Escolha outro resultado com preço visível.",
      };
    }
    const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;
    const description = (desc?.plain_text || desc?.text || item.description || p.description || "").slice(0, 5000);
    const attributes = Array.isArray(item.attributes)
      ? item.attributes
          .map((attribute: any) => ({
            name: String(attribute?.name ?? ""),
            value: String(attribute?.value ?? attribute?.value_name ?? ""),
          }))
          .filter((attribute: any) => attribute.name && attribute.value)
          .slice(0, 30)
      : [];
    const reviewList = Array.isArray(reviewsPayload?.reviews) ? reviewsPayload.reviews : [];
    const reviews = reviewList.slice(0, 20).map((review: any) => ({
      id: String(review?.id ?? crypto.randomUUID()),
      title: String(review?.title ?? ""),
      content: String(review?.content ?? "").slice(0, 1000),
      rating: Number(review?.rating ?? review?.rate ?? 0),
      likes: Number(review?.likes ?? 0),
      dislikes: Number(review?.dislikes ?? 0),
      date: String(review?.date ?? review?.date_created ?? ""),
    }));
    const ratingAverage = Number(reviewsPayload?.rating_average);
    const ratingCount = Number(reviewsPayload?.paging?.total ?? reviewsPayload?.rating_count);
    const homeImages = images.length ? images : thumbnail ? [thumbnail] : [];
    if (!thumbnail || !homeImages.length) {
      return {
        ok: false as const,
        error: "image_missing",
        message: "Não consegui confirmar uma foto válida desse produto. Escolha outro resultado.",
      };
    }
    console.log("[assistantPublish] PRODUCT_SNAPSHOT_READY", JSON.stringify({
      mlbId,
      current,
      original,
      reusedSnapshot: hasFreshSnapshot,
      images: homeImages.length,
    }));

    const basePayload = {
      user_id: context.userId,
      ml_item_id: mlbId,
      // Preserva o link que o afiliado gerou; o URL resolvido serve apenas à validação.
      affiliate_link: data.affiliateUrl,
      original_affiliate_url: data.affiliateUrl,
      title: String(item.title ?? p.title ?? ""),
      description,
      current_price: current,
      original_price: original,
      discount_percentage: discount,
      images: homeImages as any,
      thumbnail,
      availability: item.status === "active" && (item.available_quantity ?? 0) > 0,
      quantity: item.available_quantity ?? 0,
      attributes: attributes as any,
      reviews: reviews as any,
      rating_average: Number.isFinite(ratingAverage) && ratingAverage > 0 ? ratingAverage : null,
      rating_count: Number.isFinite(ratingCount) && ratingCount > 0 ? ratingCount : null,
      free_shipping: Boolean(item.shipping?.free_shipping),
      sold_quantity: Number(item.sold_quantity ?? 0),
      last_updated: new Date().toISOString(),
    };

    // A capacidade é determinada no banco pelo plano ativo. Inserimos (em vez de
    // upsert) para nunca sobrescrever uma publicação existente caso duas abas
    // tentem publicar ao mesmo tempo; um conflito de unicidade é reavaliado.
    let slot: number | null = null;
    let saveErr: { code?: string; message: string } | null = null;
    for (let attempt = 0; attempt < 3; attempt++) {
      const { data: reservedSlot, error: reserveErr } = await admin.rpc(
        "reserve_ml_product_slot" as any,
        { _user_id: context.userId } as any,
      );
      if (reserveErr) {
        return { ok: false as const, error: "slot_unavailable", message: reserveErr.message };
      }
      const candidateSlot = Number(reservedSlot);
      if (!Number.isInteger(candidateSlot) || candidateSlot < 1) {
        return { ok: false as const, error: "slot_unavailable", message: "Não foi possível reservar um slot de publicação." };
      }
      const { error } = await admin
        .from("ml_products")
        .insert({ ...basePayload, slot_number: candidateSlot });
      if (!error) {
        slot = candidateSlot;
        saveErr = null;
        break;
      }
      saveErr = error;
      if (error.code !== "23505") break;
    }
    if (!slot || saveErr) {
      return {
        ok: false as const,
        error: "save_failed",
        message: saveErr?.message || "Não foi possível reservar um slot de publicação.",
      };
    }
    const payload = { ...basePayload, slot_number: slot };

    // Cleanup pending
    await admin
      .from("vip_pending_publications" as any)
      .delete()
      .eq("id", data.pendingId)
      .eq("user_id", context.userId);

    return { ok: true as const, slot, mlItemId: mlbId, title: payload.title };
  });

/**
 * LLM wrapper para o Assistente VIP.
 * Ordem de preferência:
 *   1) xAI Grok (XAI_API_KEY env, model: grok-4-latest) — canal oficial
 *   2) Groq Cloud (llama-3.3-70b-versatile) — fallback legado
 *   3) Frases determinísticas
 */
async function loadGroqKey(): Promise<string> {
  const admin = getAdmin();
  const { data } = await admin
    .from("app_secrets" as any)
    .select("value")
    .eq("key", "ai_keys")
    .maybeSingle();
  return ((data as any)?.value as any)?.groq_api_key ?? "";
}

type LLMProvider = { url: string; headers: Record<string, string>; model: string; name: "grok" | "groq" | "lovable" };

async function resolveLLMProvider(): Promise<LLMProvider | null> {
  const xaiKey = (process.env.XAI_API_KEY ?? "").trim();
  if (xaiKey) {
    return {
      name: "grok",
      url: "https://api.x.ai/v1/chat/completions",
      headers: { Authorization: `Bearer ${xaiKey}`, "Content-Type": "application/json" },
      model: "grok-4-latest",
    };
  }
  const groqKey = await loadGroqKey();
  if (groqKey) {
    return {
      name: "groq",
      url: "https://api.groq.com/openai/v1/chat/completions",
      headers: { Authorization: `Bearer ${groqKey}`, "Content-Type": "application/json" },
      model: "llama-3.3-70b-versatile",
    };
  }
  const lovableKey = (process.env.LOVABLE_API_KEY ?? "").trim();
  if (lovableKey) {
    return {
      name: "lovable",
      url: "https://ai.gateway.lovable.dev/v1/chat/completions",
      headers: {
        "Lovable-API-Key": lovableKey,
        "Content-Type": "application/json",
      },
      model: "google/gemini-3.6-flash",
    };
  }
  return null;
}

const FALLBACK_MESSAGES: Record<string, string> = {
  greeting: "Oba, o que vamos publicar hoje?",
  no_results: "Não achei produtos com esse termo. Tenta um nome mais específico (marca, modelo)?",
  results: "Encontrei 5 opções incríveis pra você! Qual delas quer publicar? É só tocar em uma abaixo.",
  ask_affiliate: "Perfeito! 🔗 Abra esse produto no Mercado Livre, gere o seu link de afiliado e cole aqui embaixo.",
  invalid_link: "Esse link não bate com o produto selecionado. Confirme se você gerou o link do produto certo.",
  ready_to_publish: "✅ Link de afiliado validado! Toque em Publicar para enviar tudo pra sua vitrine.",
  published: "🎉 Pronto! Produto publicado na sua página. Quer cadastrar outro?",
  limit_reached: "Você atingiu o limite diário de buscas com IA. Ainda dá pra publicar colando o link direto abaixo.",
};

export const assistantChat = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      stage: z.enum([
        "greeting",
        "no_results",
        "results",
        "ask_affiliate",
        "invalid_link",
        "ready_to_publish",
        "published",
        "limit_reached",
      ]),
      context: z.string().max(400).optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAssistantVip(context.userId);
    const provider = await resolveLLMProvider();
    if (!provider) return { ok: true as const, message: FALLBACK_MESSAGES[data.stage], provider: "fallback" as const };

    const systemPrompt =
      "Você é o Assistente VIP do AfiliShop, copiloto de afiliados do Mercado Livre. Fale português brasileiro, tom amigável, direto e motivador (máx 2 frases curtas). Nunca invente dados de produto. Regras fixas: a saudação inicial DEVE ser exatamente 'Oba, o que vamos publicar hoje?' (sem emojis e sem variações). Nas outras etapas, conduza o usuário para o próximo passo (buscar, escolher 1 de 5, colar link de afiliado, publicar).";
    const userPrompt =
      `Estágio: ${data.stage}. Mensagem base: "${FALLBACK_MESSAGES[data.stage]}". ` +
      (data.context ? `Contexto: ${data.context}. ` : "") +
      (data.stage === "greeting"
        ? "Responda EXATAMENTE com a mensagem base, sem alterar uma vírgula."
        : "Reescreva de forma natural, curta e amigável mantendo o propósito.");

    try {
      const res = await fetch(provider.url, {
        method: "POST",
        headers: provider.headers,
        body: JSON.stringify({
          model: provider.model,
          messages: [
            { role: "system", content: systemPrompt },
            { role: "user", content: userPrompt },
          ],
          max_tokens: 200,
          temperature: 0.6,
        }),
        signal: AbortSignal.timeout(12000),
      });
      if (!res.ok) return { ok: true as const, message: FALLBACK_MESSAGES[data.stage], provider: "fallback" as const };
      const json: any = await res.json();
      const content = json.choices?.[0]?.message?.content?.trim() ?? "";
      return { ok: true as const, message: content || FALLBACK_MESSAGES[data.stage], provider: provider.name };
    } catch {
      return { ok: true as const, message: FALLBACK_MESSAGES[data.stage], provider: "fallback" as const };
    }
  });
