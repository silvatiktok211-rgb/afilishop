import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { useAuth } from "@/hooks/useAuth";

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
    (async () => {
      const { data } = await supabase
        .from("favorites")
        .select("product:products(id,title,price,currency,image_url)")
        .eq("user_id", user.id);
      setItems((data ?? []).map((r: any) => r.product).filter(Boolean));
    })();
  }, [user]);

  if (!user) return null;

  return (
    <div className="px-4 py-4">
      <h1 className="mb-3 text-xl font-display font-semibold">Meus favoritos</h1>
      {items === null ? (
        <p className="text-sm text-muted-foreground">Carregando...</p>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-8 text-center">
          <p className="text-sm text-muted-foreground">Você ainda não favoritou nenhum produto.</p>
          <Link to="/" className="mt-3 inline-block text-sm font-semibold text-primary">Explorar produtos</Link>
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
          {items.map((p) => <ProductCard key={p.id} product={p} />)}
        </div>
      )}
    </div>
  );
}
