import { useEffect, useState } from "react";
import { Minus, Plus, Zap } from "lucide-react";
import { useServerFn } from "@tanstack/react-start";
import { toast } from "sonner";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from "@/components/ui/dialog";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import {
  createExtraSearchRequest,
  getMyExtraSearchCredits,
} from "@/lib/server-functions";

const UNIT_PRICE = 3;
const brl = (v: number) => `R$ ${v.toFixed(2).replace(".", ",")}`;

export function ExtraSearchCreditsDialog({
  open,
  onOpenChange,
  onRequested,
}: {
  open: boolean;
  onOpenChange: (v: boolean) => void;
  onRequested?: () => void;
}) {
  const { user } = useAuth();
  const createRequest = useServerFn(createExtraSearchRequest);
  const getCredits = useServerFn(getMyExtraSearchCredits);
  const [qty, setQty] = useState(1);
  const [balance, setBalance] = useState<number | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!open || !user) return;
    getCredits()
      .then((r: any) => setBalance(Number(r?.balance ?? 0)))
      .catch(() => setBalance(null));
  }, [open, user, getCredits]);

  const total = qty * UNIT_PRICE;

  const onConfirm = async () => {
    if (!user) return toast.info("Faça login para comprar buscas extras.");
    setLoading(true);
    try {
      const res: any = await createRequest({ data: { quantity: qty, provider: "whatsapp" } });
      const requestId = res?.request?.id;

      const { data: setting } = await supabase
        .from("site_settings")
        .select("value")
        .eq("key", "whatsapp_config")
        .maybeSingle();
      const cfg = (setting?.value as any) || {};
      const num = String(cfg?.number || "").replace(/\D/g, "");

      if (cfg?.enabled !== false && num) {
        const message =
          `Olá, quero comprar buscas extras da IA no AfiliShop.\n` +
          `Quantidade: ${qty}\nValor unitário: ${brl(UNIT_PRICE)}\nTotal: ${brl(total)}\n` +
          `Email: ${user.email}\nID: ${user.id}\nSolicitação: ${requestId}`;
        window.open(
          `https://wa.me/${num}?text=${encodeURIComponent(message)}`,
          "_blank",
          "noopener,noreferrer",
        );
      }
      toast.success("Solicitação enviada! Após a confirmação do pagamento, os créditos são liberados.");
      onRequested?.();
      onOpenChange(false);
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível criar a solicitação.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-sm rounded-3xl p-0 overflow-hidden border-none">
        <div className="bg-gradient-to-br from-orange-500 to-orange-600 p-5 text-white">
          <div className="flex items-center gap-3">
            <div className="h-11 w-11 rounded-2xl bg-white/20 backdrop-blur flex items-center justify-center">
              <Zap className="h-5 w-5" />
            </div>
            <div>
              <DialogTitle className="text-xl font-black text-white">Comprar buscas extras</DialogTitle>
              <DialogDescription className="text-white/85 text-xs">
                1 busca extra = {brl(UNIT_PRICE)}
              </DialogDescription>
            </div>
          </div>
          {balance !== null && (
            <p className="mt-3 text-xs font-semibold text-white/90">
              Saldo atual: {balance} busca{balance === 1 ? "" : "s"} extra{balance === 1 ? "" : "s"}
            </p>
          )}
        </div>

        <div className="p-5 space-y-4">
          <div className="flex items-center justify-center gap-5">
            <button
              type="button"
              onClick={() => setQty((q) => Math.max(1, q - 1))}
              className="h-12 w-12 rounded-full border border-border bg-background text-foreground inline-flex items-center justify-center active:scale-95 transition"
              aria-label="Diminuir"
            >
              <Minus className="h-5 w-5" />
            </button>
            <span className="min-w-[3ch] text-center text-4xl font-black tabular-nums text-foreground">{qty}</span>
            <button
              type="button"
              onClick={() => setQty((q) => Math.min(100, q + 1))}
              className="h-12 w-12 rounded-full bg-primary text-primary-foreground inline-flex items-center justify-center active:scale-95 transition"
              aria-label="Aumentar"
            >
              <Plus className="h-5 w-5" />
            </button>
          </div>

          <div className="rounded-2xl border border-border bg-muted/40 p-4 space-y-1">
            <div className="flex items-center justify-between text-sm text-muted-foreground">
              <span>Valor unitário</span>
              <span className="font-semibold text-foreground">{brl(UNIT_PRICE)}</span>
            </div>
            <div className="flex items-center justify-between">
              <span className="text-sm font-bold text-foreground">Total</span>
              <span className="text-2xl font-black text-primary">{brl(total)}</span>
            </div>
          </div>

          <button
            type="button"
            onClick={onConfirm}
            disabled={loading}
            className="w-full h-12 rounded-full bg-primary hover:bg-orange-600 text-primary-foreground font-bold disabled:opacity-60"
          >
            {loading ? "Enviando..." : `Comprar ${qty} busca${qty === 1 ? "" : "s"} — ${brl(total)}`}
          </button>
          <p className="text-[11px] text-center text-muted-foreground">
            A liberação é feita pelo administrador após a confirmação do pagamento.
          </p>
        </div>
      </DialogContent>
    </Dialog>
  );
}
