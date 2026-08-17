import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ShoppingBag } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { MLProductPreviewDialog, type MLPreviewSeed } from "@/components/MLProductPreviewDialog";

type MLProd = {
  id: string;
  ml_item_id: string;
  affiliate_link: string;
  original_affiliate_url?: string;
  title: string;
  description?: string | null;
  current_price: number;
  original_price: number | null;
  discount_percentage: number | null;
  thumbnail: string | null;
  images: any;
  attributes?: any;
  reviews?: any;
  rating_average?: number | null;
  rating_count?: number | null;
  free_shipping?: boolean;
  sold_quantity?: number;
  availability: boolean;
};

export function MLProductsSection() {
  const [items, setItems] = useState<MLProd[] | null>(null);
  const [seed, setSeed] = useState<MLPreviewSeed | null>(null);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    (async () => {
      const { data } = await supabase
        .from("ml_products" as any)
        .select("*")
        .eq("availability", true)
        .order("last_updated", { ascending: false })
        .limit(24);
      setItems((data as any) || []);
    })();
  }, []);

  if (!items || items.length === 0) return null;

  const openPreview = (p: MLProd) => {
    setSeed({
      mlItemId: p.ml_item_id,
      title: p.title,
      thumbnail: p.thumbnail || (Array.isArray(p.images) && p.images[0]) || null,
      price: p.current_price,
      originalPrice: p.original_price,
      discount: p.discount_percentage,
      description: p.description,
      images: Array.isArray(p.images) ? p.images : [],
      attributes: Array.isArray(p.attributes) ? p.attributes : [],
      reviews: Array.isArray(p.reviews) ? p.reviews : [],
      ratingAverage: p.rating_average ?? null,
      ratingCount: p.rating_count ?? null,
      freeShipping: Boolean(p.free_shipping),
      soldQuantity: Number(p.sold_quantity ?? 0),
      buyUrl: p.original_affiliate_url || p.affiliate_link,
      productId: p.id,
    });
    setOpen(true);
  };

  return (
    <section className="px-3 mt-6">
      <div className="flex items-end justify-between mb-3">
        <div className="flex items-center gap-2 min-w-0">
          <ShoppingBag className="h-4 w-4 text-yellow-500 shrink-0" />
          <h2 className="truncate text-base sm:text-lg font-display font-black">Ofertas Premium · Mercado Livre</h2>
        </div>
      </div>
      <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-2 snap-x snap-mandatory">
        {items.map((p) => {
          const img = p.thumbnail || (Array.isArray(p.images) && p.images[0]) || "";
          return (
            <button
              key={p.id}
              type="button"
              onClick={() => openPreview(p)}
              className="group text-left w-[148px] shrink-0 snap-start rounded-2xl bg-card border border-border/60 shadow-sm hover:shadow-md hover:-translate-y-0.5 transition-all overflow-hidden flex flex-col"
            >
              <div className="relative aspect-square bg-muted">
                {img ? (
                  <img src={img} alt={p.title} loading="lazy" className="w-full h-full object-contain p-2.5 group-hover:scale-105 transition-transform duration-300" />
                ) : null}
                {(p.discount_percentage ?? 0) > 0 && (
                  <span className="absolute bottom-1.5 left-1.5 rounded-md bg-primary text-primary-foreground text-[10px] font-black px-1.5 py-0.5">
                    -{p.discount_percentage}%
                  </span>
                )}
              </div>
              <div className="p-2.5 flex-1 flex flex-col">
                <p className="text-[12px] font-semibold line-clamp-2 min-h-[32px] group-hover:text-primary">{p.title}</p>
                <div className="mt-1">
                  <p className="text-[15px] font-black text-primary leading-tight">{formatPrice(p.current_price, "BRL")}</p>
                  {p.original_price && p.original_price > p.current_price && (
                    <p className="text-[10px] text-muted-foreground line-through">{formatPrice(p.original_price, "BRL")}</p>
                  )}
                </div>
              </div>
            </button>
          );
        })}
      </div>


      <MLProductPreviewDialog seed={seed} open={open} onOpenChange={setOpen} />
    </section>
  );
}
