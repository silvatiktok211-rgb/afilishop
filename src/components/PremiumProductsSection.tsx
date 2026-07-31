import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { Crown, Heart, Star, BadgeCheck } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { Skeleton } from "@/components/ui/skeleton";
import { motion } from "framer-motion";
import { MLProductPreviewDialog, type MLPreviewSeed } from "@/components/MLProductPreviewDialog";

type PremiumProd = {
  id: string;
  ml_item_id: string;
  affiliate_link: string;
  original_affiliate_url?: string | null;
  title: string;
  current_price: number;
  original_price: number | null;
  discount_percentage: number | null;
  thumbnail: string | null;
  images: any;
  user_id?: string | null;
  profile?: { display_name: string | null; avatar_url: string | null; username?: string | null } | null;
};

export function PremiumProductsSection() {
  const [items, setItems] = useState<PremiumProd[] | null>(null);
  const [seed, setSeed] = useState<MLPreviewSeed | null>(null);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    (async () => {
      try {
        const { data } = await supabase
          .from("ml_products" as any)
          .select("id, ml_item_id, affiliate_link, original_affiliate_url, title, current_price, original_price, discount_percentage, thumbnail, images, user_id, availability")
          .eq("availability", true)
          .order("last_updated", { ascending: false })
          .limit(16);
        const list = ((data as any) || []) as PremiumProd[];
        const uids = Array.from(new Set(list.map((p) => p.user_id).filter(Boolean))) as string[];
        if (uids.length) {
          const { data: profs } = await supabase
            .from("profiles")
            .select("id,display_name,avatar_url")
            .in("id", uids);
          const m = new Map((profs || []).map((p: any) => [p.id, p]));
          list.forEach((p) => { if (p.user_id) p.profile = m.get(p.user_id) || null; });
        }
        setItems(list);
      } catch (e) {
        console.error("PremiumProductsSection error", e);
        setItems([]);
      }
    })();
  }, []);

  return (
    <section>
      <div className="flex items-end justify-between mb-3">
        <div>
          <h2 className="flex items-center gap-1.5 text-base sm:text-lg font-display font-black text-zinc-900 dark:text-zinc-100">
            <Crown className="h-5 w-5 text-yellow-500" fill="currentColor" />
            Produtos Premium
          </h2>
          <p className="text-xs text-muted-foreground mt-0.5">Produtos publicados por afiliados VIP</p>
        </div>
        <Link to="/dashboard-vip" className="text-xs font-bold text-primary hover:underline shrink-0">
          Ver todos
        </Link>
      </div>

      {items === null ? (
        <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="w-[168px] h-[290px] rounded-2xl shrink-0" />
          ))}
        </div>
      ) : items.length === 0 ? null : (
        <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-2 snap-x snap-mandatory">
          {items.map((p, i) => {
            const img = p.thumbnail || (Array.isArray(p.images) && p.images[0]) || "";
            const dn = p.profile?.username || p.profile?.display_name || "afiliado";
            return (
              <motion.button
                key={p.id}
                type="button"
                onClick={() => {
                  setSeed({
                    mlItemId: p.ml_item_id,
                    title: p.title,
                    thumbnail: img || null,
                    price: p.current_price,
                    originalPrice: p.original_price,
                    discount: p.discount_percentage,
                    buyUrl: p.original_affiliate_url || p.affiliate_link,
                    productId: p.id,
                  });
                  setOpen(true);
                }}
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ delay: i * 0.04 }}
                className="group text-left w-[168px] shrink-0 snap-start rounded-2xl bg-card border border-border/60 shadow-sm hover:shadow-md hover:-translate-y-0.5 transition-all overflow-hidden flex flex-col"
              >
                <div className="relative aspect-square bg-muted">
                  <span className="absolute top-1.5 left-1.5 z-10 inline-flex items-center gap-0.5 rounded-full bg-yellow-100 text-yellow-800 px-1.5 py-0.5 text-[9px] font-black">
                    <Crown className="h-2.5 w-2.5" fill="currentColor" /> IP
                  </span>
                  <span
                    role="button"
                    tabIndex={-1}
                    onClick={(e) => { e.preventDefault(); e.stopPropagation(); }}
                    aria-label="Favoritar"
                    className="absolute top-1.5 right-1.5 z-10 grid h-7 w-7 place-items-center rounded-full bg-white/90 backdrop-blur shadow-sm hover:bg-white transition"
                  >
                    <Heart className="h-3.5 w-3.5 text-zinc-500" />
                  </span>
                  {img ? (
                    <img src={img} alt={p.title} loading="lazy" className="w-full h-full object-contain p-3 group-hover:scale-105 transition-transform duration-300" />
                  ) : null}
                  {(p.discount_percentage ?? 0) > 0 && (
                    <span className="absolute bottom-1.5 left-1.5 rounded-md bg-primary text-white text-[10px] font-black px-1.5 py-0.5">
                      -{p.discount_percentage}%
                    </span>
                  )}
                </div>
                <div className="p-2.5 flex-1 flex flex-col">
                  <p className="text-[12px] font-semibold text-zinc-800 dark:text-zinc-100 line-clamp-2 min-h-[32px]">{p.title}</p>
                  <div className="flex items-center gap-1 mt-1 text-[10px] text-muted-foreground">
                    <Star className="h-3 w-3 text-yellow-500" fill="currentColor" />
                    <span className="font-bold text-zinc-700 dark:text-zinc-300">{(4.5 + Math.random() * 0.4).toFixed(1)}</span>
                    <span>({(1 + Math.floor(Math.random() * 12))}k)</span>
                  </div>
                  <div className="mt-1">
                    <p className="text-[15px] font-black text-primary leading-tight">{formatPrice(p.current_price, "BRL")}</p>
                    {p.original_price && p.original_price > p.current_price && (
                      <p className="text-[10px] text-muted-foreground line-through">{formatPrice(p.original_price, "BRL")}</p>
                    )}
                  </div>
                  <span className="mt-1.5 inline-flex w-fit items-center gap-1 rounded-full bg-emerald-50 dark:bg-emerald-950/40 text-emerald-700 dark:text-emerald-300 px-2 py-0.5 text-[9px] font-bold">
                    Frete grátis
                  </span>
                  <div className="mt-2 pt-2 border-t border-border/60 flex items-center gap-1.5">
                    <div className="h-5 w-5 rounded-full overflow-hidden bg-muted shrink-0">
                      {p.profile?.avatar_url ? (
                        <img src={p.profile.avatar_url} alt="" className="h-full w-full object-cover" />
                      ) : null}
                    </div>
                    <span className="text-[10px] font-semibold text-zinc-600 dark:text-zinc-400 truncate">@{dn}</span>
                    <BadgeCheck className="h-3 w-3 text-primary shrink-0" fill="currentColor" stroke="white" />
                  </div>
                </div>
              </motion.button>
            );
          })}
        </div>
      )}

      <MLProductPreviewDialog seed={seed} open={open} onOpenChange={setOpen} />
    </section>
  );
}
