import { memo } from "react";
import { Link } from "@tanstack/react-router";
import { Heart, ImageIcon, Crown, Sparkles, BadgeCheck, Star, TrendingUp } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";
import { useTracking } from "@/hooks/useTracking";
import { useSettings } from "@/hooks/useSettings";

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

const TIER_BADGE: Record<number, { label: string; className: string; Icon: any }> = {
  1: { label: "Verificado", className: "bg-blue-500 text-white", Icon: BadgeCheck },
  2: { label: "PRO", className: "bg-gradient-to-r from-orange-500 to-pink-500 text-white", Icon: Sparkles },
  3: { label: "VIP", className: "bg-gradient-to-r from-yellow-400 to-amber-500 text-zinc-900", Icon: Crown },
};

const TIER_RING: Record<number, string> = {
  1: "ring-1 ring-blue-300/60",
  2: "ring-1 ring-orange-300/70",
  3: "ring-2 ring-yellow-300/70",
};

// Deterministic pseudo-random based on id for placeholder rating/sales
function hashSeed(id: string) {
  let h = 0;
  for (let i = 0; i < id.length; i++) h = (h * 31 + id.charCodeAt(i)) | 0;
  return Math.abs(h);
}

function formatCompact(n: number) {
  if (n >= 1000) return `${(n / 1000).toFixed(n >= 10000 ? 0 : 1)}k`;
  return String(n);
}

export const ProductCard = memo(function ProductCard({ product, compact = false }: { product: ProductCardData; compact?: boolean }) {
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const { trackClick } = useTracking();
  const { settings } = useSettings();
  const navigate = useNavigate();
  const fav = isFavorite(product.id);

  const onFav = async (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    if (!user) { navigate({ to: "/login" }); return; }
    await toggle(product.id);
  };

  const onAffiliateClick = () => trackClick(product.id, "Affiliate");
  const onClick = () => trackClick(product.id);

  const tier = product.priority_tier ?? 0;
  const badge = TIER_BADGE[tier];

  const seed = hashSeed(product.id);
  const rating = product.rating ?? Number((4.2 + ((seed % 80) / 100)).toFixed(1));
  const sales = product.sales_count ?? ((seed % 4800) + 120);
  const commission = product.commission_rate ?? ((seed % 18) + 6);

  const href = product.original_affiliate_url || product.affiliate_url || settings.global_affiliate_link;

  const CardContent = (
    <>
      <div className="relative aspect-square overflow-hidden rounded-t-2xl bg-white">
        {product.image_url ? (
          <img
            src={product.image_url}
            alt={product.title}
            loading="lazy"
            decoding="async"
            className="h-full w-full object-contain p-2 transition-transform duration-300 group-hover:scale-[1.04]"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-muted-foreground">
            <ImageIcon className="h-10 w-10" />
          </div>
        )}

        {product.discount_percentage ? (
          <div className="absolute left-2 top-2 z-10 rounded-full bg-destructive px-2 py-0.5 text-[10px] font-extrabold text-white shadow-soft">
            -{product.discount_percentage}%
          </div>
        ) : null}

        {badge && (
          <div className={`absolute ${product.discount_percentage ? "left-2 top-9" : "left-2 top-2"} z-10 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider ${badge.className}`}>
            <badge.Icon className="h-2.5 w-2.5" />
            {badge.label}
          </div>
        )}

        <button
          onClick={onFav}
          aria-label={fav ? "Remover dos favoritos" : "Favoritar"}
          className="absolute right-2 top-2 z-10 flex h-8 w-8 items-center justify-center rounded-full bg-white/85 shadow-soft backdrop-blur transition-transform hover:scale-110 active:scale-95"
        >
          <Heart className={`h-4 w-4 ${fav ? "fill-primary text-primary" : "text-zinc-500"}`} />
        </button>
      </div>

      <div className={`flex flex-1 flex-col ${compact ? "gap-0.5 p-2" : "gap-1 p-3"}`}>
        <h3 className={`line-clamp-2 font-medium leading-snug text-zinc-800 dark:text-zinc-100 ${compact ? "h-8 text-[11px]" : "h-9 text-[13px]"}`}>
          {product.title}
        </h3>

        {!compact && (
          <div className="flex items-center gap-1.5 text-[11px] text-muted-foreground">
            <span className="inline-flex items-center gap-0.5 font-semibold text-amber-500">
              <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
              {rating}
            </span>
            <span className="opacity-50">•</span>
            <span>({formatCompact(sales)})</span>
          </div>
        )}

        <div>
          {product.old_price && (
            <span className={`block text-muted-foreground line-through leading-none ${compact ? "text-[9px]" : "text-[10px]"}`}>
              {formatPrice(product.old_price, product.currency)}
            </span>
          )}
          <div className="flex items-baseline gap-1">
            <span className={`font-extrabold leading-tight text-primary ${compact ? "text-sm" : "text-base"}`}>
              {formatPrice(product.price, product.currency)}
            </span>
          </div>
          {!compact && (
            <span className="block text-[11px] font-semibold text-emerald-600 leading-tight">
              Ganhe {formatPrice((product.price || 0) * (commission / 100), product.currency)}
            </span>
          )}
        </div>

        {product.free_shipping && !compact && (
          <span className="self-start rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-600 dark:bg-emerald-500/10">
            Frete grátis
          </span>
        )}

        <button
          onClick={(e) => { e.preventDefault(); e.stopPropagation(); if (href) { onAffiliateClick(); window.open(href, "_blank", "noopener,noreferrer"); } else { onClick(); navigate({ to: "/produto/$id", params: { id: product.id } }); } }}
          className={`mt-1 w-full rounded-full bg-primary font-bold text-white shadow-sm transition-all hover:bg-orange-600 active:scale-95 ${compact ? "py-1 text-[10px]" : "py-1.5 text-[12px]"}`}
        >
          Comprar
        </button>
      </div>
    </>
  );

  const wrapperClass = `group relative flex h-full flex-col overflow-hidden rounded-2xl bg-card shadow-card transition-all duration-300 hover:-translate-y-0.5 hover:shadow-pop active:scale-[0.99] ${TIER_RING[tier] || ""}`;

  return href ? (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className={wrapperClass}
      onClick={onAffiliateClick}
    >
      {CardContent}
    </a>
  ) : (
    <Link
      to="/produto/$id"
      params={{ id: product.id }}
      onClick={onClick}
      className={wrapperClass}
    >
      {CardContent}
    </Link>
  );
});

