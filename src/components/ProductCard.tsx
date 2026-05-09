import { Link } from "@tanstack/react-router";
import { Heart, ImageIcon, Zap } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";
import { usePoints } from "@/hooks/usePoints";

export type ProductCardData = {
  id: string;
  title: string;
  price: number | null;
  currency: string;
  image_url: string | null;
  free_shipping?: boolean;
  old_price?: number | null;
  discount_percentage?: number;
};

export function ProductCard({ product }: { product: ProductCardData }) {
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const { award } = usePoints();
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
    if (!wasFav) { /* favorites no longer give points per request */ }
  };

  const onClick = () => {
    if (user) { /* clicks no longer give points per request */ }
  };

  return (
    <Link
      to="/produto/$id"
      params={{ id: product.id }}
      onClick={onClick}
      className="group flex flex-col overflow-hidden rounded-2xl bg-card border border-border transition-all hover:shadow-lg hover:-translate-y-0.5"
    >
      <div className="relative aspect-square overflow-hidden bg-muted">
        {product.image_url ? (
          <img
            src={product.image_url}
            alt={product.title}
            loading="lazy"
            className="h-full w-full object-contain p-2 transition-transform group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-muted-foreground">
            <ImageIcon className="h-10 w-10" />
          </div>
        )}
        {product.free_shipping && (
          <div className="absolute left-2 top-2 flex items-center gap-1 rounded-full bg-primary px-2 py-1 text-[10px] font-bold text-white shadow-lg animate-pulse">
            <Zap className="h-3 w-3 fill-white" />
            FRETE GRÁTIS
          </div>
        )}
        <button
          onClick={onFav}
          aria-label={fav ? "Remover dos favoritos" : "Favoritar"}
          className="absolute right-2 top-2 flex h-9 w-9 items-center justify-center rounded-full bg-card/90 backdrop-blur shadow-sm hover:bg-card"
        >
          <Heart className={`h-4 w-4 ${fav ? "fill-primary text-primary" : "text-muted-foreground"}`} />
        </button>
      </div>
      <div className="flex flex-1 flex-col gap-1 p-3">
        <h3 className="line-clamp-2 text-sm font-medium leading-snug">{product.title}</h3>
        <div className="mt-auto flex items-center justify-between gap-2 pt-2">
          <div className="text-base price-text">{formatPrice(product.price, product.currency)}</div>
          <span className="inline-flex items-center gap-0.5 rounded-full bg-success/10 px-1.5 py-0.5 text-[9px] font-semibold text-success">
            <svg viewBox="0 0 24 24" className="h-2.5 w-2.5" fill="currentColor"><path d="M12 1l3.09 6.26L22 8.27l-5 4.87 1.18 6.88L12 16.77l-6.18 3.25L7 13.14 2 8.27l6.91-1.01L12 1z"/></svg>
            seguro
          </span>
        </div>
      </div>
    </Link>
  );
}
