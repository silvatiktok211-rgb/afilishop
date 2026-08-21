from pathlib import Path

# 1) V2: resolve MLB items behind MLBU/catalog and choose by confirmed item price.
p = Path('src/lib/srv/assistant-search-v2.functions.ts')
s = p.read_text()
old = '''  const itemIds = Array.isArray(search?.results) ? search.results : [];
  for (const entry of itemIds.slice(0, 5)) {
    const itemId = normalizeMLB(
      typeof entry === "string" ? entry : entry?.id || entry?.item_id,
    );
    if (!itemId) continue;
    const resolved = await resolveItem(itemId, callML, {
      ...seed,
      user_product_id: upId,
      seller_id: resolvedSellerId,
    });
    if (resolved) return resolved;
  }

  return null;'''
new = '''  const itemIds = Array.isArray(search?.results) ? search.results : [];
  const resolvedItems = await Promise.all(
    itemIds.slice(0, 5).map(async (entry: any) => {
      const itemId = normalizeMLB(
        typeof entry === "string" ? entry : entry?.id || entry?.item_id,
      );
      if (!itemId) return null;
      return resolveItem(itemId, callML, {
        ...seed,
        user_product_id: upId,
        seller_id: resolvedSellerId,
      });
    }),
  );

  const pricedItems = resolvedItems
    .filter((item): item is any => Boolean(item && positive(item.price) > 0))
    .sort((a, b) => positive(a.price) - positive(b.price));

  return pricedItems[0] || null;'''
assert old in s, 'V2 resolveUserProduct block not found'
s = s.replace(old, new, 1)

old = '''  for (const offer of ordered.slice(0, 6)) {
    const itemId = normalizeMLB(
      typeof offer === "string" ? offer : offer?.item_id || offer?.id,
    );
    if (!itemId) continue;

    const resolved = await resolveItem(itemId, callML, {
      ...seed,
      ...offer,
      catalog_product_id: id,
      user_product_id: normalizeMLBU(offer?.user_product_id) || seed?.user_product_id,
      seller_id: offer?.seller_id ?? seed?.seller_id,
      price: priceFromPayload(offer).price || seed?.price,
      original_price:
        priceFromPayload(offer).original_price ?? seed?.original_price ?? null,
    });
    if (resolved) return resolved;
  }

  // Alguns produtos de catálogo não têm winner/oferta ativa. Nesse caso não
  // inventamos preço e não devolvemos o card ao usuário.
  return null;'''
new = '''  const resolvedOffers = await Promise.all(
    ordered.slice(0, 6).map(async (offer: any) => {
      const itemId = normalizeMLB(
        typeof offer === "string" ? offer : offer?.item_id || offer?.id,
      );
      if (!itemId) return null;

      return resolveItem(itemId, callML, {
        ...seed,
        ...(typeof offer === "object" ? offer : {}),
        catalog_product_id: id,
        user_product_id: normalizeMLBU(offer?.user_product_id) || seed?.user_product_id,
        seller_id: offer?.seller_id ?? seed?.seller_id,
        price: priceFromPayload(offer).price || seed?.price,
        original_price:
          priceFromPayload(offer).original_price ?? seed?.original_price ?? null,
      });
    }),
  );

  const pricedOffers = resolvedOffers
    .filter((item): item is any => Boolean(item && positive(item.price) > 0))
    .sort((a, b) => positive(a.price) - positive(b.price));

  // O valor final é o preço confirmado do item MLB, não o preço-resumo do catálogo.
  return pricedOffers[0] || null;'''
assert old in s, 'V2 resolveCatalog block not found'
s = s.replace(old, new, 1)
p.write_text(s)

# 2) V5: every catalog fallback must resolve to a concrete MLB item and official price.
p = Path('src/lib/srv/assistant-search-v5.functions.ts')
s = p.read_text()
start = s.index('async function enrichCatalogOffer(product: SearchProduct): Promise<SearchProduct> {')
end = s.index('\nasync function officialDomainFallback', start)
replacement = r'''async function enrichCatalogOffer(product: SearchProduct): Promise<SearchProduct> {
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
'''
s = s[:start] + replacement + s[end:]
p.write_text(s)

# 3) Detail: official sale_price overrides stale/deprecated /items.price.
p = Path('src/lib/srv/assistant-detail-price.functions.ts')
p.write_text(r'''import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantFetchProductDetail as baseAssistantFetchProductDetail } from "@/lib/srv/assistant.functions";
import { callML } from "@/lib/srv/ml.functions";

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

async function readJson(response: Response): Promise<any | null> {
  if (!response.ok) return null;
  try {
    return await response.json();
  } catch {
    return null;
  }
}

function priceFromPricesPayload(payload: any) {
  const list = Array.isArray(payload?.prices)
    ? payload.prices
    : Array.isArray(payload?.prices?.prices)
      ? payload.prices.prices
      : [];
  const marketplace = list.filter((entry: any) => {
    const restrictions = entry?.conditions?.context_restrictions;
    return !Array.isArray(restrictions) || restrictions.length === 0 || restrictions.includes("channel_marketplace");
  });
  const pool = marketplace.length ? marketplace : list;
  const valid = pool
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
  const first = valid[0];
  return {
    price: first?.price || 0,
    original_price: first && first.regular > first.price ? first.regular : null as number | null,
  };
}

async function resolveOfficialPrice(productId: string) {
  const itemId = normalizeMLB(productId);
  if (!itemId) return { price: 0, original_price: null as number | null };

  const [salePayload, pricesPayload] = await Promise.all([
    callML(`/items/${itemId}/sale_price?context=channel_marketplace`, {
      signal: AbortSignal.timeout(8000),
    }).then(readJson).catch(() => null),
    callML(`/items/${itemId}/prices`, {
      signal: AbortSignal.timeout(8000),
    }).then(readJson).catch(() => null),
  ]);

  const salePrice = positive(salePayload?.amount ?? salePayload?.price);
  const saleOriginal = positive(salePayload?.regular_amount);
  if (salePrice > 0) {
    return {
      price: salePrice,
      original_price: saleOriginal > salePrice ? saleOriginal : null,
    };
  }
  return priceFromPricesPayload(pricesPayload);
}

/** Card, detalhe e publicação usam o mesmo item MLB e o mesmo preço oficial. */
export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      productId: z.string().trim().min(3).max(64),
      pendingId: z.string().uuid().optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    let preservedPrice = 0;
    if (data.pendingId) {
      const { data: pending } = await context.supabase
        .from("vip_pending_publications" as any)
        .select("price")
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId)
        .maybeSingle();
      preservedPrice = positive((pending as any)?.price);
    }

    const [detail, official] = await Promise.all([
      baseAssistantFetchProductDetail({ data }) as Promise<any>,
      resolveOfficialPrice(data.productId),
    ]);
    if (!detail?.ok) return detail;

    const finalPrice = positive(official.price) || positive(detail.price) || preservedPrice;
    const originalCandidates = [positive(official.original_price), positive(detail.original_price)]
      .filter((value) => value > finalPrice);
    const finalOriginal = originalCandidates.length ? Math.max(...originalCandidates) : null;
    const discount = finalOriginal && finalPrice > 0
      ? Math.round(((finalOriginal - finalPrice) / finalOriginal) * 100)
      : 0;

    const merged = {
      ...detail,
      price: finalPrice,
      original_price: finalOriginal,
      discount,
    };

    if (data.pendingId && finalPrice > 0) {
      await context.supabase
        .from("vip_pending_publications" as any)
        .update({ price: finalPrice, product_snapshot: merged as any } as any)
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId);
    }
    return merged;
  });
''')

# 4) V4: distinguish catalog URLs from listing URLs before probing /items.
p = Path('src/lib/srv/assistant-search-v4.functions.ts')
s = p.read_text()
old = '''    const parsed = parseMLUrl(data.query);
    const itemId = normalizeMLB(parsed.itemId || parsed.mlb || data.query);'''
new = r'''    const parsed = parseMLUrl(data.query);
    const isCatalogPath = /^https?:\/\//i.test(data.query) && /\/p\/MLB-?\d{6,15}/i.test(data.query);
    const itemId = normalizeMLB(
      parsed.itemId || (!isCatalogPath ? parsed.mlb || data.query : ""),
    );'''.replace('\\\\/', '\\/').replace('\\\\d', '\\d')
assert old in s, 'V4 item probe block not found'
s = s.replace(old, new, 1)
old = '''        if (looksLikePermissionDenied(response.status, body)) {
          const usage = await getUsageSafely();'''
new = '''        if (looksLikePermissionDenied(response.status, body)) {
          const fallback: any = await previousAssistantSearch({ data }).catch(() => null);
          if (Array.isArray(fallback?.results) && fallback.results.length > 0) return fallback;
          const usage = await getUsageSafely();'''
assert old in s, 'V4 permission block not found'
s = s.replace(old, new, 1)
p.write_text(s)

# 5) End-user UI: one compact field accepts product name, ML URL, MLB or MLBU.
p = Path('src/components/vip/VipAssistant.tsx')
s = p.read_text()
old = '''  deleteMLProduct,
  mlSearchByNameOrLink,
  mlTestMultipleCategories,
  getExampleMlbProducts,
  getTestCategories,
} from "@/lib/server-functions";'''
new = '''  deleteMLProduct,
} from "@/lib/server-functions";'''
assert old in s, 'VipAssistant debug imports not found'
s = s.replace(old, new, 1)
old = '''  const delMl = useServerFn(deleteMLProduct);
  const mlSearchByNameOrLinkFn = useServerFn(mlSearchByNameOrLink);
  const mlTestCategoriesFn = useServerFn(mlTestMultipleCategories);'''
assert old in s, 'VipAssistant debug server fns not found'
s = s.replace(old, '  const delMl = useServerFn(deleteMLProduct);', 1)

marker = '''function greetingForLocalDevice() {
  const hour = new Date().getHours();
  if (hour >= 5 && hour < 12) return "Bom dia! O que vamos publicar hoje?";
  if (hour >= 12 && hour < 18) return "Boa tarde! O que vamos publicar hoje?";
  return "Boa noite! O que vamos publicar hoje?";
}
'''
helper = marker + r'''
function isMercadoLivreDirectInput(value: string) {
  const input = value.trim();
  if (/^(?:MLB-?\d{6,15}|MLBU\d{6,18}|\d{6,15})$/i.test(input)) return true;
  if (!/^https?:\/\//i.test(input)) return false;
  try {
    return /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i.test(
      new URL(input).hostname,
    );
  } catch {
    return false;
  }
}
'''
# Convert doubled regex escapes in raw Python source to valid JS regex literal escapes.
helper = helper.replace('\\\\', '\\')
assert marker in s, 'greeting marker not found'
s = s.replace(marker, helper, 1)

old = '''  const runSearch = async (queryText: string, displayLabel?: string, expand = false) => {
    if (usage && usage.remaining <= 0) {'''
new = '''  const runSearch = async (queryText: string, displayLabel?: string, expand = false) => {
    const directMlInput = isMercadoLivreDirectInput(queryText);
    if (usage && usage.remaining <= 0 && !directMlInput) {'''
assert old in s, 'runSearch limit block not found'
s = s.replace(old, new, 1)
s = s.replace('      setUsage(res.usage);', '      if (res.usage) setUsage(res.usage);', 1)

start = s.index('  /**\n   * Testa busca por nome ou link de compartilhamento')
end = s.index('  return (\n', start)
paste_helper = r'''  const pasteSearchFromClipboard = async () => {
    try {
      const text = (await navigator.clipboard.readText()).trim();
      if (!text) return;
      setInput(text);
      if (isMercadoLivreDirectInput(text)) toast.success("Link do Mercado Livre colado.");
    } catch {
      toast.info("Cole o link manualmente no campo de busca.");
    }
  };

'''
s = s[:start] + paste_helper + s[end:]

replacements = [
  ('className="rounded-2xl border border-zinc-200 bg-white shadow-sm overflow-hidden mb-4"', 'className="w-full min-w-0 max-w-full rounded-2xl border border-zinc-200 bg-white shadow-sm overflow-x-hidden overflow-y-visible mb-4"'),
  ('className="max-w-[80%] rounded-2xl rounded-bl-sm bg-white border border-zinc-100 px-3 py-2 text-sm text-zinc-800 shadow-sm"', 'className="min-w-0 max-w-[85%] rounded-2xl rounded-bl-sm bg-white border border-zinc-100 px-3 py-2 text-sm text-zinc-800 shadow-sm whitespace-pre-wrap break-words [overflow-wrap:anywhere]"'),
  ('className="max-w-[80%] rounded-2xl rounded-br-sm bg-orange-100 text-zinc-900 px-3 py-2 text-sm shadow-sm"', 'className="min-w-0 max-w-[85%] rounded-2xl rounded-br-sm bg-orange-100 text-zinc-900 px-3 py-2 text-sm shadow-sm whitespace-pre-wrap break-words [overflow-wrap:anywhere]"'),
  ('className="flex-1 space-y-2"', 'className="flex-1 min-w-0 space-y-2"'),
  ('className={`w-full flex gap-3 items-start p-2.5 rounded-2xl border bg-white text-left transition ${', 'className={`w-full min-w-0 overflow-hidden flex gap-2 sm:gap-3 items-start p-2 sm:p-2.5 rounded-2xl border bg-white text-left transition ${'),
  ('className="relative h-20 w-20 rounded-xl overflow-hidden bg-white border border-zinc-100 shrink-0"', 'className="relative h-16 w-16 sm:h-20 sm:w-20 rounded-xl overflow-hidden bg-white border border-zinc-100 shrink-0"'),
  ('className="text-xs font-semibold line-clamp-2 text-zinc-800"', 'className="text-[11px] sm:text-xs font-semibold line-clamp-2 text-zinc-800 break-words [overflow-wrap:anywhere]"'),
  ('className="text-[10px] text-zinc-500 line-clamp-2 mt-0.5"', 'className="text-[10px] text-zinc-500 line-clamp-2 mt-0.5 break-words [overflow-wrap:anywhere]"'),
  ('className="text-sm font-semibold text-zinc-900 line-clamp-2"', 'className="text-sm font-semibold text-zinc-900 line-clamp-2 break-words [overflow-wrap:anywhere]"'),
  ('className="whitespace-pre-wrap leading-relaxed"', 'className="whitespace-pre-wrap leading-relaxed break-words [overflow-wrap:anywhere]"'),
  ('className="text-xs font-semibold text-emerald-800"', 'className="text-xs font-semibold text-emerald-800 break-words [overflow-wrap:anywhere]"'),
]
for old, new in replacements:
    assert old in s, f'VipAssistant UI marker not found: {old[:40]}'
    s = s.replace(old, new, 1)

s = s.replace('disabled={loading || stage === "limit"}', 'disabled={loading}', 1)
s = s.replace(
    'stage === "limit"\n                  ? "Limite diário atingido — use o modo manual abaixo"\n                  : "Digite o nome do produto..."',
    'stage === "limit"\n                  ? "Limite de IA atingido — cole um link do Mercado Livre"\n                  : "Nome do produto ou link do Mercado Livre..."',
    1,
)
s = s.replace(
    'className="w-full h-11 pl-4 pr-12 rounded-xl border border-zinc-200 bg-white text-sm focus:outline-none focus:border-[#FF6B00] disabled:bg-zinc-50 disabled:text-zinc-400"',
    'className="w-full h-11 pl-4 pr-20 rounded-xl border border-zinc-200 bg-white text-sm focus:outline-none focus:border-[#FF6B00] disabled:bg-zinc-50 disabled:text-zinc-400"',
    1,
)
send_marker = '''            <button
              onClick={onSearch}
              disabled={loading || input.trim().length < 2 || stage === "limit"}'''
send_replacement = '''            <button
              type="button"
              onClick={pasteSearchFromClipboard}
              disabled={loading}
              title="Colar link do Mercado Livre"
              className="absolute right-10 top-1/2 -translate-y-1/2 h-8 w-8 rounded-lg text-zinc-500 hover:bg-zinc-100 disabled:opacity-40 inline-flex items-center justify-center"
            >
              <Clipboard className="h-4 w-4" />
            </button>
            <button
              onClick={onSearch}
              disabled={loading || input.trim().length < 2 || (stage === "limit" && !isMercadoLivreDirectInput(input))}'''
assert send_marker in s, 'search send button marker not found'
s = s.replace(send_marker, send_replacement, 1)

old_buttons = '''          <div className="flex gap-1.5 mt-2">
            <button
              onClick={() => onTestMlSearch(input)}
              disabled={loading || input.trim().length < 2}
              className="flex-1 h-8 rounded-lg bg-blue-500 hover:bg-blue-600 disabled:opacity-40 text-white text-xs font-semibold inline-flex items-center justify-center gap-1"
              title="Testar busca por nome ou link"
            >
              <Link2 className="h-3.5 w-3.5" />
              Buscar por Link
            </button>
            <button
              onClick={onTestCategories}
              disabled={loading}
              className="flex-1 h-8 rounded-lg bg-purple-500 hover:bg-purple-600 disabled:opacity-40 text-white text-xs font-semibold inline-flex items-center justify-center gap-1"
              title="Testar buscas em múltiplas categorias"
            >
              <Star className="h-3.5 w-3.5" />
              Testar Categorias
            </button>
          </div>'''
hint = '''          <p className="mt-1.5 px-1 text-[10px] text-zinc-400 break-words [overflow-wrap:anywhere]">
            Aceita nome, link compartilhado, MLB ou MLBU.
          </p>'''
assert old_buttons in s, 'debug buttons block not found'
s = s.replace(old_buttons, hint, 1)
p.write_text(s)

print('VIP patch applied successfully')
