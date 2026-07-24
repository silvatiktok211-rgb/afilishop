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
import { searchMLProducts, fetchMLProduct, saveMLProduct } from "@/lib/srv/ml.functions";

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

// Daily search limits per tier (0=Free, 1=Verificado, 2=PRO, 3=VIP/Dominante)
const DAILY_LIMIT_BY_TIER: Record<number, number> = { 0: 3, 1: 10, 2: 30, 3: 100 };

async function getUserTier(userId: string): Promise<number> {
  const admin = getAdmin();
  const { data } = await admin
    .from("user_subscriptions")
    .select("tier")
    .eq("user_id", userId)
    .maybeSingle();
  return Number((data as any)?.tier ?? 0);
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

async function incrementSearchUsage(userId: string) {
  const admin = getAdmin();
  const day = todayUTC();
  const { data: existing } = await admin
    .from("vip_ai_search_usage" as any)
    .select("count")
    .eq("user_id", userId)
    .eq("day", day)
    .maybeSingle();
  const next = Number((existing as any)?.count ?? 0) + 1;
  await admin
    .from("vip_ai_search_usage" as any)
    .upsert(
      { user_id: userId, day, count: next, updated_at: new Date().toISOString() },
      { onConflict: "user_id,day" },
    );
  return next;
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
  let price = Number(it?.price ?? 0);
  let original = it?.original_price ? Number(it.original_price) : null;

  if ((!price || price <= 0) && Array.isArray(it?.prices?.prices)) {
    const arr = it.prices.prices as any[];
    const promo = arr.find((p) => p?.type === "promotion" && Number(p?.amount) > 0);
    const std = arr.find((p) => p?.type === "standard" && Number(p?.amount) > 0);
    const anyP = arr.find((p) => Number(p?.amount) > 0);
    const chosen = promo || std || anyP;
    if (chosen) {
      price = Number(chosen.amount);
      if (promo && std && Number(std.amount) > price) original = Number(std.amount);
    }
  }

  if ((!price || price <= 0) && it?.buy_box_winner?.price) {
    price = Number(it.buy_box_winner.price);
    if (it.buy_box_winner.original_price) original = Number(it.buy_box_winner.original_price);
  }

  return { price: price > 0 ? price : 0, original_price: original && original > 0 ? original : null };
}

function normalizeSearchProduct(it: any): AssistantSearchProduct {
  const thumbnail = String(it.thumbnail || it.secure_thumbnail || "").replace("http://", "https://");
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
  };
}

function normalizeCatalogSearchProduct(product: any): AssistantSearchProduct {
  const id = String(product.catalog_product_id || product.id || "");
  const pictures = Array.isArray(product.pictures) ? product.pictures : [];
  const thumbnail = String(product.main_picture?.secure_url || product.main_picture?.url || pictures[0]?.secure_url || pictures[0]?.url || "").replace("http://", "https://");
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

async function searchMercadoLivreProducts(
  query: string,
  limit = 50,
): Promise<{ ok: true; results: AssistantSearchProduct[] } | { ok: false; status: number; body: string }> {
  const { callML } = await import("@/lib/srv/ml.functions");
  const endpoint = `/sites/MLB/search?q=${encodeURIComponent(query)}&limit=${limit}`;
  const res = await callML(endpoint);
  const body = await res.text().catch(() => "");
  console.log("[assistantSearch] ML_SEARCH", JSON.stringify({ query, endpoint, status: res.status, body: body.slice(0, 500) }));
  let json: any = null;
  try {
    json = body ? JSON.parse(body) : null;
  } catch {
    json = null;
  }
  if (res.ok) {
    const results = Array.isArray(json?.results) ? json.results.map(normalizeSearchProduct) : [];
    if (results.length) return { ok: true, results };
  }

  const catalogEndpoint = `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(query)}&limit=${limit}`;
  const catalogRes = await callML(catalogEndpoint);
  const catalogBody = await catalogRes.text().catch(() => "");
  console.log("[assistantSearch] ML_CATALOG_SEARCH", JSON.stringify({ query, endpoint: catalogEndpoint, status: catalogRes.status, body: catalogBody.slice(0, 500) }));
  if (!catalogRes.ok) return { ok: false, status: catalogRes.status, body: catalogBody || body };
  let catalogJson: any = null;
  try {
    catalogJson = catalogBody ? JSON.parse(catalogBody) : null;
  } catch {
    catalogJson = null;
  }
  const catalogResults = Array.isArray(catalogJson?.results) ? catalogJson.results.map(normalizeCatalogSearchProduct) : [];
  return { ok: true, results: catalogResults };
}

type SearchIntent = {
  category: string;
  optimizedQuery: string;
  excludeTerms: string[];
  alternatives: string[];
};

/**
 * Uses Grok/Groq to interpret user intent and produce an optimized ML query
 * plus a list of accessory/related terms to exclude. Falls back to a naive
 * pass-through when no LLM key is available.
 */
async function interpretSearchIntent(rawQuery: string): Promise<SearchIntent> {
  const fallback: SearchIntent = {
    category: rawQuery,
    optimizedQuery: rawQuery,
    excludeTerms: [
      "capinha", "capa", "case", "película", "pelicula", "suporte",
      "carregador", "cabo", "adaptador", "kit", "peça", "peca", "reposição",
      "reposicao", "acessório", "acessorio", "refil", "brinde",
    ],
    alternatives: [],
  };
  const provider = await resolveLLMProviderSafe();
  if (!provider) return fallback;

  const system =
    "Você interpreta a intenção de busca de um usuário do Mercado Livre. " +
    "Retorne SOMENTE JSON válido (sem markdown, sem texto extra) com o formato: " +
    `{"category":"...","optimizedQuery":"...","excludeTerms":["..."],"alternatives":["...","..."]}. ` +
    "category = nome do produto principal (ex: Smartphone, Smart TV, Perfume). " +
    "optimizedQuery = termos otimizados em português (2-5 palavras) que tragam o produto principal, evitando ambiguidade. " +
    "excludeTerms = lista de palavras a remover: acessórios, peças, capas, películas, kits, refis, reposição, etc. relacionados ao produto. " +
    "alternatives = 2 consultas alternativas caso a principal traga poucos resultados válidos.";
  const user = `Usuário digitou: "${rawQuery}"`;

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
        max_tokens: 400,
        temperature: 0.2,
      }),
      signal: AbortSignal.timeout(10000),
    });
    if (!res.ok) return fallback;
    const json: any = await res.json();
    const content: string = json.choices?.[0]?.message?.content?.trim() ?? "";
    const parsed = JSON.parse(content);
    const intent: SearchIntent = {
      category: String(parsed.category || rawQuery),
      optimizedQuery: String(parsed.optimizedQuery || rawQuery).trim() || rawQuery,
      excludeTerms: Array.isArray(parsed.excludeTerms)
        ? parsed.excludeTerms.map((s: any) => String(s)).filter(Boolean)
        : fallback.excludeTerms,
      alternatives: Array.isArray(parsed.alternatives)
        ? parsed.alternatives.map((s: any) => String(s)).filter(Boolean).slice(0, 3)
        : [],
    };
    // Union with default acessory terms so obvious noise is always filtered
    const merged = new Set<string>([...intent.excludeTerms, ...fallback.excludeTerms]);
    intent.excludeTerms = Array.from(merged);
    console.log("[assistantSearch] INTENT", JSON.stringify(intent));
    return intent;
  } catch (e) {
    console.log("[assistantSearch] INTENT_ERROR", String(e));
    return fallback;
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
  .handler(async ({ context }) => getSearchUsage(context.userId));

/**
 * Search products via ML public API. Enforces daily quota by plan tier.
 * Returns up to 5 concise cards for the chat.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ query: z.string().trim().min(2).max(120) }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const usage = await getSearchUsage(context.userId);
    if (usage.remaining <= 0) {
      return {
        ok: false as const,
        error: "daily_limit_reached",
        message: `Você atingiu o limite diário de ${usage.limit} buscas com IA. Você ainda pode publicar colando o link direto abaixo.`,
        usage,
      };
    }

    // 1) Grok interpreta a intenção do usuário → query otimizada + termos a excluir
    const intent = await interpretSearchIntent(data.query);
    const queries = [intent.optimizedQuery, ...intent.alternatives, data.query].filter(
      (q, i, arr) => q && arr.indexOf(q) === i,
    );

    // 2) Busca no ML e filtra até obter 5 válidos
    let filtered: AssistantSearchProduct[] = [];
    let lastError: { status: number; body: string } | null = null;
    const seen = new Set<string>();
    for (const q of queries) {
      const r = await searchMercadoLivreProducts(q, 50);
      if (!r.ok) {
        lastError = { status: r.status, body: r.body };
        continue;
      }
      const uniq = r.results.filter((it) => it.id && !seen.has(it.id));
      uniq.forEach((it) => seen.add(it.id));
      const clean = filterByExcludeTerms(uniq, intent.excludeTerms);
      filtered = filtered.concat(clean);
      if (filtered.length >= 5) break;
    }

    if (!filtered.length) {
      return {
        ok: false as const,
        error: "ml_error",
        message: lastError
          ? "A busca do Mercado Livre precisa que a integração esteja conectada/renovada. Peça ao administrador para reconectar e tente novamente."
          : "Não encontrei produtos válidos para esse termo. Tente algo mais específico (marca, modelo).",
        usage,
      };
    }

    const results = filtered.slice(0, 5);
    await incrementSearchUsage(context.userId);
    const nextUsage = { ...usage, used: usage.used + 1, remaining: Math.max(0, usage.remaining - 1) };
    return {
      ok: true as const,
      results,
      intent: { category: intent.category, optimizedQuery: intent.optimizedQuery, excludeTerms: intent.excludeTerms },
      usage: nextUsage,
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
 * Fetch full ML product detail (pictures, description, price, reviews) for the
 * rich preview shown in the assistant BEFORE the user pastes the affiliate link.
 * Uses the authenticated ML integration; falls back to /products for catalog IDs.
 */
export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ productId: z.string().trim().min(3).max(64) }).parse(d),
  )
  .handler(async ({ data }) => {
    const { callML } = await import("@/lib/srv/ml.functions");
    const id = data.productId;
    const isCatalog = /^MLB\d{6,15}$/i.test(id) && id.length <= 12;
    // Try item endpoint first (works for item IDs)
    const [itemRes, descRes] = await Promise.all([
      callML(`/items/${id}`, { signal: AbortSignal.timeout(12000) }),
      callML(`/items/${id}/description`, { signal: AbortSignal.timeout(10000) }),
    ]);
    let item: any | null = null;
    let description = "";
    let attributes: Array<{ name: string; value: string }> = [];
    if (itemRes.ok) {
      item = await itemRes.json();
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

    return {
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
    };
  });

/**
 * Resolve any ML share/affiliate URL to a canonical URL and try to extract MLB ID.
 * Follows redirects (up to 3 hops) manually so we can inspect Location headers,
 * including short links like mercadolivre.com/sec/... and mercadolivre.com/social/....
 */
async function resolveAffiliateUrl(input: string): Promise<{ finalUrl: string; mlbId: string | null }> {
  let current = input.trim();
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
          current = new URL(loc, current).toString();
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
    // Basic sanity check: must contain a mercadolivre / meli.la / mercadolibre domain
    if (!/mercadoli(vre|bre)|meli\.la|mercadolibre/i.test(data.affiliateUrl)) {
      return { ok: false as const, error: "invalid_domain", message: "O link não parece ser do Mercado Livre." };
    }
    const { finalUrl, mlbId } = await resolveAffiliateUrl(data.affiliateUrl);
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
 * Publish: fetch fresh ML data (via existing fetchMLProduct logic — inlined for simplicity)
 * and save to ml_products via saveMLProduct-equivalent upsert on the next free slot.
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

    // Fetch ML item details through the configured Mercado Livre integration.
    // Direct public calls now return 403 for many endpoints, so keep this on
    // the same authenticated path used by the search routine.
    const affiliateResolved = await resolveAffiliateUrl(data.affiliateUrl);
    const mlbId = affiliateResolved.mlbId && affiliateResolved.mlbId !== String(p.ml_product_id)
      ? affiliateResolved.mlbId
      : String(p.ml_product_id);
    const { callML } = await import("@/lib/srv/ml.functions");
    const [itemRes, descRes] = await Promise.all([
      callML(`/items/${mlbId}`, { signal: AbortSignal.timeout(15000) }),
      callML(`/items/${mlbId}/description`, { signal: AbortSignal.timeout(10000) }),
    ]);
    let item: any | null = null;
    let desc: any | null = descRes.ok ? await descRes.json() : null;
    if (itemRes.ok) {
      item = await itemRes.json();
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
        };
      } else {
        return { ok: false as const, error: "ml_fetch_failed", message: `Não foi possível carregar o produto (${itemRes.status}).` };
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
    const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;
    const description = (desc?.plain_text || desc?.text || item.description || p.description || "").slice(0, 5000);
    console.log("[assistantPublish] PRICE_RESOLVED", JSON.stringify({ mlbId, current, original, source: priceInfo.price > 0 ? "ml" : "pending" }));

    // Find next free slot for this user (mirrors existing ml_products slot model)
    const { data: existing } = await admin
      .from("ml_products")
      .select("slot_number")
      .eq("user_id", context.userId)
      .order("slot_number");
    const used = new Set<number>(((existing as any[]) || []).map((r) => Number(r.slot_number)));
    let slot = 1;
    while (used.has(slot) && slot < 200) slot++;

    const payload = {
      user_id: context.userId,
      slot_number: slot,
      ml_item_id: mlbId,
      affiliate_link: data.affiliateUrl,
      title: String(item.title ?? p.title ?? ""),
      description,
      current_price: current,
      original_price: original,
      discount_percentage: discount,
      images: images as any,
      thumbnail,
      availability: item.status === "active" && (item.available_quantity ?? 0) > 0,
      quantity: item.available_quantity ?? 0,
      last_updated: new Date().toISOString(),
    };
    const { error: saveErr } = await admin
      .from("ml_products")
      .upsert(payload, { onConflict: "user_id,slot_number" });
    if (saveErr) {
      return { ok: false as const, error: "save_failed", message: saveErr.message };
    }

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

type LLMProvider = { url: string; headers: Record<string, string>; model: string; name: "grok" | "groq" };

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
  .handler(async ({ data }) => {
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

// Keep unused imports referenced to satisfy TS if unused elsewhere in build (they are used above via ML calls semantics).
void searchMLProducts;
void fetchMLProduct;
void saveMLProduct;
