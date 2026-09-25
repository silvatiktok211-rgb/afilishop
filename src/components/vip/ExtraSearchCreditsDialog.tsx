import { useEffect, useState } from "react";
import { Minus, Plus, Zap } from "lucide-react";
import { toast } from "sonner";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogTitle,
} from "@/components/ui/dialog";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";

const DEFAULT_UNIT_PRICE = 3;
const brl = (value: number) =>
  `R$ ${Number(value || 0).toFixed(2).replace(".", ",")}`;

export function ExtraSearchCreditsDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (value: boolean) => void;
}) {
  const { user } = useAuth();
  const [quantity, setQuantity] = useState(1);
  const [balance, setBalance] = useState<number | null>(null);
  const [unitPrice, setUnitPrice] = useState(DEFAULT_UNIT_PRICE);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!open || !user) return;

    void (async () => {
      const [credits, pricing] = await Promise.all([
        supabase.rpc("get_my_extra_search_credits" as any),
        supabase
          .from("site_settings")
          .select("value")
          .eq("key", "vip_extra_search_price")
          .maybeSingle(),
      ]);
      setBalance(credits.error ? null : Number(credits.data ?? 0));
      const configured = Number((pricing.data as any)?.value ?? DEFAULT_UNIT_PRICE);
      setUnitPrice(Number.isFinite(configured) && configured > 0 ? configured : DEFAULT_UNIT_PRICE);
    })();
  }, [open, user?.id]);

  const total = quantity * unitPrice;

  const confirmPurchase = async () => {
    if (!user) {
      toast.info("Faça login para comprar buscas extras.");
      return;
    }

    setLoading(true);
    try {
      const { data, error } = await supabase.rpc(
        "create_extra_search_request" as any,
        { _quantity: quantity, _provider: "whatsapp" } as any,
      );
      if (error) throw error;

      const request = Array.isArray(data) ? data[0] : data;
      const requestId = String((request as any)?.id || "");
      const serverUnitPrice = Number((request as any)?.unit_price_brl ?? unitPrice);
      const serverTotal = Number((request as any)?.total_brl ?? total);

      const { data: setting } = await supabase
        .from("site_settings")
        .select("value")
        .eq("key", "whatsapp_config")
        .maybeSingle();

      const config = (setting?.value as any) || {};
      const number = String(config?.number || "").replace(/\D/g, "");

      if (config?.enabled !== false && number) {
        const message =
          `Olá, quero comprar buscas extras da IA no AfiliShop.\n` +
          `Quantidade: ${quantity}\n` +
          `Valor unitário: ${brl(serverUnitPrice)}\n` +
          `Total: ${brl(serverTotal)}\n` +
          `Email: ${user.email || "-"}\n` +
          `ID: ${user.id}\n` +
          `Solicitação: ${requestId}`;

        window.open(
          `https://wa.me/${number}?text=${encodeURIComponent(message)}`,
          "_blank",
          "noopener,noreferrer",
        );
      }

      toast.success(
        "Solicitação criada. As buscas extras entram no saldo após a confirmação do pagamento.",
      );
      onOpenChange(false);
    } catch (error: any) {
      toast.error(error?.message || "Não foi possível criar a solicitação.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-sm overflow-hidden rounded-3xl border-none p-0">
        <div className="bg-gradient-to-br from-orange-500 to-orange-600 p-5 text-white">
          <div className="flex items-center gap-3">
            <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-white/20 backdrop-blur">
              <Zap className="h-5 w-5" />
            </div>
            <div>
              <DialogTitle className="text-xl font-black text-white">
                Comprar buscas extras
              </DialogTitle>
              <DialogDescription className="text-xs text-white/85">
                1 busca extra = {brl(unitPrice)}
              </DialogDescription>
            </div>
          </div>
          {balance !== null && (
            <p className="mt-3 text-xs font-semibold text-white/90">
              Saldo atual: {balance} busca{balance === 1 ? "" : "s"} extra
              {balance === 1 ? "" : "s"}
            </p>
          )}
        </div>

        <div className="space-y-4 bg-background p-5">
          <div className="flex items-center justify-center gap-5">
            <button
              type="button"
              onClick={() => setQuantity((value) => Math.max(1, value - 1))}
              className="inline-flex h-12 w-12 items-center justify-center rounded-full border border-border bg-background text-foreground transition active:scale-95"
              aria-label="Diminuir quantidade"
            >
              <Minus className="h-5 w-5" />
            </button>

            <span className="min-w-[3ch] text-center text-4xl font-black tabular-nums text-foreground">
              {quantity}
            </span>

            <button
              type="button"
              onClick={() => setQuantity((value) => Math.min(100, value + 1))}
              className="inline-flex h-12 w-12 items-center justify-center rounded-full bg-primary text-primary-foreground transition active:scale-95"
              aria-label="Aumentar quantidade"
            >
              <Plus className="h-5 w-5" />
            </button>
          </div>

          <div className="space-y-1 rounded-2xl border border-border bg-muted/40 p-4">
            <div className="flex items-center justify-between text-sm text-muted-foreground">
              <span>Valor unitário</span>
              <span className="font-semibold text-foreground">{brl(unitPrice)}</span>
            </div>
            <div className="flex items-center justify-between">
              <span className="text-sm font-bold text-foreground">Total</span>
              <span className="text-2xl font-black text-primary">{brl(total)}</span>
            </div>
          </div>

          <button
            type="button"
            onClick={confirmPurchase}
            disabled={loading}
            className="h-12 w-full rounded-full bg-primary font-bold text-primary-foreground transition hover:bg-orange-600 disabled:opacity-60"
          >
            {loading
              ? "Enviando..."
              : `Comprar ${quantity} busca${quantity === 1 ? "" : "s"} — ${brl(total)}`}
          </button>

          <p className="text-center text-[11px] text-muted-foreground">
            O saldo só é liberado após a confirmação do pagamento pelo administrador.
          </p>
        </div>
      </DialogContent>
    </Dialog>
  );
}
