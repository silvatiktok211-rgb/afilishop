import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";

export const Route = createFileRoute("/_app/categoria/$slug")({
  component: CategoryPage,
});

function CategoryPage() {
  const { slug } = Route.useParams();
  const [items, setItems] = useState<ProductCardData[] | null>(null);
  const [name, setName] = useState("");

  useEffect(() => {
    (async () => {
      const { data: cat } = await supabase.from("categories").select("id,name").eq("slug", slug).maybeSingle();
      setName(cat?.name ?? slug);
      if (!cat) { setItems([]); return; }
      const { data } = await supabase
        .from("products")
        .select("id,title,price,currency,image_url")
        .eq("category_id", cat.id)
        .order("created_at", { ascending: false });
      setItems(data ?? []);
    })();
  }, [slug]);

  return (
    <div className="px-4 py-4">
      <h1 className="mb-3 text-xl font-display font-semibold">{name}</h1>
      {items === null ? (
        <p className="text-sm text-muted-foreground">Carregando...</p>
      ) : items.length === 0 ? (
        <p className="text-sm text-muted-foreground">Nenhum produto nesta categoria ainda.</p>
      ) : (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
          {items.map((p) => <ProductCard key={p.id} product={p} />)}
        </div>
      )}
    </div>
  );
}
