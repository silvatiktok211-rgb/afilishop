import { memo } from "react";
import { Link, useNavigate } from "@tanstack/react-router";
import { Heart, ImageIcon, Crown, Sparkles, Star } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { useTracking } from "@/hooks/useTracking";
import { useSettings } from "@/hooks/useSettings";
import { usePoints } from "@/hooks/usePoints";

export type ProductCardData = {
  id: string;
  title: string;
  price: number | null;
  currency: string;
  image_url: string | null;
  affiliate_url?: string;
  original_affiliate_url?: string;
  free_shipping?: boolean;
  old_price?: number | null;
  discount_percentage?: number;
  priority_tier?: number;
  rating?: number;
  sales_count?: number;
  commission_rate?: number;
};

const TIER_BADGE: Record<
  number,
  { label: string; className: string; Icon: typeof Sparkles }
> = {
  1: { label: "Destaque", className: "bg-blue-500 text-white", Icon: Sparkles },
  2: {
    label: "PRO",
    className: "bg-gradient-to-r from-orange-500 to-pink-500 text-white",
    Icon: Sparkles,
  },
  3: {
    label: "VIP",
    className: "bg-gradient-to-r from-yellow-400 to-amber-500 text-zinc-900",
    Icon: Crown,
  },
};

const TIER_RING: Record<number, string> = {
  1: "ring-1 ring-blue-300/60",
  2: "ring-1 ring-orange-300/70",
  3: "ring-2 ring-yellow-300/70",
};

// Imagens do Mercado Livre em 2X pesam ~4x mais do que o card precisa.
// Servimos a variante padrão nos cards da vitrine.
function thumbUrl(url: string) {
  if (!url.includes("mlstatic.com")) return url;
  return url.replace("D_NQ_NP_2X_", "D_NQ_NP_");
}

function formatCompact(value: number) {

  return new Intl.NumberFormat("pt-BR", {
    notation: value >= 1000 ? "compact" : "standard",
    maximumFractionDigits: 1,
  }).format(value);
}

export const ProductCard = memo(function ProductCard({
  product,
  compact = false,
}: {
  product: ProductCardData;
  compact?: boolean;
}) {
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const { trackClick } = useTracking();
  const { settings } = useSettings();
  const { award } = usePoints();
  const navigate = useNavigate();
  const favorite = isFavorite(product.id);

  const tier = product.priority_tier ?? 0;
  const badge = TIER_BADGE[tier];
  // Para publicações VIP, o destino de compra deve ser o link de afiliado salvo.
  // A URL original fica apenas como fallback técnico quando não houver afiliado.
  const href =
    product.affiliate_url ||
    product.original_affiliate_url ||
    settings.global_affiliate_link;

  const hasRating =
    typeof product.rating === "number" &&
    Number.isFinite(product.rating) &&
    product.rating > 0;
  const hasSales =
    typeof product.sales_count === "number" &&
    Number.isFinite(product.sales_count) &&
    product.sales_count > 0;
  const hasCommission =
    typeof product.commission_rate === "number" &&
    Number.isFinite(product.commission_rate) &&
    product.commission_rate > 0 &&
    typeof product.price === "number" &&
    product.price > 0;

  const onFavorite = async (event: React.MouseEvent) => {
    event.preventDefault();
    event.stopPropagation();
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    await toggle(product.id);
  };

  const onBuy = (event: React.MouseEvent) => {
    event.preventDefault();
    event.stopPropagation();
    if (!href) {
      navigate({ to: "/produto/$id", params: { id: product.id } });
      return;
    }

    void trackClick(product.id, "Affiliate");
    void award("store_visit", product.id);
    window.open(href, "_blank", "noopener,noreferrer");
  };

  const details = { to: "/produto/$id" as const, params: { id: product.id } };

  return (
    <article
      className={`group relative flex h-full flex-col overflow-hidden rounded-2xl bg-card shadow-card transition-all duration-300 hover:-translate-y-0.5 hover:shadow-pop ${TIER_RING[tier] || ""}`}
    >
      <div className="relative aspect-square overflow-hidden rounded-t-2xl bg-white">
        <Link
          {...details}
          className="block h-full w-full"
          aria-label={`Ver detalhes de ${product.title}`}
        >
          {product.image_url ? (
            <img
              src={thumbUrl(product.image_url)}
              alt={product.title}
              loading="lazy"
              decoding="async"
              sizes="(max-width: 640px) 45vw, 200px"
              className="h-full w-full object-contain p-2 transition-transform duration-300 group-hover:scale-[1.04]"
            />

          ) : (
            <span className="flex h-full w-full items-center justify-center text-muted-foreground">
              <ImageIcon className="h-10 w-10" />
            </span>
          )}
        </Link>

        {product.discount_percentage ? (
          <div className="absolute left-2 top-2 z-10 rounded-full bg-destructive px-2 py-0.5 text-[10px] font-extrabold text-white shadow-soft">
            -{product.discount_percentage}%
          </div>
        ) : null}

        {badge ? (
          <div
            className={`absolute ${product.discount_percentage ? "left-2 top-9" : "left-2 top-2"} z-10 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider ${badge.className}`}
          >
            <badge.Icon className="h-2.5 w-2.5" />
            {badge.label}
          </div>
        ) : null}

        <button
          type="button"
          onClick={onFavorite}
          aria-label={favorite ? "Remover dos favoritos" : "Favoritar"}
          className="absolute right-2 top-2 z-10 flex h-8 w-8 items-center justify-center rounded-full bg-white/90 shadow-soft backdrop-blur transition-transform hover:scale-110 active:scale-95"
        >
          <Heart
            className={`h-4 w-4 ${favorite ? "fill-primary text-primary" : "text-zinc-500"}`}
          />
        </button>
      </div>

      <div
        className={`flex flex-1 flex-col ${compact ? "gap-0.5 p-2" : "gap-1 p-3"}`}
      >
        <Link {...details}>
          <h3
            className={`line-clamp-2 font-medium leading-snug text-zinc-800 dark:text-zinc-100 ${compact ? "h-8 text-[11px]" : "h-9 text-[13px]"}`}
          >
            {product.title}
          </h3>
        </Link>

        {!compact && (hasRating || hasSales) ? (
          <div className="flex items-center gap-1.5 text-[11px] text-muted-foreground">
            {hasRating ? (
              <span className="inline-flex items-center gap-0.5 font-semibold text-amber-500">
                <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
                {product.rating!.toFixed(1)}
              </span>
            ) : null}
            {hasRating && hasSales ? <span className="opacity-50">•</span> : null}
            {hasSales ? <span>{formatCompact(product.sales_count!)} vendidos</span> : null}
          </div>
        ) : null}

        <div>
          {product.old_price ? (
            <span
              className={`block leading-none text-muted-foreground line-through ${compact ? "text-[9px]" : "text-[10px]"}`}
            >
              {formatPrice(product.old_price, product.currency)}
            </span>
          ) : null}
          <span
            className={`font-extrabold leading-tight text-primary ${compact ? "text-sm" : "text-base"}`}
          >
            {formatPrice(product.price, product.currency)}
          </span>
          {!compact && hasCommission ? (
            <span className="block text-[11px] font-semibold leading-tight text-emerald-600">
              Comissão informada:{" "}
              {formatPrice(
                product.price! * (product.commission_rate! / 100),
                product.currency,
              )}
            </span>
          ) : null}
        </div>

        {product.free_shipping && !compact ? (
          <span className="self-start rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-600 dark:bg-emerald-500/10">
            Frete grátis
          </span>
        ) : null}

        <button
          type="button"
          onClick={onBuy}
          className={`mt-auto w-full rounded-full bg-primary font-bold text-white shadow-sm transition-all hover:bg-orange-600 active:scale-95 ${compact ? "py-1 text-[10px]" : "py-1.5 text-[12px]"}`}
        >
          Comprar
        </button>
      </div>
    </article>
  );
});
