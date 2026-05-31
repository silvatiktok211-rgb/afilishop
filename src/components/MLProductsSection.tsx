import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ShoppingBag, Crown } from "lucide-react";
import { formatPrice } from "@/lib/format";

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
  user_id: string;
  created_at: string;
  _tier?: number;
};

// VIP retention windows in Premium section by tier
// tier >= 3: permanent
// tier 2: 30 days
// tier 1: 7 days
// tier 0 / none: never shown in Premium
function premiumWindowDays(tier: number): number | null {
  if (tier >= 3) return null; // permanent
  if (tier === 2) return 30;
  if (tier === 1) return 7;
  return 0;
}

function isWithinWindow(createdAt: string, days: number | null): boolean {
  if (days === null) return true;
  if (days === 0) return false;
  const ageMs = Date.now() - new Date(createdAt).getTime();
  return ageMs <= days * 86400000;
}

export function MLProductsSection() {
  const [items, setItems] = useState<MLProd[] | null>(null);

  useEffect(() => {
    (async () => {
      const { data: prods } = await supabase
        .from("ml_products" as any)
        .select("id, ml_item_id, affiliate_link, original_affiliate_url, title, current_price, original_price, discount_percentage, thumbnail, images, availability, user_id, created_at")
        .eq("availability", true)
        .order("last_updated", { ascending: false })
        .limit(80);

      const list = (prods as any as MLProd[]) || [];
      if (list.length === 0) {
        setItems([]);
        return;
      }

      const userIds = Array.from(new Set(list.map((p) => p.user_id).filter(Boolean)));
      const tierMap = new Map<string, number>();
      if (userIds.length) {
        const { data: subs } = await supabase
          .from("user_subscriptions")
          .select("user_id, tier, status, expires_at")
          .in("user_id", userIds);
        (subs || []).forEach((s: any) => {
          const active = s.status === "active" && (!s.expires_at || new Date(s.expires_at) > new Date());
          tierMap.set(s.user_id, active ? (s.tier ?? 0) : 0);
        });
      }

      const filtered = list
        .map((p) => ({ ...p, _tier: tierMap.get(p.user_id) ?? 0 }))
        .filter((p) => {
          const tier = p._tier ?? 0;
          if (tier <= 0) return false;
          return isWithinWindow(p.created_at, premiumWindowDays(tier));
        })
        .sort((a, b) => {
          const t = (b._tier ?? 0) - (a._tier ?? 0);
          if (t !== 0) return t;
          return new Date(b.created_at).getTime() - new Date(a.created_at).getTime();
        })
        .slice(0, 24);

      setItems(filtered);
    })();
  }, []);

  if (!items || items.length === 0) return null;

  return (
    <section className="px-4 mt-6">
      <div className="flex items-center gap-2 mb-3">
        <ShoppingBag className="h-5 w-5 text-yellow-500" />
        <h2 className="text-lg font-display font-bold">Ofertas Premium · Mercado Livre</h2>
      </div>
      <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3">
        {items.map((p) => {
          const img = p.thumbnail || (Array.isArray(p.images) && p.images[0]) || "";
          const isTopVip = (p._tier ?? 0) >= 3;
          return (
            <a
              key={p.id}
              href={p.original_affiliate_url || p.affiliate_link}
              target="_blank"
              rel="noopener noreferrer sponsored"
              className={`group rounded-2xl bg-card border shadow-sm hover:shadow-md transition overflow-hidden flex flex-col ${
                isTopVip ? "ring-2 ring-yellow-400 shadow-yellow-200/40" : ""
              }`}
            >
              <div className="relative aspect-square bg-muted">
                {img ? (
                  <img src={img} alt={p.title} loading="lazy" className="w-full h-full object-contain p-2" />
                ) : null}
                {isTopVip && (
                  <span className="absolute top-2 right-2 inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-gradient-to-r from-yellow-400 to-amber-500 text-black text-[10px] font-black shadow">
                    <Crown className="h-3 w-3" /> VIP
                  </span>
                )}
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
                  Comprar
                </div>
              </div>
            </a>
          );
        })}
      </div>
    </section>
  );
}
