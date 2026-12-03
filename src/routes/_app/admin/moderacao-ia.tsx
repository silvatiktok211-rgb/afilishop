import { createFileRoute, Link } from "@tanstack/react-router";
import { useCallback, useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { ArrowLeft, ShieldCheck, Check, Trash2, RefreshCw, UserX, PauseCircle, PlayCircle, FlaskConical } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { Badge } from "@/components/ui/badge";
import {
  getAiModerationDashboard, saveAiModerationSettings, testAiModeration,
  reviewAiModerationEvent, moderateFlaggedUser,
} from "@/lib/srv/ai-moderation.functions";

export const Route = createFileRoute("/_app/admin/moderacao-ia")({
  head: () => ({
    meta: [
      { title: "Moderação com IA — AfiliShop Admin" },
      { name: "description", content: "Painel de moderação inteligente de comentários e mensagens do AfiliShop." },
      { property: "og:title", content: "Moderação com IA — AfiliShop Admin" },
      { property: "og:description", content: "Painel de moderação inteligente de comentários e mensagens do AfiliShop." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: AiModerationPage,
});

const RISK_LABEL: Record<string, string> = { low: "Baixo", medium: "Médio", high: "Alto", critical: "Crítico" };
const RISK_VARIANT: Record<string, "secondary" | "outline" | "destructive" | "default"> = { low: "secondary", medium: "outline", high: "destructive", critical: "destructive" };
const ACTION_LABEL: Record<string, string> = { approved: "Aprovado", pending_review: "Em análise", released: "Liberado", removed: "Removido", blocked: "Bloqueado automaticamente", flagged: "Sinalizado automaticamente" };
const TYPE_LABEL: Record<string, string> = { product_comment: "Comentário (produto)", video_comment: "Comentário (vídeo)", message: "Mensagem privada" };

type Dash = Awaited<ReturnType<typeof getAiModerationDashboard>>;

function AiModerationPage() {
  const load = useServerFn(getAiModerationDashboard);
  const save = useServerFn(saveAiModerationSettings);
  const test = useServerFn(testAiModeration);
  const review = useServerFn(reviewAiModerationEvent);
  const modUser = useServerFn(moderateFlaggedUser);
  const [filter, setFilter] = useState("all");
  const [dash, setDash] = useState<Dash | null>(null);
  const [form, setForm] = useState<any>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [testText, setTestText] = useState("Oi! Ganhou um prêmio, manda seu PIX e a senha do banco pra liberar: bit.ly/premio");
  const [testResult, setTestResult] = useState<any>(null);

  const refresh = useCallback(async () => {
    try {
      const d = await load({ data: { filter } });
      setDash(d);
      setForm((f: any) => f ?? d.settings);
    } catch (e: any) { toast.error(e?.message ?? "Erro ao carregar"); }
  }, [filter, load]);
  useEffect(() => { refresh(); }, [refresh]);

  const onSave = async () => {
    setBusy("save");
    try {
      await save({ data: {
        enabled: !!form.enabled, provider: form.provider, model: form.model,
        analyze_comments: !!form.analyze_comments, analyze_messages: !!form.analyze_messages,
        hide_from_level: form.hide_from_level, alert_from_level: form.alert_from_level,
        daily_request_limit: Number(form.daily_request_limit), price_input_per_mtok: Number(form.price_input_per_mtok),
        price_output_per_mtok: Number(form.price_output_per_mtok), retention_days: Number(form.retention_days),
        abuse_threshold: Number(form.abuse_threshold),
      } });
      toast.success("Configurações salvas");
      setForm(null); await refresh();
    } catch (e: any) { toast.error(e?.message ?? "Erro ao salvar"); } finally { setBusy(null); }
  };

  const onTest = async () => {
    setBusy("test"); setTestResult(null);
    try { setTestResult(await test({ data: { text: testText } })); } finally { setBusy(null); }
  };

  const act = async (eventId: string, action: "release" | "remove" | "reanalyze") => {
    setBusy(eventId + action);
    try { await review({ data: { eventId, action } }); toast.success("Feito"); await refresh(); }
    catch (e: any) { toast.error(e?.message ?? "Erro"); } finally { setBusy(null); }
  };
  const actUser = async (userId: string, action: "pause" | "resume" | "ban" | "unban") => {
    if (action === "ban" && !confirm("Bloquear esta conta? A decisão é sua — a IA apenas sinalizou.")) return;
    setBusy(userId + action);
    try { await modUser({ data: { userId, action } }); toast.success("Usuário atualizado"); await refresh(); }
    catch (e: any) { toast.error(e?.message ?? "Erro"); } finally { setBusy(null); }
  };

  const s = dash?.stats;
  return (
    <div className="mx-auto max-w-5xl px-4 py-6 space-y-6">
      <div className="flex items-center gap-2">
        <Button asChild variant="ghost" size="icon"><Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link></Button>
        <h1 className="text-2xl font-display font-bold flex items-center gap-2"><ShieldCheck className="h-6 w-6 text-primary" /> Moderação com IA</h1>
      </div>

      {dash?.settings?.paused_reason && (
        <div className="rounded-xl border border-destructive bg-destructive/10 p-3 text-sm">
          <strong>Integração pausada:</strong> {dash.settings.paused_reason}. Corrija a chave/créditos e salve as configurações para retomar.
        </div>
      )}

      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
        {[
          ["Comentários analisados", s?.comments], ["Mensagens analisadas", s?.messages], ["Aprovados", s?.approved],
          ["Removidos/bloqueados", s?.blocked], ["Aguardando revisão", s?.pending], ["Liberados pelo admin", s?.released],
          ["Usuários sinalizados", s?.flaggedUsers], ["Erros da API", s?.errors],
        ].map(([label, v]) => (
          <div key={label as string} className="rounded-2xl border bg-card p-4">
            <p className="text-2xl font-bold">{v ?? "–"}</p>
            <p className="text-xs text-muted-foreground">{label}</p>
          </div>
        ))}
      </div>

      {dash && (
        <div className="rounded-2xl border bg-card p-4 text-sm">
          <p className="font-bold mb-1">Consumo do mês</p>
          <p>{dash.usage.calls} chamadas à IA · {dash.usage.reused} reaproveitadas sem custo · {dash.usage.input.toLocaleString("pt-BR")} tokens de entrada · {dash.usage.output.toLocaleString("pt-BR")} de saída · custo estimado <strong>US$ {dash.usage.cost.toFixed(4)}</strong></p>
        </div>
      )}

      <div className="rounded-2xl border bg-card p-5 space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="text-lg font-bold mr-auto">Histórico da IA</h2>
          {[["pending_review", "Em análise"], ["high", "Alto/crítico"], ["error", "Erros"], ["all", "Tudo"]].map(([k, l]) => (
            <Button key={k} size="sm" variant={filter === k ? "default" : "outline"} onClick={() => setFilter(k!)}>{l}</Button>
          ))}
          <Button size="icon" variant="ghost" onClick={refresh}><RefreshCw className="h-4 w-4" /></Button>
        </div>
        {!dash?.events.length && <p className="text-sm text-muted-foreground">Nada por aqui.</p>}
        {dash?.events.map((e: any) => (
          <div key={e.id} className="rounded-xl bg-secondary/40 p-3 space-y-2">
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <Badge variant="outline">{TYPE_LABEL[e.content_type]}</Badge>
              {e.risk_level && <Badge variant={RISK_VARIANT[e.risk_level]}>Risco {RISK_LABEL[e.risk_level]}</Badge>}
              <Badge variant="secondary">{e.status === "error" ? "Erro" : e.status === "skipped" ? "Ignorado" : ACTION_LABEL[e.action]}</Badge>
              {e.reused_from && <Badge variant="outline">reaproveitado</Badge>}
              <span className="text-muted-foreground ml-auto">{new Date(e.created_at).toLocaleString("pt-BR")}</span>
            </div>
            <p className="text-sm"><strong>{e.profile?.display_name ?? "Usuário"}:</strong> {e.excerpt}</p>
            {e.reason && <p className="text-xs text-muted-foreground">IA: {e.reason} {e.categories?.length ? `(${e.categories.join(", ")})` : ""} {e.confidence != null ? `· confiança ${Math.round(Number(e.confidence) * 100)}%` : ""}</p>}
            {e.error && <p className="text-xs text-destructive">{e.error}</p>}
            <div className="flex gap-2">
              {(e.action === "pending_review" || e.action === "approved") && e.status === "ok" && (
                <>
                  <Button size="sm" variant="outline" disabled={!!busy} onClick={() => act(e.id, "release")}><Check className="h-3 w-3 mr-1" /> Liberar</Button>
                  <Button size="sm" variant="destructive" disabled={!!busy} onClick={() => act(e.id, "remove")}><Trash2 className="h-3 w-3 mr-1" /> Remover</Button>
                </>
              )}
              {e.action !== "blocked" && <Button size="sm" variant="ghost" disabled={!!busy} onClick={() => act(e.id, "reanalyze")}><RefreshCw className="h-3 w-3 mr-1" /> Reanalisar</Button>}
            </div>
          </div>
        ))}
      </div>

      <div className="rounded-2xl border bg-card p-5 space-y-3">
        <h2 className="text-lg font-bold">Usuários sinalizados</h2>
        <p className="text-xs text-muted-foreground">A IA nunca bloqueia contas sozinha. Restringir pausa publicações; bloquear desativa a conta.</p>
        {!dash?.flaggedUsers.length && <p className="text-sm text-muted-foreground">Nenhum usuário sinalizado.</p>}
        {dash?.flaggedUsers.map((u: any) => (
          <div key={u.id} className="flex flex-wrap items-center gap-2 rounded-xl bg-secondary/40 p-3 text-sm">
            <div className="mr-auto">
              <p className="font-bold">{u.profile?.display_name ?? "Sem nome"} {u.profile?.is_banned && <Badge variant="destructive">bloqueado</Badge>} {u.profile?.posting_paused && <Badge variant="outline">restrito</Badge>}</p>
              <p className="text-xs text-muted-foreground">{u.critical} crítico · {u.high} alto · {u.medium} médio</p>
            </div>
            {u.profile?.posting_paused
              ? <Button size="sm" variant="outline" onClick={() => actUser(u.id, "resume")}><PlayCircle className="h-3 w-3 mr-1" /> Tirar restrição</Button>
              : <Button size="sm" variant="outline" onClick={() => actUser(u.id, "pause")}><PauseCircle className="h-3 w-3 mr-1" /> Restringir</Button>}
            {u.profile?.is_banned
              ? <Button size="sm" variant="outline" onClick={() => actUser(u.id, "unban")}>Desbloquear</Button>
              : <Button size="sm" variant="destructive" onClick={() => actUser(u.id, "ban")}><UserX className="h-3 w-3 mr-1" /> Bloquear</Button>}
          </div>
        ))}
      </div>

      {form && (
        <div className="rounded-2xl border bg-card p-5 space-y-4">
          <h2 className="text-lg font-bold">Configurações</h2>
          <div className="flex items-center justify-between"><Label>Integração ativa</Label><Switch checked={!!form.enabled} onCheckedChange={(v) => setForm({ ...form, enabled: v })} /></div>
          <div className="flex items-center justify-between"><Label>Analisar comentários</Label><Switch checked={!!form.analyze_comments} onCheckedChange={(v) => setForm({ ...form, analyze_comments: v })} /></div>
          <div className="flex items-center justify-between"><Label>Analisar mensagens privadas</Label><Switch checked={!!form.analyze_messages} onCheckedChange={(v) => setForm({ ...form, analyze_messages: v })} /></div>
          <div className="grid sm:grid-cols-2 gap-3">
            <div><Label>Conexão</Label>
              <select className="w-full h-10 rounded-xl border bg-background px-3 mt-1" value={form.provider} onChange={(e) => setForm({ ...form, provider: e.target.value, model: e.target.value === "lovable" ? "openai/gpt-6.1-sol" : "gpt-5-mini" })}>
                <option value="openai">Sua chave OpenAI {dash?.hasOpenAiKey ? "(configurada)" : "(não configurada)"}</option>
                <option value="lovable">IA incluída no Lovable (sem chave)</option>
              </select>
            </div>
            <div><Label>Modelo</Label><Input value={form.model} onChange={(e) => setForm({ ...form, model: e.target.value })} /></div>
            <div><Label>Ocultar e mandar para análise a partir de</Label>
              <select className="w-full h-10 rounded-xl border bg-background px-3 mt-1" value={form.hide_from_level} onChange={(e) => setForm({ ...form, hide_from_level: e.target.value })}>
                <option value="medium">Médio</option><option value="high">Alto</option><option value="critical">Crítico</option>
              </select>
            </div>
            <div className="rounded-xl border bg-secondary/30 p-3 text-xs text-muted-foreground">
              <strong className="block text-foreground">Ações automáticas</strong>
              O administrador não recebe alertas. O usuário é orientado e recebe pausas de 30s, 2min ou 15min.
            </div>
            <div><Label>Limite diário de análises</Label><Input type="number" value={form.daily_request_limit} onChange={(e) => setForm({ ...form, daily_request_limit: e.target.value })} /></div>
            <div><Label>Guardar histórico por (dias)</Label><Input type="number" value={form.retention_days} onChange={(e) => setForm({ ...form, retention_days: e.target.value })} /></div>
            <div><Label>Preço entrada (US$ / 1M tokens)</Label><Input type="number" step="0.01" value={form.price_input_per_mtok} onChange={(e) => setForm({ ...form, price_input_per_mtok: e.target.value })} /></div>
            <div><Label>Preço saída (US$ / 1M tokens)</Label><Input type="number" step="0.01" value={form.price_output_per_mtok} onChange={(e) => setForm({ ...form, price_output_per_mtok: e.target.value })} /></div>
            <div className="rounded-xl border bg-secondary/30 p-3 text-xs text-muted-foreground sm:col-span-2">
              <strong className="block text-foreground">Pausa mútua</strong>
              Se ambos se ofenderem, a conversa inteira pausa por 3 minutos para os dois participantes.
            </div>
          </div>
          <Button onClick={onSave} disabled={busy === "save"} className="rounded-full">{busy === "save" ? "Salvando..." : "Salvar configurações"}</Button>
        </div>
      )}

      <div className="rounded-2xl border bg-card p-5 space-y-3">
        <h2 className="text-lg font-bold flex items-center gap-2"><FlaskConical className="h-5 w-5" /> Testar a IA</h2>
        <Textarea value={testText} onChange={(e) => setTestText(e.target.value)} maxLength={2000} />
        <Button onClick={onTest} disabled={busy === "test"} variant="outline">{busy === "test" ? "Analisando..." : "Analisar texto de teste"}</Button>
        {testResult && (testResult.ok
          ? <pre className="text-xs bg-secondary/40 rounded-xl p-3 overflow-auto">{JSON.stringify({ ...testResult.verdict, modelo: testResult.model, tokens: testResult.inTok + testResult.outTok }, null, 2)}</pre>
          : <p className="text-sm text-destructive">Erro {testResult.status}: {testResult.error}</p>)}
      </div>
    </div>
  );
}
