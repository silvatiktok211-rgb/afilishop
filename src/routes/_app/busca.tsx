import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { z } from "zod";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";

export const Route = createFileRoute("/_app/busca")({
  validateSearch: z.object({ q: z.string().optional() }),
  loaderDeps: ({ search: { q } }) => ({ q }),
  loader: async ({ deps: { q } }) => {
    try {
      let qb = supabase
        .from("products")
        .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage")
        .order("created_at", { ascending: false })
        .limit(60);
      
      if (q) qb = qb.ilike("title", `%${q}%`);
      const { data } = await qb;
      
      return {
        products: (data ?? []).map((item: any) => ({
          ...item,
          free_shipping: !!item.free_shipping,
          price: item.price ? Number(item.price) : 0,
          old_price: item.old_price ? Number(item.old_price) : null
        })) as ProductCardData[]
      };
    } catch (err) {
      console.error("Search loader error:", err);
      return { products: [] };
    }
  },
  component: SearchPage,
});

function SearchPage() {
  const { q } = Route.useSearch();
  const loaderData = Route.useLoaderData();
  const [items, setItems] = useState<ProductCardData[] | null>(loaderData.products?.length > 0 ? loaderData.products : null);

  useEffect(() => {
    const fetchFresh = async () => {
      try {
        let qb = supabase
          .from("products")
          .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage")
          .order("created_at", { ascending: false })
          .limit(60);
        
        if (q) qb = qb.ilike("title", `%${q}%`);
        const { data } = await qb;
        
        if (data) {
          const mapped = data.map((item: any) => ({
            ...item,
            free_shipping: !!item.free_shipping,
            price: item.price ? Number(item.price) : 0,
            old_price: item.old_price ? Number(item.old_price) : null
          })) as ProductCardData[];
          setItems(mapped);
        } else {
          setItems([]);
        }
      } catch (err) {
        console.error("Fetch fresh search items error:", err);
        setItems([]);
      }
    };
    fetchFresh();
  }, [q]);

  return (
    <div className="px-4 py-4 max-w-7xl mx-auto">
      <h1 className="mb-4 text-xl font-display font-semibold">
        {q ? <>Resultados para "<span className="text-primary">{q}</span>"</> : "Explorar produtos"}
      </h1>
      
      {items === null ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {Array.from({ length: 8 }).map((_, i) => (
            <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-8 text-center bg-card/50">
          <p className="text-sm text-muted-foreground">Nenhum produto encontrado.</p>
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
