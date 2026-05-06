import { Link } from "@tanstack/react-router";
import { Heart, ImageIcon } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "@tanstack/react-router";

export type ProductCardData = {
  id: string;
  title: string;
  price: number | null;
  currency: string;
  image_url: string | null;
};

export function ProductCard({ product }: { product: ProductCardData }) {
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const navigate = useNavigate();
  const fav = isFavorite(product.id);

  const onFav = async (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    await toggle(product.id);
  };

  return (
    <Link
      to="/produto/$id"
      params={{ id: product.id }}
      className="group flex flex-col overflow-hidden rounded-2xl bg-card border border-border transition-all hover:shadow-lg hover:-translate-y-0.5"
    >
      <div className="relative aspect-square overflow-hidden bg-muted">
        {product.image_url ? (
          <img
            src={product.image_url}
            alt={product.title}
            loading="lazy"
            className="h-full w-full object-cover transition-transform group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-muted-foreground">
            <ImageIcon className="h-10 w-10" />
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
        <div className="mt-auto pt-2 text-base price-text">{formatPrice(product.price, product.currency)}</div>
      </div>
    </Link>
  );
}
