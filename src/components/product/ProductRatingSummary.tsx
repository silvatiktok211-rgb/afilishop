import { useEffect, useState } from "react";
import { motion } from "framer-motion";
import { Star } from "lucide-react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Stars } from "@/components/product/Stars";
import { toast } from "sonner";

export type RatingSummary = {
  average: number;
  total: number;
  distribution: Record<string, number>;
};

export function ProductRatingSummary({
  productId,
  summary,
  onChanged,
}: {
  productId: string;
  summary: RatingSummary;
  onChanged: () => void;
}) {
  const { user } = useAuth();
  const [mine, setMine] = useState<number | null>(null);
  const [hover, setHover] = useState(0);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!user) {
      setMine(null);
      return;
    }
    let alive = true;
    (async () => {
      const { data } = await supabase
        .from("product_ratings")
        .select("rating")
        .eq("product_id", productId)
        .eq("user_id", user.id)
        .maybeSingle();
      if (alive) setMine(data?.rating ?? null);
    })();
    return () => {
      alive = false;
    };
  }, [user, productId]);

  const rate = async (value: number) => {
    if (!user) return;
    setSaving(true);
    const { error } = await supabase
      .from("product_ratings")
      .upsert({ product_id: productId, user_id: user.id, rating: value }, { onConflict: "product_id,user_id" });
    setSaving(false);
    if (error) {
      toast.error("Não foi possível salvar sua avaliação");
      return;
    }
    setMine(value);
    toast.success(mine ? "Avaliação atualizada" : "Obrigado por avaliar!");
    onChanged();
  };

  return (
    <div className="rounded-3xl border border-border bg-card p-4">
      <div className="flex items-center gap-5">
        <div className="text-center shrink-0">
          <p className="text-4xl font-display font-black leading-none">
            {summary.total ? summary.average.toFixed(1) : "—"}
          </p>
          <Stars value={summary.average} className="mt-1.5 justify-center" />
          <p className="mt-1 text-[11px] text-muted-foreground">
            {summary.total} avaliaç{summary.total === 1 ? "ão" : "ões"}
          </p>
        </div>
        <div className="flex-1 min-w-0 space-y-1">
          {[5, 4, 3, 2, 1].map((s) => {
            const n = Number(summary.distribution?.[String(s)] ?? 0);
            const pct = summary.total ? (n / summary.total) * 100 : 0;
            return (
              <div key={s} className="flex items-center gap-2">
                <span className="w-3 text-[11px] font-semibold text-muted-foreground">{s}</span>
                <Star className="h-3 w-3 fill-primary text-primary shrink-0" />
                <div className="h-1.5 flex-1 rounded-full bg-muted overflow-hidden">
                  <motion.div
                    initial={{ width: 0 }}
                    animate={{ width: `${pct}%` }}
                    transition={{ duration: 0.5, ease: "easeOut" }}
                    className="h-full rounded-full bg-primary"
                  />
                </div>
                <span className="w-6 text-right text-[10px] text-muted-foreground">{n}</span>
              </div>
            );
          })}
        </div>
      </div>

      <div className="mt-4 border-t border-border/60 pt-3">
        {user ? (
          <div className="flex items-center gap-3 flex-wrap">
            <span className="text-xs font-semibold text-muted-foreground">
              {mine ? "Sua avaliação:" : "Avalie este produto:"}
            </span>
            <div className="flex gap-1" onMouseLeave={() => setHover(0)}>
              {[1, 2, 3, 4, 5].map((s) => (
                <button
                  key={s}
                  type="button"
                  disabled={saving}
                  onMouseEnter={() => setHover(s)}
                  onClick={() => rate(s)}
                  className="transition-transform active:scale-90 disabled:opacity-50"
                  aria-label={`Dar ${s} estrelas`}
                >
                  <Star
                    className={`h-6 w-6 ${
                      s <= (hover || mine || 0) ? "fill-primary text-primary" : "text-muted-foreground/30"
                    }`}
                  />
                </button>
              ))}
            </div>
            {mine ? <span className="text-[11px] text-muted-foreground">Você pode alterar quando quiser</span> : null}
          </div>
        ) : (
          <p className="text-xs text-muted-foreground">
            <Link to="/login" className="font-semibold text-primary">
              Entre na sua conta
            </Link>{" "}
            para avaliar este produto.
          </p>
        )}
      </div>
    </div>
  );
}
