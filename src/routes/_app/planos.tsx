import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription, type Plan } from "@/hooks/useSubscription";
import { Button } from "@/components/ui/button";
import {
  Check,
  Crown,
  Smartphone,
  ArrowLeft,
  Info,
} from "lucide-react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { activatePlayBillingPurchase } from "@/lib/srv/play-billing.functions";
import { isAndroidTWA, PLAN_TO_SKU, purchaseSku } from "@/lib/play-billing";
import { PlanDetailDialog } from "@/components/PlanDetailDialog";
import { VipAssistant } from "@/components/vip/VipAssistant";
import { useVip } from "@/hooks/useVip";
import { buildPlanComparisonRows, getFeaturesForTier, PLAN_META } from "@/lib/entitlements";

export const Route = createFileRoute("/_app/planos")({
  head: () => ({
    meta: [
      { title: "VIP — AfiliShop" },
      { name: "description", content: "Seja um afiliado VIP e ganhe muito mais." },
    ],
  }),
  component: PlanosPage,
});

function PlanosPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { sub, reload } = useSubscription();
  const [plans, setPlans] = useState<Plan[]>([]);
  const [planFeatures, setPlanFeatures] = useState<Array<{ key: string; name: string; min_tier: number; limit_value: number | null; limit_period: string | null }>>([]);
  const [whatsapp, setWhatsapp] = useState<{ number: string; enabled: boolean }>({
    number: "",
    enabled: true,
  });
  const [isTwa, setIsTwa] = useState(false);
  const [buying, setBuying] = useState<string | null>(null);
  const [detailPlan, setDetailPlan] = useState<Plan | null>(null);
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
      .from("plan_features")
      .select("key,name,min_tier,limit_value,limit_period")
      .eq("is_active", true)
      .order("sort_order")
      .then(({ data }) => setPlanFeatures((data || []) as any));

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
    if (!sku) return toast.error("Plano não disponível na Play Store.");
    try {
      setBuying(plan.id);
      const result = await purchaseSku(sku);
      if (!result) return toast.error("Compra cancelada.");
      const res: any = await activatePlay({
        data: { sku, purchaseToken: result.purchaseToken },
      });
      if (res?.ok) {
        toast.success(`Plano ${res.planName || plan.name} ativado!`);
        reload();
      } else toast.error("Não foi possível ativar o plano.");
    } catch (e: any) {
      toast.error(e?.message || "Erro no pagamento.");
    } finally {
      setBuying(null);
    }
  };

  const onBuyWhatsapp = async (plan: Plan) => {
    if (!whatsapp.enabled || !whatsapp.number)
      return toast.error("WhatsApp do administrador não configurado.");
    await supabase
      .from("plan_purchase_requests")
      .insert({ user_id: user!.id, plan_id: plan.id });
    const message =
      `Olá, quero ativar o plano ${plan.name.toUpperCase()} no AfiliShop.\n` +
      `Valor: R$ ${plan.price_brl.toFixed(2).replace(".", ",")}\n` +
      `Email: ${user!.email}\nID: ${user!.id}`;
    const num = whatsapp.number.replace(/\D/g, "");
    window.open(
      `https://wa.me/${num}?text=${encodeURIComponent(message)}`,
      "_blank",
      "noopener,noreferrer",
    );
    toast.success("Solicitação enviada!");
  };

  const onBuy = async (plan: Plan) => {
    if (!user) {
      toast.info("Faça login.");
      return navigate({ to: "/login" });
    }
    if (plan.code === "free") return toast.info("Plano gratuito.");
    if (isTwa && PLAN_TO_SKU[plan.code]) await onBuyAndroid(plan);
    else await onBuyWhatsapp(plan);
  };

  const paidPlans = plans.filter((p) => p.code !== "free");
  const popularPlan = paidPlans.find((p) => p.tier === 2) || paidPlans[0];
  const comparisonRows = buildPlanComparisonRows(plans, planFeatures);
  const { isVip, loading: vipLoading } = useVip();

  if (vipLoading) {
    return (
      <div className="min-h-screen bg-white pb-24" aria-busy="true" aria-live="polite">
        <div className="sticky top-0 z-30 bg-white/95 backdrop-blur-md border-b border-zinc-100">
          <div className="max-w-xl mx-auto px-4 h-14 flex items-center gap-3">
            <button
              onClick={() => navigate({ to: "/" })}
              className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-zinc-100"
              aria-label="Voltar"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="flex items-center gap-2">
              <Crown className="h-5 w-5 text-primary" />
              <h1 className="text-lg font-bold">VIP</h1>
            </div>
          </div>
        </div>
        <div className="max-w-xl mx-auto px-4 py-6 space-y-4">
          <div className="h-32 rounded-3xl bg-zinc-100 animate-pulse" />
          <div className="h-40 rounded-2xl bg-zinc-100 animate-pulse" />
          <div className="h-40 rounded-2xl bg-zinc-100 animate-pulse" />
          <p className="text-center text-sm text-muted-foreground">Carregando seu plano…</p>
        </div>
      </div>
    );
  }

  if (isVip) {
    return (
      <div className="min-h-screen bg-background pb-24">
        <div className="sticky top-0 z-30 bg-white/95 dark:bg-background/95 backdrop-blur-md border-b border-zinc-100 dark:border-border">
          <div className="max-w-xl mx-auto px-4 h-14 flex items-center gap-3">
            <button
              onClick={() => navigate({ to: "/" })}
              className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-zinc-100 dark:hover:bg-secondary"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="flex items-center gap-2">
              <Crown className="h-5 w-5 text-primary" />
              <h1 className="text-lg font-bold">VIP</h1>
            </div>
          </div>
        </div>
        <div className="max-w-xl mx-auto px-4 py-4">
          <VipAssistant />
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-white pb-24">
      {/* Top bar */}
      <div className="sticky top-0 z-30 bg-white/95 backdrop-blur-md border-b border-zinc-100">
        <div className="max-w-xl mx-auto px-4 h-14 flex items-center gap-3">
          <button
            onClick={() => navigate({ to: "/" })}
            className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-zinc-100"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <div className="flex items-center gap-2">
            <Crown className="h-5 w-5 text-primary" />
            <h1 className="text-lg font-bold">VIP</h1>
          </div>
        </div>
      </div>

      <div className="max-w-xl mx-auto px-4 py-6 space-y-12">
        {/* Hero banner */}
        <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-orange-500 via-pink-500 to-purple-600 p-5 shadow-xl shadow-orange-500/30">
          <div className="absolute -top-10 -right-10 h-40 w-40 rounded-full bg-yellow-300/30 blur-3xl" />
          <div className="relative flex items-center gap-4">
            <div className="flex-1 min-w-0">
              <h2 className="text-xl font-black text-white tracking-tight leading-tight">
                Seja um afiliado VIP
              </h2>
              <p className="text-xs text-white/90 mt-1 leading-snug">
                Tenha mais benefícios e ganhe ainda mais!
              </p>
              <button
                onClick={() => {
                  document.getElementById("plans")?.scrollIntoView({ behavior: "smooth" });
                }}
                className="mt-3 inline-flex items-center rounded-full bg-white text-primary text-xs font-bold px-4 py-2 shadow-lg hover:scale-105 transition"
              >
                Ver planos
              </button>
            </div>
            <div className="relative shrink-0">
              <Crown className="h-20 w-20 text-yellow-300 drop-shadow-[0_4px_12px_rgba(0,0,0,0.3)]" />
            </div>
          </div>
        </div>

        {/* Plans */}
        <div id="plans" className="scroll-mt-20">
          <div className="mb-4">
            <h3 className="text-xl font-black tracking-tight">Planos</h3>
            <p className="text-xs text-muted-foreground mt-0.5">
              Escolha o plano ideal para o seu volume de produtos.
            </p>
          </div>
          <div className="space-y-4">

            {paidPlans.map((p) => {
              const isPopular = p.tier === 2;
              const isCurrent = sub?.plan_id === p.id;
              const meta = PLAN_META[p.tier];
              const monthly = p.price_brl;
              const includedFeatures = getFeaturesForTier(p.tier, planFeatures);
              return (
                <div
                  key={p.id}
                  onClick={() => setDetailPlan(p)}
                  className={`relative rounded-2xl border bg-white p-4 cursor-pointer transition-all hover:-translate-y-0.5 hover:shadow-lg ${
                    isPopular
                      ? "border-primary/50 shadow-lg shadow-orange-500/10"
                      : "border-zinc-200"
                  }`}
                >
                  {isPopular && (
                    <span className="absolute -top-2 right-4 rounded-full bg-primary text-white text-[10px] font-bold px-2.5 py-0.5">
                      ⭐ Melhor custo-benefício
                    </span>
                  )}
                  {isCurrent && (
                    <span className="absolute -top-2 left-4 rounded-full bg-emerald-500 text-white text-[10px] font-bold px-2.5 py-0.5">
                      Ativo
                    </span>
                  )}
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex-1 min-w-0">
                      <p className="text-sm font-bold text-zinc-800">
                        {p.name}
                        {p.tier === 3 && " 👑"}
                      </p>
                      <p className="text-[11px] text-zinc-500">{meta?.tagline}</p>
                      <p className="text-2xl font-black mt-1">
                        R$ {monthly.toFixed(2).replace(".", ",")}
                        <span className="text-xs font-medium text-zinc-500">/mês</span>
                      </p>
                      <p className="text-[11px] font-semibold text-zinc-600 mt-0.5">
                        Até {p.slots} produtos ativos
                      </p>
                      <ul className="mt-2 space-y-1">
                        {includedFeatures.slice(0, 3).map((feature) => (
                          <li key={feature.key} className="flex items-start gap-1.5 text-xs text-zinc-700">
                            <Check className="h-3.5 w-3.5 text-emerald-500 mt-0.5 shrink-0" />
                            <span>{feature.name}</span>
                          </li>
                        ))}
                      </ul>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setDetailPlan(p);
                        }}
                        className="mt-2 inline-flex items-center gap-1 text-[11px] font-semibold text-primary hover:underline"
                      >
                        <Info className="h-3 w-3" /> Ver detalhes
                      </button>
                    </div>
                    <Button
                      onClick={(e) => {
                        e.stopPropagation();
                        onBuy(p);
                      }}
                      disabled={buying === p.id || isCurrent}
                      className="shrink-0 rounded-full bg-primary hover:bg-orange-600 text-white font-bold h-10 px-5 shadow-md shadow-orange-500/30"
                    >
                      {isCurrent ? (
                        "Ativo"
                      ) : isTwa && PLAN_TO_SKU[p.code] ? (
                        <>
                          <Smartphone className="h-4 w-4 mr-1" />
                          {buying === p.id ? "..." : "Assinar"}
                        </>
                      ) : (
                        "Assinar"
                      )}
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
          <p className="mt-6 text-center text-[11px] text-muted-foreground">
            {isTwa
              ? "Pagamento processado pelo Google Play."
              : "Pagamento via WhatsApp com o administrador."}
          </p>
        </div>

        {/* Comparação de benefícios */}
        <div className="pt-2 border-t border-zinc-100">
          <h3 className="text-xl font-black tracking-tight mt-8 mb-1">Compare os planos</h3>
          <p className="text-xs text-muted-foreground mb-4">
            Veja lado a lado o que cada plano libera.
          </p>

          <div className="overflow-x-auto rounded-2xl border border-zinc-200">
            <table className="w-full text-[11px]">
              <thead className="bg-zinc-50">
                <tr className="text-zinc-600">
                  <th className="text-left font-semibold px-3 py-2">Recurso</th>
                  {[...plans].sort((a, b) => a.tier - b.tier).map((plan) => (
                    <th key={plan.id} className={`font-semibold px-2 py-2 ${plan.tier === 2 ? "text-primary" : ""}`}>
                      {plan.name}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {comparisonRows.map((row) => (
                  <tr key={row.label} className="border-t border-zinc-100">
                    <td className="px-3 py-2 text-left text-zinc-700">{row.label}</td>
                    {row.values.map((v, i) => (
                      <td
                        key={i}
                        className={`px-2 py-2 text-center ${
                          i === 2 ? "font-semibold text-primary" : "text-zinc-600"
                        }`}
                      >
                        {v}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="mt-2 text-[10px] text-muted-foreground">
            Todos os recursos listados são verificados pelo servidor de acordo com o seu plano
            ativo.
          </p>
        </div>

      </div>

      <PlanDetailDialog
        plan={detailPlan}
        open={!!detailPlan}
        onOpenChange={(v) => !v && setDetailPlan(null)}
        onSubscribe={(p) => {
          setDetailPlan(null);
          onBuy(p);
        }}
        isCurrent={sub?.plan_id === detailPlan?.id}
        loading={buying === detailPlan?.id}
        features={detailPlan ? getFeaturesForTier(detailPlan.tier, planFeatures) : []}
      />
    </div>
  );
}
