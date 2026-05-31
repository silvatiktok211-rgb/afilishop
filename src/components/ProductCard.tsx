import { Link } from "@tanstack/react-router";
import { Heart, ImageIcon, Zap, Crown, Sparkles, BadgeCheck, Eye, ArrowRight } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";
import { usePoints } from "@/hooks/usePoints";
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
};

const TIER_BADGE: Record<number, { label: string; className: string; Icon: any }> = {
  1: { label: "Verificado", className: "bg-blue-500 text-white", Icon: BadgeCheck },
  2: { label: "PRO", className: "bg-gradient-to-r from-orange-500 to-pink-500 text-white", Icon: Sparkles },
  3: { label: "VIP", className: "bg-gradient-to-r from-yellow-400 to-amber-500 text-zinc-900", Icon: Crown },
};

const TIER_BORDER: Record<number, string> = {
  1: "border-blue-300/60",
  2: "border-orange-400/70 shadow-orange-200/40 shadow-md",
  3: "border-yellow-400 shadow-yellow-300/50 shadow-lg ring-1 ring-yellow-300/40",
};

export function ProductCard({ product }: { product: ProductCardData }) {
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const { award } = usePoints();
  const { trackClick } = useTracking();
  const { settings } = useSettings();
  const navigate = useNavigate();
  const fav = isFavorite(product.id);

  const onFav = async (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    const wasFav = fav;
    await toggle(product.id);
    // Force sync with DB is handled inside useFavorites.tsx toggle
  };

  const onClick = () => {
    trackClick(product.id);
  };

  const onAffiliateClick = () => {
    trackClick(product.id, "Affiliate");
  };

  const tier = product.priority_tier ?? 0;
  const badge = TIER_BADGE[tier];

  const CardContent = (
    <>
      <div className="relative aspect-square overflow-hidden bg-white">
        {product.image_url ? (
          <img
            src={product.image_url}
            alt={product.title}
            loading="lazy"
            className="h-full w-full object-contain p-2"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-muted-foreground">
            <ImageIcon className="h-10 w-10" />
          </div>
        )}
        {badge && (
          <div className={`absolute left-2 top-2 z-10 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider ${badge.className}`}>
            <badge.Icon className="h-2.5 w-2.5" />
            {badge.label}
          </div>
        )}
        <button
          onClick={onFav}
          aria-label={fav ? "Remover dos favoritos" : "Favoritar"}
          className="absolute right-2 top-2 flex h-8 w-8 items-center justify-center rounded-full bg-white/80 backdrop-blur shadow-sm hover:bg-white z-10"
        >
          <Heart className={`h-3.5 w-3.5 ${fav ? "fill-primary text-primary" : "text-muted-foreground"}`} />
        </button>
      </div>
      <div className="flex flex-1 flex-col gap-1 p-3 border-t border-border">
        <h3 className="line-clamp-2 text-xs font-normal text-zinc-700 leading-snug h-8">{product.title}</h3>
        
        <div className="mt-2 space-y-0.5">
          {product.old_price && (
            <span className="text-[10px] text-muted-foreground line-through">
              {formatPrice(product.old_price, product.currency)}
            </span>
          )}
          <div className="flex items-center gap-2">
            <span className="text-lg font-bold text-primary leading-none">
              {formatPrice(product.price, product.currency)}
            </span>
            {product.discount_percentage && (
              <span className="text-xs font-semibold text-green-600">
                {product.discount_percentage}% OFF
              </span>
            )}
          </div>
        </div>

        {product.free_shipping && (
          <div className="mt-1 flex items-center gap-1 text-[11px] font-bold text-green-600">
            Frete grátis
          </div>
        )}

        <div className="mt-auto pt-2">
          <span className="inline-flex items-center gap-0.5 text-[9px] font-bold uppercase tracking-wider text-muted-foreground">
            <Zap className="h-2 w-2 fill-primary text-primary" />
            Oferta Especial
          </span>
        </div>
      </div>
    </>
  );

  const wrapperClass = `group flex flex-col overflow-hidden rounded-xl bg-card border-2 transition-all hover:shadow-lg h-full ${TIER_BORDER[tier] || "border-border"}`;

  return (
    <div className="flex flex-col h-full">
      {(product.original_affiliate_url || product.affiliate_url || settings.global_affiliate_link) ? (
        <a
          href={product.original_affiliate_url || product.affiliate_url || settings.global_affiliate_link}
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
      )}
      
      <div className="px-1 pb-1 mt-2">
        <Link
          to="/produto/$id"
          params={{ id: product.id }}
          onClick={onClick}
          className="group/btn w-full flex items-center justify-center gap-1.5 py-2.5 rounded-lg bg-gradient-to-r from-primary to-orange-500 text-white text-xs font-bold uppercase tracking-wide shadow-md hover:shadow-lg hover:scale-[1.02] active:scale-[0.98] transition-all"
        >
          <Eye className="h-3.5 w-3.5" />
          Ver detalhes
          <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover/btn:translate-x-0.5" />
        </Link>
      </div>
    </div>
  );
}