import { createFileRoute, notFound } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductForm, type ProductFormValues } from "@/components/admin/ProductForm";
import { ProductOffersManager } from "@/components/admin/ProductOffersManager";

export const Route = createFileRoute("/_app/admin/produto/$id")({
  component: EditProduct,
});

function EditProduct() {
  const { id } = Route.useParams();
  const [initial, setInitial] = useState<Partial<ProductFormValues> | null | undefined>(undefined);

  useEffect(() => {
    (async () => {
      const { data } = await supabase
        .from("products")
        .select("title,description,price,currency,image_url,affiliate_url,source_url,category_id")
        .eq("id", id)
        .maybeSingle();
      if (!data) { setInitial(null); return; }
      setInitial({
        title: data.title ?? "",
        description: data.description ?? "",
        price: data.price != null ? String(data.price) : "",
        currency: data.currency ?? "BRL",
        image_url: data.image_url ?? "",
        affiliate_url: data.affiliate_url ?? "",
        source_url: data.source_url ?? "",
        category_id: data.category_id ?? null,
      });
    })();
  }, [id]);

  if (initial === undefined) return <div className="p-6 text-sm text-muted-foreground">Carregando...</div>;
  if (initial === null) throw notFound();

  return (
    <div className="px-4 py-4">
      <h1 className="mb-4 text-2xl font-display font-bold">Editar produto</h1>
      <ProductForm initial={initial} productId={id} />
      <ProductOffersManager productId={id} />
    </div>
  );
}
