import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { CheckCircle2, CircleHelp, Eye, Loader2, Play, RefreshCw, ShieldAlert, XCircle } from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription } from "@/components/ui/dialog";
import {
  getAdminVideoReviewQueue,
  decideAdminVideoReview,
  type AdminVideoReviewRow,
} from "@/lib/server-functions";

const statusLabel: Record<string, string> = {
  candidate: "Aguardando decisão",
  pending: "Na fila da IA",
  processing: "Análise em andamento",
  manual_review: "Encaminhado para revisão",
};
const outcomeLabel: Record<string, string> = {
  approved: "Revisão aprovada",
  rejected: "Vídeo restringido",
  needs_more_info: "Pendente de investigação",
};
const signalLabel: Record<string, string> = {
  sensitive_conflict: "Conflito sensível",
  dangerous_activity: "Atividade perigosa",
  age_18: "Possível restrição etária",
  ai_generated: "Origem artificial indicada na análise",
};

export function VideoReviewQueue() {
  const { isAdmin, loading: authLoading } = useAuth();
  const loadQueue = useServerFn(getAdminVideoReviewQueue);
  const sendDecision = useServerFn(decideAdminVideoReview);
  const loadQueueRef = useRef(loadQueue);
  loadQueueRef.current = loadQueue;
  const [rows, setRows] = useState<AdminVideoReviewRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [decisionsReady, setDecisionsReady] = useState(false);
  const [truncated, setTruncated] = useState(false);
  const [filter, setFilter] = useState<"pending" | "critical" | "ai" | "reviewed" | "all">("pending");
  const [search, setSearch] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [origin, setOrigin] = useState<"unknown" | "suspected_ai" | "no_indication">("unknown");
  const [reason, setReason] = useState("");
  const [saving, setSaving] = useState(false);
  const [videoPlayed, setVideoPlayed] = useState(false);
  const [videoError, setVideoError] = useState(false);

  const load = useCallback(async (initial = false) => {
    if (!isAdmin) return;
    if (initial) setLoading(true);
    else setRefreshing(true);
    try {
      const response = await loadQueueRef.current();
      setRows(response.rows);
      setDecisionsReady(response.decisionsReady);
      setTruncated(response.truncated);
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Falha ao consultar a revisão.");
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [isAdmin]);

  useEffect(() => {
    if (authLoading) return;
    if (isAdmin) void load(true);
    else setLoading(false);
  }, [authLoading, isAdmin, load]);

  const selected = rows.find(r => r.id === selectedId) ?? null;
  const pendingCount = rows.filter(r => (!r.decision || r.decision === "needs_more_info") && r.status === "candidate").length;
  const visible = useMemo(() => rows.filter(row => {
    if (filter === "pending" && (row.decision && row.decision !== "needs_more_info" || row.status !== "candidate")) return false;
    if (filter === "reviewed" && (!row.decision || row.decision === "needs_more_info")) return false;
    if (filter === "critical" && (row.decision && row.decision !== "needs_more_info" || !row.candidate?.suggestTemporaryHide)) return false;
    if (filter === "ai" && !row.candidate?.labels?.includes("ai_generated")) return false;
    const needle = search.trim().toLocaleLowerCase("pt-BR");
    return !needle || [row.description, row.ownerName, row.videoId].some(t => t.toLocaleLowerCase("pt-BR").includes(needle));
  }), [rows, filter, search]);

  const open = (row: AdminVideoReviewRow) => {
    setOrigin(row.aiOriginAssessment ?? "unknown");
    setReason("");
    setVideoPlayed(false);
    setVideoError(false);
    setSelectedId(row.id);
  };

  const decide = async (decision: "approved" | "rejected" | "needs_more_info") => {
    if (!selected || saving || !decisionsReady || (selected.decision && selected.decision !== "needs_more_info") || selected.status !== "candidate") return;
    if (decision === "needs_more_info" && selected.decision === "needs_more_info") return;
    if (decision === "approved" && (!videoPlayed || videoError)) {
      toast.error("Reproduza o vídeo antes de aprovar.");
      return;
    }
    if (reason.trim().length < 3) {
      toast.error("Descreva o motivo da decisão (mínimo 3 caracteres).");
      return;
    }
    if (decision === "rejected" && !window.confirm("Restringir este vídeo? Ele ficará oculto do feed até outra intervenção administrativa.")) return;
    setSaving(true);
    try {
      const result = await sendDecision({ data: {
        jobId: selected.id,
        decision,
        aiOriginAssessment: origin,
        reason: reason.trim(),
      } });
      if (!result.ok) throw new Error("A decisão não foi confirmada.");
      toast.success(decision === "rejected" ? "Vídeo restringido e decisão registrada." : "Decisão registrada no histórico.");
      setSelectedId(null);
      await load();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Erro ao registrar decisão.");
    } finally {
      setSaving(false);
    }
  };

  if (authLoading || (isAdmin && loading)) {
    return <section id="revisao" className="rounded-2xl border bg-card p-6 text-sm text-muted-foreground"><Loader2 className="inline h-4 w-4 animate-spin mr-2" />Carregando fila de revisão...</section>;
  }
  if (!isAdmin) {
    return <section id="revisao" className="rounded-2xl border p-5 text-sm text-muted-foreground">Somente administradores podem revisar vídeos.</section>;
  }

  return (
    <section id="revisao" className="scroll-mt-20 rounded-2xl border bg-card p-4 sm:p-6 space-y-4">
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-xl font-bold"><ShieldAlert className="h-5 w-5 text-primary" /> Revisão humana de vídeos</h2>
          <p className="mt-1 text-xs text-muted-foreground">
            {pendingCount} análises candidatas aguardando sua avaliação. Alertas da IA são sugestões, não decisões.
          </p>
          <p className="mt-1 text-xs text-muted-foreground">
            {rows.filter(r => (!r.decision || r.decision === "needs_more_info") && r.candidate?.suggestTemporaryHide).length} com alerta grave de ocultação preventiva.
          </p>
        </div>
        <Button type="button" size="sm" variant="outline" onClick={() => void load()} disabled={refreshing}>
          <RefreshCw className={`h-4 w-4 mr-2 ${refreshing ? "animate-spin" : ""}`} /> Atualizar
        </Button>
      </header>

      {!decisionsReady && !error && (
        <p className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs">
          A fila pode ser consultada, mas as decisões ainda não estão disponíveis: é necessário aplicar a migração administrativa do banco. Nenhuma alteração será realizada até lá.
        </p>
      )}
      {truncated && <p className="text-xs text-muted-foreground">Exibindo as 100 análises mais recentes; a paginação completa ainda não está disponível.</p>}
      {error && <div role="alert" className="rounded-lg border border-destructive/40 p-3 text-sm text-destructive">{error}<Button size="sm" variant="outline" className="ml-3" onClick={() => void load()}>Tentar novamente</Button></div>}

      <div className="flex flex-wrap gap-2">
        {(["pending", "critical", "ai", "reviewed", "all"] as const).map(value => (
          <Button key={value} type="button" size="sm" variant={filter === value ? "default" : "outline"} onClick={() => setFilter(value)}>
            {value === "pending" ? "Pendentes" : value === "critical" ? "Graves" : value === "ai" ? "IA" : value === "reviewed" ? "Decididos" : "Todos"}
          </Button>
        ))}
      </div>
      <Input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por autor, descrição ou ID do vídeo..." aria-label="Buscar vídeos em revisão" />
      {visible.length === 0 && !error ? (
        <div className="rounded-xl border border-dashed p-6 text-center text-sm text-muted-foreground">
          Nenhum vídeo nesta seleção.
        </div>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          {visible.map(row => (
            <article key={row.id} className="flex gap-3 rounded-xl border p-3 min-w-0">
              <div className="h-28 w-20 shrink-0 overflow-hidden rounded-lg bg-muted">
                {row.thumbnailUrl ? <img src={row.thumbnailUrl} alt="" loading="lazy" className="h-full w-full object-cover" /> : <div className="flex h-full items-center justify-center"><Play className="h-6 w-6 text-muted-foreground" /></div>}
              </div>
              <div className="flex min-w-0 flex-1 flex-col gap-1">
                <span className="truncate text-xs font-semibold">{row.ownerName}</span>
                <p className="line-clamp-2 text-sm">{row.description || "Sem descrição"}</p>
                <p className="text-xs text-muted-foreground">{row.decision ? outcomeLabel[row.decision] : statusLabel[row.status] || row.status}</p>
                {row.candidate?.suggestTemporaryHide && (!row.decision || row.decision === "needs_more_info") && <p className="text-xs font-semibold text-destructive">ALERTA GRAVE · prioridade</p>}
                {(row.candidate?.labels?.length ?? 0) > 0 && (
                  <p className="text-xs text-amber-700 dark:text-amber-300 line-clamp-2">
                    {(row.candidate?.labels ?? []).map(l => signalLabel[l] || l).join(" · ")}
                  </p>
                )}
                <Button type="button" size="sm" variant="outline" className="mt-auto w-fit" onClick={() => open(row)}>
                  <Eye className="mr-1.5 h-4 w-4" /> Assistir e revisar
                </Button>
              </div>
            </article>
          ))}
        </div>
      )}

      <Dialog open={!!selected} onOpenChange={openValue => { if (!openValue && !saving) setSelectedId(null); }}>
        <DialogContent className="max-h-[94vh] overflow-y-auto sm:max-w-xl">
          <DialogHeader>
            <DialogTitle>Revisão do vídeo</DialogTitle>
            <DialogDescription>Assista ao vídeo antes de registrar a decisão. A avaliação humana não comprova a origem artificial.</DialogDescription>
          </DialogHeader>
          {selected && (
            <div className="space-y-4">
              {selected.videoUrl ? (
                <video key={selected.videoId} src={selected.videoUrl} poster={selected.thumbnailUrl || undefined}
                  controls playsInline preload="metadata" onPlay={() => setVideoPlayed(true)} onError={() => { setVideoError(true); setVideoPlayed(false); }}
                  className="mx-auto max-h-[44vh] w-full rounded-xl bg-black object-contain" />
              ) : (
                <p className="rounded-lg border p-4 text-sm text-muted-foreground">O arquivo do vídeo não está disponível para reprodução.</p>
              )}
              <div className="text-sm">
                <p className="font-semibold">{selected.ownerName}</p>
                <p className="mt-1">{selected.description || "Sem descrição"}</p>
                <p className="mt-1 text-xs text-muted-foreground">Estado: {selected.decision ? outcomeLabel[selected.decision] : statusLabel[selected.status] || selected.status}</p>
                <p className="mt-1 text-xs text-muted-foreground">Revisão IA: {selected.candidate?.needsReview ? "avaliação humana solicitada" : "sem alerta obrigatório"}.</p>
              </div>
              <div className="space-y-2 rounded-xl border p-3 text-sm">
                <p className="font-semibold">O que a IA identificou</p>
                {selected.candidate?.suggestTemporaryHide ? (
                  <p className="font-semibold text-destructive">Alerta grave: sugeriu ocultação preventiva. Isso requer verificação humana.</p>
                ) : (
                  <p className="text-xs text-muted-foreground">Sem sinal de ocultação preventiva registrado. Isso não garante segurança.</p>
                )}
                {selected.candidate?.labels?.length ? (
                  <ul className="list-inside list-disc space-y-1">
                    {selected.candidate.labels.map(label => <li key={label}>{signalLabel[label] || label}</li>)}
                  </ul>
                ) : <p className="text-xs text-muted-foreground">Nenhum rótulo específico foi disponibilizado nessa análise.</p>}
                {!!selected.candidate?.frameObservations?.length && (
                  <div className="space-y-1">
                    <p className="font-semibold">Classificação por quadro</p>
                    {selected.candidate.frameObservations.map(observation => {
                      const categories: Record<string, string> = {
                        none: "sem risco visual específico identificado",
                        sensitive_conflict: "possível conflito sensível",
                        dangerous_activity: "possível atividade perigosa",
                        mature_theme: "possível tema adulto",
                        prohibited: "possível conteúdo proibido",
                        uncertain: "inconclusivo",
                        unavailable: "sem resultado utilizável",
                      };
                      return <p key={observation.frame} className="text-xs">
                        Quadro {observation.frame}: {categories[observation.category] || "sinal não catalogado"}
                        {observation.syntheticSuspicion === true && " · suspeita visual de IA (não comprovada)"}
                      </p>;
                    })}
                  </div>
                )}
                <p className="text-xs text-muted-foreground">Este resultado resume sinais de quadros. Não inclui transcrição do áudio, explicação detalhada ou porcentagem de confiança.</p>
              </div>
              {(!selected.decision || selected.decision === "needs_more_info") && selected.status === "candidate" && decisionsReady && (
                <div className="space-y-3">
                  {selected.decision === "needs_more_info" && (
                    <p className="rounded-lg border p-3 text-sm">Investigação solicitada anteriormente. Você pode concluir agora a análise deste vídeo. {selected.reviewerReason && <span>Motivo anterior: {selected.reviewerReason}</span>}</p>
                  )}
                  <div className="space-y-1">
                    <Label htmlFor="origin-assessment">Avaliação da origem (não é verificação de procedência)</Label>
                    <select id="origin-assessment" value={origin} onChange={e => setOrigin(e.target.value as typeof origin)} className="w-full rounded-lg border bg-background px-3 py-2 text-sm">
                      <option value="unknown">Não é possível determinar</option>
                      <option value="suspected_ai">Parece produzido com IA</option>
                      <option value="no_indication">Não encontrei indícios de IA</option>
                    </select>
                  </div>
                  <div className="space-y-1">
                    <Label htmlFor="review-reason">Motivo da decisão</Label>
                    <Textarea id="review-reason" value={reason} onChange={e => setReason(e.target.value)} maxLength={500} placeholder="O que você observou no vídeo?" rows={3} />
                  </div>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                    <Button type="button" disabled={saving || reason.trim().length < 3 || !selected.videoUrl || !videoPlayed || videoError || !selected.isActive || selected.moderationDisabled} onClick={() => void decide("approved")}>
                      <CheckCircle2 className="mr-1 h-4 w-4" /> Aprovar revisão
                    </Button>
                    <Button type="button" variant="outline" disabled={saving || reason.trim().length < 3 || selected.decision === "needs_more_info"} onClick={() => void decide("needs_more_info")}>
                      <CircleHelp className="mr-1 h-4 w-4" /> Investigar
                    </Button>
                    <Button type="button" variant="destructive" disabled={saving || reason.trim().length < 3} onClick={() => void decide("rejected")}>
                      <XCircle className="mr-1 h-4 w-4" /> Restringir vídeo
                    </Button>
                  </div>
                  <p className="text-xs text-muted-foreground">Aprovar não reativa vídeos bloqueados por outras regras. Restringir oculta a publicação e registra auditoria.</p>
                </div>
              )}
              {selected.decision && selected.decision !== "needs_more_info" && (
                <div className="space-y-1 rounded-lg border p-3 text-sm">
                  <p className="font-semibold">{outcomeLabel[selected.decision] || selected.decision}</p>
                  <p className="text-xs text-muted-foreground">Revisão concluída em {selected.reviewedAt ? new Date(selected.reviewedAt).toLocaleString("pt-BR") : "data não informada"}.</p>
                  {selected.reviewerReason && <p>Justificativa: {selected.reviewerReason}</p>}
                  <p>Avaliação de origem: {selected.aiOriginAssessment === "suspected_ai" ? "Parece gerado por IA" : selected.aiOriginAssessment === "no_indication" ? "Sem indícios de IA" : "Indeterminada"}</p>
                </div>
              )}
              {!decisionsReady && <p className="text-xs text-muted-foreground">Decisões ainda indisponíveis até a migração do banco ser aplicada.</p>}
            </div>
          )}
        </DialogContent>
      </Dialog>
    </section>
  );
}
