import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";
import { mapMLCategoryToLocal } from "./ml-category";

const ML_BASE = "https://api.mercadolibre.com";

// ---- helpers (server-only; this file only runs on server inside .handler) ----

function getAdmin() {
  const url = process.env.SUPABASE_URL!;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY!;
  return createClient<Database>(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

async function loadConfig() {
  const admin = getAdmin();
  // Prefer new ml_integration table (OAuth/PKCE flow). Fall back to legacy ml_config.
  const { data: integ } = await admin.from("ml_integration").select("*").limit(1).maybeSingle();
  const { data: legacy } = await admin.from("ml_config").select("*").limit(1).maybeSingle();
  const envClientId = process.env.ML_CLIENT_ID;
  const envClientSecret = process.env.ML_CLIENT_SECRET;

  // Merge: env creds + OAuth tokens (if connected) + legacy fallback
  const cfg: any = {
    id: (legacy as any)?.id ?? null,
    client_id: envClientId ?? (legacy as any)?.client_id ?? null,
    client_secret: envClientSecret ?? (legacy as any)?.client_secret ?? null,
    access_token: (integ as any)?.access_token ?? (legacy as any)?.access_token ?? null,
    refresh_token: (integ as any)?.refresh_token ?? (legacy as any)?.refresh_token ?? null,
    token_expires_at: (integ as any)?.expires_at ?? (legacy as any)?.token_expires_at ?? null,
    ml_user_name: (integ as any)?.ml_nickname ?? (legacy as any)?.ml_user_name ?? null,
    is_active: ((integ as any)?.status === "connected") || (legacy as any)?.is_active || false,
    auto_sync: (legacy as any)?.auto_sync ?? true,
    last_tested_at: (legacy as any)?.last_tested_at ?? null,
    last_sync_at: (legacy as any)?.last_sync_at ?? null,
    _integration_id: (integ as any)?.id ?? null,
  };
  if (!cfg.access_token && !cfg.client_id) {
    throw new Error("Mercado Livre não configurado. Conecte em Admin → Integrações → Mercado Livre.");
  }
  return { admin, cfg };
}

async function requireAdmin(userId: string) {
  const admin = getAdmin();
  const { data } = await admin
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  if (!data) throw new Error("Acesso restrito a administradores");
}

async function requireVip(userId: string) {
  const admin = getAdmin();
  const { data } = await admin
    .from("user_subscriptions")
    .select("tier,status")
    .eq("user_id", userId)
    .maybeSingle();
  if (!data || (data as any).tier < 1 || (data as any).status !== "active") {
    throw new Error("Recurso exclusivo para usuários VIP");
  }
}

async function requireAdminOrVip(userId: string) {
  const admin = getAdmin();
  const { data: role } = await admin
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .in("role", ["admin", "editor"])
    .maybeSingle();
  if (role) return;
  await requireVip(userId);
}

async function refreshTokenInternal() {
  const { admin, cfg } = await loadConfig();
  if (!cfg.client_id || !cfg.client_secret || !cfg.refresh_token) {
    throw new Error("Credenciais incompletas (falta client_id/secret/refresh_token)");
  }
  const body = new URLSearchParams({
    grant_type: "refresh_token",
    client_id: cfg.client_id,
    client_secret: cfg.client_secret,
    refresh_token: cfg.refresh_token,
  });
  const res = await fetch(`${ML_BASE}/oauth/token`, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
    body,
  });
  const json: any = await res.json();
  if (!res.ok) throw new Error(`Falha ao renovar token: ${json.message || res.statusText}`);
  const expiresAt = new Date(Date.now() + (json.expires_in ?? 21600) * 1000).toISOString();
  // Write to new ml_integration table when available
  if (cfg._integration_id) {
    await admin
      .from("ml_integration")
      .update({
        access_token: json.access_token,
        refresh_token: json.refresh_token ?? cfg.refresh_token,
        expires_at: expiresAt,
        status: "connected",
        last_error: null,
      })
      .eq("id", cfg._integration_id);
  } else if (cfg.id) {
    await admin
      .from("ml_config")
      .update({
        access_token: json.access_token,
        refresh_token: json.refresh_token ?? cfg.refresh_token,
        token_expires_at: expiresAt,
      })
      .eq("id", cfg.id);
  }
  return json.access_token as string;
}

export async function callML(path: string, init: RequestInit = {}, retried = false): Promise<Response> {
  const { cfg } = await loadConfig();
  
  // Try with authentication if available
  if (cfg.access_token) {
    const res = await fetch(`${ML_BASE}${path}`, {
      ...init,
      headers: {
        Authorization: `Bearer ${cfg.access_token}`,
        Accept: "application/json",
        ...(init.headers || {}),
      },
    });

    // If the Mercado Livre token is expired/revoked, the API may return either
    // 401 or a PolicyAgent 403. Refresh once before surfacing the error.
    if ((res.status === 401 || res.status === 403) && !retried && cfg.refresh_token && cfg.client_id && cfg.client_secret) {
      try {
        await refreshTokenInternal();
        return callML(path, init, true);
      } catch (e) {
        console.error("[callML] Refresh token failed, falling back when possible:", e);
      }
    }

    // If 403 (Forbidden) or 401 after retry, try a PUBLIC call (no auth)
    // Some endpoints or tokens might have restricted scopes, but items are often public.
    if ((res.status === 403 || res.status === 401) && path.startsWith("/items/")) {
      console.log(`[callML] Received ${res.status} for ${path}, attempting public call...`);
      return fetch(`${ML_BASE}${path}`, {
        ...init,
        headers: {
          Accept: "application/json",
          ...(init.headers || {}),
        },
      });
    }

    return res;
  }

  // Fallback: public call if no token configured
  return fetch(`${ML_BASE}${path}`, {
    ...init,
    headers: {
      Accept: "application/json",
      ...(init.headers || {}),
    },
  });
}

function upgradeImg(url: string | null | undefined): string {
  if (!url) return "";
  return url.replace(/-I\.(jpg|jpeg|png|webp)/i, "-O.$1");
}

function extractMLPrice(source: any): { current: number; original: number | null } {
  const toNumber = (value: any) => {
    const n = Number(value);
    return Number.isFinite(n) && n > 0 ? n : 0;
  };

  let current = toNumber(source?.price);
  let original = toNumber(source?.original_price) || null;

  const saleAmount = toNumber(source?.sale_price?.amount ?? source?.sale_price?.price);
  if (!current && saleAmount) current = saleAmount;
  const regularAmount = toNumber(source?.sale_price?.regular_amount ?? source?.regular_amount);
  if (!original && regularAmount && regularAmount > current) original = regularAmount;

  if ((!current || current <= 0) && Array.isArray(source?.prices?.prices)) {
    const prices = source.prices.prices as any[];
    const promo = prices.find((p) => p?.type === "promotion" && toNumber(p?.amount));
    const standard = prices.find((p) => p?.type === "standard" && toNumber(p?.amount));
    const anyPrice = prices.find((p) => toNumber(p?.amount));
    const chosen = promo || standard || anyPrice;
    if (chosen) current = toNumber(chosen.amount);
    const standardAmount = toNumber(standard?.amount);
    if (!original && promo && standardAmount > current) original = standardAmount;
  }

  const winner = source?.buy_box_winner ?? source?.winner ?? source?.best_price;
  if ((!current || current <= 0) && winner) {
    const winnerPrice = extractMLPrice(winner);
    current = winnerPrice.current;
    if (!original) original = winnerPrice.original;
  }

  const minPrice = toNumber(source?.price_range?.min?.amount ?? source?.price_range?.minimum_price ?? source?.minimum_price);
  if (!current && minPrice) current = minPrice;

  if (!current && source?.installments) {
    const amount = toNumber(source.installments.amount);
    const quantity = Number(source.installments.quantity ?? 0);
    if (amount && quantity > 1) current = Number((amount * quantity).toFixed(2));
  }

  return { current: current > 0 ? current : 0, original: original && original > 0 ? original : null };
}

function normalizeMLB(value: string | null | undefined): string | null {
  if (!value) return null;
  const match = value.match(/MLB-?(\d{6,15})/i);
  return match ? `MLB${match[1]}` : null;
}

function normalizeMLBU(value: string | null | undefined): string | null {
  if (!value) return null;
  const match = value.match(/MLBU(\d{6,15})/i);
  return match ? `MLBU${match[1]}` : null;
}

function extractMLBU(input: string): string | null {
  const parsed = parseMLUrl(input);
  return parsed.mlbu;
}

// Real MLB IDs are: MLB followed by 6 to 15 digits
function isRealMLBId(id: string): boolean {
  return /^MLB\d{6,15}$/.test((id || "").toUpperCase());
}
function isRealMLBUId(id: string): boolean {
  return /^MLBU\d{6,15}$/.test((id || "").toUpperCase());
}

/**
 * Robust Mercado Livre URL parser.
 * Identifies:
 *   - /up/MLBU... → catalog "product" (preferred for /products/{id} API)
 *   - /p/MLB...   → catalog product id
 *   - ?pdp_filters=item_id:MLB... → reference anúncio (item_id)
 *   - wid=MLB... / item_id=MLB... query params (also URL-encoded)
 *   - bare MLB / MLBU ids anywhere in the string
 *
 * Returns { mlbu, mlb, itemId, isMLUrl }.
 *   - mlb     = catalog product id (from /p/ or bare MLB)
 *   - itemId  = reference anúncio MLB (from pdp_filters/wid/item_id)
 *   - mlbu    = MLBU id when present
 *   - isMLUrl = true when host is a Mercado Livre/Libre domain
 *
 * Tolerates tracking params (?, #) and URL encoding without failing.
 */
export type MLIdCandidate = {
  source: string;
  value: string;
  kind: "item" | "catalog_product" | "user_product" | "unknown";
};

export type MLUrlParsed = {
  mlbu: string | null;
  mlb: string | null;
  itemId: string | null;
  isMLUrl: boolean;
  candidates: MLIdCandidate[];
};

const ML_HOST_RE = /(^|\.)mercadoli(vre|bre)\.com(\.[a-z]{2,3})?$/i;

export function parseMLUrl(input: string): MLUrlParsed {
  const raw = (input || "").trim();
  const out: MLUrlParsed = { mlbu: null, mlb: null, itemId: null, isMLUrl: false, candidates: [] };
  if (!raw) return out;

  const addCandidate = (candidate: MLIdCandidate) => {
    if (!out.candidates.some((c) => c.source === candidate.source && c.value === candidate.value)) {
      out.candidates.push(candidate);
    }
  };

  // Decode aggressively (some links double-encode the colon as %253A)
  let decoded = raw;
  for (let i = 0; i < 2; i++) {
    try {
      const d = decodeURIComponent(decoded);
      if (d === decoded) break;
      decoded = d;
    } catch {
      break;
    }
  }

  // Try to parse as URL to inspect host + query
  let urlObj: URL | null = null;
  try {
    urlObj = new URL(raw);
  } catch {
    urlObj = null;
  }
  if (urlObj && ML_HOST_RE.test(urlObj.hostname)) out.isMLUrl = true;

  // 1) /up/MLBU…
  const upMatch = decoded.match(/\/up\/(MLBU\d{6,15})/i);
  if (upMatch) {
    out.mlbu = normalizeMLBU(upMatch[1]);
    if (out.mlbu) addCandidate({ source: "path:/up", value: out.mlbu, kind: "user_product" });
  }
  else {
    const bareMlbu = decoded.match(/\b(MLBU\d{6,15})\b/i);
    if (bareMlbu) {
      out.mlbu = normalizeMLBU(bareMlbu[1]);
      if (out.mlbu) addCandidate({ source: "bare_mlbu", value: out.mlbu, kind: "user_product" });
    }
  }

  // 2) /p/MLB… (catalog product)
  const pMatch = decoded.match(/\/p\/(MLB\d{6,15})/i);
  if (pMatch && isRealMLBId(pMatch[1])) {
    out.mlb = pMatch[1].toUpperCase();
    addCandidate({ source: "path:/p", value: out.mlb, kind: "catalog_product" });
  }

  // 3) Query params via URLSearchParams — PRIORITY: wid > item_id > productId.
  //    These correspond to the actual anúncio (item) selected by the user.
  //    Never fall back to the /p/ or /up/ catalog id as an item_id.
  const idCandidates: MLIdCandidate[] = [];
  if (urlObj) {
    const sp = urlObj.searchParams;
    for (const key of ["wid", "item_id", "productId"] as const) {
      const v = sp.get(key);
      if (v) {
        const norm = normalizeMLB(v);
        if (norm && isRealMLBId(norm)) idCandidates.push({ source: key, value: norm, kind: "item" });
      }
    }
    // pdp_filters=item_id:MLB… as a whole query param
    const pdpRaw = sp.get("pdp_filters");
    if (pdpRaw) {
      const m = pdpRaw.match(/item_id[:=](MLB\d{6,15})/i);
      if (m && isRealMLBId(m[1])) idCandidates.push({ source: "pdp_filters", value: m[1].toUpperCase(), kind: "item" });
    }
  }
  // Regex fallback on decoded string (handles double-encoded links).
  const widRe = decoded.match(/[?&#]wid=(MLB\d{6,15})/i);
  if (widRe && isRealMLBId(widRe[1])) idCandidates.push({ source: "wid(raw)", value: widRe[1].toUpperCase(), kind: "item" });
  const itemIdRe = decoded.match(/[?&#]item_id=(MLB\d{6,15})/i);
  if (itemIdRe && isRealMLBId(itemIdRe[1])) idCandidates.push({ source: "item_id(raw)", value: itemIdRe[1].toUpperCase(), kind: "item" });
  const pdpMatch = decoded.match(/pdp_filters=[^&#]*item_id[:=](MLB\d{6,15})/i);
  if (pdpMatch && isRealMLBId(pdpMatch[1])) idCandidates.push({ source: "pdp_filters(raw)", value: pdpMatch[1].toUpperCase(), kind: "item" });

  // Deduplicate keeping the priority order: wid > item_id > productId > pdp_filters.
  const priority = ["wid", "wid(raw)", "item_id", "item_id(raw)", "productId", "pdp_filters", "pdp_filters(raw)"];
  idCandidates.sort((a, b) => priority.indexOf(a.source) - priority.indexOf(b.source));
  for (const c of idCandidates) addCandidate(c);
  const chosen = idCandidates[0];
  if (chosen) out.itemId = chosen.value;

  if (out.isMLUrl && (idCandidates.length || out.mlb || out.mlbu)) {
    console.log("[parseMLUrl] candidates=%o | chosen_item_id=%s | catalog_mlb=%s | mlbu=%s",
      idCandidates, out.itemId, out.mlb, out.mlbu);
  }

  // 5) If no /p/ catalog match, but a bare MLB exists, treat as candidate mlb
  if (!out.mlb) {
    const direct = normalizeMLB(decoded);
    if (direct && isRealMLBId(direct)) {
      out.mlb = direct;
      addCandidate({ source: /^MLB-?\d{6,15}$/i.test(raw) ? "bare_mlb" : "embedded_mlb", value: direct, kind: "unknown" });
    }
  }

  return out;
}

/**
 * Extract MLB id from user input WITHOUT any network call.
 * Returns null for short links (meli.la), app links, or unrecognized inputs.
 * Priority for traditional MLB resolution: /p/MLB → itemId (pdp_filters/wid) → bare MLB.
 */
export function extractMLBIdLocally(input: string): string | null {
  const raw = (input || "").trim();
  if (!raw) return null;

  // Pure numeric ID → prepend MLB
  if (/^\d{6,15}$/.test(raw)) {
    const id = `MLB${raw}`;
    return isRealMLBId(id) ? id : null;
  }

  // Skip meli.la — its slug may look like MLB but isn't the product id
  if (/meli\.la/i.test(raw)) return null;

  const parsed = parseMLUrl(raw);
  // Prefer itemId (real anúncio, works with /items/) over catalog mlb (/p/MLB → /products/).
  // Share links often include both; the item_id is the specific listing the user picked.
  return parsed.itemId || parsed.mlb || null;
}

/**
 * Validate a Mercado Livre product/listing URL or id.
 * Returns { ok, reason } so callers can surface a clean error to the UI.
 */
export function validateMLInput(
  input: string,
): { ok: true; parsed: MLUrlParsed } | { ok: false; reason: string } {
  const raw = (input || "").trim();
  if (!raw) return { ok: false, reason: "Informe um link ou ID do Mercado Livre." };

  // Bare id formats are always accepted
  if (/^\d{6,15}$/.test(raw)) return { ok: true, parsed: parseMLUrl(`MLB${raw}`) };
  if (isRealMLBId(raw) || isRealMLBUId(raw))
    return { ok: true, parsed: parseMLUrl(raw) };

  // Anything else: it must look like a URL
  if (!/^https?:\/\//i.test(raw)) {
    return {
      ok: false,
      reason: "URL inválida: este formato não é um produto ou anúncio do Mercado Livre",
    };
  }

  let host = "";
  try {
    host = new URL(raw).hostname;
  } catch {
    return {
      ok: false,
      reason: "URL inválida: este formato não é um produto ou anúncio do Mercado Livre",
    };
  }

  const isML = ML_HOST_RE.test(host) || /meli\.la$/i.test(host);
  if (!isML) {
    return {
      ok: false,
      reason: "URL inválida: este formato não é um produto ou anúncio do Mercado Livre",
    };
  }

  const parsed = parseMLUrl(raw);
  if (!parsed.mlbu && !parsed.mlb && !parsed.itemId && !/meli\.la$/i.test(host)) {
    return {
      ok: false,
      reason: "URL inválida: este formato não é um produto ou anúncio do Mercado Livre",
    };
  }
  return { ok: true, parsed };
}

async function resolveMLB(input: string, opts?: { skipParamMatch?: boolean }): Promise<string | null> {
  const skipParamMatch = opts?.skipParamMatch === true;
  const raw = (input || "").trim();
  if (!raw) return null;

  // 1. Fast path: pure local extraction, no network (skipped on forced re-resolve)
  if (!skipParamMatch) {
    const localId = extractMLBIdLocally(raw);
    if (localId) {
      console.log(`[resolveMLB] ✓ Resolved locally: ${localId}`);
      return localId;
    }
  }

  // 2. If it's not even an HTTP URL, abort — never burn an API call on garbage
  if (!/^https?:\/\//i.test(raw)) {
    console.warn(`[resolveMLB] ✗ Not a URL and no MLB id found locally: ${raw}`);
    return null;
  }

  // SSRF guard: only follow redirects on Mercado Livre / Mercado Libre hosts.
  try {
    const host = new URL(raw).hostname;
    const ML_HOSTS = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.ar|mercadolibre\.com\.mx|meli\.la|mlstatic\.com)$/i;
    if (!ML_HOSTS.test(host)) {
      console.warn(`[resolveMLB] ✗ Host not allowed: ${host}`);
      return null;
    }
  } catch {
    return null;
  }

  const isMeliLa = /meli\.la/i.test(raw);
  if (isMeliLa) console.log(`[resolveMLB] meli.la short link, de-shortening...`);

  // 2. Follow redirects with a real Browser User-Agent
  const BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
  
  try {
    console.log(`[resolveMLB] Fetching ${raw}...`);
    const res = await fetch(raw, {
      method: "GET",
      redirect: "follow",
      headers: { 
        "User-Agent": BROWSER_UA,
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8",
      },
      // Increase timeout for slow redirects
      signal: AbortSignal.timeout(15000),
    });

    const finalUrl = res.url || "";
    console.log(`[resolveMLB] Final URL after redirects: ${finalUrl}`);

    // Check final URL for MLB ID patterns (skipped on forced HTML re-resolve)
    if (!skipParamMatch) {
      // 1. Check for wid= or item_id= (even if encoded as %3A or %3D)
      const decodedFinalUrl = decodeURIComponent(finalUrl);
      const regexParam = /(?:wid=|item_id(?:[:=]))(MLB\d+)/i;
      const matchParam = decodedFinalUrl.match(regexParam) || finalUrl.match(/(?:wid=|item_id(?:%3A|%3a|%3D|%3d|=))(MLB\d+)/i);

      if (matchParam && matchParam[1]) {
        const foundId = matchParam[1].toUpperCase();
        console.log(`[resolveMLB] ID found in URL parameters (wid/item_id): ${foundId}`);
        if (isRealMLBId(foundId)) {
          console.log(`[resolveMLB] ✓ Validated as real MLB ID: ${foundId}`);
          return foundId;
        } else {
          console.warn(`[resolveMLB] Found ID ${foundId} does not match real MLB format, continuing search...`);
        }
      }

      // 2. Catalog products (/p/MLB...)
      const catalogMatch = finalUrl.match(/\/p\/(MLB\d+)/i);
      if (catalogMatch) {
        const catalogId = catalogMatch[1].toUpperCase();
        if (isRealMLBId(catalogId)) {
          console.log(`[resolveMLB] ✓ ID found in catalog URL: ${catalogId}`);
          return catalogId;
        }
      }

      // 3. Standard product URL (MLB-1234567890)
      const standardMatch = finalUrl.match(/MLB-?(\d{10,12})/i);
      if (standardMatch) {
        const standardId = `MLB${standardMatch[1]}`;
        if (isRealMLBId(standardId)) {
          console.log(`[resolveMLB] ✓ ID found in standard URL format: ${standardId}`);
          return standardId;
        }
      }

      // 4. URLSearchParams fallback
      try {
        const urlObj = new URL(finalUrl);
        const itemIdParam = urlObj.searchParams.get("item_id") || urlObj.searchParams.get("productId") || urlObj.searchParams.get("wid");
        if (itemIdParam) {
          const paramId = itemIdParam.toUpperCase();
          if (isRealMLBId(paramId)) {
            console.log(`[resolveMLB] ✓ ID found via URLSearchParams: ${paramId}`);
            return paramId;
          }
        }
      } catch (e) {
        // ignore URL parsing errors for malformed finalUrls
      }
    }

    // If URL params didn't yield a valid id (or we're re-resolving), parse HTML
    const html = await res.text();
    const decodedHtml = html.replace(/\\u002F/g, "/").replace(/&amp;/g, "&");

    // Look for canonical URL first
    const canonical = decodedHtml.match(/<link[^>]+rel="canonical"[^>]+href="([^"]+)"/i);
    if (canonical) {
      const cid = normalizeMLB(canonical[1]);
      if (cid && isRealMLBId(cid)) {
        console.log(`[resolveMLB] ✓ ID found in canonical: ${cid}`);
        return cid;
      }
    }

    // Look for JSON-LD Product ID
    const jsonLd = decodedHtml.match(/"sku"\s*:\s*"(MLB\d+)"/i) || decodedHtml.match(/"productId"\s*:\s*"(MLB\d+)"/i);
    if (jsonLd && isRealMLBId(jsonLd[1])) {
      console.log(`[resolveMLB] ✓ ID found in JSON-LD: ${jsonLd[1]}`);
      return jsonLd[1].toUpperCase();
    }

    // Look for pdp_filters (common in social/meli.la redirects)
    const pdpFilters = decodedHtml.match(/item_id%3D(MLB\d+)/i) || decodedHtml.match(/item_id=(MLB\d+)/i);
    if (pdpFilters && isRealMLBId(pdpFilters[1])) {
      console.log(`[resolveMLB] ✓ ID found in pdp_filters: ${pdpFilters[1]}`);
      return pdpFilters[1].toUpperCase();
    }

    // Look for social profile links (e.g., in profile featured products)
    const socialLink = decodedHtml.match(/produto\.mercadolivre\.com\.br\/(MLB-?\d{10,12})/i);
    if (socialLink) {
      const socialId = normalizeMLB(socialLink[1]);
      if (socialId && isRealMLBId(socialId)) {
        console.log(`[resolveMLB] ✓ ID found in social link: ${socialId}`);
        return socialId;
      }
    }

    // Last resort: find the first MLB ID with 10+ digits that isn't a picture
    // Picture IDs usually contain the MLB ID but have extra suffixes, we want the base one.
    const allMlbIds = decodedHtml.match(/MLB-?\d{10,12}/gi) || [];
    for (const id of allMlbIds) {
      const normalized = normalizeMLB(id);
      if (normalized && isRealMLBId(normalized)) {
        // Simple heuristic: product IDs in HTML usually appear near "produto.mercadolivre"
        if (decodedHtml.includes(`produto.mercadolivre.com.br/${id}`) || decodedHtml.includes(`item_id":"${id}`)) {
          console.log(`[resolveMLB] ✓ ID found via heuristic: ${normalized}`);
          return normalized;
        }
      }
    }

    // If we still don't have it, try any 10+ digit MLB ID found
    if (allMlbIds.length > 0) {
      const firstId = normalizeMLB(allMlbIds[0]);
      if (firstId && isRealMLBId(firstId)) {
        console.log(`[resolveMLB] ✓ Falling back to first found MLB ID: ${firstId}`);
        return firstId;
      }
    }

    console.warn(`[resolveMLB] ✗ No valid MLB ID found after all attempts`);
    return null;
  } catch (error) {
    console.error("[resolveMLB] Critical error resolving URL:", error);
    return null;
  }
}

type MLResolvedIds = {
  originalUrl: string;
  finalUrl: string | null;
  parsedInput: MLUrlParsed;
  parsedFinal: MLUrlParsed | null;
  htmlCandidates: MLIdCandidate[];
  allCandidates: MLIdCandidate[];
  itemIds: string[];
  catalogProductIds: string[];
  userProductIds: string[];
  unknownMlbIds: string[];
};

type MLLoggedResponse = {
  path: string;
  status: number;
  ok: boolean;
  body: string;
  json: any;
};

function uniqueValues(values: Array<string | null | undefined>): string[] {
  return Array.from(new Set(values.filter(Boolean).map((v) => String(v).toUpperCase())));
}

function addUniqueCandidate(list: MLIdCandidate[], candidate: MLIdCandidate) {
  if (!list.some((c) => c.source === candidate.source && c.value === candidate.value)) {
    list.push(candidate);
  }
}

function extractHtmlCandidates(html: string): MLIdCandidate[] {
  const text = (html || "")
    .replace(/\\u002F/g, "/")
    .replace(/\\u003A/g, ":")
    .replace(/\\u0026/g, "&")
    .replace(/&amp;/g, "&");
  const candidates: MLIdCandidate[] = [];

  const addItem = (source: string, value?: string | null) => {
    const id = normalizeMLB(value);
    if (id && isRealMLBId(id)) addUniqueCandidate(candidates, { source, value: id, kind: "item" });
  };
  const addCatalog = (source: string, value?: string | null) => {
    const id = normalizeMLB(value);
    if (id && isRealMLBId(id)) addUniqueCandidate(candidates, { source, value: id, kind: "catalog_product" });
  };
  const addUserProduct = (source: string, value?: string | null) => {
    const id = normalizeMLBU(value);
    if (id && isRealMLBUId(id)) addUniqueCandidate(candidates, { source, value: id, kind: "user_product" });
  };

  for (const re of [
    /(?:[?&#]|\b)wid=(MLB\d{6,15})/gi,
    /item_id[:=](MLB\d{6,15})/gi,
    /item_id%3A(MLB\d{6,15})/gi,
    /"item_id"\s*:\s*"(MLB\d{6,15})"/gi,
    /"itemId"\s*:\s*"(MLB\d{6,15})"/gi,
  ]) {
    let match: RegExpExecArray | null;
    while ((match = re.exec(text))) addItem(`html:${re.source.slice(0, 24)}`, match[1]);
  }

  const productUrlRe = /produto\.mercadolivre\.com\.br\/(MLB-?\d{6,15})/gi;
  let itemMatch: RegExpExecArray | null;
  while ((itemMatch = productUrlRe.exec(text))) addItem("html:produto_url", itemMatch[1]);

  const pRe = /\/p\/(MLB\d{6,15})/gi;
  let pMatch: RegExpExecArray | null;
  while ((pMatch = pRe.exec(text))) addCatalog("html:path:/p", pMatch[1]);

  const upRe = /\/up\/(MLBU\d{6,15})/gi;
  let upMatch: RegExpExecArray | null;
  while ((upMatch = upRe.exec(text))) addUserProduct("html:path:/up", upMatch[1]);

  return candidates;
}

async function resolveMLIds(input: string): Promise<MLResolvedIds> {
  const originalUrl = (input || "").trim();
  const parsedInput = parseMLUrl(originalUrl);
  let finalUrl: string | null = null;
  let parsedFinal: MLUrlParsed | null = null;
  let htmlCandidates: MLIdCandidate[] = [];

  if (/^https?:\/\//i.test(originalUrl)) {
    try {
      const host = new URL(originalUrl).hostname;
      const ML_HOSTS = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i;
      if (ML_HOSTS.test(host)) {
        const res = await fetch(originalUrl, {
          method: "GET",
          redirect: "follow",
          headers: {
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
          },
          signal: AbortSignal.timeout(15000),
        });
        finalUrl = res.url || originalUrl;
        parsedFinal = parseMLUrl(finalUrl);
        const html = await res.text().catch(() => "");
        htmlCandidates = extractHtmlCandidates(html);
      }
    } catch (error) {
      console.warn("[resolveMLIds] Redirect/HTML resolution failed:", error);
    }
  }

  const allCandidates: MLIdCandidate[] = [];
  for (const candidate of [
    ...parsedInput.candidates,
    ...(parsedFinal?.candidates ?? []),
    ...htmlCandidates,
  ]) {
    addUniqueCandidate(allCandidates, candidate);
  }

  const itemPriority = ["wid", "wid(raw)", "item_id", "item_id(raw)", "pdp_filters", "pdp_filters(raw)", "productId"];
  const itemIds = uniqueValues(
    allCandidates
      .filter((c) => c.kind === "item")
      .sort((a, b) => {
        const ap = itemPriority.includes(a.source) ? itemPriority.indexOf(a.source) : itemPriority.length;
        const bp = itemPriority.includes(b.source) ? itemPriority.indexOf(b.source) : itemPriority.length;
        return ap - bp;
      })
      .map((c) => c.value),
  );

  const catalogProductIds = uniqueValues([
    parsedInput.mlb,
    parsedFinal?.mlb,
    ...allCandidates.filter((c) => c.kind === "catalog_product").map((c) => c.value),
  ]);
  const userProductIds = uniqueValues([
    parsedInput.mlbu,
    parsedFinal?.mlbu,
    ...allCandidates.filter((c) => c.kind === "user_product").map((c) => c.value),
  ]);
  const unknownMlbIds = uniqueValues(allCandidates.filter((c) => c.kind === "unknown").map((c) => c.value));

  return { originalUrl, finalUrl, parsedInput, parsedFinal, htmlCandidates, allCandidates, itemIds, catalogProductIds, userProductIds, unknownMlbIds };
}

async function callMLJsonLogged(path: string): Promise<MLLoggedResponse> {
  const res = await callML(path);
  const body = await res.text().catch((error) => JSON.stringify({ read_error: String(error) }));
  let json: any = null;
  try {
    json = body ? JSON.parse(body) : null;
  } catch {
    json = null;
  }
  console.log(`[fetchMLProduct] ENDPOINT ${path} → ${res.status} | RESPONSE_BODY=${body}`);
  return { path, status: res.status, ok: res.ok, body, json };
}

function extractCatalogItemIds(product: any): string[] {
  const ids: string[] = [];
  const add = (value: unknown) => {
    if (typeof value !== "string") return;
    const id = normalizeMLB(value);
    if (id && isRealMLBId(id)) ids.push(id);
  };
  add(product?.buy_box_winner?.item_id);
  add(product?.buy_box_winner?.id);
  add(product?.buy_box_winner?.item?.id);
  add(product?.winner_item_id);
  add(product?.winner?.item_id);
  const winner = product?.buy_box_winner;
  if (winner && typeof winner === "object") {
    for (const key of ["item_id", "itemId", "id"]) add(winner[key]);
  }
  if (Array.isArray(product?.items)) {
    for (const item of product.items) {
      add(item?.item_id);
      add(item?.id);
    }
  }
  if (Array.isArray(product?.results)) {
    for (const item of product.results) {
      add(item?.item_id);
      add(item?.id);
    }
  }
  return uniqueValues(ids);
}

function summarizeMLAttributes(source: any): string {
  const attributes = Array.isArray(source?.attributes) ? source.attributes : [];
  const lines = attributes
    .map((attr: any) => {
      const name = attr?.name;
      const value =
        attr?.value_name ??
        (Array.isArray(attr?.values) ? attr.values.map((v: any) => v?.name).filter(Boolean).join(", ") : null);
      return name && value ? `${name}: ${value}` : null;
    })
    .filter(Boolean)
    .slice(0, 12);
  return lines.join("\n");
}

function buildItemFromCatalogProduct(product: any, itemId: string, originalInput: string) {
  const winner = product?.buy_box_winner ?? {};
  const priceInfo = extractMLPrice(product);
  const pictures = Array.isArray(product?.pictures)
    ? product.pictures.map((p: any) => ({ secure_url: p.secure_url || p.url })).filter((p: any) => p.secure_url)
    : Array.isArray(product?.images)
      ? product.images.map((p: any) => ({ secure_url: p.secure_url || p.url })).filter((p: any) => p.secure_url)
      : [];
  const thumbnail = product?.main_picture?.secure_url || product?.main_picture?.url || product?.thumbnail || pictures[0]?.secure_url || "";
  return {
    id: itemId,
    title: product?.name || product?.title || winner?.title || "Produto Mercado Livre",
    description: product?.description || summarizeMLAttributes(product),
    price: priceInfo.current,
    original_price: priceInfo.original,
    currency_id: winner?.currency_id ?? product?.currency_id ?? "BRL",
    pictures,
    secure_thumbnail: thumbnail,
    thumbnail,
    shipping: { free_shipping: Boolean(winner?.shipping?.free_shipping ?? product?.shipping?.free_shipping) },
    category_id: product?.domain_id ?? winner?.category_id ?? null,
    status: "active",
    available_quantity: Number(winner?.available_quantity ?? 1),
    permalink: originalInput,
  };
}

function pickCatalogOffer(catalogItems: any, preferredItemIds: string[]): any | null {
  const results = Array.isArray(catalogItems?.results) ? catalogItems.results : [];
  if (!results.length) return null;
  const preferred = uniqueValues(preferredItemIds);
  return (
    results.find((offer: any) => preferred.includes(normalizeMLB(offer?.item_id) || "")) ??
    results[0]
  );
}

function buildItemFromCatalogOffer(product: any, offer: any, originalInput: string) {
  const offerItemId = normalizeMLB(offer?.item_id) || normalizeMLB(offer?.id) || "";
  const base = buildItemFromCatalogProduct(product, offerItemId, originalInput);
  const offerPrice = extractMLPrice(offer);
  return {
    ...base,
    id: offerItemId || base.id,
    title: product?.name || product?.title || offer?.title || base.title,
    price: offerPrice.current || base.price,
    original_price: offerPrice.original || base.original_price,
    currency_id: offer?.currency_id ?? base.currency_id ?? "BRL",
    shipping: { free_shipping: Boolean(offer?.shipping?.free_shipping ?? base.shipping?.free_shipping) },
    category_id: offer?.category_id ?? base.category_id ?? product?.domain_id ?? null,
    status: offer?.status ?? base.status ?? "active",
    available_quantity: Number(offer?.available_quantity ?? base.available_quantity ?? 1),
    permalink: offer?.permalink ?? originalInput,
  };
}

async function fetchCategoryPath(categoryId: string | null | undefined): Promise<string[]> {
  if (!categoryId) return [];
  try {
    const res = await callML(`/categories/${categoryId}`);
    if (!res.ok) return [];
    const data: any = await res.json();
    const path = Array.isArray(data.path_from_root)
      ? data.path_from_root.map((p: any) => p.name).filter(Boolean)
      : [];
    return path;
  } catch {
    return [];
  }
}

async function fetchFromUserProduct(userProductId: string, fallbackItemId: string, originalInput: string) {
  const [userProductRes, offersRes, descRes] = await Promise.all([
    callMLJsonLogged(`/user-products/${userProductId}`),
    callMLJsonLogged(`/products/${userProductId}/items`),
    callMLJsonLogged(`/items/${fallbackItemId}/description`),
  ]);

  if (!userProductRes.ok) return null;

  const userProduct: any = userProductRes.json;
  const offers: any = offersRes.ok ? offersRes.json : null;
  const offer = pickCatalogOffer(offers, [fallbackItemId]);
  const offerPrice = extractMLPrice(offer);
  const desc: any = descRes.ok ? descRes.json : null;
  const pictures = Array.isArray(userProduct.pictures)
    ? userProduct.pictures.map((p: any) => ({ secure_url: p.secure_url || p.url })).filter((p: any) => p.secure_url)
    : [];

  return {
    id: offer?.item_id || fallbackItemId,
    title: userProduct.name || userProduct.family_name || "Produto Mercado Livre",
    description: (desc?.plain_text || desc?.text || summarizeMLAttributes(userProduct)).slice(0, 5000),
    price: offerPrice.current,
    original_price: offerPrice.original,
    currency_id: offer?.currency_id ?? "BRL",
    pictures,
    secure_thumbnail: userProduct.thumbnail?.secure_url || userProduct.thumbnail?.url || pictures[0]?.secure_url || "",
    thumbnail: userProduct.thumbnail?.secure_url || userProduct.thumbnail?.url || pictures[0]?.secure_url || "",
    shipping: { free_shipping: Boolean(offer?.shipping?.free_shipping) },
    category_id: offer?.category_id ?? null,
    status: "active",
    available_quantity: Number(offer?.available_quantity ?? 1),
    permalink: originalInput,
  };
}

async function hydrateSearchResult(item: any): Promise<any> {
  const priceInfo = extractMLPrice(item);
  const hasUsableImage = Boolean(item?.thumbnail || item?.secure_thumbnail);
  if (priceInfo.current > 0 && hasUsableImage) return item;

  const id = normalizeMLB(item?.id) || String(item?.id || "");
  if (!id) return item;
  try {
    const [detailRes, pricesRes] = await Promise.all([
      callML(`/items/${id}`, { signal: AbortSignal.timeout(9000) }),
      callML(`/items/${id}/prices`, { signal: AbortSignal.timeout(7000) }),
    ]);
    if (!detailRes.ok) return item;
    const detail: any = await detailRes.json();
    if (pricesRes.ok) detail.prices = await pricesRes.json().catch(() => detail.prices);
    return { ...item, ...detail, reviews: item.reviews ?? detail.reviews };
  } catch {
    return item;
  }
}

function scoreMLSearchResult(item: any): number {
  const priceInfo = extractMLPrice(item);
  let score = 0;
  if (priceInfo.current > 0) score += 120;
  if (item?.thumbnail || item?.secure_thumbnail || (Array.isArray(item?.pictures) && item.pictures.length)) score += 80;
  if (item?.shipping?.free_shipping) score += 12;
  score += Math.min(Number(item?.sold_quantity ?? 0) / 100, 30);
  score += Math.min(Number(item?.reviews?.total ?? 0) / 50, 20);
  score += Math.max(0, Number(item?.reviews?.rating_average ?? 0) - 4) * 10;
  if (String(item?.condition || "").toLowerCase() === "new") score += 8;
  return score;
}

// ---- server functions ----

export const saveMLConfig = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        client_id: z.string().trim().max(200).optional().nullable(),
        client_secret: z.string().trim().max(500).optional().nullable(),
        access_token: z.string().trim().max(2000).optional().nullable(),
        refresh_token: z.string().trim().max(2000).optional().nullable(),
        is_active: z.boolean().optional(),
        auto_sync: z.boolean().optional(),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAdmin(context.userId);
    const admin = getAdmin();
    const { data: existing } = await admin.from("ml_config").select("id").limit(1).maybeSingle();
    const patch: any = {};
    for (const k of Object.keys(data)) {
      const v = (data as any)[k];
      if (v === undefined) continue;
      if ((k === "client_secret" || k === "access_token" || k === "refresh_token" || k === "client_id") && v === "") continue;
      patch[k] = v;
    }
    if (existing) {
      const { error } = await admin.from("ml_config").update(patch).eq("id", (existing as any).id);
      if (error) throw new Error(error.message);
    } else {
      const { error } = await admin.from("ml_config").insert(patch);
      if (error) throw new Error(error.message);
    }
    return { ok: true };
  });

export const getMLAdminInfo = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAdmin(context.userId);
    const admin = getAdmin();
    const { data: cfg } = await admin.from("ml_config").select("*").limit(1).maybeSingle();
    const c: any = cfg || {};
    const [{ count: total }, { count: avail }, { count: out }] = await Promise.all([
      admin.from("ml_products").select("id", { count: "exact", head: true }),
      admin.from("ml_products").select("id", { count: "exact", head: true }).eq("availability", true),
      admin.from("ml_products").select("id", { count: "exact", head: true }).eq("availability", false),
    ]);
    return {
      has_client_id: !!c.client_id,
      has_client_secret: !!c.client_secret,
      has_access_token: !!c.access_token,
      has_refresh_token: !!c.refresh_token,
      is_active: !!c.is_active,
      auto_sync: c.auto_sync ?? true,
      ml_user_name: c.ml_user_name ?? null,
      last_tested_at: c.last_tested_at ?? null,
      last_sync_at: c.last_sync_at ?? null,
      token_expires_at: c.token_expires_at ?? null,
      stats: { total: total ?? 0, available: avail ?? 0, out_of_stock: out ?? 0 },
    };
  });

export const testMLConnection = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAdmin(context.userId);
    try {
      const res = await callML("/users/me");
      const json: any = await res.json();
      if (!res.ok) {
        return { ok: false, error: json.message || `Erro ${res.status}` };
      }
      const admin = getAdmin();
      const { data: cfg } = await admin.from("ml_config").select("id").limit(1).maybeSingle();
      const name = json.nickname || json.first_name || `ID ${json.id}`;
      if (cfg)
        await admin
          .from("ml_config")
          .update({ last_tested_at: new Date().toISOString(), ml_user_name: name })
          .eq("id", (cfg as any).id);
      return { ok: true, name };
    } catch (e: any) {
      return { ok: false, error: e.message };
    }
  });

export const fetchMLProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        // Accept full URL OR raw MLB id
        url: z
          .string()
          .trim()
          .min(3)
          .max(2048)
          .refine(
            (v) => /^MLB-?\d{6,}$/i.test(v) || /^\d{6,15}$/.test(v) || /^https?:\/\//i.test(v),
            { message: "Informe uma URL do Mercado Livre, link meli.la, ou um ID MLB" },
          ),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAdminOrVip(context.userId);
    // NOTE: /items/{MLB} is a PUBLIC endpoint — no need to gate on OAuth `is_active`.
    // We use OAuth token if available (richer data), and silently fall back to public fetch.
    const { admin } = await loadConfig();

    // Preserve the original input URL (could be Meli link or direct link)
    const originalInput = data.url.trim();
    const resolved = await resolveMLIds(originalInput);
    console.log("[fetchMLProduct] URL recebida:", originalInput);
    console.log("[fetchMLProduct] IDs encontrados:", JSON.stringify({
      finalUrl: resolved.finalUrl,
      candidates: resolved.allCandidates,
      itemIds: resolved.itemIds,
      catalogProductIds: resolved.catalogProductIds,
      userProductIds: resolved.userProductIds,
      unknownMlbIds: resolved.unknownMlbIds,
    }));

    const itemQueue = uniqueValues([...resolved.itemIds, ...resolved.unknownMlbIds]);
    const catalogQueue = resolved.catalogProductIds;
    const userProductQueue = resolved.userProductIds;

    if (!itemQueue.length && !catalogQueue.length && !userProductQueue.length) {
      console.error(`[fetchMLProduct] Failed to resolve IDs for: ${originalInput}`);
      throw new Error("Não foi possível identificar o anúncio (MLB ID) no link informado. Verifique se o link está correto.");
    }

    let item: any | null = null;
    let resolvedItemId = itemQueue[0] || "";
    let lastResponse: MLLoggedResponse | null = null;

    const tryItem = async (id: string, reason: string) => {
      if (item) return;
      resolvedItemId = id;
      console.log(`[fetchMLProduct] ID escolhido=${id} | motivo=${reason} | endpoint=/items/${id}`);
      const response = await callMLJsonLogged(`/items/${id}`);
      lastResponse = response;
      if (response.ok && response.json?.id) {
        item = response.json;
        resolvedItemId = response.json.id;
      }
    };

    // Official item IDs from share params have priority: wid first, then item_id/pdp_filters.
    for (const id of itemQueue) {
      await tryItem(id, resolved.itemIds.includes(id) ? "share_param_item_id" : "legacy_or_standard_item_id");
      if (item) break;
    }

    // /p/MLB... is a catalog product page, not a listing. Never call it as /items first;
    // consult /products and then follow the winner/listed item id when available.
    for (const catalogId of catalogQueue) {
      if (item) break;
      console.log(`[fetchMLProduct] ID escolhido=${catalogId} | motivo=catalog_product | endpoint=/products/${catalogId}`);
      const productResponse = await callMLJsonLogged(`/products/${catalogId}`);
      lastResponse = productResponse;
      if (productResponse.ok && productResponse.json) {
        const catalogItemIds = extractCatalogItemIds(productResponse.json);
        console.log(`[fetchMLProduct] IDs derivados do catálogo ${catalogId}: ${JSON.stringify(catalogItemIds)}`);
        for (const catalogItemId of catalogItemIds) {
          await tryItem(catalogItemId, `catalog:${catalogId}`);
          if (item) break;
        }
        if (!item && catalogItemIds[0]) {
          resolvedItemId = catalogItemIds[0];
          item = buildItemFromCatalogProduct(productResponse.json, resolvedItemId, originalInput);
          console.log(`[fetchMLProduct] Usando resposta de /products/${catalogId} como fallback estruturado para ${resolvedItemId}`);
          break;
        }
      }

      if (!item) {
        console.log(`[fetchMLProduct] ID escolhido=${catalogId} | motivo=catalog_items | endpoint=/products/${catalogId}/items`);
        const catalogItemsResponse = await callMLJsonLogged(`/products/${catalogId}/items`);
        lastResponse = catalogItemsResponse;
        const preferredIds = uniqueValues([...resolved.itemIds, ...itemQueue]);
        const matchingOffer = catalogItemsResponse.ok ? pickCatalogOffer(catalogItemsResponse.json, preferredIds) : null;
        if (matchingOffer) {
          const offerItemId = normalizeMLB(matchingOffer.item_id) || normalizeMLB(matchingOffer.id) || "";
          resolvedItemId = offerItemId || resolvedItemId;
          item = buildItemFromCatalogOffer(productResponse.json, matchingOffer, originalInput);
          console.log(`[fetchMLProduct] ID final utilizado=${resolvedItemId} | origem=/products/${catalogId}/items | oferta=${JSON.stringify(matchingOffer)}`);
          break;
        }
        const derivedIds = extractCatalogItemIds(catalogItemsResponse.json);
        for (const derivedId of derivedIds) {
          await tryItem(derivedId, `catalog_items:${catalogId}`);
          if (item) break;
        }
      }
    }

    // /up/MLBU... is a User Product page. It is not an item id, so use the User Product route.
    for (const userProductId of userProductQueue) {
      if (item) break;
      const fallbackId = itemQueue[0] || resolvedItemId || userProductId;
      console.log(`[fetchMLProduct] ID escolhido=${userProductId} | motivo=user_product | endpoint=/user-products/${userProductId}`);
      item = await fetchFromUserProduct(userProductId, fallbackId, originalInput);
      if (item?.id) resolvedItemId = item.id;
    }

    if (!item) {
      console.error("[fetchMLProduct] API Error after all resolution attempts:", JSON.stringify({
        originalInput,
        candidates: resolved.allCandidates,
        lastEndpoint: lastResponse?.path,
        lastStatus: lastResponse?.status,
        lastBody: lastResponse?.body,
      }));
      const chosen = resolvedItemId || itemQueue[0] || catalogQueue[0] || userProductQueue[0] || "MLB";
      if (lastResponse?.status === 404) {
        throw new Error(`Anúncio ${chosen} não encontrado. Verifique se o link está correto ou se o produto ainda está ativo.`);
      }
      throw new Error(`Não foi possível importar este produto do Mercado Livre. Todos os formatos conhecidos foram testados para ${chosen}.`);
    }

    const [descRes, pricesRes] = await Promise.all([
      item.description ? Promise.resolve(null) : callMLJsonLogged(`/items/${resolvedItemId}/description`),
      callMLJsonLogged(`/items/${resolvedItemId}/prices`),
    ]);
    if (pricesRes.ok) item.prices = pricesRes.json;
    const desc: any = descRes?.ok ? descRes.json : null;

    // Extract clean description without affiliate data
    let cleanDescription = (item.description || desc?.plain_text || desc?.text || "").slice(0, 5000);
    cleanDescription = cleanDescription
      .replace(/\[?Anúncio\]?/gi, "")
      .replace(/Publicado por:.*?(?=\n|$)/gi, "")
      .replace(/Loja:.*?(?=\n|$)/gi, "")
      .trim();

    const images: string[] = Array.isArray(item.pictures)
      ? item.pictures.map((p: any) => upgradeImg(p.secure_url || p.url)).filter(Boolean)
      : [];
    const thumbnail = upgradeImg(item.secure_thumbnail || item.thumbnail) || images[0] || "";
    const priceInfo = extractMLPrice(item);
    const current = priceInfo.current;
    const original = priceInfo.original;
    const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;
    const freeShipping = Boolean(item.shipping?.free_shipping);

    const path = await fetchCategoryPath(item.category_id);
    const localCategoryId = await mapMLCategoryToLocal(admin as any, path);

    console.log(`[fetchMLProduct] ID final utilizado=${resolvedItemId}`);
    console.log(`[fetchMLProduct] Successfully fetched product ${resolvedItemId}: ${item.title}`);

    return {
      ml_item_id: item.id as string,
      title: item.title as string,
      description: cleanDescription,
      current_price: current,
      original_price: original,
      discount_percentage: discount,
      images,
      thumbnail,
      availability: (item.status === "active") && (item.available_quantity ?? 0) > 0,
      quantity: item.available_quantity ?? 0,
      // Preserve the original input URL (Mali link or direct link) for affiliate tracking
      affiliate_link: originalInput,
      free_shipping: freeShipping,
      ml_category_id: item.category_id ?? null,
      ml_category_path: path,
      local_category_id: localCategoryId,
      permalink: item.permalink ?? null,
    };
  });

export const saveMLProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        slot_number: z.number().int().min(1).max(100),
        ml_item_id: z.string().min(1).max(50),
        affiliate_link: z.string().min(1).max(2048),
        original_affiliate_url: z.string().max(2048).optional(),
        title: z.string().min(1).max(500),
        description: z.string().max(5000).optional().default(""),
        current_price: z.number().nonnegative(),
        original_price: z.number().nonnegative().nullable().optional(),
        discount_percentage: z.number().int().min(0).max(100).optional().default(0),
        images: z.array(z.string().url()).default([]),
        thumbnail: z.string().default(""),
        availability: z.boolean().default(true),
        quantity: z.number().int().min(0).default(0),
      })
      .passthrough()
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    await requireAdminOrVip(context.userId);
    const admin = getAdmin();
    // Only keep columns that exist in ml_products
    const {
      slot_number, ml_item_id, affiliate_link, title, description,
      current_price, original_price, discount_percentage, images, thumbnail,
      availability, quantity,
    } = data as any;
    const payload = {
      user_id: context.userId,
      slot_number, ml_item_id, affiliate_link,
      title, description,
      current_price, original_price: original_price ?? null, discount_percentage,
      images: images as any, thumbnail, availability, quantity,
      last_updated: new Date().toISOString(),
    };
    const { error } = await admin
      .from("ml_products")
      .upsert(payload, { onConflict: "user_id,slot_number" });
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteMLProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ slot_number: z.number().int().min(1).max(100) }).parse(d))
  .handler(async ({ data, context }) => {
    const admin = getAdmin();
    const { error } = await admin
      .from("ml_products")
      .delete()
      .eq("user_id", context.userId)
      .eq("slot_number", data.slot_number);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const listMyMLProducts = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const admin = getAdmin();
    const { data, error } = await admin
      .from("ml_products")
      .select("*")
      .eq("user_id", context.userId)
      .order("slot_number");
    if (error) throw new Error(error.message);
    return { products: data ?? [] };
  });

export const syncAllMLPrices = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAdmin(context.userId);
    const admin = getAdmin();
    const { data: list } = await admin.from("ml_products").select("id,ml_item_id");
    let updated = 0;
    let failed = 0;
    for (const p of (list as any[]) || []) {
      try {
        const [res, pricesRes] = await Promise.all([
          callML(`/items/${p.ml_item_id}`),
          callML(`/items/${p.ml_item_id}/prices`),
        ]);
        if (!res.ok) { failed++; continue; }
        const item: any = await res.json();
        if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
        const priceInfo = extractMLPrice(item);
        const current = priceInfo.current;
        const original = priceInfo.original;
        const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;
        await admin
          .from("ml_products")
          .update({
            current_price: current,
            original_price: original,
            discount_percentage: discount,
            availability: item.status === "active" && (item.available_quantity ?? 0) > 0,
            quantity: item.available_quantity ?? 0,
            last_updated: new Date().toISOString(),
          })
          .eq("id", p.id);
        updated++;
      } catch {
        failed++;
      }
      await new Promise((r) => setTimeout(r, 300));
    }
    const { data: cfg } = await admin.from("ml_config").select("id").limit(1).maybeSingle();
    if (cfg) await admin.from("ml_config").update({ last_sync_at: new Date().toISOString() }).eq("id", (cfg as any).id);
    return { ok: true, updated, failed };
  });

// Resolve an MLB id from any of the supported inputs (URL/short/MLB id).
// Public-ish: any authenticated user may request enrichment for a product they
// can already see in the storefront.
export const getMLEnrichment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ input: z.string().trim().min(3).max(2048) }).parse(d),
  )
  .handler(async ({ data }) => {
    const mlbId = await resolveMLB(data.input);
    if (!mlbId) return { ok: false as const, error: "MLB id não encontrado" };
    try {
      const [itemRes, descRes, pricesRes] = await Promise.all([
        callML(`/items/${mlbId}`),
        callML(`/items/${mlbId}/description`),
        callML(`/items/${mlbId}/prices`),
      ]);
      if (!itemRes.ok) return { ok: false as const, error: `HTTP ${itemRes.status}` };
      const item: any = await itemRes.json();
      if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
      const desc: any = descRes.ok ? await descRes.json() : null;
      const priceInfo = extractMLPrice(item);

      const pictures: string[] = Array.isArray(item.pictures)
        ? item.pictures.map((p: any) => upgradeImg(p.secure_url || p.url)).filter(Boolean)
        : [];
      const attributes = Array.isArray(item.attributes)
        ? item.attributes
            .filter((a: any) => a.value_name && a.name)
            .slice(0, 20)
            .map((a: any) => ({ name: a.name as string, value: a.value_name as string }))
        : [];
      const installments = item.installments
        ? {
            quantity: item.installments.quantity,
            amount: item.installments.amount,
            rate: item.installments.rate,
          }
        : null;
      return {
        ok: true as const,
        ml_item_id: item.id as string,
        title: item.title as string,
        price: priceInfo.current,
        original_price: priceInfo.original,
        currency: item.currency_id ?? "BRL",
        pictures,
        thumbnail: upgradeImg(item.secure_thumbnail || item.thumbnail) || pictures[0] || "",
        free_shipping: Boolean(item.shipping?.free_shipping),
        sold_quantity: Number(item.sold_quantity ?? 0),
        available_quantity: Number(item.available_quantity ?? 0),
        condition: item.condition ?? null,
        installments,
        attributes,
        description: (desc?.plain_text || desc?.text || "").slice(0, 8000),
        permalink: item.permalink ?? null,
      };
    } catch (e: any) {
      return { ok: false as const, error: e?.message || "Falha ao enriquecer" };
    }
  });

// Admin-only: re-sync products in `public.products` that come from ML.
// Resolves MLB from existing affiliate_url / source_url, calls API, and
// updates title/price/images/description/category. Preserves affiliate_url.
export const backfillMLProducts = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAdmin(context.userId);
    const { admin } = await loadConfig();
    const { data: list } = await admin
      .from("products")
      .select("id, title, affiliate_url, source_url, image_url");

    let updated = 0;
    let failed = 0;
    let skipped = 0;
    for (const p of (list as any[]) || []) {
      const candidate = p.affiliate_url || p.source_url || "";
      if (!/meli\.la|mercadoliv|mercadolibre|MLB-?\d+/i.test(candidate)) {
        skipped++;
        continue;
      }
      try {
        const mlbId = await resolveMLB(candidate);
        if (!mlbId) { failed++; continue; }
        const [itemRes, descRes, pricesRes] = await Promise.all([
          callML(`/items/${mlbId}`),
          callML(`/items/${mlbId}/description`),
          callML(`/items/${mlbId}/prices`),
        ]);
        if (!itemRes.ok) { failed++; continue; }
        const item: any = await itemRes.json();
        if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
        const desc: any = descRes.ok ? await descRes.json() : null;

        const images: string[] = Array.isArray(item.pictures)
          ? item.pictures.map((pic: any) => upgradeImg(pic.secure_url || pic.url)).filter(Boolean)
          : [];
        const thumb = upgradeImg(item.secure_thumbnail || item.thumbnail) || images[0] || p.image_url;
        const priceInfo = extractMLPrice(item);
        const current = priceInfo.current;
        const original = priceInfo.original;
        const discount = original && original > current ? Math.round(((original - current) / original) * 100) : 0;
        const path = await fetchCategoryPath(item.category_id);
        const localCategoryId = await mapMLCategoryToLocal(admin as any, path);

        const patch: any = {
          title: item.title,
          description: (desc?.plain_text || desc?.text || "").slice(0, 5000),
          price: current,
          old_price: original,
          discount_percentage: discount || null,
          currency: item.currency_id ?? "BRL",
          image_url: thumb,
          images,
          free_shipping: Boolean(item.shipping?.free_shipping),
          source_url: item.permalink ?? p.source_url,
          // Preserve affiliate_url (commission link) — never overwrite.
        };
        if (localCategoryId) patch.category_id = localCategoryId;

        const { error } = await admin.from("products").update(patch).eq("id", p.id);
        if (error) { failed++; continue; }
        updated++;
      } catch {
        failed++;
      }
      await new Promise((r) => setTimeout(r, 250));
    }
    return { ok: true, updated, failed, skipped };
  });

// ============================================================
// Public ML search (visitor navigation) — for VIP in-app search
// Uses public endpoints (no auth required); safe to call without token.
// ============================================================
export const searchMLProducts = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      q: z.string().trim().min(2).max(120),
      limit: z.number().int().min(1).max(50).optional(),
      offset: z.number().int().min(0).max(1000).optional(),
    }).parse(d),
  )
  .handler(async ({ context, data }) => {
    await requireAdminOrVip(context.userId);
    const limit = data.limit ?? 20;
    const offset = data.offset ?? 0;
    const url = `/sites/MLB/search?q=${encodeURIComponent(data.q)}&limit=${limit}&offset=${offset}`;
    const res = await callML(url);
    if (!res.ok) throw new Error(`Falha na busca (${res.status})`);
    const json: any = await res.json();
    const rawResults = Array.isArray(json.results) ? json.results : [];
    const hydrated = await Promise.all(rawResults.slice(0, Math.max(limit, 20)).map((it: any) => hydrateSearchResult(it)));
    const results = hydrated
      .map((it: any) => ({ item: it, priceInfo: extractMLPrice(it), score: scoreMLSearchResult(it) }))
      .filter(({ item, priceInfo }: any) => {
        const image = item.thumbnail || item.secure_thumbnail || (Array.isArray(item.pictures) && item.pictures[0]?.secure_url);
        return priceInfo.current > 0 && Boolean(image) && String(item.title || "").trim().length > 3;
      })
      .sort((a: any, b: any) => b.score - a.score)
      .slice(0, limit);
    return {
      total: Number(json.paging?.total ?? results.length),
      results: results.map(({ item: it, priceInfo }: any) => ({
        id: it.id as string,
        title: it.title as string,
        price: priceInfo.current,
        original_price: priceInfo.original,
        currency: it.currency_id ?? "BRL",
        thumbnail: upgradeImg(it.thumbnail || it.secure_thumbnail || it.pictures?.[0]?.secure_url || it.pictures?.[0]?.url) || "",
        permalink: it.permalink as string,
        free_shipping: Boolean(it.shipping?.free_shipping),
        sold_quantity: Number(it.sold_quantity ?? 0),
        condition: it.condition ?? null,
        rating: it.reviews?.rating_average ?? null,
        rating_count: it.reviews?.total ?? null,
      })),
    };
  });

export const getMLProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ id: z.string().trim().min(3).max(64) }).parse(d),
  )
  .handler(async ({ context, data }) => {
    await requireAdminOrVip(context.userId);
    const mlbId = normalizeMLB(data.id) || data.id.toUpperCase();
    const [itemRes, descRes, pricesRes] = await Promise.all([
      callML(`/items/${mlbId}`),
      callML(`/items/${mlbId}/description`),
      callML(`/items/${mlbId}/prices`),
    ]);
    if (!itemRes.ok) throw new Error(`HTTP ${itemRes.status}`);
    const item: any = await itemRes.json();
    if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
    const desc: any = descRes.ok ? await descRes.json() : null;
    const priceInfo = extractMLPrice(item);
    const pictures: string[] = Array.isArray(item.pictures)
      ? item.pictures.map((p: any) => upgradeImg(p.secure_url || p.url)).filter(Boolean)
      : [];
    const attributes = Array.isArray(item.attributes)
      ? item.attributes
          .filter((a: any) => a.value_name && a.name)
          .slice(0, 30)
          .map((a: any) => ({ name: a.name as string, value: a.value_name as string }))
      : [];
    return {
      id: item.id as string,
      title: item.title as string,
      price: priceInfo.current,
      original_price: priceInfo.original,
      currency: item.currency_id ?? "BRL",
      pictures,
      thumbnail: upgradeImg(item.secure_thumbnail || item.thumbnail) || pictures[0] || "",
      free_shipping: Boolean(item.shipping?.free_shipping),
      sold_quantity: Number(item.sold_quantity ?? 0),
      available_quantity: Number(item.available_quantity ?? 0),
      condition: item.condition ?? null,
      attributes,
      description: (desc?.plain_text || desc?.text || "").slice(0, 8000),
      permalink: item.permalink ?? null,
    };
  });

