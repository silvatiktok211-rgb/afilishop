import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";
import { HomeCarousel } from "@/components/HomeCarousel";

type Category = { id: string; name: string; slug: string };

export const Route = createFileRoute("/_app/")({
  head: () => ({
    meta: [
      { title: "AfiliShop — Ofertas e produtos selecionados" },
      { name: "description", content: "Encontre produtos com as melhores ofertas de marketplaces parceiros." },
    ],
  }),
  component: HomePage,
});

function HomePage() {
  const [categories, setCategories] = useState<Category[]>([]);
  const [products, setProducts] = useState<ProductCardData[] | null>(null);

  useEffect(() => {
    (async () => {
      const [{ data: c }, { data: p }] = await Promise.all([
        supabase.from("categories").select("id,name,slug").order("name"),
        supabase.from("products").select("id,title,price,currency,image_url").order("created_at", { ascending: false }).limit(40),
      ]);
      setCategories(c ?? []);
      setProducts(p ?? []);
    })();
  }, []);

  return (
    <div className="px-4 py-4">
      <HomeCarousel />

      {categories.length > 0 && (
        <section className="mb-5">
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-lg font-display font-semibold">Categorias</h2>
          </div>
          <div className="flex gap-2 overflow-x-auto no-scrollbar -mx-4 px-4 pb-1">
            {categories.map((c) => (
              <Link
                key={c.id}
                to="/categoria/$slug"
                params={{ slug: c.slug }}
                className="shrink-0 rounded-full border border-border bg-card px-4 py-2 text-sm font-medium hover:bg-secondary"
              >
                {c.name}
              </Link>
            ))}
          </div>
        </section>
      )}

      <section>
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-lg font-display font-semibold">Produtos</h2>
        </div>
        {products === null ? (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
            {Array.from({ length: 8 }).map((_, i) => (
              <Skeleton key={i} className="aspect-[3/4] rounded-2xl" />
            ))}
          </div>
        ) : products.length === 0 ? (
          <EmptyState />
        ) : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
            {products.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        )}
      </section>
    </div>
  );
}

function EmptyState() {
  return (
    <div className="rounded-2xl border border-dashed border-border bg-card/50 p-8 text-center">
      <p className="text-sm text-muted-foreground">
        Nenhum produto cadastrado ainda. Faça login como administrador para adicionar o primeiro link de afiliado.
      </p>
    </div>
  );
}
