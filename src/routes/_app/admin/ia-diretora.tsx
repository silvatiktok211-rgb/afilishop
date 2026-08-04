import { createFileRoute, Link } from "@tanstack/react-router";
import { useState, useCallback, useEffect } from "react";
import { useServerFn } from "@tanstack/react-start";
import {
  ArrowLeft, Brain, Search, TrendingUp, ShieldAlert, Sparkles, Loader2,
  Check, X, RefreshCw, AlertCircle,
} from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import {
  runSeoAgent, runTrendsAgent, runModerationAgent, runRecommendationsAgent,
  listAiSuggestions, reviewAiSuggestion,
} from "@/lib/server-functions";

export const Route = createFileRoute("/_app/admin/ia-diretora")({
  head: () => ({
    meta: [
      { title: "IA Diretora de Inteligência — AfiliShop" },
      { name: "description", content: "Painel de análise inteligente: SEO, tendências, moderação e recomendações da AfiliShop." },
      { name: "robots", content: "noindex" },
    ],
  }),
  component: IaDiretoraPage,
});

type Suggestion = {
  id: string;
  agent: string;
  level: number;
  entity_type: string;
  entity_id: string | null;
  entity_label: string | null;
  seo_score: number | null;
  sales_potential: string | null;
  issues: string[];
  current_value: any;
  suggested_value: any;
  reason: string | null;
  status: string;
  apply_error: string | null;
  created_at: string;
};

const AGENTS = [
  { key: "seo", label: "SEO / Copy", icon: Search, tint: "from-blue-500/15 to-indigo-500/10 border-blue-500/30" },
  { key: "trends", label: "Tendências", icon: TrendingUp, tint: "from-emerald-500/15 to-teal-500/10 border-emerald-500/30" },
  { key: "moderation", label: "Moderação", icon: ShieldAlert, tint: "from-rose-500/15 to-orange-500/10 border-rose-500/30" },
  { key: "recommendations", label: "Recomendações", icon: Sparkles, tint: "from-violet-500/15 to-fuchsia-500/10 border-violet-500/30" },
] as const;

const LEVEL_LABEL: Record<number, string> = {
  1: "Nível 1 · Português",
  2: "Nível 2 · Título",
  3: "Nível 3 · Descrição",
  4: "Nível 4 · Reordenar",
  5: "Nível 5 · Tendência",
  6: "Nível 6 · Recomendação",
};

function agentMeta(key: string) {
  return AGENTS.find((a) => a.key === key) ?? AGENTS[0];
}

function IaDiretoraPage() {
  const seo = useServerFn(runSeoAgent);
  const trends = useServerFn(runTrendsAgent);
  const moderation = useServerFn(runModerationAgent);
  const recs = useServerFn(runRecommendationsAgent);
  const list = useServerFn(listAiSuggestions);
  const review = useServerFn(reviewAiSuggestion);

  const [running, setRunning] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [items, setItems] = useState<Suggestion[]>([]);
  const [runs, setRuns] = useState<any[]>([]);
  const [statusFilter, setStatusFilter] = useState<"pending" | "applied" | "rejected" | "all">("pending");
  const [agentFilter, setAgentFilter] = useState<string>("all");
  const [busyId, setBusyId] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const res: any = await list({ data: { status: statusFilter, agent: agentFilter as any, limit: 60 } });
      if (res?.ok) {
        setItems(res.suggestions as Suggestion[]);
        setRuns(res.runs ?? []);
      } else if (res?.error) toast.error(res.error);
    } catch (e: any) {
      toast.error(e?.message ?? "Falha ao carregar sugestões.");
    } finally {
      setLoading(false);
    }
  }, [list, statusFilter, agentFilter]);

  useEffect(() => { void refresh(); }, [refresh]);

  const runAgent = async (key: string) => {
    setRunning(key);
    try {
      const fn = key === "seo" ? seo : key === "trends" ? trends : key === "moderation" ? moderation : recs;
      const res: any = await (fn as any)({ data: {} });
      if (res?.ok) toast.success(`${agentMeta(key).label}: ${res.created} sugestão(ões) gerada(s) de ${res.analyzed ?? 0} itens.`);
      else toast.error(res?.error ?? "Falha ao executar o agente.");
      await refresh();
    } catch (e: any) {
      toast.error(e?.message ?? "Falha ao executar o agente.");
    } finally {
      setRunning(null);
    }
  };

  const decide = async (id: string, action: "approve" | "reject") => {
    setBusyId(id);
    try {
      const res: any = await review({ data: { id, action } });
      if (res?.ok) {
        toast.success(action === "approve" ? "Sugestão aprovada e aplicada." : "Sugestão rejeitada.");
        setItems((prev) => prev.filter((i) => i.id !== id));
      } else toast.error(res?.error ?? "Falha na revisão.");
    } catch (e: any) {
      toast.error(e?.message ?? "Falha na revisão.");
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="max-w-5xl mx-auto px-3 py-4 pb-24 space-y-5">
      <div className="flex items-center gap-3">
        <Button asChild variant="ghost" size="icon" className="rounded-full">
          <Link to="/admin"><ArrowLeft className="h-5 w-5" /></Link>
        </Button>
        <div className="flex items-center gap-2">
          <div className="h-10 w-10 rounded-2xl bg-gradient-to-br from-primary to-violet-500 grid place-items-center text-white">
            <Brain className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-lg font-display font-black leading-tight">IA Diretora de Inteligência</h1>
            <p className="text-[11px] text-muted-foreground">Analisa e recomenda. Nada é aplicado sem sua aprovação.</p>
          </div>
        </div>
      </div>

      {/* Agentes */}
      <section className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
        {AGENTS.map((a) => (
          <button
            key={a.key}
            onClick={() => runAgent(a.key)}
            disabled={!!running}
            className={`text-left rounded-2xl border bg-gradient-to-br ${a.tint} p-3 transition-all hover:-translate-y-0.5 disabled:opacity-60`}
          >
            <div className="flex items-center justify-between">
              <a.icon className="h-5 w-5 text-primary" />
              {running === a.key ? <Loader2 className="h-4 w-4 animate-spin text-primary" /> : null}
            </div>
            <p className="mt-2 text-[13px] font-black leading-tight">{a.label}</p>
            <p className="text-[10px] text-muted-foreground">Executar análise</p>
          </button>
        ))}
      </section>

      {/* Filtros */}
      <div className="flex flex-wrap items-center gap-2">
        {(["pending", "applied", "rejected", "all"] as const).map((s) => (
          <button
            key={s}
            onClick={() => setStatusFilter(s)}
            className={`rounded-full px-3 py-1 text-[11px] font-bold border transition-colors ${
              statusFilter === s ? "bg-primary text-primary-foreground border-primary" : "bg-card border-border text-muted-foreground"
            }`}
          >
            {s === "pending" ? "Pendentes" : s === "applied" ? "Aplicadas" : s === "rejected" ? "Rejeitadas" : "Todas"}
          </button>
        ))}
        <span className="mx-1 h-4 w-px bg-border" />
        {["all", ...AGENTS.map((a) => a.key)].map((k) => (
          <button
            key={k}
            onClick={() => setAgentFilter(k)}
            className={`rounded-full px-3 py-1 text-[11px] font-bold border transition-colors ${
              agentFilter === k ? "bg-foreground text-background border-foreground" : "bg-card border-border text-muted-foreground"
            }`}
          >
            {k === "all" ? "Todos agentes" : agentMeta(k).label}
          </button>
        ))}
        <Button variant="ghost" size="sm" className="ml-auto rounded-full" onClick={() => void refresh()}>
          <RefreshCw className={`h-4 w-4 ${loading ? "animate-spin" : ""}`} />
        </Button>
      </div>

      {/* Fila */}
      {loading ? (
        <div className="py-12 grid place-items-center text-muted-foreground">
          <Loader2 className="h-6 w-6 animate-spin" />
        </div>
      ) : !items.length ? (
        <div className="rounded-2xl border border-dashed p-8 text-center text-sm text-muted-foreground">
          Nenhuma sugestão nesta visão. Execute um agente acima para gerar análises.
        </div>
      ) : (
        <div className="space-y-3">
          {items.map((s) => {
            const meta = agentMeta(s.agent);
            return (
              <article key={s.id} className="rounded-2xl border bg-card p-4 shadow-sm">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant="secondary" className="gap-1 rounded-full">
                    <meta.icon className="h-3 w-3" /> {meta.label}
                  </Badge>
                  <Badge variant="outline" className="rounded-full">{LEVEL_LABEL[s.level] ?? `Nível ${s.level}`}</Badge>
                  {typeof s.seo_score === "number" && (
                    <Badge className="rounded-full" variant={s.seo_score >= 70 ? "default" : "destructive"}>
                      SEO {s.seo_score}/100
                    </Badge>
                  )}
                  {s.sales_potential && (
                    <Badge variant="outline" className="rounded-full">Potencial: {s.sales_potential}</Badge>
                  )}
                  <span className="ml-auto text-[10px] text-muted-foreground">
                    {new Date(s.created_at).toLocaleString("pt-BR")}
                  </span>
                </div>

                <p className="mt-2 text-sm font-bold line-clamp-2">{s.entity_label ?? "Item"}</p>

                {!!s.issues?.length && (
                  <ul className="mt-2 space-y-1">
                    {s.issues.map((i, idx) => (
                      <li key={idx} className="flex gap-1.5 text-[12px] text-muted-foreground">
                        <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0 text-amber-500" />
                        <span>{i}</span>
                      </li>
                    ))}
                  </ul>
                )}

                {s.suggested_value?.title && (
                  <div className="mt-3 rounded-xl bg-muted/50 p-3">
                    <p className="text-[10px] font-bold uppercase text-muted-foreground">Título atual</p>
                    <p className="text-[12px] line-through opacity-70">{s.current_value?.title}</p>
                    <p className="mt-2 text-[10px] font-bold uppercase text-primary">Novo título sugerido</p>
                    <p className="text-[13px] font-semibold">{s.suggested_value.title}</p>
                  </div>
                )}

                {s.suggested_value?.description && (
                  <div className="mt-2 rounded-xl bg-muted/50 p-3">
                    <p className="text-[10px] font-bold uppercase text-primary">Nova descrição sugerida</p>
                    <p className="text-[12px] whitespace-pre-wrap">{s.suggested_value.description}</p>
                  </div>
                )}

                {typeof s.suggested_value?.priority_tier === "number" && (
                  <p className="mt-2 text-[12px]">
                    Posição: <b>{s.current_value?.priority_tier ?? 0}</b> → <b className="text-primary">{s.suggested_value.priority_tier}</b>
                  </p>
                )}

                {!!s.suggested_value?.keywords?.length && (
                  <div className="mt-2 flex flex-wrap gap-1">
                    {s.suggested_value.keywords.map((k: string) => (
                      <span key={k} className="rounded-full bg-primary/10 px-2 py-0.5 text-[10px] font-semibold text-primary">{k}</span>
                    ))}
                  </div>
                )}

                {!!s.suggested_value?.related?.length && (
                  <div className="mt-2 space-y-1">
                    <p className="text-[10px] font-bold uppercase text-muted-foreground">Produtos semelhantes</p>
                    {s.suggested_value.related.map((r: any) => (
                      <p key={r.id} className="text-[12px] text-muted-foreground line-clamp-1">• {r.title} <span className="opacity-60">(afinidade {r.affinity})</span></p>
                    ))}
                  </div>
                )}

                {s.suggested_value?.recommendation && (
                  <p className="mt-2 text-[12px]">
                    Recomendação: <b className="uppercase">{s.suggested_value.recommendation}</b>
                    {s.suggested_value.risk ? ` · risco ${s.suggested_value.risk}` : ""}
                  </p>
                )}

                {s.reason && <p className="mt-2 text-[12px] text-muted-foreground italic">{s.reason}</p>}
                {s.apply_error && <p className="mt-2 text-[12px] text-destructive">Erro ao aplicar: {s.apply_error}</p>}

                {s.status === "pending" ? (
                  <div className="mt-3 flex gap-2">
                    <Button size="sm" className="rounded-full flex-1" disabled={busyId === s.id} onClick={() => decide(s.id, "approve")}>
                      {busyId === s.id ? <Loader2 className="h-4 w-4 animate-spin" /> : <Check className="h-4 w-4 mr-1" />}
                      Aprovar e aplicar
                    </Button>
                    <Button size="sm" variant="outline" className="rounded-full flex-1" disabled={busyId === s.id} onClick={() => decide(s.id, "reject")}>
                      <X className="h-4 w-4 mr-1" /> Rejeitar
                    </Button>
                  </div>
                ) : (
                  <Badge variant="outline" className="mt-3 rounded-full">{s.status}</Badge>
                )}
              </article>
            );
          })}
        </div>
      )}

      {/* Histórico de execuções */}
      {!!runs.length && (
        <section className="rounded-2xl border bg-card p-4">
          <h2 className="text-sm font-black mb-2">Últimas execuções</h2>
          <div className="space-y-1.5">
            {runs.map((r) => (
              <div key={r.id} className="flex items-center gap-2 text-[11px] text-muted-foreground">
                <Badge variant="outline" className="rounded-full">{agentMeta(r.agent).label}</Badge>
                <span>{r.items_analyzed} itens · {r.suggestions_created} sugestões · {r.duration_ms ?? 0}ms</span>
                {r.error && <span className="text-destructive truncate">{r.error}</span>}
                <span className="ml-auto">{new Date(r.created_at).toLocaleString("pt-BR")}</span>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
