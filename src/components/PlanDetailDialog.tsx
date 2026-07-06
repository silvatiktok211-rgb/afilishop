import { Check, Crown, Sparkles, Zap, Gift, Star, Headphones, ShieldCheck } from "lucide-react";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import type { Plan } from "@/hooks/useSubscription";

const TIER_STYLES: Record<number, { grad: string; Icon: any; label: string }> = {
  0: { grad: "from-zinc-500 to-zinc-700", Icon: ShieldCheck, label: "Gratuito" },
  1: { grad: "from-blue-500 to-cyan-500", Icon: ShieldCheck, label: "Verificado" },
  2: { grad: "from-orange-500 to-pink-500", Icon: Sparkles, label: "PRO" },
  3: { grad: "from-yellow-400 via-amber-500 to-orange-600", Icon: Crown, label: "VIP" },
};

export function PlanDetailDialog({
  plan,
  open,
  onOpenChange,
  onSubscribe,
  isCurrent,
  loading,
}: {
  plan: Plan | null;
  open: boolean;
  onOpenChange: (v: boolean) => void;
  onSubscribe: (plan: Plan) => void;
  isCurrent?: boolean;
  loading?: boolean;
}) {
  if (!plan) return null;
  const style = TIER_STYLES[plan.tier] ?? TIER_STYLES[0];
  const Icon = style.Icon;
  const isYearly = plan.code.includes("year") || plan.code.includes("anual");

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md rounded-3xl overflow-hidden p-0 border-none">
        <div className={`bg-gradient-to-br ${style.grad} p-6 text-white`}>
          <div className="flex items-center gap-3">
            <div className="h-12 w-12 rounded-2xl bg-white/20 backdrop-blur flex items-center justify-center">
              <Icon className="h-6 w-6" />
            </div>
            <div>
              <p className="text-[11px] uppercase tracking-widest font-bold opacity-80">{style.label}</p>
              <DialogTitle className="text-2xl font-black text-white">{plan.name}</DialogTitle>
            </div>
          </div>
          <div className="mt-4 flex items-baseline gap-1">
            <span className="text-4xl font-black">R$ {plan.price_brl.toFixed(2).replace(".", ",")}</span>
            <span className="text-sm opacity-80">/{isYearly ? "ano" : "mês"}</span>
          </div>
          <DialogDescription className="mt-2 text-white/85 text-sm">
            {plan.tier >= 2
              ? "Ganhe destaque premium, comissões maiores e acesso a recursos exclusivos."
              : plan.tier === 1
              ? "Selo de verificação, mais slots e prioridade no feed."
              : "Comece a divulgar produtos e ganhar comissões gratuitamente."}
          </DialogDescription>
        </div>

        <div className="p-6 space-y-5 max-h-[60vh] overflow-y-auto">
          <div>
            <h3 className="text-sm font-bold uppercase tracking-wider text-muted-foreground mb-3">
              O que está incluso
            </h3>
            <ul className="space-y-2.5">
              <li className="flex items-start gap-2.5 text-sm">
                <div className="mt-0.5 h-5 w-5 rounded-full bg-emerald-500/15 flex items-center justify-center shrink-0">
                  <Check className="h-3 w-3 text-emerald-600" />
                </div>
                <span>
                  <strong>{plan.slots}</strong> slot{plan.slots !== 1 ? "s" : ""} de produto para divulgar
                </span>
              </li>
              {plan.duration_days && (
                <li className="flex items-start gap-2.5 text-sm">
                  <div className="mt-0.5 h-5 w-5 rounded-full bg-emerald-500/15 flex items-center justify-center shrink-0">
                    <Check className="h-3 w-3 text-emerald-600" />
                  </div>
                  <span>
                    Validade de <strong>{plan.duration_days} dias</strong>
                  </span>
                </li>
              )}
              {(plan.benefits || []).map((b, i) => (
                <li key={i} className="flex items-start gap-2.5 text-sm">
                  <div className="mt-0.5 h-5 w-5 rounded-full bg-emerald-500/15 flex items-center justify-center shrink-0">
                    <Check className="h-3 w-3 text-emerald-600" />
                  </div>
                  <span>{b}</span>
                </li>
              ))}
            </ul>
          </div>

          {plan.tier >= 2 && (
            <div className="rounded-2xl bg-gradient-to-br from-orange-50 to-amber-50 dark:from-orange-500/10 dark:to-amber-500/10 border border-orange-100 dark:border-orange-500/20 p-4">
              <p className="text-xs font-bold uppercase tracking-widest text-orange-600 dark:text-orange-400 mb-2 flex items-center gap-1.5">
                <Zap className="h-3 w-3" /> Vantagens exclusivas
              </p>
              <div className="grid grid-cols-2 gap-2 text-xs">
                <div className="flex items-center gap-1.5"><Star className="h-3 w-3 text-primary" /> Destaque no feed</div>
                <div className="flex items-center gap-1.5"><Headphones className="h-3 w-3 text-primary" /> Suporte prioritário</div>
                <div className="flex items-center gap-1.5"><Gift className="h-3 w-3 text-primary" /> Bônus exclusivos</div>
                <div className="flex items-center gap-1.5"><Sparkles className="h-3 w-3 text-primary" /> Selo premium</div>
              </div>
            </div>
          )}
        </div>

        <div className="p-6 pt-0">
          <Button
            onClick={() => onSubscribe(plan)}
            disabled={isCurrent || loading}
            className="w-full h-12 rounded-full font-bold bg-primary hover:bg-orange-600 shadow-lg shadow-orange-500/30"
          >
            {isCurrent ? "Plano ativo" : loading ? "Processando..." : `Assinar ${plan.name}`}
          </Button>
        </div>
      </DialogContent>
    </Dialog>
  );
}
