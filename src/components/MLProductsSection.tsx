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
  current_price: number;
  original_price: number | null;
  discount_percentage: number | null;
  thumbnail: string | null;
  images: any;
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
        .select("id, ml_item_id, affiliate_link, original_affiliate_url, title, current_price, original_price, discount_percentage, thumbnail, images, availability")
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
      buyUrl: p.original_affiliate_url || p.affiliate_link,
      productId: p.id,
    });
    setOpen(true);
  };

  return (
    <section className="px-4 mt-6">
      <div className="flex items-center gap-2 mb-3">
        <ShoppingBag className="h-5 w-5 text-yellow-500" />
        <h2 className="text-lg font-display font-bold">Ofertas Premium · Mercado Livre</h2>
      </div>
      <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3">
        {items.map((p) => {
          const img = p.thumbnail || (Array.isArray(p.images) && p.images[0]) || "";
          return (
            <button
              key={p.id}
              type="button"
              onClick={() => openPreview(p)}
              className="group text-left rounded-2xl bg-card border shadow-sm hover:shadow-md transition overflow-hidden flex flex-col"
            >
              <div className="relative aspect-square bg-muted">
                {img ? (
                  <img src={img} alt={p.title} loading="lazy" className="w-full h-full object-contain p-2" />
                ) : null}
                {(p.discount_percentage ?? 0) > 0 && (
                  <span className="absolute top-2 left-2 px-2 py-0.5 rounded-full bg-[#FF6B00] text-white text-[10px] font-black">
                    -{p.discount_percentage}%
                  </span>
                )}
              </div>
              <div className="p-2.5 flex-1 flex flex-col">
                <p className="text-xs font-medium line-clamp-2 mb-1.5 group-hover:text-[#FF6B00]">{p.title}</p>
                <div className="mt-auto">
                  {p.original_price && p.original_price > p.current_price && (
                    <p className="text-[10px] text-muted-foreground line-through">{formatPrice(p.original_price, "BRL")}</p>
                  )}
                  <p className="text-sm font-black text-[#FF6B00]">{formatPrice(p.current_price, "BRL")}</p>
                </div>
                <div className="mt-2 text-center text-[11px] font-bold rounded-full bg-[#FF6B00] text-white py-1 group-hover:bg-orange-600">
                  Ver produto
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
