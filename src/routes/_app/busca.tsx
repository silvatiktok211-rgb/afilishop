import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { z } from "zod";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";

export const Route = createFileRoute("/_app/busca")({
  head: () => {
    const url = "https://afilishop.lovable.app/busca";
    const title = "Buscar produtos e ofertas | AfiliShop";
    const desc =
      "Pesquise entre milhares de produtos afiliados do Mercado Livre e outras lojas. Compare preços, veja descontos, cupons e frete grátis.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
      scripts: [
        {
          type: "application/ld+json",
          children: JSON.stringify({
            "@context": "https://schema.org",
            "@type": "SearchResultsPage",
            name: title,
            url,
            description: desc,
          }),
        },
      ],
    };
  },
  validateSearch: z.object({ q: z.string().optional() }),
  loaderDeps: ({ search: { q } }) => ({ q }),
  loader: async ({ deps: { q } }) => {

    try {
      let qb = supabase
        .from("products")
        .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url")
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

import { Search } from "lucide-react";

function SearchPage() {
  const { q } = Route.useSearch();
  const loaderData = Route.useLoaderData();
  const [items, setItems] = useState<ProductCardData[] | null>(loaderData?.products || null);

  useEffect(() => {
    const fetchFresh = async () => {
      try {
        let qb = supabase
          .from("products")
          .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url")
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
          {Array.from({ length: 10 }).map((_, i) => (
            <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-12 text-center bg-card/50 flex flex-col items-center gap-4">
          <div className="h-16 w-16 rounded-full bg-secondary flex items-center justify-center">
            <Search className="h-8 w-8 text-muted-foreground" />
          </div>
          <div>
            <p className="font-semibold">Nenhum produto encontrado</p>
            <p className="text-sm text-muted-foreground">Tente buscar por termos diferentes ou explore as categorias.</p>
          </div>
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
