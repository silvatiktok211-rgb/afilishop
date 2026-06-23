import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { Loader2, ExternalLink } from "lucide-react";
import { formatPrice } from "@/lib/format";

type P = { id: string; title: string; image_url: string | null; price: number | null };

const cache = new Map<string, P>();

export function SharedProductCard({ productId, mine }: { productId: string; mine: boolean }) {
  const [p, setP] = useState<P | null>(() => cache.get(productId) ?? null);
  const [loading, setLoading] = useState(!p);

  useEffect(() => {
    if (p) return;
    let alive = true;
    supabase
      .from("products")
      .select("id,title,image_url,price")
      .eq("id", productId)
      .maybeSingle()
      .then(({ data }) => {
        if (!alive) return;
        if (data) {
          cache.set(productId, data as P);
          setP(data as P);
        }
        setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [productId, p]);

  if (loading) {
    return (
      <div className={`rounded-xl p-3 w-64 ${mine ? "bg-white/15" : "bg-[#F5F5F5]"} flex items-center justify-center`}>
        <Loader2 className={`h-4 w-4 animate-spin ${mine ? "text-white" : "text-[#FF6B00]"}`} />
      </div>
    );
  }
  if (!p) {
    return (
      <div className={`rounded-xl p-3 w-64 text-xs ${mine ? "text-white/80" : "text-muted-foreground"}`}>
        Produto indisponível
      </div>
    );
  }

  return (
    <Link
      to="/produto/$id"
      params={{ id: p.id }}
      className={`block rounded-xl overflow-hidden w-64 border ${
        mine ? "bg-white/10 border-white/20" : "bg-white border-[#E5E7EB]"
      } hover:scale-[1.01] transition`}
    >
      {p.image_url && (
        <div className="aspect-video bg-[#F5F5F5]">
          <img src={p.image_url} className="h-full w-full object-cover" alt={p.title} />
        </div>
      )}
      <div className="p-2.5 space-y-1">
        <p className={`text-xs font-semibold line-clamp-2 ${mine ? "text-white" : "text-[#111827]"}`}>
          {p.title}
        </p>
        {p.price != null && (
          <p className={`text-sm font-bold ${mine ? "text-white" : "text-[#FF6B00]"}`}>
            {formatPrice(p.price)}
          </p>
        )}
        <div className={`text-[10px] flex items-center gap-1 ${mine ? "text-white/80" : "text-[#FF6B00]"}`}>
          <ExternalLink className="h-3 w-3" /> Ver produto
        </div>
      </div>
    </Link>
  );
}
