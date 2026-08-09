import { useState } from "react";
import { Rocket, Megaphone } from "lucide-react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { boostProduct } from "@/lib/srv/entitlements.functions";
import { useEntitlements } from "@/hooks/useEntitlements";

/**
 * Boost real: consome o benefício no backend (`boost_product` -> `consume_feature`),
 * respeitando plano e limites por período. Nada é decidido no frontend.
 */
export function BoostButton({ productId }: { productId: string }) {
  const { can, usageFor, reload } = useEntitlements();
  const run = useServerFn(boostProduct);
  const [busy, setBusy] = useState<string | null>(null);

  const canBoost = can("boost_auto") || can("boost_premium");
  const canPromo = can("weekly_promotion");
  if (!canBoost && !canPromo) return null;

  const promo = usageFor("weekly_promotion");
  const promoLeft = promo.limit != null ? Math.max(promo.limit - promo.used, 0) : null;

  const doBoost = async (kind: "auto" | "weekly_promotion") => {
    setBusy(kind);
    try {
      await run({ data: { productId, kind } });
      toast.success(kind === "auto" ? "Produto impulsionado!" : "Promoção semanal ativada!");
      await reload();
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível impulsionar.");
    } finally {
      setBusy(null);
    }
  };

  return (
    <div className="flex gap-1.5">
      {canBoost && (
        <button
          type="button"
          onClick={(e) => {
            e.preventDefault();
            e.stopPropagation();
            void doBoost("auto");
          }}
          disabled={busy !== null}
          className="flex-1 inline-flex items-center justify-center gap-1 rounded-full bg-primary/10 text-primary text-[10px] font-bold px-2 py-1.5 hover:bg-primary/20 disabled:opacity-50"
        >
          <Rocket className="h-3 w-3" /> {busy === "auto" ? "..." : "Boost"}
        </button>
      )}
      {canPromo && (
        <button
          type="button"
          onClick={(e) => {
            e.preventDefault();
            e.stopPropagation();
            void doBoost("weekly_promotion");
          }}
          disabled={busy !== null || promoLeft === 0}
          className="flex-1 inline-flex items-center justify-center gap-1 rounded-full bg-amber-500/15 text-amber-600 text-[10px] font-bold px-2 py-1.5 hover:bg-amber-500/25 disabled:opacity-50"
        >
          <Megaphone className="h-3 w-3" />
          {busy === "weekly_promotion"
            ? "..."
            : promoLeft === 0
              ? "Promo usada"
              : "Promo semanal"}
        </button>
      )}
    </div>
  );
}
