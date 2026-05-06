import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { z } from "zod";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";

export const Route = createFileRoute("/_app/busca")({
  validateSearch: z.object({ q: z.string().optional() }),
  component: SearchPage,
});

function SearchPage() {
  const { q } = Route.useSearch();
  const [items, setItems] = useState<ProductCardData[] | null>(null);

  useEffect(() => {
    (async () => {
      let qb = supabase.from("products").select("id,title,price,currency,image_url").order("created_at", { ascending: false }).limit(60);
      if (q) qb = qb.ilike("title", `%${q}%`);
      const { data } = await qb;
      setItems(data ?? []);
    })();
  }, [q]);

  return (
    <div className="px-4 py-4">
      <h1 className="mb-3 text-xl font-display font-semibold">
        {q ? <>Resultados para "<span className="text-primary">{q}</span>"</> : "Explorar produtos"}
      </h1>
      {items === null ? (
        <p className="text-sm text-muted-foreground">Buscando...</p>
      ) : items.length === 0 ? (
        <p className="text-sm text-muted-foreground">Nenhum produto encontrado.</p>
      ) : (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
          {items.map((p) => <ProductCard key={p.id} product={p} />)}
        </div>
      )}
    </div>
  );
}
