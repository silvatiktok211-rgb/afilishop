import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { mapMLCategoryToLocal } from "@/lib/srv/ml-category";
import {
  affiliateEvidence,
  isDirectMercadoLivreInput,
  isSafeMercadoLivreUrl,
  normalizeMLB,
  resolveItem,
  type VipResolvedProduct,
} from "@/lib/srv/vip-ml.server";
import {
  categoryPathAuthenticated,
  resolveDirectInputAuthenticated,
  searchMercadoLivreByNameAuthenticated,
} from "@/lib/srv/vip-ml-auth.server";

const searchSchema = z.object({
  query: z.string().trim().min(2).max(2048),
  expand: z.boolean().optional(),
});

const selectSchema = z.object({
  productId: z.string().trim().min(3).max(64),
  permalink: z.string().trim().max(2048).optional(),
  title: z.string().trim().max(500).optional(),
  thumbnail: z.string().trim().max(2048).optional(),
  price: z.number().nonnegative().optional(),
});

const detailSchema = z.object({
  productId: z.string().trim().min(3).max(64),
  pendingId: z.string().uuid().optional(),
});

const affiliateSchema = z.object({
  pendingId: z.string().uuid(),
  affiliateUrl: z.string().trim().min(8).max(2048),
});

function firstRpcRow(data: any): any {
  return Array.isArray(data) ? data[0] : data;
}

function usageShape(row: any) {
  const used = Math.max(0, Number(row?.used || 0));
  const limit = Math.max(0, Number(row?.limit || 0));
  const remaining = Math.max(0, Number(row?.remaining ?? limit - used));
  return { used, limit, remaining };
}

async function getUsage(db: any) {
  const { data, error } = await db.rpc("vip_get_my_ai_usage" as any);
  if (error) throw new Error(error.message);
  return usageShape(firstRpcRow(data));
}

async function consumeSearch(db: any) {
  const { data, error } = await db.rpc("vip_consume_my_ai_search" as any);
  if (error) throw new Error(error.message);
  const row = firstRpcRow(data) || {};
  return {
    allowed: Boolean(row.allowed),
    usage: usageShape(row),
  };
}

function toSearchResult(product: VipResolvedProduct) {
  return {
    id: product.itemId,
    item_id: product.itemId,
    catalog_product_id: product.catalogProductId,
    user_product_id: product.userProductId,
    title: product.title,
    description: product.description,
    price: product.price,
    original_price: product.originalPrice,
    thumbnail: product.thumbnail,
    permalink: product.sourceUrl,
    free_shipping: product.freeShipping,
    sold_quantity: product.soldQuantity,
    rating: product.ratingAverage,
    rating_count: product.ratingCount,
    seller: product.seller,
    seller_id: product.sellerId,
    price_verified: product.priceVerified,
  };
}

function snapshot(product: VipResolvedProduct) {
  return {
    itemId: product.itemId,
    catalogProductId: product.catalogProductId,
    userProductId: product.userProductId,
    title: product.title,
    description: product.description,
    price: product.price,
    originalPrice: product.originalPrice,
    currency: product.currency,
    thumbnail: product.thumbnail,
    images: product.images,
    sourceUrl: product.sourceUrl,
    categoryId: product.categoryId,
    available: product.available,
    availableQuantity: product.availableQuantity,
    freeShipping: product.freeShipping,
    soldQuantity: product.soldQuantity,
    seller: product.seller,
    sellerId: product.sellerId,
    attributes: product.attributes,
    reviews: [],
    ratingAverage: product.ratingAverage,
    ratingCount: product.ratingCount,
    priceVerified: product.priceVerified,
    resolvedAt: product.resolvedAt,
  };
}

function snapshotSeed(value: any) {
  if (!value || typeof value !== "object") return {};
  return {
    title: value.title,
    description: value.description,
    price: value.price,
    original_price: value.originalPrice,
    thumbnail: value.thumbnail,
    images: value.images,
    permalink: value.sourceUrl,
    catalog_product_id: value.catalogProductId,
    user_product_id: value.userProductId,
    category_id: value.categoryId,
    free_shipping: value.freeShipping,
    sold_quantity: value.soldQuantity,
    seller: value.seller,
    seller_id: value.sellerId,
    rating: value.ratingAverage,
    rating_count: value.ratingCount,
  };
}

async function resolveSelectedProduct(db: any, productId: string, pending: any): Promise<VipResolvedProduct | null> {
  const permalink = String(pending?.permalink || pending?.product_snapshot?.sourceUrl || "");
  if (permalink && isSafeMercadoLivreUrl(permalink)) {
    const products = await resolveDirectInputAuthenticated(db, permalink).catch(() => []);
    const exact = products.find((p) => p.itemId === normalizeMLB(productId));
    if (exact) return exact;
    // Nunca troque silenciosamente o produto escolhido: só aceite outra oferta
    // se o título continuar sendo o mesmo produto.
    const chosenTitle = String(pending?.title || pending?.product_snapshot?.title || "").toLowerCase();
    const sameProduct = products.find((p) => chosenTitle && p.title.toLowerCase().slice(0, 40) === chosenTitle.slice(0, 40));
    if (sameProduct) return sameProduct;
  }


  // Último fallback para anúncios cujo /items continua público. Não é a rota
  // principal do VIP reconstruído.
  const seed = {
    ...snapshotSeed(pending?.product_snapshot),
    title: pending?.title || pending?.product_snapshot?.title,
    thumbnail: pending?.thumbnail || pending?.product_snapshot?.thumbnail,
    price: Number(pending?.price || pending?.product_snapshot?.price || 0),
    permalink,
  };
  return resolveItem(productId, seed).catch(() => null);
}

async function loadPending(db: any, userId: string, pendingId: string) {
  const { data, error } = await db
    .from("vip_pending_publications" as any)
    .select("id,user_id,ml_product_id,permalink,title,thumbnail,price,product_snapshot,created_at")
    .eq("id", pendingId)
    .eq("user_id", userId)
    .maybeSingle();
  if (error) throw new Error(error.message);
  return data as any;
}

export const assistantGetUsage = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => getUsage(context.supabase));

export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => searchSchema.parse(data))
  .handler(async ({ data, context }) => {
    const directInput = isDirectMercadoLivreInput(data.query);

    if (!directInput) {
      const consumed = await consumeSearch(context.supabase);
      if (!consumed.allowed) {
        return {
          ok: false as const,
          error: "daily_limit_reached" as const,
          usage: consumed.usage,
          results: [],
          message: "Você atingiu o limite diário de buscas por nome. Ainda pode localizar um produto colando o link de compartilhamento do Mercado Livre.",
        };
      }

      const products = await searchMercadoLivreByNameAuthenticated(context.supabase as any, data.query);
      if (!products.length) {
        return {
          ok: true as const,
          results: [],
          usage: consumed.usage,
          message: "Não encontrei uma oferta ativa e confiável para esse nome. Tente marca/modelo ou cole o link de compartilhamento do produto.",
          precision: { matched: 0, mode: "name" },
        };
      }

      return {
        ok: true as const,
        results: products.map(toSearchResult),
        usage: consumed.usage,
        message: products.length === 1
          ? "Encontrei 1 produto com oferta ativa. Selecione para conferir fotos, descrição e preço."
          : `Encontrei ${products.length} produtos com oferta ativa. Escolha o que corresponde ao produto que você quer publicar.`,
        precision: { matched: products.length, mode: "name", maxResults: 3 },
      };
    }

    const usage = await getUsage(context.supabase).catch(() => undefined);
    const products = await resolveDirectInputAuthenticated(context.supabase as any, data.query);
    if (!products.length) {
      return {
        ok: true as const,
        results: [],
        usage,
        directLink: true,
        message: "Reconheci o link do Mercado Livre, mas não consegui resolver um item comprável com preço e fotos. Copie novamente pelo botão Compartilhar do produto.",
      };
    }

    return {
      ok: true as const,
      results: products.slice(0, 3).map(toSearchResult),
      usage,
      directLink: true,
      message: products.length === 1
        ? "Produto localizado pelo link de compartilhamento. Selecione para conferir os dados antes de informar seu link de afiliado."
        : `Esse link abriu uma página com vários produtos. Encontrei ${Math.min(3, products.length)} opções; escolha o produto correto.`,
      precision: { matched: Math.min(3, products.length), mode: "share_link", maxResults: 3 },
    };
  });

export const assistantSelectProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => selectSchema.parse(data))
  .handler(async ({ data, context }) => {
    const db = context.supabase;
    const { error: cleanupError } = await db
      .from("vip_pending_publications" as any)
      .delete()
      .eq("user_id", context.userId);
    if (cleanupError) throw new Error(cleanupError.message);

    const minimalSnapshot = {
      itemId: normalizeMLB(data.productId) || data.productId,
      title: data.title || "",
      price: data.price || 0,
      thumbnail: data.thumbnail || "",
      images: data.thumbnail ? [data.thumbnail] : [],
      sourceUrl: data.permalink || "",
      resolvedAt: new Date().toISOString(),
    };

    const { data: row, error } = await db
      .from("vip_pending_publications" as any)
      .insert({
        user_id: context.userId,
        ml_product_id: data.productId,
        permalink: data.permalink ?? null,
        title: data.title ?? null,
        thumbnail: data.thumbnail ?? null,
        price: data.price ?? null,
        product_snapshot: minimalSnapshot,
      })
      .select("id")
      .single();

    if (error) throw new Error(error.message);
    return { ok: true as const, pendingId: (row as any).id as string };
  });

export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => detailSchema.parse(data))
  .handler(async ({ data, context }) => {
    const pending = data.pendingId ? await loadPending(context.supabase, context.userId, data.pendingId) : null;
    const product = await resolveSelectedProduct(context.supabase as any, data.productId, pending);
    if (!product) {
      return {
        ok: false as const,
        error: "product_unavailable" as const,
        message: "Não consegui confirmar preço, fotos e dados desse anúncio agora. Escolha outra opção ou tente o link de compartilhamento.",
      };
    }

    const fullSnapshot = snapshot(product);
    if (data.pendingId) {
      await context.supabase
        .from("vip_pending_publications" as any)
        .update({
          ml_product_id: product.itemId,
          permalink: product.sourceUrl,
          title: product.title,
          thumbnail: product.thumbnail,
          price: product.price,
          product_snapshot: fullSnapshot,
        })
        .eq("id", data.pendingId)
        .eq("user_id", context.userId);
    }

    const discount = product.originalPrice && product.originalPrice > product.price
      ? Math.round(((product.originalPrice - product.price) / product.originalPrice) * 100)
      : 0;

    return {
      ok: true as const,
      productId: product.itemId,
      title: product.title,
      price: product.price,
      original_price: product.originalPrice,
      discount,
      free_shipping: product.freeShipping,
      available_quantity: product.availableQuantity,
      thumbnail: product.thumbnail,
      images: product.images,
      description: product.description,
      attributes: product.attributes,
      reviews: [],
      rating_average: product.ratingAverage,
      rating_count: product.ratingCount,
      price_verified: product.priceVerified,
    };
  });

async function validateAffiliateInternal(db: any, userId: string, pendingId: string, affiliateUrl: string) {
  if (!isSafeMercadoLivreUrl(affiliateUrl)) {
    return { ok: false as const, error: "invalid_link" as const, message: "Cole um link de afiliado válido do Mercado Livre." };
  }

  const pending = await loadPending(db, userId, pendingId);
  if (!pending) return { ok: false as const, error: "pending_not_found" as const, message: "Selecione o produto novamente." };

  const selectedItem = normalizeMLB(pending.ml_product_id);
  const selectedCatalog = normalizeMLB(pending.product_snapshot?.catalogProductId);
  const evidence = await affiliateEvidence(affiliateUrl);
  if (!evidence.safe) return { ok: false as const, error: "invalid_link" as const, message: "Link de afiliado inválido." };

  if (evidence.itemIds.includes(selectedItem) || (selectedCatalog && evidence.catalogIds.includes(selectedCatalog))) {
    return { ok: true as const, verified: true as const, message: "Link de afiliado validado para o produto selecionado." };
  }

  for (const candidate of evidence.itemIds.slice(0, 6)) {
    const related = await resolveItem(candidate).catch(() => null);
    if (!related) continue;
    if (related.itemId === selectedItem || (selectedCatalog && related.catalogProductId === selectedCatalog)) {
      return { ok: true as const, verified: true as const, message: "Link de afiliado validado para o produto selecionado." };
    }
  }

  if (evidence.inspected && (evidence.itemIds.length || evidence.catalogIds.length)) {
    return {
      ok: false as const,
      error: "product_mismatch" as const,
      message: "Esse link de afiliado parece apontar para outro produto. Gere o link de afiliado do produto que você selecionou.",
    };
  }

  // Alguns links meli.la não permitem inspeção completa fora do app. O domínio
  // ainda é validado e o usuário mantém controle sobre o link final de compra.
  return {
    ok: true as const,
    verified: false as const,
    message: "Link do Mercado Livre aceito. Não consegui confirmar automaticamente a relação, então confira se ele é o link de afiliado desse produto.",
  };
}

export const assistantValidateAffiliate = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => affiliateSchema.parse(data))
  .handler(async ({ data, context }) => validateAffiliateInternal(context.supabase, context.userId, data.pendingId, data.affiliateUrl));

export const assistantPublish = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => affiliateSchema.parse(data))
  .handler(async ({ data, context }) => {
    const validation = await validateAffiliateInternal(context.supabase, context.userId, data.pendingId, data.affiliateUrl);
    if (!validation.ok) return validation;

    const pending = await loadPending(context.supabase, context.userId, data.pendingId);
    if (!pending) return { ok: false as const, error: "pending_not_found" as const, message: "Selecione o produto novamente." };

    // Reconfirma o anúncio imediatamente antes de publicar. Se o endpoint estiver
    // indisponível, só reutiliza um snapshot recente já confirmado no fluxo.
    let product = await resolveSelectedProduct(context.supabase as any, String(pending.ml_product_id), pending).catch(() => null);
    if (!product) {
      const snap = pending.product_snapshot;
      const age = snap?.resolvedAt ? Date.now() - new Date(snap.resolvedAt).getTime() : Number.POSITIVE_INFINITY;
      if (snap?.itemId && Number(snap?.price) > 0 && Array.isArray(snap?.images) && snap.images.length && age < 15 * 60_000) {
        product = {
          itemId: String(snap.itemId),
          catalogProductId: snap.catalogProductId || null,
          userProductId: snap.userProductId || null,
          title: String(snap.title || pending.title || ""),
          description: String(snap.description || ""),
          price: Number(snap.price),
          originalPrice: snap.originalPrice == null ? null : Number(snap.originalPrice),
          currency: String(snap.currency || "BRL"),
          thumbnail: String(snap.thumbnail || snap.images[0]),
          images: snap.images.map(String),
          sourceUrl: String(snap.sourceUrl || pending.permalink || ""),
          categoryId: snap.categoryId || null,
          available: snap.available !== false,
          availableQuantity: Math.max(0, Number(snap.availableQuantity || 1)),
          freeShipping: Boolean(snap.freeShipping),
          soldQuantity: Math.max(0, Number(snap.soldQuantity || 0)),
          seller: snap.seller || null,
          sellerId: snap.sellerId || null,
          attributes: Array.isArray(snap.attributes) ? snap.attributes : [],
          ratingAverage: snap.ratingAverage == null ? null : Number(snap.ratingAverage),
          ratingCount: snap.ratingCount == null ? null : Number(snap.ratingCount),
          priceVerified: Boolean(snap.priceVerified),
          resolvedAt: String(snap.resolvedAt),
        } satisfies VipResolvedProduct;
      }
    }

    if (!product || !product.available || product.price <= 0 || !product.images.length) {
      return {
        ok: false as const,
        error: "product_unavailable" as const,
        message: "Não consegui confirmar que o anúncio continua disponível com preço e fotos. Tente novamente antes de publicar.",
      };
    }

    const path = await categoryPathAuthenticated(context.supabase as any, product.categoryId);
    let localCategoryId = await mapMLCategoryToLocal(context.supabase as any, path);
    if (!localCategoryId) {
      const { data: fallback } = await context.supabase.from("categories").select("id").eq("slug", "outros").maybeSingle();
      localCategoryId = (fallback as any)?.id || null;
    }
    if (!localCategoryId) {
      return { ok: false as const, error: "category_missing" as const, message: "Não consegui definir a categoria do produto." };
    }

    const finalSnapshot = snapshot(product);
    const { data: published, error } = await context.supabase.rpc("vip_publish_my_product" as any, {
      _pending_id: data.pendingId,
      _affiliate_url: data.affiliateUrl.trim(),
      _snapshot: finalSnapshot,
      _category_id: localCategoryId,
    } as any);

    if (error) {
      const text = String(error.message || "");
      const slotError = /slot|plano|upgrade/i.test(text);
      return {
        ok: false as const,
        error: slotError ? "slot_limit_reached" as const : "publish_failed" as const,
        message: text || "Não foi possível publicar o produto.",
      };
    }

    const row = firstRpcRow(published) || {};
    return {
      ok: true as const,
      slot: Number(row.slot),
      mlItemId: product.itemId,
      title: product.title,
      homeProductId: row.home_product_id,
      homePublished: true as const,
      affiliateVerified: validation.verified,
    };
  });

export const deleteMLProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => z.object({ slot_number: z.number().int().min(1).max(100) }).parse(data))
  .handler(async ({ data, context }) => {
    const { data: deleted, error } = await context.supabase.rpc("vip_delete_my_product" as any, { _slot: data.slot_number } as any);
    if (error) throw new Error(error.message);
    return { ok: Boolean(deleted) };
  });
