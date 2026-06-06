import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription, type Plan } from "@/hooks/useSubscription";
import { Button } from "@/components/ui/button";
import { Check, Crown, Sparkles, Zap, Star, MessageCircle, Smartphone } from "lucide-react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { activatePlayBillingPurchase } from "@/lib/srv/play-billing.functions";
import { isAndroidTWA, PLAN_TO_SKU, purchaseSku } from "@/lib/play-billing";

export const Route = createFileRoute("/_app/planos")({
  head: () => ({
    meta: [
      { title: "Planos Premium — AfiliShop" },
      { name: "description", content: "Compre slots premium e turbine seus produtos no AfiliShop." },
    ],
  }),
  component: PlanosPage,
});

const TIER_VISUAL: Record<number, { icon: any; gradient: string; border: string }> = {
  0: { icon: Star, gradient: "from-muted to-card", border: "border-border" },
  1: { icon: Sparkles, gradient: "from-blue-500/10 to-cyan-500/10 dark:from-blue-500/20 dark:to-cyan-500/15", border: "border-blue-400/60" },
  2: { icon: Zap, gradient: "from-orange-500/10 to-pink-500/10 dark:from-orange-500/20 dark:to-pink-500/15", border: "border-orange-500/70" },
  3: { icon: Crown, gradient: "from-yellow-500/15 via-amber-500/10 to-orange-500/10 dark:from-yellow-500/25 dark:via-amber-500/15 dark:to-orange-500/15", border: "border-yellow-500/80" },
};

function PlanosPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { sub, plan: currentPlan, slotsLeft, reload } = useSubscription();
  const [plans, setPlans] = useState<Plan[]>([]);
  const [whatsapp, setWhatsapp] = useState<{ number: string; enabled: boolean }>({ number: "", enabled: true });
  const [isTwa, setIsTwa] = useState(false);
  const [buying, setBuying] = useState<string | null>(null);
  const activatePlay = useServerFn(activatePlayBillingPurchase);

  useEffect(() => {
    setIsTwa(isAndroidTWA());

    supabase
      .from("subscription_plans")
      .select("*")
      .eq("is_active", true)
      .order("sort_order")
      .then(({ data }) => {
        if (data) setPlans(data.map((p: any) => ({ ...p, benefits: p.benefits || [] })));
      });

    supabase
      .from("site_settings")
      .select("value")
      .eq("key", "whatsapp_config")
      .maybeSingle()
      .then(({ data }) => {
        if (data?.value) setWhatsapp(data.value as any);
      });
  }, []);

  const onBuyAndroid = async (plan: Plan) => {
    const sku = PLAN_TO_SKU[plan.code];
    if (!sku) {
      toast.error("Plano não disponível na Play Store.");
      return;
    }
    try {
      setBuying(plan.id);
      toast.info("Abrindo Google Play...");
      const result = await purchaseSku(sku);
      if (!result) {
        toast.error("Compra cancelada.");
        return;
      }
      toast.info("Validando compra...");
      const res: any = await activatePlay({ data: { sku, purchaseToken: result.purchaseToken } });
      if (res?.ok) {
        toast.success(`Plano ${res.planName || plan.name} ativado! ${res.slots ? `+${res.slots} slots` : ""}`);
        reload();
      } else {
        toast.error("Não foi possível ativar o plano.");
      }
    } catch (e: any) {
      console.error("[PlayBilling]", e);
      toast.error(e?.message || "Erro no pagamento via Google Play.");
    } finally {
      setBuying(null);
    }
  };

  const onBuyWhatsapp = async (plan: Plan) => {
    if (!whatsapp.enabled || !whatsapp.number) {
      toast.error("WhatsApp do administrador não configurado. Tente novamente em breve.");
      return;
    }

    await supabase.from("plan_purchase_requests").insert({
      user_id: user!.id,
      plan_id: plan.id,
    });

    const profileRes = await supabase.from("profiles").select("display_name").eq("id", user!.id).maybeSingle();
    const name = profileRes.data?.display_name || user!.email?.split("@")[0] || "Usuário";

    const message =
      `Olá, quero ativar um plano no AfiliShop.\n\n` +
      `Plano Escolhido: ${plan.name.toUpperCase()}\n` +
      `Quantidade de Slots: ${plan.slots}\n` +
      `Valor: R$ ${plan.price_brl.toFixed(2).replace(".", ",")}\n\n` +
      `Nome: ${name}\n` +
      `Email: ${user!.email}\n` +
      `ID da Conta: ${user!.id}\n\n` +
      `Aguardo informações para pagamento.`;

    const num = whatsapp.number.replace(/\D/g, "");
    const url = `https://wa.me/${num}?text=${encodeURIComponent(message)}`;
    window.open(url, "_blank", "noopener,noreferrer");
    toast.success("Solicitação enviada! Continue a conversa no WhatsApp.");
  };

  const onBuy = async (plan: Plan) => {
    if (!user) {
      toast.info("Faça login para comprar um plano.");
      navigate({ to: "/login" });
      return;
    }
    if (plan.code === "free") {
      toast.info("O plano Iniciante já é gratuito.");
      return;
    }
    if (isTwa && PLAN_TO_SKU[plan.code]) {
      await onBuyAndroid(plan);
    } else {
      await onBuyWhatsapp(plan);
    }
  };

  return (
    <div className="px-4 py-8 max-w-6xl mx-auto pb-20">
      <div className="text-center mb-10">
        <h1 className="text-4xl font-display font-black tracking-tight">
          Planos <span className="text-primary">Premium</span>
        </h1>
        <p className="mt-3 text-muted-foreground max-w-xl mx-auto">
          Cada produto publicado consome 1 slot. Quanto maior seu plano, mais visibilidade e prioridade no feed.
        </p>
      </div>

      {user && sub && currentPlan && (
        <div className="mb-8 mx-auto max-w-md rounded-2xl border-2 border-primary/30 bg-primary/5 p-5 text-center">
          <p className="text-xs font-bold uppercase tracking-wider text-muted-foreground">Seu plano atual</p>
          <p className="mt-1 text-2xl font-display font-bold">{currentPlan.name}</p>
          <p className="mt-2 text-sm">
            <span className="font-bold text-primary">{slotsLeft}</span> de{" "}
            <span className="font-bold">{sub.slots_total}</span> slots disponíveis
          </p>
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
        {plans.map((p) => {
          const visual = TIER_VISUAL[p.tier] || TIER_VISUAL[0];
          const Icon = visual.icon;
          const isCurrent = sub?.plan_id === p.id;
          const isPopular = p.tier === 2;

          return (
            <div
              key={p.id}
              className={`relative rounded-3xl border-2 ${visual.border} bg-gradient-to-br ${visual.gradient} p-6 flex flex-col transition-all hover:shadow-xl ${
                isPopular ? "scale-[1.02] shadow-lg" : ""
              }`}
            >
              {isPopular && (
                <div className="absolute -top-3 left-1/2 -translate-x-1/2 px-3 py-1 rounded-full bg-gradient-to-r from-orange-500 to-pink-500 text-white text-[10px] font-bold uppercase tracking-wider shadow-md">
                  Mais Popular
                </div>
              )}
              {isCurrent && (
                <div className="absolute -top-3 right-4 px-3 py-1 rounded-full bg-green-500 text-white text-[10px] font-bold uppercase tracking-wider shadow-md">
                  Ativo
                </div>
              )}

              <div className="flex items-center gap-2 mb-3">
                <div className={`h-10 w-10 rounded-xl flex items-center justify-center ${p.tier >= 2 ? "bg-primary text-primary-foreground" : "bg-card border border-border"}`}>
                  <Icon className={`h-5 w-5 ${p.tier >= 2 ? "" : "text-primary"}`} />
                </div>
                <h3 className="font-display font-bold text-xl text-foreground">{p.name}</h3>
              </div>

              <div className="mb-4">
                <span className="text-3xl font-display font-black text-foreground">
                  {p.price_brl > 0 ? `R$ ${p.price_brl.toFixed(2).replace(".", ",")}` : "Grátis"}
                </span>
              </div>

              <div className="mb-4 p-3 rounded-xl bg-card/80 dark:bg-card/40 border border-border/60 backdrop-blur">
                <p className="text-xs uppercase tracking-wider font-bold text-muted-foreground">Slots</p>
                <p className="text-2xl font-bold text-primary">{p.slots}</p>
              </div>

              <ul className="space-y-2 mb-6 flex-1">
                {p.benefits.map((b, i) => (
                  <li key={i} className="flex items-start gap-2 text-sm text-foreground/90">
                    <Check className="h-4 w-4 shrink-0 text-success mt-0.5" />
                    <span>{b}</span>
                  </li>
                ))}
              </ul>

              {p.code === "free" ? (
                <Button disabled variant="outline" className="w-full rounded-full">
                  Plano gratuito
                </Button>
              ) : (
                <Button
                  onClick={() => onBuy(p)}
                  disabled={buying === p.id}
                  className={`w-full rounded-full font-bold ${
                    p.tier === 3
                      ? "bg-gradient-to-r from-yellow-500 to-orange-500 hover:from-yellow-600 hover:to-orange-600 text-white"
                      : ""
                  }`}
                >
                  {isTwa && PLAN_TO_SKU[p.code] ? (
                    <><Smartphone className="h-4 w-4 mr-2" />{buying === p.id ? "Processando..." : "Assinar via Google Play"}</>
                  ) : (
                    <><MessageCircle className="h-4 w-4 mr-2" />Comprar Plano</>
                  )}
                </Button>
              )}
            </div>
          );
        })}
      </div>

      <p className="mt-10 text-center text-xs text-muted-foreground max-w-lg mx-auto">
        {isTwa
          ? "Pagamento processado pelo Google Play. A ativação é automática após a confirmação."
          : 'Após clicar em "Comprar Plano", você será redirecionado para o WhatsApp do administrador para combinar o pagamento. A ativação é manual e geralmente leva poucas horas.'}
      </p>
    </div>
  );
}
