import { createFileRoute, Link, notFound } from "@tanstack/react-router";
import { ExternalLink, Heart, ImageIcon } from "lucide-react";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";

type Product = {
  id: string; title: string; description: string | null; price: number | null;
  currency: string; image_url: string | null; affiliate_url: string;
  category: { name: string; slug: string } | null;
};

export const Route = createFileRoute("/_app/produto/$id")({
  component: ProductPage,
});

function ProductPage() {
  const { id } = Route.useParams();
  const [product, setProduct] = useState<Product | null | undefined>(undefined);
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();

  useEffect(() => {
    (async () => {
      const { data } = await supabase
        .from("products")
        .select("id,title,description,price,currency,image_url,affiliate_url,category:categories(name,slug)")
        .eq("id", id)
        .maybeSingle();
      setProduct((data as Product | null) ?? null);
    })();
  }, [id]);

  if (product === undefined) return <div className="p-6 text-sm text-muted-foreground">Carregando...</div>;
  if (!product) throw notFound();

  const fav = isFavorite(product.id);

  return (
    <article className="px-4 py-4 md:grid md:grid-cols-2 md:gap-8">
      <div className="overflow-hidden rounded-3xl bg-muted aspect-square flex items-center justify-center">
        {product.image_url ? (
          <img src={product.image_url} alt={product.title} className="h-full w-full object-cover" />
        ) : (
          <ImageIcon className="h-16 w-16 text-muted-foreground" />
        )}
      </div>

      <div className="mt-4 md:mt-0">
        {product.category && (
          <Link to="/categoria/$slug" params={{ slug: product.category.slug }} className="text-xs font-semibold uppercase tracking-wider text-primary">
            {product.category.name}
          </Link>
        )}
        <h1 className="mt-1 text-2xl font-display font-bold leading-tight">{product.title}</h1>
        <div className="mt-3 text-3xl price-text">{formatPrice(product.price, product.currency)}</div>

        {product.description && (
          <p className="mt-4 whitespace-pre-line text-sm leading-relaxed text-muted-foreground">{product.description}</p>
        )}

        <div className="mt-6 flex gap-2">
          <Button asChild size="lg" className="flex-1 rounded-full font-semibold h-12 text-base">
            <a href={product.affiliate_url} target="_blank" rel="noopener noreferrer sponsored">
              Comprar agora
              <ExternalLink className="ml-2 h-4 w-4" />
            </a>
          </Button>
          <Button
            variant="outline"
            size="lg"
            className="rounded-full h-12 w-12 p-0"
            onClick={() => user ? toggle(product.id) : null}
            asChild={!user}
          >
            {user ? <Heart className={`h-5 w-5 ${fav ? "fill-primary text-primary" : ""}`} /> : (
              <Link to="/login"><Heart className="h-5 w-5" /></Link>
            )}
          </Button>
        </div>

        <p className="mt-3 text-xs text-muted-foreground">
          Ao clicar em comprar, você será redirecionado para a loja parceira.
        </p>
      </div>
    </article>
  );
}
