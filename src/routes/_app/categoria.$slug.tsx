import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";

export const Route = createFileRoute("/_app/categoria/$slug")({
  loader: async ({ params: { slug } }) => {
    try {
      const { data: cat } = await supabase.from("categories").select("id,name").eq("slug", slug).maybeSingle();
      if (!cat) return { products: [], name: slug };

      const { data: products } = await supabase
        .from("products")
        .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url")
        .eq("category_id", cat.id)
        .order("created_at", { ascending: false });

      return {
        products: (products ?? []).map((item: any) => ({
          ...item,
          free_shipping: !!item.free_shipping,
          price: item.price ? Number(item.price) : 0,
          old_price: item.old_price ? Number(item.old_price) : null
        })) as ProductCardData[],
        name: cat.name
      };
    } catch (err) {
      console.error("Category loader error:", err);
      return { products: [], name: slug };
    }
  },
  head: ({ params, loaderData }) => {
    const name = loaderData?.name || params.slug;
    const url = `https://afilishop.lovable.app/categoria/${params.slug}`;
    const title = `${name} — Ofertas em ${name} | AfiliShop`;
    const desc = `Ofertas selecionadas em ${name}. Descontos, cupons e frete grátis nas melhores lojas.`;
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
      ],
      links: [{ rel: "canonical", href: url }],
      scripts: [{
        type: "application/ld+json",
        children: JSON.stringify({
          "@context": "https://schema.org",
          "@type": "CollectionPage",
          name,
          url,
          description: desc,
        }),
      }],
    };
  },
  component: CategoryPage,
});

function CategoryPage() {
  const { slug } = Route.useParams();
  const loaderData = Route.useLoaderData();
  const [items, setItems] = useState<ProductCardData[] | null>(loaderData?.products || null);
  const [name, setName] = useState(loaderData.name);

  useEffect(() => {
    const fetchFresh = async () => {
      try {
        const { data: cat } = await supabase.from("categories").select("id,name").eq("slug", slug).maybeSingle();
        if (cat) setName(cat.name);
        
        if (!cat) { setItems([]); return; }
        
        const { data } = await supabase
          .from("products")
          .select("id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url")
          .eq("category_id", cat.id)
          .order("created_at", { ascending: false });
        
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
        console.error("Fetch fresh category items error:", err);
        setItems([]);
      }
    };
    fetchFresh();
  }, [slug]);

  return (
    <div className="px-4 py-4 max-w-7xl mx-auto">
      <h1 className="mb-4 text-xl font-display font-semibold">{name}</h1>
      
      {items === null ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {Array.from({ length: 8 }).map((_, i) => (
            <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-8 text-center bg-card/50">
          <p className="text-sm text-muted-foreground">Nenhum produto nesta categoria ainda.</p>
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
