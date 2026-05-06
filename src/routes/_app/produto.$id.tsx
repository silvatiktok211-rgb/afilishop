import { createFileRoute, Link, notFound } from "@tanstack/react-router";
import { Heart, ImageIcon, ExternalLink, ShieldCheck } from "lucide-react";
import { useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { TrustBadges } from "@/components/TrustBadges";
import { BuyButton } from "@/components/BuyButton";
import { PriceBadge, computeTrend } from "@/components/PriceBadge";
import { detectStore } from "@/lib/store-detector";
import { trackProductView } from "@/server/tracking.functions";

type Offer = { id: string; store: string; url: string; price: number | null; currency: string };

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
  const [offers, setOffers] = useState<Offer[]>([]);
  const [history, setHistory] = useState<number[]>([]);
  const { isFavorite, toggle } = useFavorites();
  const { user } = useAuth();
  const track = useServerFn(trackProductView);

  useEffect(() => {
    (async () => {
      const [{ data: p }, { data: o }, { data: h }] = await Promise.all([
        supabase.from("products").select("id,title,description,price,currency,image_url,affiliate_url,category:categories(name,slug)").eq("id", id).maybeSingle(),
        supabase.from("product_offers").select("id,store,url,price,currency").eq("product_id", id),
        supabase.from("price_history").select("price").eq("product_id", id).order("recorded_at", { ascending: false }).limit(10),
      ]);
      setProduct((p as Product | null) ?? null);
      setOffers((o as Offer[]) ?? []);
      setHistory(((h as { price: number }[]) ?? []).map((r) => Number(r.price)));
    })();
  }, [id]);

  // Track view (debounced once per mount, only if logged in)
  useEffect(() => {
    if (!user || !product) return;
    const t = setTimeout(() => {
      track({ data: { productId: product.id } }).catch(() => {});
    }, 1500);
    return () => clearTimeout(t);
  }, [user, product, track]);

  if (product === undefined) {
    return (
      <div className="px-4 py-4 md:grid md:grid-cols-2 md:gap-8">
        <div className="aspect-square rounded-3xl bg-muted animate-pulse" />
        <div className="mt-4 space-y-3 md:mt-0">
          <div className="h-6 w-1/3 rounded bg-muted animate-pulse" />
          <div className="h-8 w-3/4 rounded bg-muted animate-pulse" />
          <div className="h-10 w-1/2 rounded bg-muted animate-pulse" />
        </div>
      </div>
    );
  }
  if (!product) throw notFound();

  const fav = isFavorite(product.id);

  return (
    <article className="px-4 py-4 md:grid md:grid-cols-2 md:gap-8">
      <div className="overflow-hidden rounded-3xl bg-muted aspect-square flex items-center justify-center shadow-sm">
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

        <div className="mt-4">
          <TrustBadges />
        </div>

        {product.description && (
          <p className="mt-4 whitespace-pre-line text-sm leading-relaxed text-muted-foreground">{product.description}</p>
        )}

        <div className="mt-6 flex gap-2 items-stretch">
          <BuyButton href={product.affiliate_url} />
          <Button
            variant="outline"
            size="lg"
            className="rounded-full h-12 w-12 p-0 shrink-0"
            onClick={() => user ? toggle(product.id) : null}
            asChild={!user}
          >
            {user ? <Heart className={`h-5 w-5 ${fav ? "fill-primary text-primary" : ""}`} /> : (
              <Link to="/login"><Heart className="h-5 w-5" /></Link>
            )}
          </Button>
        </div>

        <p className="mt-3 text-xs text-muted-foreground text-center">
          Você será redirecionado para o site oficial da loja para finalizar a compra.
        </p>
      </div>
    </article>
  );
}
