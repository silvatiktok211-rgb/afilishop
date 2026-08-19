import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { ArrowLeft, Search, Check, X, Crown, Zap } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { toast } from "sonner";
import { activateSubscriptionPlan } from "@/lib/server-functions";

export const Route = createFileRoute("/_app/admin/planos")({
  component: AdminPlanos,
});

type Plan = { id: string; code: string; name: string; tier: number; slots: number; price_brl: number; duration_days: number | null };
type Request = { id: string; user_id: string; plan_id: string; status: string; created_at: string };
type UserHit = { id: string; email?: string; display_name: string | null };

function AdminPlanos() {
  const [plans, setPlans] = useState<Plan[]>([]);
  const [requests, setRequests] = useState<any[]>([]);
  const [extraRequests, setExtraRequests] = useState<any[]>([]);
  const [extraBusy, setExtraBusy] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [hits, setHits] = useState<UserHit[]>([]);
  const [selectedUser, setSelectedUser] = useState<UserHit | null>(null);
  const [selectedPlan, setSelectedPlan] = useState<string>("");
  const [activating, setActivating] = useState(false);
  const [currentSub, setCurrentSub] = useState<any>(null);
  const activateSubscription = useServerFn(activateSubscriptionPlan);

  const loadPlans = async () => {
    const { data } = await supabase.from("subscription_plans").select("*").order("sort_order");
    setPlans((data || []) as Plan[]);
  };

  const loadRequests = async () => {
    const { data } = await supabase
      .from("plan_purchase_requests")
      .select("id, user_id, plan_id, status, created_at, notes, subscription_plans(name, price_brl, slots)")
      .eq("status", "pending")
      .order("created_at", { ascending: false });
    if (!data) return;
    // Enrich with profiles
    const userIds = Array.from(new Set(data.map((r: any) => r.user_id)));
    const { data: profs } = await supabase
      .from("profiles")
      .select("id, display_name")
      .in("id", userIds);
    const byId: Record<string, any> = {};
    (profs || []).forEach((p: any) => (byId[p.id] = p));
    setRequests(data.map((r: any) => ({ ...r, profile: byId[r.user_id] })));
  };

  const loadExtraRequests = async () => {
    const { data, error } = await supabase
      .from("vip_extra_search_purchases" as any)
      .select("id,user_id,quantity,unit_price_brl,total_brl,provider,status,created_at")
      .eq("status", "pending")
      .order("created_at", { ascending: false });

    if (error) {
      console.warn("Não foi possível carregar buscas extras", error);
      return;
    }

    const rows = (data || []) as any[];
    const userIds = Array.from(new Set(rows.map((r) => r.user_id)));
    const byId: Record<string, any> = {};

    if (userIds.length) {
      const { data: profiles } = await supabase
        .from("profiles")
        .select("id,display_name")
        .in("id", userIds);
      (profiles || []).forEach((profile: any) => (byId[profile.id] = profile));
    }

    setExtraRequests(rows.map((row) => ({ ...row, profile: byId[row.user_id] })));
  };

  useEffect(() => {
    loadPlans();
    loadRequests();
    loadExtraRequests();
  }, []);

  const approveExtraRequest = async (id: string) => {
    setExtraBusy(id);
    try {
      const { error } = await supabase.rpc(
        "admin_approve_extra_search_request" as any,
        { _request_id: id } as any,
      );
      if (error) throw error;
      toast.success("Buscas extras liberadas!");
      await loadExtraRequests();
    } catch (error: any) {
      toast.error(error?.message || "Não foi possível aprovar a compra.");
    } finally {
      setExtraBusy(null);
    }
  };

  const rejectExtraRequest = async (id: string) => {
    setExtraBusy(id);
    try {
      const { error } = await supabase.rpc(
        "admin_reject_extra_search_request" as any,
        { _request_id: id, _notes: null } as any,
      );
      if (error) throw error;
      toast.success("Solicitação rejeitada.");
      await loadExtraRequests();
    } catch (error: any) {
      toast.error(error?.message || "Não foi possível rejeitar a solicitação.");
    } finally {
      setExtraBusy(null);
    }
  };

  const onSearchUser = async (e: React.FormEvent) => {
    e.preventDefault();
    const q = search.trim();
    if (!q) return;
    let query = supabase.from("profiles").select("id, display_name").limit(10);
    if (q.length === 36 && q.includes("-")) {
      query = query.eq("id", q);
    } else {
      query = query.ilike("display_name", `%${q}%`);
    }
    const { data } = await query;
    setHits((data || []) as UserHit[]);
  };

  const selectUser = async (u: UserHit) => {
    setSelectedUser(u);
    const { data: s } = await supabase
      .from("user_subscriptions")
      .select("*, subscription_plans(name)")
      .eq("user_id", u.id)
      .maybeSingle();
    setCurrentSub(s);
  };

  const onActivate = async () => {
    if (!selectedUser || !selectedPlan) {
      toast.error("Escolha usuário e plano");
      return;
    }
    const plan = plans.find((p) => p.id === selectedPlan);
    if (!plan) return;
    setActivating(true);

    try {
      await activateSubscription({ data: { userId: selectedUser.id, planId: plan.id } });
    } catch (error: any) {
      toast.error(error?.message || "Não foi possível ativar o plano.");
      setActivating(false);
      return;
    }

    // Mark pending requests for this user/plan as approved
    await supabase
      .from("plan_purchase_requests")
      .update({ status: "approved", resolved_at: new Date().toISOString() })
      .eq("user_id", selectedUser.id)
      .eq("status", "pending");

    toast.success("Plano ativado!");
    setActivating(false);
    selectUser(selectedUser);
    loadRequests();
  };

  const onSuspend = async () => {
    if (!selectedUser) return;
    const { error } = await supabase
      .from("user_subscriptions")
      .update({ status: "suspended" })
      .eq("user_id", selectedUser.id);
    if (error) toast.error(error.message);
    else {
      toast.success("Plano suspenso");
      selectUser(selectedUser);
    }
  };

  const onReject = async (id: string) => {
    await supabase.from("plan_purchase_requests").update({ status: "rejected", resolved_at: new Date().toISOString() }).eq("id", id);
    loadRequests();
  };

  return (
    <div className="mx-auto max-w-4xl px-4 py-6">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon">
          <Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link>
        </Button>
        <h1 className="text-2xl font-display font-bold flex items-center gap-2">
          <Crown className="h-6 w-6 text-primary" /> Gerenciar Planos Premium
        </h1>
      </div>

      {/* Extra search requests */}
      <div className="mb-8 rounded-2xl border border-orange-500/20 bg-card p-6">
        <div className="mb-4 flex items-center gap-2">
          <Zap className="h-5 w-5 text-orange-500" fill="currentColor" />
          <h2 className="text-lg font-bold">Buscas extras pendentes ({extraRequests.length})</h2>
        </div>
        {extraRequests.length === 0 ? (
          <p className="text-sm text-muted-foreground">Nenhuma compra de buscas extras pendente.</p>
        ) : (
          <div className="space-y-3">
            {extraRequests.map((request) => (
              <div key={request.id} className="rounded-xl bg-secondary/40 p-3 sm:flex sm:items-center sm:gap-3">
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-bold">{request.profile?.display_name || "Usuário"}</p>
                  <p className="truncate text-xs text-muted-foreground">ID: {request.user_id}</p>
                  <p className="mt-1 text-xs">
                    <strong>{request.quantity}</strong> busca{request.quantity === 1 ? "" : "s"} × R$ {Number(request.unit_price_brl).toFixed(2).replace(".", ",")} = <strong>R$ {Number(request.total_brl).toFixed(2).replace(".", ",")}</strong>
                  </p>
                  <p className="text-[11px] text-muted-foreground">
                    {new Date(request.created_at).toLocaleString("pt-BR")} · {request.provider}
                  </p>
                </div>
                <div className="mt-3 flex gap-2 sm:mt-0">
                  <Button
                    size="sm"
                    disabled={extraBusy === request.id}
                    onClick={() => approveExtraRequest(request.id)}
                  >
                    <Check className="mr-1 h-3 w-3" /> Aprovar
                  </Button>
                  <Button
                    size="sm"
                    variant="ghost"
                    disabled={extraBusy === request.id}
                    onClick={() => rejectExtraRequest(request.id)}
                  >
                    <X className="h-3 w-3" />
                  </Button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Pending requests */}
      <div className="mb-8 rounded-2xl border bg-card p-6">
        <h2 className="text-lg font-bold mb-4">Solicitações pendentes ({requests.length})</h2>
        {requests.length === 0 ? (
          <p className="text-sm text-muted-foreground">Nenhuma solicitação pendente.</p>
        ) : (
          <div className="space-y-3">
            {requests.map((r) => (
              <div key={r.id} className="flex items-center gap-3 p-3 rounded-xl bg-secondary/40">
                <div className="flex-1 min-w-0">
                  <p className="font-bold text-sm">{r.profile?.display_name || "Usuário"}</p>
                  <p className="text-xs text-muted-foreground truncate">ID: {r.user_id}</p>
                  <p className="text-xs">
                    Plano: <span className="font-bold">{r.subscription_plans?.name}</span> · R$ {Number(r.subscription_plans?.price_brl || 0).toFixed(2)}
                  </p>
                </div>
                <Button size="sm" onClick={() => { selectUser({ id: r.user_id, display_name: r.profile?.display_name }); setSelectedPlan(r.plan_id); window.scrollTo({ top: 9999, behavior: "smooth" }); }}>
                  <Check className="h-3 w-3 mr-1" /> Ativar
                </Button>
                <Button size="sm" variant="ghost" onClick={() => onReject(r.id)}>
                  <X className="h-3 w-3" />
                </Button>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Search & activate */}
      <div className="rounded-2xl border bg-card p-6 space-y-5">
        <h2 className="text-lg font-bold">Ativar plano manualmente</h2>

        <form onSubmit={onSearchUser} className="flex gap-2">
          <Input
            placeholder="Pesquisar por nome ou ID do usuário..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <Button type="submit" size="icon"><Search className="h-4 w-4" /></Button>
        </form>

        {hits.length > 0 && !selectedUser && (
          <div className="space-y-2">
            {hits.map((u) => (
              <button
                key={u.id}
                onClick={() => selectUser(u)}
                className="w-full text-left p-3 rounded-xl bg-secondary/40 hover:bg-secondary transition-colors"
              >
                <p className="font-bold text-sm">{u.display_name || "Sem nome"}</p>
                <p className="text-xs text-muted-foreground">{u.id}</p>
              </button>
            ))}
          </div>
        )}

        {selectedUser && (
          <div className="space-y-4 p-4 rounded-xl border-2 border-primary/30 bg-primary/5">
            <div className="flex items-start justify-between">
              <div>
                <p className="text-xs uppercase tracking-wider font-bold text-muted-foreground">Usuário selecionado</p>
                <p className="font-bold">{selectedUser.display_name || "Sem nome"}</p>
                <p className="text-xs text-muted-foreground">{selectedUser.id}</p>
                {currentSub && (
                  <p className="text-xs mt-2">
                    Plano atual: <strong>{currentSub.subscription_plans?.name}</strong> ({currentSub.slots_used}/{currentSub.slots_total} slots) · {currentSub.status}
                  </p>
                )}
              </div>
              <Button size="sm" variant="ghost" onClick={() => { setSelectedUser(null); setCurrentSub(null); }}>
                <X className="h-4 w-4" />
              </Button>
            </div>

            <div>
              <Label>Plano</Label>
              <select
                value={selectedPlan}
                onChange={(e) => setSelectedPlan(e.target.value)}
                className="w-full h-10 rounded-xl border bg-background px-3 mt-1"
              >
                <option value="">Selecione...</option>
                {plans.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} — {p.slots} slots — R$ {Number(p.price_brl).toFixed(2)}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex gap-2">
              <Button onClick={onActivate} disabled={activating || !selectedPlan} className="flex-1 rounded-full">
                {activating ? "Ativando..." : "Ativar plano"}
              </Button>
              {currentSub && currentSub.status === "active" && (
                <Button variant="outline" onClick={onSuspend} className="rounded-full">Suspender</Button>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
