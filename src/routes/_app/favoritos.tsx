import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { useAuth } from "@/hooks/useAuth";
import { Skeleton } from "@/components/ui/skeleton";

export const Route = createFileRoute("/_app/favoritos")({
  component: FavoritesPage,
});

function FavoritesPage() {
  const { user, loading } = useAuth();
  const navigate = useNavigate();
  const [items, setItems] = useState<ProductCardData[] | null>(null);

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  useEffect(() => {
    if (!user) return;
    const fetchFavorites = async () => {
      try {
        const { data } = await supabase
          .from("favorites")
          .select("product:products(id,title,price,currency,image_url,free_shipping,old_price,discount_percentage)")
          .eq("user_id", user.id);
        
        if (data) {
          const mapped = (data as any[]).map((r: any) => {
            if (!r.product) return null;
            return {
              ...r.product,
              free_shipping: !!r.product.free_shipping,
              price: r.product.price ? Number(r.product.price) : 0,
              old_price: r.product.old_price ? Number(r.product.old_price) : null
            };
          }).filter(Boolean) as ProductCardData[];
          setItems(mapped);
        } else {
          setItems([]);
        }
      } catch (err) {
        console.error("Fetch favorites error:", err);
        setItems([]);
      }
    };
    fetchFavorites();
  }, [user]);

  if (!user && !loading) return null;

  return (
    <div className="px-4 py-4 max-w-7xl mx-auto">
      <h1 className="mb-4 text-xl font-display font-semibold">Meus favoritos</h1>
      
      {items === null ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-8 text-center bg-card/50">
          <p className="text-sm text-muted-foreground">Você ainda não favoritou nenhum produto.</p>
          <Link to="/" className="mt-3 inline-block text-sm font-semibold text-primary">Explorar produtos</Link>
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {items.map((p) => (
            <div key={p.id}>
              <ProductCard product={p} />
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
