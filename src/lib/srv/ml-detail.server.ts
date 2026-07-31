/**
 * Public (unauthenticated) fetch of Mercado Livre product detail used by the
 * product preview dialog shown before redirecting the user to the store.
 */
import { callML } from "@/lib/srv/ml.functions";

function toNumber(v: any): number {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

function extractPrice(item: any): { price: number; original_price: number | null } {
  let price = toNumber(item?.price);
  let original = toNumber(item?.original_price) || null;

  const prices = item?.prices;
  if (prices && Array.isArray(prices.prices)) {
    const std = prices.prices.find((p: any) => p?.type === "standard");
    const promo = prices.prices.find((p: any) => p?.type === "promotion");
    const best = promo || std || prices.prices[0];
    if (!price) price = toNumber(best?.amount);
    if (!original && std && promo) original = toNumber(std.amount) || null;
  }
  if (!price) price = toNumber(item?.buy_box_winner?.price);
  if (!original) original = toNumber(item?.buy_box_winner?.original_price) || null;
  if (original && original <= price) original = null;
  return { price, original_price: original };
}

export type MLPublicDetail = {
  ok: true;
  productId: string;
  title: string;
  price: number;
  original_price: number | null;
  discount: number;
  free_shipping: boolean;
  permalink: string | null;
  thumbnail: string;
  images: string[];
  description: string;
  attributes: Array<{ name: string; value: string }>;
  reviews: Array<{ id: string; title: string; content: string; rating: number; date: string }>;
  rating_average: number | null;
  rating_count: number | null;
};

export async function fetchPublicMLDetail(
  id: string,
): Promise<MLPublicDetail | { ok: false; error: string }> {
  const [itemRes, descRes, pricesRes] = await Promise.all([
    callML(`/items/${id}`, { signal: AbortSignal.timeout(12000) }),
    callML(`/items/${id}/description`, { signal: AbortSignal.timeout(10000) }),
    callML(`/items/${id}/prices`, { signal: AbortSignal.timeout(8000) }),
  ]);

  let item: any | null = null;
  let description = "";

  if (itemRes.ok) {
    item = await itemRes.json();
    if (pricesRes.ok) item.prices = await pricesRes.json().catch(() => item.prices);
    if (descRes.ok) {
      const d: any = await descRes.json().catch(() => null);
      description = String(d?.plain_text || d?.text || "").slice(0, 5000);
    }
  } else {
    const catRes = await callML(`/products/${id}`);
    if (catRes.ok) {
      const product: any = await catRes.json();
      item = {
        id,
        title: product?.name || "Produto Mercado Livre",
        price: product?.buy_box_winner?.price ?? 0,
        original_price: product?.buy_box_winner?.original_price ?? null,
        pictures: Array.isArray(product?.pictures) ? product.pictures : [],
        thumbnail: product?.main_picture?.secure_url || product?.main_picture?.url,
        permalink: product?.permalink ?? null,
        attributes: product?.attributes,
      };
      description = String(product?.short_description?.content || "").slice(0, 5000);
    }
  }

  if (!item) return { ok: false as const, error: "not_found" };

  const images: string[] = Array.isArray(item.pictures)
    ? item.pictures
        .map((pic: any) => String(pic?.secure_url || pic?.url || "").replace("http://", "https://"))
        .filter(Boolean)
    : [];
  const thumbnail = String(item.secure_thumbnail || item.thumbnail || images[0] || "").replace(
    "http://",
    "https://",
  );

  const attributes = Array.isArray(item.attributes)
    ? item.attributes
        .map((a: any) => ({ name: String(a?.name ?? ""), value: String(a?.value_name ?? "") }))
        .filter((a: any) => a.name && a.value)
        .slice(0, 12)
    : [];

  if (!description && attributes.length) {
    description = attributes.map((a: { name: string; value: string }) => `${a.name}: ${a.value}`).join(" • ");
  }

  let reviews: MLPublicDetail["reviews"] = [];
  let ratingAvg: number | null = null;
  let ratingCount: number | null = null;
  try {
    const rRes = await callML(`/reviews/item/${id}?limit=20`, { signal: AbortSignal.timeout(8000) });
    if (rRes.ok) {
      const rJson: any = await rRes.json();
      ratingAvg = rJson?.rating_average ?? null;
      ratingCount = rJson?.paging?.total ?? null;
      reviews = (Array.isArray(rJson?.reviews) ? rJson.reviews : []).slice(0, 20).map((r: any) => ({
        id: String(r?.id ?? Math.random()),
        title: String(r?.title ?? ""),
        content: String(r?.content ?? "").slice(0, 1000),
        rating: Number(r?.rate ?? 0),
        date: String(r?.date_created ?? ""),
      }));
    }
  } catch {
    /* reviews are optional */
  }

  const { price, original_price } = extractPrice(item);
  const discount =
    original_price && original_price > price
      ? Math.round(((original_price - price) / original_price) * 100)
      : 0;

  return {
    ok: true as const,
    productId: id,
    title: String(item.title ?? ""),
    price,
    original_price,
    discount,
    free_shipping: Boolean(item?.shipping?.free_shipping),
    permalink: item?.permalink ? String(item.permalink) : null,
    thumbnail,
    images: images.length ? images : thumbnail ? [thumbnail] : [],
    description,
    attributes,
    reviews,
    rating_average: ratingAvg,
    rating_count: ratingCount,
  };
}
