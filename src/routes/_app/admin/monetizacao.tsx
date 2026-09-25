import { createFileRoute } from "@tanstack/react-router";
import {
  BarChart3,
  Bell,
  Bot,
  CalendarDays,
  Check,
  CircleDollarSign,
  Coins,
  Crown,
  FileText,
  Gift,
  LayoutDashboard,
  Megaphone,
  RefreshCw,
  Search,
  Settings,
  ShoppingBag,
  SlidersHorizontal,
  Store,
  TicketPercent,
  TrendingUp,
  UserRound,
  Users,
  WalletCards,
} from "lucide-react";
import { useEffect, useMemo, useState, type ReactNode } from "react";
import {
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
} from "recharts";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";

export const Route = createFileRoute("/_app/admin/monetizacao")({
  component: AdminMonetizacao,
});

type Plan = {
  id: string;
  code: string;
  name: string;
  tier: number;
  slots: number;
  price_brl: number;
  duration_days: number | null;
  is_active: boolean;
};

type RevenueSource = "vip" | "extras" | "commercial" | "ads";

type RevenueSnapshot = {
  vip: number;
  extras: number;
  commercial: number;
  ads: number;
};

type RevenueComparison = {
  current: RevenueSnapshot;
  previous: RevenueSnapshot;
};

type MoneyTransaction = {
  id: string;
  source: RevenueSource;
  label: string;
  amount: number;
  status: string;
  createdAt: string;
};

type Campaign = {
  id: string;
  title: string;
  status: string;
  budget: number;
  spent: number;
  qualifiedViews: number;
  clicks: number;
  conversions: number;
  createdAt: string;
};

type PricingKey =
  | "premium_extra_slot_price"
  | "vip_extra_search_price"
  | "commercial_monthly_price"
  | "commercial_base_slots"
  | "commercial_extra_slot_price"
  | "commercial_qualified_view_price"
  | "commercial_min_campaign_budget"
  | "video_watch_reward_points"
  | "video_watch_daily_cap";

type PricingDraft = Record<PricingKey, string>;

const PRICING_DEFAULTS: PricingDraft = {
  premium_extra_slot_price: "4.90",
  vip_extra_search_price: "3.00",
  commercial_monthly_price: "19.90",
  commercial_base_slots: "3",
  commercial_extra_slot_price: "4.90",
  commercial_qualified_view_price: "0.02",
  commercial_min_campaign_budget: "10.00",
  video_watch_reward_points: "1",
  video_watch_daily_cap: "20",
};

const MONEY_KEYS = new Set<PricingKey>([
  "premium_extra_slot_price",
  "vip_extra_search_price",
  "commercial_monthly_price",
  "commercial_extra_slot_price",
  "commercial_qualified_view_price",
  "commercial_min_campaign_budget",
]);

const brl = (value: number) =>
  new Intl.NumberFormat("pt-BR", {
    style: "currency",
    currency: "BRL",
  }).format(Number.isFinite(value) ? value : 0);

const number = (value: unknown, fallback = 0) => {
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (typeof value === "string") {
    const parsed = Number(value.replace(",", "."));
    return Number.isFinite(parsed) ? parsed : fallback;
  }
  if (value && typeof value === "object" && "value" in value) {
    return number((value as { value?: unknown }).value, fallback);
  }
  return fallback;
};

const toDateInput = (value: Date) => {
  const year = value.getFullYear();
  const month = String(value.getMonth() + 1).padStart(2, "0");
  const day = String(value.getDate()).padStart(2, "0");
  return [year, month, day].join("-");
};

const startOfDay = (isoDate: string) => new Date(isoDate + "T00:00:00");
const endOfDay = (isoDate: string) => new Date(isoDate + "T23:59:59.999");

const deltaPercent = (current: number, previous: number) => {
  if (previous <= 0) return current > 0 ? 100 : 0;
  return ((current - previous) / previous) * 100;
};

const sourceLabel: Record<RevenueSource, string> = {
  vip: "Planos VIP",
  extras: "Extras VIP",
  commercial: "Conta comercial",
  ads: "Anúncios",
};

const sourceAccent: Record<RevenueSource, string> = {
  vip: "#ff7a00",
  extras: "#9b5cff",
  commercial: "#f0a63a",
  ads: "#2f8cff",
};

function AdminMonetizacao() {
  const { isAdmin } = useAuth();
  const now = useMemo(() => new Date(), []);
  const initialStart = useMemo(() => {
    const d = new Date(now);
    d.setDate(d.getDate() - 29);
    return toDateInput(d);
  }, [now]);
  const initialEnd = useMemo(() => toDateInput(now), [now]);

  const [startDate, setStartDate] = useState(initialStart);
  const [endDate, setEndDate] = useState(initialEnd);
  const [plans, setPlans] = useState<Plan[]>([]);
  const [pricing, setPricing] = useState<PricingDraft>(PRICING_DEFAULTS);
  const [revenue, setRevenue] = useState<RevenueComparison>({
    current: { vip: 0, extras: 0, commercial: 0, ads: 0 },
    previous: { vip: 0, extras: 0, commercial: 0, ads: 0 },
  });
  const [transactions, setTransactions] = useState<MoneyTransaction[]>([]);
  const [campaigns, setCampaigns] = useState<Campaign[]>([]);
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [searchText, setSearchText] = useState("");

  const loadDashboard = async () => {
    if (!isAdmin) return;
    setLoading(true);
    try {
      const currentStart = startOfDay(startDate);
      const currentEnd = endOfDay(endDate);
      if (currentEnd < currentStart) {
        throw new Error("O fim do período não pode ser anterior ao início.");
      }
      const span = currentEnd.getTime() - currentStart.getTime() + 1;
      const previousStart = new Date(currentStart.getTime() - span);
      const previousEnd = new Date(currentStart.getTime() - 1);
      const queryStart = previousStart.toISOString();
      const queryEnd = currentEnd.toISOString();

      const db = supabase as any;
      const [
        plansResult,
        settingsResult,
        subscriptionResult,
        manualPlansResult,
        slotResult,
        extraSearchResult,
        commercialTxResult,
        campaignResult,
      ] = await Promise.all([
        supabase
          .from("subscription_plans")
          .select("id,code,name,tier,slots,price_brl,duration_days,is_active")
          .order("tier", { ascending: true }),
        supabase
          .from("site_settings")
          .select("key,value")
          .in("key", Object.keys(PRICING_DEFAULTS)),
        supabase
          .from("subscription_transactions")
          .select("id,plan_id,amount_brl,status,provider,created_at")
          .gte("created_at", queryStart)
          .lte("created_at", queryEnd)
          .order("created_at", { ascending: false })
          .limit(5000),
        db
          .from("plan_purchase_requests")
          .select("id,plan_id,status,created_at,resolved_at,amount_brl")
          .eq("status", "approved")
          .gte("created_at", queryStart)
          .lte("created_at", queryEnd)
          .order("created_at", { ascending: false })
          .limit(5000),
        supabase
          .from("extra_slot_requests")
          .select("id,total_brl,status,created_at,qty")
          .eq("status", "paid")
          .gte("created_at", queryStart)
          .lte("created_at", queryEnd)
          .order("created_at", { ascending: false })
          .limit(5000),
        supabase
          .from("vip_extra_search_purchases")
          .select("id,total_brl,status,created_at,quantity")
          .eq("status", "approved")
          .gte("created_at", queryStart)
          .lte("created_at", queryEnd)
          .order("created_at", { ascending: false })
          .limit(5000),
        db
          .from("commercial_ad_transactions")
          .select("id,kind,amount_brl,status,description,created_at")
          .in("status", ["paid", "settled"])
          .gte("created_at", queryStart)
          .lte("created_at", queryEnd)
          .order("created_at", { ascending: false })
          .limit(5000),
        db
          .from("commercial_ad_campaigns")
          .select("id,title,status,budget_brl,spent_brl,qualified_views,clicks,conversions,created_at")
          .order("created_at", { ascending: false })
          .limit(8),
      ]);

      if (plansResult.error) throw plansResult.error;
      if (settingsResult.error) throw settingsResult.error;
      if (subscriptionResult.error) throw subscriptionResult.error;
      if (slotResult.error) throw slotResult.error;
      if (extraSearchResult.error) throw extraSearchResult.error;

      const loadedPlans = (plansResult.data || []) as Plan[];
      setPlans(loadedPlans);
      const planById = new Map(loadedPlans.map((plan) => [plan.id, plan]));

      const nextPricing = { ...PRICING_DEFAULTS };
      for (const row of settingsResult.data || []) {
        const key = row.key as PricingKey;
        if (!(key in nextPricing)) continue;
        const fallback = number(PRICING_DEFAULTS[key]);
        const configured = number(row.value, fallback);
        nextPricing[key] = MONEY_KEYS.has(key)
          ? configured.toFixed(key === "commercial_qualified_view_price" ? 3 : 2)
          : String(Math.round(configured));
      }
      setPricing(nextPricing);

      const current: RevenueSnapshot = { vip: 0, extras: 0, commercial: 0, ads: 0 };
      const previous: RevenueSnapshot = { vip: 0, extras: 0, commercial: 0, ads: 0 };
      const recent: MoneyTransaction[] = [];

      const bucketFor = (createdAt: string) => {
        const when = new Date(createdAt).getTime();
        if (when >= currentStart.getTime() && when <= currentEnd.getTime()) return current;
        if (when >= previousStart.getTime() && when <= previousEnd.getTime()) return previous;
        return null;
      };

      const subscriptionStatuses = new Set(["active", "expired", "cancelled", "paid", "approved", "completed"]);
      for (const row of subscriptionResult.data || []) {
        if (!subscriptionStatuses.has(String(row.status || "").toLowerCase())) continue;
        const amount = number(row.amount_brl);
        if (amount <= 0) continue;
        const target = bucketFor(row.created_at);
        if (target) target.vip += amount;
        if (new Date(row.created_at) >= currentStart) {
          recent.push({
            id: "sub-" + row.id,
            source: "vip",
            label: "Plano " + (planById.get(row.plan_id)?.name || "VIP"),
            amount,
            status: String(row.status || "pago"),
            createdAt: row.created_at,
          });
        }
      }

      if (!manualPlansResult.error) {
        for (const row of manualPlansResult.data || []) {
          const plan = planById.get(row.plan_id);
          const amount = number(row.amount_brl, number(plan?.price_brl));
          if (amount <= 0) continue;
          const target = bucketFor(row.created_at);
          if (target) target.vip += amount;
          if (new Date(row.created_at) >= currentStart) {
            recent.push({
              id: "manual-" + row.id,
              source: "vip",
              label: "Plano " + (plan?.name || "VIP") + " • manual",
              amount,
              status: "approved",
              createdAt: row.resolved_at || row.created_at,
            });
          }
        }
      }

      for (const row of slotResult.data || []) {
        const amount = number(row.total_brl);
        if (amount <= 0) continue;
        const target = bucketFor(row.created_at);
        if (target) target.extras += amount;
        if (new Date(row.created_at) >= currentStart) {
          recent.push({
            id: "slot-" + row.id,
            source: "extras",
            label: String(row.qty || 1) + " slot(s) adicional(is)",
            amount,
            status: String(row.status || "paid"),
            createdAt: row.created_at,
          });
        }
      }

      for (const row of extraSearchResult.data || []) {
        const amount = number(row.total_brl);
        if (amount <= 0) continue;
        const target = bucketFor(row.created_at);
        if (target) target.extras += amount;
        if (new Date(row.created_at) >= currentStart) {
          recent.push({
            id: "ai-" + row.id,
            source: "extras",
            label: String(row.quantity || 1) + " busca(s) extra(s) IA",
            amount,
            status: String(row.status || "approved"),
            createdAt: row.created_at,
          });
        }
      }

      if (!commercialTxResult.error) {
        for (const row of commercialTxResult.data || []) {
          const amount = Math.abs(number(row.amount_brl));
          if (amount <= 0) continue;
          const kind = String(row.kind || "");
          const source: RevenueSource =
            kind === "commercial_subscription" || kind === "commercial_slot"
              ? "commercial"
              : "ads";
          const target = bucketFor(row.created_at);
          if (target) target[source] += amount;
          if (new Date(row.created_at) >= currentStart) {
            recent.push({
              id: "commercial-" + row.id,
              source,
              label: row.description || (source === "commercial" ? "Conta comercial" : "Saldo de anúncios"),
              amount,
              status: String(row.status || "paid"),
              createdAt: row.created_at,
            });
          }
        }
      }

      setRevenue({ current, previous });
      setTransactions(
        recent
          .sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime())
          .slice(0, 8),
      );

      if (!campaignResult.error) {
        setCampaigns(
          (campaignResult.data || []).map((row: any) => ({
            id: row.id,
            title: row.title || "Campanha",
            status: row.status || "draft",
            budget: number(row.budget_brl),
            spent: number(row.spent_brl),
            qualifiedViews: number(row.qualified_views),
            clicks: number(row.clicks),
            conversions: number(row.conversions),
            createdAt: row.created_at,
          })),
        );
      } else {
        setCampaigns([]);
      }
    } catch (error: any) {
      console.error("[AdminMonetizacao] load failed", error);
      toast.error(error?.message || "Não foi possível carregar a monetização.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadDashboard();
  }, [isAdmin, startDate, endDate]);

  const updatePricingDraft = (key: PricingKey, value: string) => {
    const clean = MONEY_KEYS.has(key)
      ? value.replace(/[^0-9,.-]/g, "")
      : value.replace(/\D/g, "");
    setPricing((current) => ({ ...current, [key]: clean }));
  };

  const saveSetting = async (key: PricingKey) => {
    const raw = pricing[key].trim().replace(",", ".");
    const parsed = Number(raw);
    const integer = !MONEY_KEYS.has(key);
    if (!Number.isFinite(parsed) || parsed < 0 || (integer && !Number.isInteger(parsed))) {
      toast.error("Informe um valor válido.");
      return;
    }
    if (
      (key === "commercial_base_slots" || key === "video_watch_reward_points" || key === "video_watch_daily_cap") &&
      parsed < 1
    ) {
      toast.error("Esse valor precisa ser pelo menos 1.");
      return;
    }
    setSavingKey(key);
    const { error } = await supabase
      .from("site_settings")
      .upsert(
        {
          key,
          value: integer ? Math.round(parsed) : parsed,
          updated_at: new Date().toISOString(),
        },
        { onConflict: "key" },
      );
    setSavingKey(null);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Valor atualizado no AfiliShop.");
    await loadDashboard();
  };

  const savePlan = async (plan: Plan) => {
    setSavingKey("plan-" + plan.id);
    const { error } = await supabase
      .from("subscription_plans")
      .update({
        price_brl: plan.price_brl,
        slots: plan.slots,
        duration_days: plan.duration_days,
        is_active: plan.is_active,
      })
      .eq("id", plan.id);
    setSavingKey(null);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Plano atualizado.");
    await loadDashboard();
  };

  if (!isAdmin) {
    return (
      <div className="mx-auto max-w-xl px-4 py-16 text-center">
        <h1 className="text-2xl font-black">Acesso restrito</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          Este painel é exclusivo para a conta administradora.
        </p>
      </div>
    );
  }

  const totalCurrent =
    revenue.current.vip + revenue.current.extras + revenue.current.commercial + revenue.current.ads;
  const totalPrevious =
    revenue.previous.vip + revenue.previous.extras + revenue.previous.commercial + revenue.previous.ads;
  const pieData = (Object.keys(sourceLabel) as RevenueSource[])
    .map((source) => ({
      source,
      name: sourceLabel[source],
      value: revenue.current[source],
    }))
    .filter((item) => item.value > 0);

  const normalizedSearch = searchText.trim().toLowerCase();
  const visibleCampaigns = normalizedSearch
    ? campaigns.filter((campaign) =>
        [campaign.title, campaign.status].some((value) =>
          value.toLowerCase().includes(normalizedSearch),
        ),
      )
    : campaigns;
  const visibleTransactions = normalizedSearch
    ? transactions.filter((item) =>
        [item.label, item.status, sourceLabel[item.source]].some((value) =>
          value.toLowerCase().includes(normalizedSearch),
        ),
      )
    : transactions;

  return (
    <div className="min-h-screen bg-[#07090d] text-white">
      <div className="mx-auto grid min-h-screen w-full max-w-[1800px] xl:grid-cols-[248px_minmax(0,1fr)]">
        <aside className="hidden min-h-screen border-r border-white/10 bg-[#090b0f] xl:block">
          <div className="sticky top-0 flex h-screen flex-col overflow-y-auto px-3 py-5">
            <div className="mb-5 flex items-center gap-3 px-3">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-orange-500 text-black">
                <TrendingUp className="h-5 w-5" strokeWidth={3} />
              </div>
              <div>
                <div className="text-xl font-black tracking-tight">AfiliShop</div>
                <div className="mt-0.5 inline-flex rounded border border-orange-500/70 px-1.5 py-0.5 text-[9px] font-black text-orange-400">
                  ADM
                </div>
              </div>
            </div>

            <SideLink href="/admin" icon={<LayoutDashboard />} label="Visão geral" />
            <SideLink href="/admin/usuarios" icon={<Users />} label="Usuários" />
            <SideLink href="/admin/conteudo" icon={<FileText />} label="Conteúdo" />
            <SideLink href="/admin" icon={<ShoppingBag />} label="Produtos" />
            <SideButton target="campanhas" icon={<Megaphone />} label="Anúncios" />
            <SideButton target="topo-monetizacao" icon={<CircleDollarSign />} label="Monetização" active />
            <div className="my-2 h-px bg-white/8" />
            <SideButton target="planos-vip" icon={<Crown />} label="Planos VIP" />
            <SideButton target="conta-comercial" icon={<Store />} label="Conta comercial" />
            <SideButton target="precos-anuncios" icon={<WalletCards />} label="Slots e anúncios" />
            <SideButton target="transacoes" icon={<WalletCards />} label="Carteira e transações" />
            <SideButton target="recompensas" icon={<Coins />} label="Moedas e recompensas" />
            <SideButton target="campanhas" icon={<TicketPercent />} label="Cupons e promoções" />
            <SideButton target="relatorios" icon={<BarChart3 />} label="Relatórios financeiros" />
            <div className="my-2 h-px bg-white/8" />
            <SideLink href="/admin/videos-metricas" icon={<SlidersHorizontal />} label="Moderação" />
            <SideLink href="/admin/notificacoes" icon={<Bell />} label="Notificações" />
            <SideLink href="/admin/configuracoes" icon={<Settings />} label="Configurações" />

            <div className="mt-auto rounded-2xl border border-white/10 bg-white/[0.03] p-3">
              <div className="flex items-center gap-3">
                <div className="flex h-10 w-10 items-center justify-center rounded-full bg-white/10">
                  <UserRound className="h-5 w-5 text-white/80" />
                </div>
                <div>
                  <div className="text-sm font-bold">Administrador</div>
                  <div className="text-[11px] text-white/45">Super Admin</div>
                </div>
              </div>
            </div>
          </div>
        </aside>

        <main className="min-w-0">
          <div className="sticky top-0 z-30 flex h-16 items-center gap-3 border-b border-white/10 bg-[#090c10]/95 px-3 backdrop-blur sm:px-5 xl:px-6">
            <div className="relative min-w-0 flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-white/35" />
              <Input
                value={searchText}
                onChange={(event) => setSearchText(event.target.value)}
                placeholder="Buscar usuários, pedidos, campanhas..."
                className="h-10 max-w-[620px] rounded-xl border-white/10 bg-[#151a20] pl-10 text-sm text-white placeholder:text-white/35"
              />
            </div>
            <a
              href="/admin/notificacoes"
              className="flex h-10 w-10 items-center justify-center rounded-full border border-white/10 bg-white/[0.03] text-white/70 hover:bg-white/8 hover:text-white"
              aria-label="Notificações"
            >
              <Bell className="h-4 w-4" />
            </a>
            <a
              href="/admin/configuracoes"
              className="flex h-10 w-10 items-center justify-center rounded-full border border-white/10 bg-white/[0.03] text-white/70 hover:bg-white/8 hover:text-white"
              aria-label="Configurações"
            >
              <Settings className="h-4 w-4" />
            </a>
            <div className="flex h-10 w-10 items-center justify-center rounded-full bg-white/10">
              <UserRound className="h-5 w-5 text-white/75" />
            </div>
          </div>

          <div id="topo-monetizacao" className="px-3 py-5 sm:px-5 xl:px-6">
          <div className="mb-5 flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
            <div>
              <h1 className="text-3xl font-black tracking-tight sm:text-4xl">Monetização</h1>
              <p className="mt-1 text-sm text-white/55">
                Gerencie todos os preços, planos, anúncios e receitas do AfiliShop.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <div className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#11151b] px-3 py-2">
                <CalendarDays className="h-4 w-4 text-white/50" />
                <input
                  type="date"
                  value={startDate}
                  onChange={(event) => setStartDate(event.target.value)}
                  className="bg-transparent text-xs text-white outline-none"
                  aria-label="Início do período"
                />
                <span className="text-white/30">—</span>
                <input
                  type="date"
                  value={endDate}
                  onChange={(event) => setEndDate(event.target.value)}
                  className="bg-transparent text-xs text-white outline-none"
                  aria-label="Fim do período"
                />
              </div>
              <Button
                variant="outline"
                size="icon"
                onClick={() => void loadDashboard()}
                className="border-white/10 bg-[#11151b] text-white hover:bg-white/10 hover:text-white"
                aria-label="Atualizar"
              >
                <RefreshCw className={"h-4 w-4 " + (loading ? "animate-spin" : "")} />
              </Button>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2 2xl:grid-cols-4">
            <KpiCard
              icon={<WalletCards />}
              label="Receita total"
              value={brl(totalCurrent)}
              delta={deltaPercent(totalCurrent, totalPrevious)}
            />
            <KpiCard
              icon={<Crown />}
              label="Planos VIP"
              value={brl(revenue.current.vip)}
              delta={deltaPercent(revenue.current.vip, revenue.previous.vip)}
            />
            <KpiCard
              icon={<Store />}
              label="Conta comercial"
              value={brl(revenue.current.commercial)}
              delta={deltaPercent(revenue.current.commercial, revenue.previous.commercial)}
            />
            <KpiCard
              icon={<Megaphone />}
              label="Anúncios"
              value={brl(revenue.current.ads)}
              delta={deltaPercent(revenue.current.ads, revenue.previous.ads)}
            />
          </div>

          <div className="mt-3 overflow-x-auto rounded-2xl border border-white/10 bg-[#0e1217] p-1.5">
            <div className="flex min-w-max gap-1">
              <TopTab label="Preços e planos" active target="planos-vip" />
              <TopTab label="Receitas" target="relatorios" />
              <TopTab label="Transações" target="transacoes" />
              <TopTab label="Relatórios" target="relatorios" />
              <TopTab label="Cupons" target="campanhas" />
              <TopTab label="Configurações" href="/admin/configuracoes" />
            </div>
          </div>

          <div className="mt-3 grid gap-3 2xl:grid-cols-[minmax(0,1fr)_300px]">
            <div className="min-w-0 space-y-3">
              <div className="grid gap-3 xl:grid-cols-[1.25fr_.95fr]">
                <Panel id="planos-vip" title="Planos VIP" subtitle="Configure preços, duração e slots dos planos." icon={<Crown />}>
                  <div className="space-y-2">
                    {plans.filter((plan) => plan.code !== "free").map((plan) => (
                      <PlanEditor
                        key={plan.id}
                        plan={plan}
                        saving={savingKey === "plan-" + plan.id}
                        onSave={(next) => void savePlan(next)}
                      />
                    ))}
                    {plans.filter((plan) => plan.code !== "free").length === 0 && (
                      <EmptyState label="Nenhum plano pago encontrado." />
                    )}
                  </div>
                  <p className="mt-3 text-[11px] leading-relaxed text-amber-300/80">
                    O catálogo do AfiliShop é atualizado aqui. Assinaturas cobradas pela Google Play também precisam ter o preço correspondente configurado no Play Console.
                  </p>
                </Panel>

                <Panel id="conta-comercial" title="Conta comercial" subtitle="Configure o plano da conta comercial." icon={<Store />}>
                  <div className="grid gap-3 sm:grid-cols-2">
                    <PriceField
                      label="Preço mensal"
                      value={pricing.commercial_monthly_price}
                      onChange={(value) => updatePricingDraft("commercial_monthly_price", value)}
                      onSave={() => void saveSetting("commercial_monthly_price")}
                      saving={savingKey === "commercial_monthly_price"}
                    />
                    <PriceField
                      label="Slots inclusos"
                      value={pricing.commercial_base_slots}
                      onChange={(value) => updatePricingDraft("commercial_base_slots", value)}
                      onSave={() => void saveSetting("commercial_base_slots")}
                      saving={savingKey === "commercial_base_slots"}
                      integer
                    />
                    <PriceField
                      label="Slot adicional"
                      value={pricing.commercial_extra_slot_price}
                      onChange={(value) => updatePricingDraft("commercial_extra_slot_price", value)}
                      onSave={() => void saveSetting("commercial_extra_slot_price")}
                      saving={savingKey === "commercial_extra_slot_price"}
                    />
                    <StatusTile label="Status" value="Ativa" />
                  </div>
                </Panel>
              </div>

              <div className="grid gap-3 xl:grid-cols-3">
                <Panel id="precos-anuncios" title="Preços de anúncios" subtitle="Valores usados no orçamento das campanhas." icon={<Megaphone />}>
                  <div className="space-y-3">
                    <PriceField
                      label="Preço por visualização qualificada"
                      value={pricing.commercial_qualified_view_price}
                      onChange={(value) => updatePricingDraft("commercial_qualified_view_price", value)}
                      onSave={() => void saveSetting("commercial_qualified_view_price")}
                      saving={savingKey === "commercial_qualified_view_price"}
                      compact
                    />
                    <PriceField
                      label="Orçamento mínimo de campanha"
                      value={pricing.commercial_min_campaign_budget}
                      onChange={(value) => updatePricingDraft("commercial_min_campaign_budget", value)}
                      onSave={() => void saveSetting("commercial_min_campaign_budget")}
                      saving={savingKey === "commercial_min_campaign_budget"}
                      compact
                    />
                  </div>
                </Panel>

                <Panel title="Busca extra IA VIP" subtitle="Preço cobrado por busca adicional." icon={<Bot />}>
                  <PriceField
                    label="Preço por busca extra"
                    value={pricing.vip_extra_search_price}
                    onChange={(value) => updatePricingDraft("vip_extra_search_price", value)}
                    onSave={() => void saveSetting("vip_extra_search_price")}
                    saving={savingKey === "vip_extra_search_price"}
                    compact
                  />
                </Panel>

                <Panel id="recompensas" title="Moedas e recompensas" subtitle="Regras reais da recompensa por assistir vídeos." icon={<Coins />}>
                  <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-1 2xl:grid-cols-2">
                    <PriceField
                      label="Moedas por vídeo"
                      value={pricing.video_watch_reward_points}
                      onChange={(value) => updatePricingDraft("video_watch_reward_points", value)}
                      onSave={() => void saveSetting("video_watch_reward_points")}
                      saving={savingKey === "video_watch_reward_points"}
                      integer
                      compact
                    />
                    <PriceField
                      label="Limite diário"
                      value={pricing.video_watch_daily_cap}
                      onChange={(value) => updatePricingDraft("video_watch_daily_cap", value)}
                      onSave={() => void saveSetting("video_watch_daily_cap")}
                      saving={savingKey === "video_watch_daily_cap"}
                      integer
                      compact
                    />
                  </div>
                </Panel>
              </div>

              <Panel title="Valores rápidos" subtitle="Atalhos dos principais valores ativos." icon={<TrendingUp />}>
                <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-5">
                  <QuickValue label="Slot adicional VIP" value={brl(number(pricing.premium_extra_slot_price))} icon={<CircleDollarSign />} />
                  <QuickValue label="Slot adicional comercial" value={brl(number(pricing.commercial_extra_slot_price))} icon={<Store />} />
                  <QuickValue label="Busca extra IA" value={brl(number(pricing.vip_extra_search_price))} icon={<Bot />} />
                  <QuickValue label="Orçamento mínimo" value={brl(number(pricing.commercial_min_campaign_budget))} icon={<Megaphone />} />
                  <QuickValue label="Visualização qualificada" value={brl(number(pricing.commercial_qualified_view_price))} icon={<Search />} />
                </div>
                <div className="mt-3 max-w-sm">
                  <PriceField
                    label="Preço do slot adicional VIP"
                    value={pricing.premium_extra_slot_price}
                    onChange={(value) => updatePricingDraft("premium_extra_slot_price", value)}
                    onSave={() => void saveSetting("premium_extra_slot_price")}
                    saving={savingKey === "premium_extra_slot_price"}
                    compact
                  />
                </div>
              </Panel>
            </div>

            <div className="space-y-3">
              <Panel id="relatorios" title="Receita por fonte" icon={<CircleDollarSign />}>
                <div className="h-[220px]">
                  {pieData.length > 0 ? (
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie
                          data={pieData}
                          dataKey="value"
                          nameKey="name"
                          innerRadius={58}
                          outerRadius={86}
                          paddingAngle={2}
                          strokeWidth={0}
                        >
                          {pieData.map((entry) => (
                            <Cell key={entry.source} fill={sourceAccent[entry.source]} />
                          ))}
                        </Pie>
                        <Tooltip
                          formatter={(value) => brl(number(value))}
                          contentStyle={{
                            background: "#11151b",
                            border: "1px solid rgba(255,255,255,.12)",
                            borderRadius: 12,
                            color: "white",
                          }}
                        />
                      </PieChart>
                    </ResponsiveContainer>
                  ) : (
                    <div className="flex h-full items-center justify-center">
                      <EmptyState label="Sem receita confirmada neste período." />
                    </div>
                  )}
                </div>
                <div className="-mt-2 text-center">
                  <div className="text-2xl font-black">{brl(totalCurrent)}</div>
                  <div className="text-xs text-white/45">Total confirmado</div>
                </div>
                <div className="mt-4 space-y-2">
                  {(Object.keys(sourceLabel) as RevenueSource[]).map((source) => (
                    <div key={source} className="flex items-center gap-2 text-xs">
                      <span className="h-2.5 w-2.5 rounded-full" style={{ background: sourceAccent[source] }} />
                      <span className="flex-1 text-white/65">{sourceLabel[source]}</span>
                      <span className="font-bold">{brl(revenue.current[source])}</span>
                    </div>
                  ))}
                </div>
              </Panel>

              <Panel id="campanhas" title="Campanhas recentes" icon={<Megaphone />}>
                <div className="space-y-2">
                  {visibleCampaigns.slice(0, 4).map((campaign) => (
                    <div key={campaign.id} className="rounded-xl border border-white/8 bg-white/[0.025] p-3">
                      <div className="flex items-start gap-3">
                        <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-orange-500/15 text-orange-400">
                          <Megaphone className="h-5 w-5" />
                        </div>
                        <div className="min-w-0 flex-1">
                          <div className="truncate text-sm font-bold">{campaign.title}</div>
                          <div className="mt-0.5 flex items-center gap-1.5 text-[11px] text-white/45">
                            <span className={"h-1.5 w-1.5 rounded-full " + statusDot(campaign.status)} />
                            {statusLabel(campaign.status)}
                          </div>
                          <div className="mt-2 text-xs font-bold">{brl(campaign.budget)}</div>
                          <div className="text-[11px] text-white/45">
                            {campaign.qualifiedViews.toLocaleString("pt-BR")} visualizações • {campaign.clicks.toLocaleString("pt-BR")} cliques
                          </div>
                        </div>
                      </div>
                    </div>
                  ))}
                  {visibleCampaigns.length === 0 && <EmptyState label="Nenhuma campanha comercial registrada." />}
                </div>
              </Panel>

              <Panel id="transacoes" title="Transações recentes" icon={<WalletCards />}>
                <div className="space-y-2">
                  {visibleTransactions.map((item) => (
                    <div key={item.id} className="flex items-center gap-3 rounded-xl border border-white/8 bg-white/[0.025] p-3">
                      <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-orange-500/12 text-orange-400">
                        {transactionIcon(item.source)}
                      </div>
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-xs font-bold">{item.label}</div>
                        <div className="text-[10px] text-white/40">
                          {new Date(item.createdAt).toLocaleString("pt-BR")}
                        </div>
                      </div>
                      <div className="text-right">
                        <div className="text-xs font-black text-emerald-400">+ {brl(item.amount)}</div>
                        <div className="text-[10px] text-white/35">{item.status}</div>
                      </div>
                    </div>
                  ))}
                  {visibleTransactions.length === 0 && <EmptyState label="Nenhuma transação confirmada neste período." />}
                </div>
              </Panel>
            </div>
          </div>
          </div>
        </main>
      </div>
    </div>
  );
}

function KpiCard({
  icon,
  label,
  value,
  delta,
}: {
  icon: ReactNode;
  label: string;
  value: string;
  delta: number;
}) {
  const positive = delta >= 0;
  return (
    <div className="rounded-2xl border border-white/10 bg-gradient-to-br from-[#151a20] to-[#0d1015] p-4 shadow-[0_18px_50px_-28px_rgba(0,0,0,.9)]">
      <div className="flex items-start gap-3">
        <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-orange-500/12 text-orange-400 [&>svg]:h-5 [&>svg]:w-5">
          {icon}
        </div>
        <div className="min-w-0">
          <div className="text-xs font-semibold text-white/65">{label}</div>
          <div className="mt-1 truncate text-2xl font-black tracking-tight">{value}</div>
          <div className={"mt-1 text-[11px] font-bold " + (positive ? "text-emerald-400" : "text-red-400")}>
            {positive ? "↑ " : "↓ "}
            {Math.abs(delta).toFixed(1).replace(".", ",")}% <span className="font-normal text-white/35">vs. período anterior</span>
          </div>
        </div>
      </div>
    </div>
  );
}

function Panel({
  id,
  title,
  subtitle,
  icon,
  children,
}: {
  id?: string;
  title: string;
  subtitle?: string;
  icon?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section id={id} className="scroll-mt-24 rounded-2xl border border-white/10 bg-[#0e1217] p-4">
      <div className="mb-4 flex items-start gap-3">
        {icon && (
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-orange-500/12 text-orange-400 [&>svg]:h-5 [&>svg]:w-5">
            {icon}
          </div>
        )}
        <div>
          <h2 className="text-base font-black">{title}</h2>
          {subtitle && <p className="mt-0.5 text-[11px] text-white/45">{subtitle}</p>}
        </div>
      </div>
      {children}
    </section>
  );
}

function PlanEditor({
  plan,
  saving,
  onSave,
}: {
  plan: Plan;
  saving: boolean;
  onSave: (plan: Plan) => void;
}) {
  const [price, setPrice] = useState(String(plan.price_brl));
  const [days, setDays] = useState(String(plan.duration_days || 30));
  const [slots, setSlots] = useState(String(plan.slots));
  const [active, setActive] = useState(plan.is_active);

  useEffect(() => {
    setPrice(String(plan.price_brl));
    setDays(String(plan.duration_days || 30));
    setSlots(String(plan.slots));
    setActive(plan.is_active);
  }, [plan.id, plan.price_brl, plan.duration_days, plan.slots, plan.is_active]);

  const commit = () => {
    const priceValue = number(price, -1);
    const daysValue = Math.round(number(days, 0));
    const slotsValue = Math.round(number(slots, -1));
    if (priceValue < 0 || daysValue < 1 || slotsValue < 0) {
      toast.error("Revise preço, duração e slots.");
      return;
    }
    onSave({
      ...plan,
      price_brl: priceValue,
      duration_days: daysValue,
      slots: slotsValue,
      is_active: active,
    });
  };

  return (
    <div className="grid gap-2 rounded-xl border border-white/8 bg-white/[0.025] p-3 lg:grid-cols-[minmax(130px,1fr)_120px_95px_95px_72px_88px] lg:items-end">
      <div>
        <div className="text-sm font-black">{plan.name}</div>
        <div className="text-[10px] uppercase tracking-wide text-white/35">{plan.code}</div>
      </div>
      <DarkField
        label="Preço"
        value={price}
        onChange={(value) => setPrice(value.replace(/[^0-9,.-]/g, ""))}
        decimal
      />
      <DarkField
        label="Duração"
        value={days}
        onChange={(value) => setDays(value.replace(/\D/g, ""))}
      />
      <DarkField
        label="Slots"
        value={slots}
        onChange={(value) => setSlots(value.replace(/\D/g, ""))}
      />
      <div>
        <div className="mb-1.5 text-[10px] text-white/40">Status</div>
        <div className="flex h-9 items-center">
          <Switch checked={active} onCheckedChange={setActive} />
        </div>
      </div>
      <Button
        onClick={commit}
        disabled={saving}
        className="h-9 bg-orange-500 font-bold text-black hover:bg-orange-400"
      >
        {saving ? "..." : "Salvar"}
      </Button>
    </div>
  );
}

function PriceField({
  label,
  value,
  onChange,
  onSave,
  saving,
  integer = false,
  compact = false,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  onSave: () => void;
  saving: boolean;
  integer?: boolean;
  compact?: boolean;
}) {
  return (
    <div className={"rounded-xl border border-white/8 bg-white/[0.025] " + (compact ? "p-3" : "p-3")}>
      <label className="text-[10px] font-semibold text-white/45">{label}</label>
      <div className="mt-1.5 flex gap-2">
        <div className="relative min-w-0 flex-1">
          {!integer && <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-xs font-bold text-white/45">R$</span>}
          <Input
            value={value}
            onChange={(event) => onChange(event.target.value)}
            inputMode={integer ? "numeric" : "decimal"}
            className={"h-9 border-white/10 bg-[#090c10] text-white " + (!integer ? "pl-9" : "")}
          />
        </div>
        <Button
          size="icon"
          onClick={onSave}
          disabled={saving}
          className="h-9 w-9 shrink-0 bg-orange-500 text-black hover:bg-orange-400"
          aria-label={"Salvar " + label}
        >
          {saving ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Check className="h-4 w-4" />}
        </Button>
      </div>
    </div>
  );
}

function DarkField({
  label,
  value,
  onChange,
  decimal = false,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  decimal?: boolean;
}) {
  return (
    <label>
      <span className="mb-1.5 block text-[10px] text-white/40">{label}</span>
      <Input
        value={value}
        onChange={(event) => onChange(event.target.value)}
        inputMode={decimal ? "decimal" : "numeric"}
        className="h-9 border-white/10 bg-[#090c10] text-white"
      />
    </label>
  );
}

function StatusTile({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl border border-white/8 bg-white/[0.025] p-3">
      <div className="text-[10px] font-semibold text-white/45">{label}</div>
      <div className="mt-2 flex items-center gap-2 text-sm font-bold">
        <span className="h-2.5 w-2.5 rounded-full bg-emerald-400 shadow-[0_0_12px_rgba(52,211,153,.7)]" />
        {value}
      </div>
    </div>
  );
}

function QuickValue({
  label,
  value,
  icon,
}: {
  label: string;
  value: string;
  icon: ReactNode;
}) {
  return (
    <div className="rounded-xl border border-white/8 bg-white/[0.025] p-3">
      <div className="flex items-center gap-2 text-orange-400 [&>svg]:h-4 [&>svg]:w-4">
        {icon}
        <span className="text-[10px] font-semibold text-white/50">{label}</span>
      </div>
      <div className="mt-2 text-base font-black">{value}</div>
    </div>
  );
}

function EmptyState({ label }: { label: string }) {
  return <div className="py-6 text-center text-xs text-white/35">{label}</div>;
}

function SideLink({
  href,
  icon,
  label,
}: {
  href: string;
  icon: ReactNode;
  label: string;
}) {
  return (
    <a
      href={href}
      className="flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium text-white/65 transition hover:bg-white/5 hover:text-white"
    >
      <span className="[&>svg]:h-[18px] [&>svg]:w-[18px]">{icon}</span>
      <span>{label}</span>
    </a>
  );
}

function SideButton({
  target,
  icon,
  label,
  active = false,
}: {
  target: string;
  icon: ReactNode;
  label: string;
  active?: boolean;
}) {
  return (
    <button
      type="button"
      onClick={() => document.getElementById(target)?.scrollIntoView({ behavior: "smooth", block: "start" })}
      className={
        "flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm font-medium transition " +
        (active
          ? "border border-orange-500/70 bg-orange-500/10 text-orange-400 shadow-[inset_3px_0_0_#ff7a00]"
          : "text-white/65 hover:bg-white/5 hover:text-white")
      }
    >
      <span className="[&>svg]:h-[18px] [&>svg]:w-[18px]">{icon}</span>
      <span>{label}</span>
    </button>
  );
}

function TopTab({
  label,
  target,
  href,
  active = false,
}: {
  label: string;
  target?: string;
  href?: string;
  active?: boolean;
}) {
  const className =
    "flex items-center gap-2 rounded-xl px-4 py-2 text-xs font-bold transition " +
    (active ? "bg-orange-500/12 text-orange-400" : "text-white/50 hover:bg-white/5 hover:text-white");

  if (href) {
    return (
      <a href={href} className={className}>
        {label}
      </a>
    );
  }
  return (
    <button
      type="button"
      className={className}
      onClick={() => target && document.getElementById(target)?.scrollIntoView({ behavior: "smooth", block: "start" })}
    >
      {label}
    </button>
  );
}

function transactionIcon(source: RevenueSource) {
  if (source === "vip") return <Crown className="h-4 w-4" />;
  if (source === "commercial") return <Store className="h-4 w-4" />;
  if (source === "ads") return <Megaphone className="h-4 w-4" />;
  return <Gift className="h-4 w-4" />;
}

function statusLabel(status: string) {
  const normalized = status.toLowerCase();
  if (normalized === "active") return "Ativa";
  if (normalized === "paused") return "Pausada";
  if (normalized === "completed") return "Concluída";
  if (normalized === "cancelled") return "Cancelada";
  return "Rascunho";
}

function statusDot(status: string) {
  const normalized = status.toLowerCase();
  if (normalized === "active") return "bg-emerald-400";
  if (normalized === "paused") return "bg-amber-400";
  if (normalized === "cancelled") return "bg-red-400";
  return "bg-blue-400";
}
