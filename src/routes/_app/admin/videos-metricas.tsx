import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { BarChart3, Eye, Heart, Share2, Save, Loader2, TrendingUp } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/_app/admin/videos-metricas")({
  component: AdminVideoMetrics,
  head: () => ({
    meta: [
      { title: "Métricas de Vídeos | Admin AfiliShop" },
      { name: "description", content: "Ajuste visualizações, curtidas e compartilhamentos dos seus próprios vídeos." },
      { property: "og:title", content: "Métricas de Vídeos | Admin AfiliShop" },
      { property: "og:description", content: "Painel administrativo de métricas de vídeos da AfiliShop." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
});

type VideoRow = {
  id: string;
  description: string | null;
  thumbnail_url: string | null;
  video_url: string;
  views_count: number;
  likes_count: number;
  shares_count: number;
  created_at: string;
};

function AdminVideoMetrics() {
  const { user, isAdmin, loading } = useAuth();
  const [rows, setRows] = useState<VideoRow[] | null>(null);
  const [draft, setDraft] = useState<Record<string, { v: string; l: string; s: string }>>({});
  const [savingId, setSavingId] = useState<string | null>(null);
  const [goal, setGoal] = useState<Record<string, { v: string; l: string; s: string; m: string }>>({});
  const [goalSavingId, setGoalSavingId] = useState<string | null>(null);

  useEffect(() => {
    // Avança o crescimento automático programado antes de exibir os números
    void (supabase as any).rpc("tick_video_auto_metrics");
  }, []);

  useEffect(() => {
    if (!user || !isAdmin) return;
    supabase
      .from("social_videos")
      .select("id, description, thumbnail_url, video_url, views_count, likes_count, shares_count, created_at")
      .eq("user_id", user.id)
      .order("created_at", { ascending: false })
      .then(({ data, error }) => {
        if (error) {
          toast.error(error.message);
          setRows([]);
          return;
        }
        const list = (data || []) as VideoRow[];
        setRows(list);
        setDraft(
          Object.fromEntries(
            list.map((r) => [
              r.id,
              { v: String(r.views_count ?? 0), l: String(r.likes_count ?? 0), s: String(r.shares_count ?? 0) },
            ]),
          ),
        );
      });
  }, [user, isAdmin]);

  const save = async (row: VideoRow) => {
    const d = draft[row.id];
    if (!d) return;
    setSavingId(row.id);
    const { error } = await supabase.rpc("admin_set_video_metrics", {
      _video_id: row.id,
      _views: Math.max(0, Number(d.v) || 0),
      _likes: Math.max(0, Number(d.l) || 0),
      _shares: Math.max(0, Number(d.s) || 0),
    });
    setSavingId(null);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Métricas atualizadas");
    setRows((prev) =>
      (prev || []).map((r) =>
        r.id === row.id
          ? { ...r, views_count: Number(d.v) || 0, likes_count: Number(d.l) || 0, shares_count: Number(d.s) || 0 }
          : r,
      ),
    );
  };

  const scheduleGoal = async (row: VideoRow) => {
    const g = goal[row.id];
    if (!g) return;
    setGoalSavingId(row.id);
    const { error } = await (supabase as any).rpc("set_video_metric_goal", {
      _video_id: row.id,
      _target_views: Math.max(0, Number(g.v) || 0),
      _target_likes: Math.max(0, Number(g.l) || 0),
      _target_shares: Math.max(0, Number(g.s) || 0),
      _duration_minutes: Math.max(1, Number(g.m) || 60),
    });
    setGoalSavingId(null);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Crescimento automático programado");
  };

  if (loading) return <div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>;
  if (!isAdmin)
    return <div className="p-6 text-center text-sm text-muted-foreground">Acesso restrito a administradores.</div>;

  return (
    <div className="container mx-auto max-w-3xl space-y-6 p-4 md:p-6">
      <div className="flex items-center gap-3">
        <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-primary/10">
          <BarChart3 className="h-5 w-5 text-primary" />
        </div>
        <div>
          <h1 className="text-2xl font-bold">Métricas dos meus vídeos</h1>
          <p className="text-sm text-muted-foreground">
            Ajuste visualizações, curtidas e compartilhamentos apenas dos vídeos publicados por você.
          </p>
        </div>
      </div>

      {rows === null ? (
        <div className="p-6 text-center text-sm text-muted-foreground">Carregando vídeos...</div>
      ) : rows.length === 0 ? (
        <div className="rounded-xl border border-dashed p-8 text-center text-sm text-muted-foreground">
          Você ainda não publicou nenhum vídeo.
        </div>
      ) : (
        <div className="space-y-3">
          {rows.map((row) => (
            <div key={row.id} className="rounded-xl border bg-card p-3">
              <div className="flex gap-3">
                <div className="h-20 w-14 shrink-0 overflow-hidden rounded-lg bg-muted">
                  {row.thumbnail_url ? (
                    <img src={row.thumbnail_url} alt="" className="h-full w-full object-cover" />
                  ) : (
                    <video src={row.video_url} muted playsInline className="h-full w-full object-cover" />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="line-clamp-2 text-sm font-semibold">
                    {row.description?.trim() || "Sem descrição"}
                  </p>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    {new Date(row.created_at).toLocaleDateString("pt-BR")}
                  </p>
                </div>
              </div>

              <div className="mt-3 grid grid-cols-3 gap-2">
                <MetricField
                  icon={<Eye className="h-3.5 w-3.5" />}
                  label="Views"
                  value={draft[row.id]?.v ?? "0"}
                  onChange={(v) => setDraft((p) => ({ ...p, [row.id]: { ...p[row.id], v } }))}
                />
                <MetricField
                  icon={<Heart className="h-3.5 w-3.5" />}
                  label="Curtidas"
                  value={draft[row.id]?.l ?? "0"}
                  onChange={(l) => setDraft((p) => ({ ...p, [row.id]: { ...p[row.id], l } }))}
                />
                <MetricField
                  icon={<Share2 className="h-3.5 w-3.5" />}
                  label="Compart."
                  value={draft[row.id]?.s ?? "0"}
                  onChange={(s) => setDraft((p) => ({ ...p, [row.id]: { ...p[row.id], s } }))}
                />
              </div>

              <div className="mt-4 rounded-lg border border-dashed bg-muted/30 p-3">
                <div className="mb-2 flex items-center gap-2 text-xs font-bold text-primary">
                  <TrendingUp className="h-3.5 w-3.5" />
                  Crescimento automático (natural)
                </div>
                <div className="grid grid-cols-4 gap-2">
                  <MetricField
                    icon={<Eye className="h-3.5 w-3.5" />}
                    label="Meta views"
                    value={goal[row.id]?.v ?? ""}
                    onChange={(v) =>
                      setGoal((p) => ({ ...p, [row.id]: { ...(p[row.id] ?? { v: "", l: "", s: "", m: "60" }), v } }))
                    }
                  />
                  <MetricField
                    icon={<Heart className="h-3.5 w-3.5" />}
                    label="Meta likes"
                    value={goal[row.id]?.l ?? ""}
                    onChange={(l) =>
                      setGoal((p) => ({ ...p, [row.id]: { ...(p[row.id] ?? { v: "", l: "", s: "", m: "60" }), l } }))
                    }
                  />
                  <MetricField
                    icon={<Share2 className="h-3.5 w-3.5" />}
                    label="Meta compart."
                    value={goal[row.id]?.s ?? ""}
                    onChange={(s) =>
                      setGoal((p) => ({ ...p, [row.id]: { ...(p[row.id] ?? { v: "", l: "", s: "", m: "60" }), s } }))
                    }
                  />
                  <MetricField
                    icon={<TrendingUp className="h-3.5 w-3.5" />}
                    label="Minutos"
                    value={goal[row.id]?.m ?? "60"}
                    onChange={(m) =>
                      setGoal((p) => ({ ...p, [row.id]: { ...(p[row.id] ?? { v: "", l: "", s: "", m: "60" }), m } }))
                    }
                  />
                </div>
                <p className="mt-2 text-[11px] text-muted-foreground">
                  Os números sobem sozinhos e de forma orgânica (poucos no início, acelerando depois) até atingir a meta
                  dentro do tempo definido.
                </p>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="mt-2 w-full"
                  disabled={goalSavingId === row.id}
                  onClick={() => scheduleGoal(row)}
                >
                  {goalSavingId === row.id ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <TrendingUp className="h-4 w-4" />
                  )}
                  Programar crescimento
                </Button>
              </div>

              <Button
                type="button"
                onClick={() => save(row)}
                disabled={savingId === row.id}
                className="mt-3 w-full"
                size="sm"
              >
                {savingId === row.id ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Save className="h-4 w-4" />
                )}
                Salvar métricas
              </Button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

function MetricField({
  icon,
  label,
  value,
  onChange,
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
  onChange: (value: string) => void;
}) {
  return (
    <div className="space-y-1">
      <Label className="flex items-center gap-1 text-[11px] font-semibold text-muted-foreground">
        {icon}
        {label}
      </Label>
      <Input
        type="number"
        min={0}
        inputMode="numeric"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="h-9"
      />
    </div>
  );
}
