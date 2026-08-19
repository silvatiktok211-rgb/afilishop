import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription, type Plan } from "@/hooks/useSubscription";
import { Button } from "@/components/ui/button";
import {
  ArrowLeft,
  ArrowUpRight,
  BadgeCheck,
  CalendarDays,
  Check,
  Crown,
  Info,
  Smartphone,
  Sparkles,
} from "lucide-react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { activatePlayBillingPurchase } from "@/lib/srv/play-billing.functions";
import { isAndroidTWA, PLAN_TO_SKU, purchaseSku } from "@/lib/play-billing";
import { PlanDetailDialog } from "@/components/PlanDetailDialog";
import { VipAssistant } from "@/components/vip/VipAssistant";
import { useVip } from "@/hooks/useVip";
import {
  buildPlanComparisonRows,
  getFeaturesForTier,
  PLAN_META,
} from "@/lib/entitlements";

export const Route = createFileRoute("/_app/planos")({
  head: () => ({
    meta: [
      { title: "VIP — AfiliShop" },
      {
        name: "description",
        content: "Seja um afiliado VIP e ganhe muito mais.",
      },
    ],
  }),
  component: PlanosPage,
});

function formatExpiry(value: string | null | undefined) {
  if (!value) return "Sem vencimento";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Vencimento indisponível";
  return date.toLocaleDateString("pt-BR", {
    day: "2-digit",
    month: "long",
    year: "numeric",
  });
}

function PlanosPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const {
    sub,
    plan: currentPlan,
    slotsLeft,
    loading: subscriptionLoading,
    reload,
  } = useSubscription();
  const { isVip, loading: vipLoading } = useVip();

  const [plans, setPlans] = useState<Plan[]>([]);
  const [planFeatures, setPlanFeatures] = useState<
    Array<{
      key: string;
      name: string;
      min_tier: number;
      limit_value: number | null;
      limit_period: string | null;
    }>
  >([]);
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
        if (data) {
          setPlans(
            data.map((p: any) => ({
              ...p,
              benefits: p.benefits || [],
            })),
          );
        }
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
        await reload();
        window.dispatchEvent(new CustomEvent("afilishop:subscription-changed"));
        toast.success(`Plano ${res.planName || plan.name} ativado! Benefícios liberados.`);
      } else {
        toast.error("Não foi possível ativar o plano.");
      }
    } catch (error: any) {
      toast.error(error?.message || "Erro no pagamento.");
    } finally {
      setBuying(null);
    }
  };

  const onBuyWhatsapp = async (plan: Plan) => {
    if (!whatsapp.enabled || !whatsapp.number) {
      return toast.error("WhatsApp do administrador não configurado.");
    }

    const { error } = await supabase.from("plan_purchase_requests").insert({
      user_id: user!.id,
      plan_id: plan.id,
    });
    if (error) return toast.error("Não foi possível registrar a solicitação.");

    const currentLabel = currentPlan?.name
      ? `\nPlano atual: ${currentPlan.name}`
      : "";
    const message =
      `Olá, quero ${currentPlan ? "fazer upgrade para" : "ativar"} o plano ${plan.name.toUpperCase()} no AfiliShop.\n` +
      `Valor: R$ ${plan.price_brl.toFixed(2).replace(".", ",")}` +
      `${currentLabel}\nEmail: ${user!.email}\nID: ${user!.id}`;
    const num = whatsapp.number.replace(/\D/g, "");

    window.open(
      `https://wa.me/${num}?text=${encodeURIComponent(message)}`,
      "_blank",
      "noopener,noreferrer",
    );
    toast.success("Solicitação registrada. O plano será atualizado após a confirmação do pagamento.");
  };

  const onBuy = async (plan: Plan) => {
    if (!user) {
      toast.info("Faça login.");
      return navigate({ to: "/login" });
    }
    if (plan.code === "free") return toast.info("Plano gratuito.");

    if (isTwa && PLAN_TO_SKU[plan.code]) {
      await onBuyAndroid(plan);
    } else {
      await onBuyWhatsapp(plan);
    }
  };

  const paidPlans = useMemo(
    () => plans.filter((plan) => plan.code !== "free"),
    [plans],
  );
  const comparisonRows = useMemo(
    () => buildPlanComparisonRows(plans, planFeatures),
    [plans, planFeatures],
  );
  const currentFeatures = useMemo(
    () => (currentPlan ? getFeaturesForTier(currentPlan.tier, planFeatures) : []),
    [currentPlan, planFeatures],
  );
  const upgradePlans = useMemo(
    () =>
      paidPlans.filter((plan) =>
        currentPlan ? plan.tier > currentPlan.tier : true,
      ),
    [currentPlan, paidPlans],
  );

  const loading = vipLoading || subscriptionLoading;

  if (loading) {
    return (
      <div className="min-h-screen bg-background pb-24" aria-busy="true" aria-live="polite">
        <VipTopBar onBack={() => navigate({ to: "/" })} />
        <div className="mx-auto max-w-xl space-y-4 px-4 py-6">
          <div className="h-36 animate-pulse rounded-3xl bg-muted" />
          <div className="h-24 animate-pulse rounded-2xl bg-muted" />
          <div className="h-56 animate-pulse rounded-2xl bg-muted" />
        </div>
      </div>
    );
  }

  if (isVip) {
    return (
      <div className="min-h-screen bg-background pb-24">
        <VipTopBar onBack={() => navigate({ to: "/" })} />

        <div className="mx-auto max-w-xl space-y-4 px-4 py-4">
          {currentPlan && sub ? (
            <>
              <section className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-zinc-950 via-zinc-900 to-orange-950 p-5 text-white shadow-xl">
                <div className="absolute -right-14 -top-14 h-40 w-40 rounded-full bg-orange-500/30 blur-3xl" />
                <div className="absolute -bottom-16 -left-10 h-36 w-36 rounded-full bg-amber-400/15 blur-3xl" />

                <div className="relative">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="mb-2 inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-white/10 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-white/90">
                        <BadgeCheck className="h-3.5 w-3.5 text-emerald-400" />
                        Plano ativo
                      </div>
                      <p className="text-xs font-semibold text-white/60">Seu plano atual</p>
                      <h2 className="mt-0.5 text-2xl font-black tracking-tight">
                        {currentPlan.name}
                      </h2>
                    </div>
                    <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-br from-orange-400 to-orange-600 shadow-lg shadow-orange-500/30">
                      <Crown className="h-6 w-6 text-white" />
                    </div>
                  </div>

                  <div className="mt-5 grid grid-cols-2 gap-2">
                    <div className="rounded-2xl border border-white/10 bg-white/5 p-3">
                      <div className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-wider text-white/50">
                        <CalendarDays className="h-3.5 w-3.5" /> Vencimento
                      </div>
                      <p className="mt-1 text-sm font-bold capitalize">
                        {formatExpiry(sub.expires_at)}
                      </p>
                    </div>
                    <div className="rounded-2xl border border-white/10 bg-white/5 p-3">
                      <div className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-wider text-white/50">
                        <Sparkles className="h-3.5 w-3.5" /> Produtos
                      </div>
                      <p className="mt-1 text-sm font-bold">
                        {slotsLeft} de {sub.slots_total} disponíveis
                      </p>
                    </div>
                  </div>
                </div>
              </section>

              <section className="rounded-2xl border bg-card p-4 shadow-sm">
                <div className="mb-3 flex items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-black">Seus benefícios ativos</p>
                    <p className="text-[11px] text-muted-foreground">
                      Liberados automaticamente pelo seu plano.
                    </p>
                  </div>
                  <span className="rounded-full bg-emerald-500/10 px-2.5 py-1 text-[10px] font-bold text-emerald-600">
                    ATIVOS
                  </span>
                </div>

                <div className="grid gap-2 sm:grid-cols-2">
                  <div className="flex items-start gap-2 rounded-xl bg-secondary/50 p-2.5">
                    <div className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-emerald-500/15">
                      <Check className="h-3 w-3 text-emerald-600" />
                    </div>
                    <span className="text-xs font-medium">
                      {currentPlan.slots} produtos ativos
                    </span>
                  </div>
                  {currentFeatures.map((feature) => (
                    <div key={feature.key} className="flex items-start gap-2 rounded-xl bg-secondary/50 p-2.5">
                      <div className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-emerald-500/15">
                        <Check className="h-3 w-3 text-emerald-600" />
                      </div>
                      <span className="text-xs font-medium">
                        {feature.name}
                        {feature.limit_value != null
                          ? ` · ${feature.limit_value}${
                              feature.limit_period === "day"
                                ? "/dia"
                                : feature.limit_period === "week"
                                  ? "/semana"
                                  : feature.limit_period === "month"
                                    ? "/mês"
                                    : ""
                            }`
                          : ""}
                      </span>
                    </div>
                  ))}
                </div>
              </section>
            </>
          ) : (
            <section className="rounded-2xl border border-primary/20 bg-primary/5 p-4">
              <p className="text-sm font-bold">Acesso VIP administrativo</p>
              <p className="mt-1 text-xs text-muted-foreground">
                Sua conta tem acesso privilegiado ao Assistente VIP.
              </p>
            </section>
          )}

          <VipAssistant />

          {currentPlan && upgradePlans.length > 0 && (
            <section className="rounded-3xl border bg-card p-4 shadow-sm">
              <div className="mb-4 flex items-start justify-between gap-3">
                <div>
                  <div className="inline-flex items-center gap-1.5 rounded-full bg-primary/10 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-primary">
                    <ArrowUpRight className="h-3.5 w-3.5" /> Upgrade
                  </div>
                  <h3 className="mt-2 text-lg font-black tracking-tight">
                    Quer liberar ainda mais?
                  </h3>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Compare os próximos níveis e escolha quando quiser evoluir.
                  </p>
                </div>
                <Crown className="h-8 w-8 shrink-0 text-amber-500" />
              </div>

              <div className="space-y-3">
                {upgradePlans.map((plan) => {
                  const features = getFeaturesForTier(plan.tier, planFeatures);
                  const newFeatures = features.filter(
                    (feature) => !currentFeatures.some((current) => current.key === feature.key),
                  );
                  return (
                    <div key={plan.id} className="rounded-2xl border border-primary/15 bg-gradient-to-br from-background to-primary/5 p-4">
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0 flex-1">
                          <p className="text-sm font-black">{plan.name}</p>
                          <p className="mt-0.5 text-[11px] text-muted-foreground">
                            {plan.slots} produtos · {PLAN_META[plan.tier]?.tagline}
                          </p>
                          <p className="mt-2 text-xl font-black text-primary">
                            R$ {Number(plan.price_brl).toFixed(2).replace(".", ",")}
                            <span className="text-[10px] font-semibold text-muted-foreground">/mês</span>
                          </p>
                          {newFeatures.length > 0 && (
                            <div className="mt-2 space-y-1">
                              {newFeatures.slice(0, 3).map((feature) => (
                                <p key={feature.key} className="flex items-center gap-1.5 text-[11px] font-medium">
                                  <Sparkles className="h-3 w-3 shrink-0 text-primary" />
                                  {feature.name}
                                </p>
                              ))}
                            </div>
                          )}
                        </div>
                        <Button
                          type="button"
                          onClick={() => setDetailPlan(plan)}
                          className="shrink-0 rounded-full px-4 text-xs font-bold"
                        >
                          Ver upgrade
                        </Button>
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}
        </div>

        <PlanDetailDialog
          plan={detailPlan}
          open={!!detailPlan}
          onOpenChange={(open) => !open && setDetailPlan(null)}
          onSubscribe={(plan) => {
            setDetailPlan(null);
            void onBuy(plan);
          }}
          isCurrent={sub?.plan_id === detailPlan?.id}
          loading={buying === detailPlan?.id}
          features={detailPlan ? getFeaturesForTier(detailPlan.tier, planFeatures) : []}
        />
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-background pb-24">
      <VipTopBar onBack={() => navigate({ to: "/" })} />

      <div className="mx-auto max-w-xl space-y-10 px-4 py-6">
        <section className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-orange-500 via-pink-500 to-purple-600 p-5 shadow-xl shadow-orange-500/20">
          <div className="absolute -right-10 -top-10 h-40 w-40 rounded-full bg-yellow-300/30 blur-3xl" />
          <div className="relative flex items-center gap-4">
            <div className="min-w-0 flex-1">
              <div className="mb-2 inline-flex items-center gap-1.5 rounded-full bg-white/15 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-white">
                <Sparkles className="h-3.5 w-3.5" /> AfiliShop VIP
              </div>
              <h2 className="text-xl font-black leading-tight tracking-tight text-white">
                Mais produtos, mais IA, mais alcance
              </h2>
              <p className="mt-1 text-xs leading-relaxed text-white/90">
                Escolha o nível que combina com o seu crescimento.
              </p>
              <button
                onClick={() => document.getElementById("plans")?.scrollIntoView({ behavior: "smooth" })}
                className="mt-3 inline-flex items-center rounded-full bg-white px-4 py-2 text-xs font-bold text-primary shadow-lg transition hover:scale-105"
              >
                Ver planos
              </button>
            </div>
            <Crown className="h-20 w-20 shrink-0 text-yellow-300 drop-shadow-[0_4px_12px_rgba(0,0,0,0.3)]" />
          </div>
        </section>

        <section id="plans" className="scroll-mt-20">
          <div className="mb-4">
            <h3 className="text-xl font-black tracking-tight">Escolha seu plano</h3>
            <p className="mt-0.5 text-xs text-muted-foreground">
              Os benefícios abaixo são controlados pelo catálogo do AfiliShop.
            </p>
          </div>

          <div className="space-y-4">
            {paidPlans.map((plan) => {
              const isPopular = plan.tier === 2;
              const meta = PLAN_META[plan.tier];
              const includedFeatures = getFeaturesForTier(plan.tier, planFeatures);

              return (
                <article
                  key={plan.id}
                  onClick={() => setDetailPlan(plan)}
                  className={`relative cursor-pointer rounded-2xl border bg-card p-4 transition-all hover:-translate-y-0.5 hover:shadow-lg ${
                    isPopular
                      ? "border-primary/50 shadow-lg shadow-orange-500/10"
                      : "border-border"
                  }`}
                >
                  {isPopular && (
                    <span className="absolute -top-2 right-4 rounded-full bg-primary px-2.5 py-0.5 text-[10px] font-bold text-white">
                      ⭐ Melhor custo-benefício
                    </span>
                  )}

                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-bold">
                        {plan.name}{plan.tier === 3 ? " 👑" : ""}
                      </p>
                      <p className="text-[11px] text-muted-foreground">{meta?.tagline}</p>
                      <p className="mt-1 text-2xl font-black">
                        R$ {Number(plan.price_brl).toFixed(2).replace(".", ",")}
                        <span className="text-xs font-medium text-muted-foreground">/mês</span>
                      </p>
                      <p className="mt-0.5 text-[11px] font-semibold text-muted-foreground">
                        Até {plan.slots} produtos ativos
                      </p>

                      <ul className="mt-2 space-y-1">
                        {includedFeatures.slice(0, 3).map((feature) => (
                          <li key={feature.key} className="flex items-start gap-1.5 text-xs">
                            <Check className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-500" />
                            <span>{feature.name}</span>
                          </li>
                        ))}
                      </ul>

                      <button
                        type="button"
                        onClick={(event) => {
                          event.stopPropagation();
                          setDetailPlan(plan);
                        }}
                        className="mt-2 inline-flex items-center gap-1 text-[11px] font-semibold text-primary hover:underline"
                      >
                        <Info className="h-3 w-3" /> Ver todos os benefícios
                      </button>
                    </div>

                    <Button
                      onClick={(event) => {
                        event.stopPropagation();
                        void onBuy(plan);
                      }}
                      disabled={buying === plan.id}
                      className="h-10 shrink-0 rounded-full px-5 font-bold shadow-md shadow-orange-500/20"
                    >
                      {isTwa && PLAN_TO_SKU[plan.code] && (
                        <Smartphone className="mr-1 h-4 w-4" />
                      )}
                      {buying === plan.id ? "..." : "Assinar"}
                    </Button>
                  </div>
                </article>
              );
            })}
          </div>

          <p className="mt-5 text-center text-[11px] text-muted-foreground">
            {isTwa
              ? "Compras no Android são verificadas antes da liberação dos benefícios."
              : "No site, a compra atual é registrada e confirmada pelo atendimento via WhatsApp."}
          </p>
        </section>

        <section className="border-t pt-8">
          <h3 className="text-xl font-black tracking-tight">Compare os planos</h3>
          <p className="mb-4 mt-1 text-xs text-muted-foreground">
            Veja lado a lado o que cada nível libera.
          </p>

          <div className="overflow-x-auto rounded-2xl border">
            <table className="w-full text-[11px]">
              <thead className="bg-muted/50">
                <tr>
                  <th className="px-3 py-2 text-left font-semibold">Recurso</th>
                  {[...plans]
                    .sort((a, b) => a.tier - b.tier)
                    .map((plan) => (
                      <th key={plan.id} className="px-2 py-2 font-semibold">
                        {plan.name}
                      </th>
                    ))}
                </tr>
              </thead>
              <tbody>
                {comparisonRows.map((row) => (
                  <tr key={row.label} className="border-t">
                    <td className="px-3 py-2 text-left">{row.label}</td>
                    {row.values.map((value, index) => (
                      <td key={index} className="px-2 py-2 text-center text-muted-foreground">
                        {value}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <PlanDetailDialog
        plan={detailPlan}
        open={!!detailPlan}
        onOpenChange={(open) => !open && setDetailPlan(null)}
        onSubscribe={(plan) => {
          setDetailPlan(null);
          void onBuy(plan);
        }}
        isCurrent={sub?.plan_id === detailPlan?.id}
        loading={buying === detailPlan?.id}
        features={detailPlan ? getFeaturesForTier(detailPlan.tier, planFeatures) : []}
      />
    </div>
  );
}

function VipTopBar({ onBack }: { onBack: () => void }) {
  return (
    <div className="sticky top-0 z-30 border-b bg-background/95 backdrop-blur-md">
      <div className="mx-auto flex h-14 max-w-xl items-center gap-3 px-4">
        <button
          type="button"
          onClick={onBack}
          className="flex h-9 w-9 items-center justify-center rounded-full transition hover:bg-secondary"
          aria-label="Voltar"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div className="flex items-center gap-2">
          <Crown className="h-5 w-5 text-primary" />
          <div>
            <h1 className="text-sm font-black leading-tight">VIP AfiliShop</h1>
            <p className="text-[10px] leading-tight text-muted-foreground">Plano, benefícios e Assistente IA</p>
          </div>
        </div>
      </div>
    </div>
  );
}
