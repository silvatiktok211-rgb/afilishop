import { createFileRoute } from "@tanstack/react-router";
import { useCallback, useEffect, useMemo, useState } from "react";
import {
  BarChart3,
  Bookmark,
  Eye,
  Heart,
  Loader2,
  MessageCircle,
  RefreshCw,
  Share2,
  Trash2,
  Play,
} from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { VideoReviewQueue } from "@/components/admin/VideoReviewQueue";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

export const Route = createFileRoute("/_app/admin/videos-metricas")({
  component: AdminVideoMetrics,
  head: () => ({
    meta: [
      { title: "Métricas de vídeos | Admin AfiliShop" },
      {
        name: "description",
        content:
          "Acompanhe e ajuste as métricas de visualizações, curtidas, comentários, compartilhamentos e salvamentos dos vídeos da AfiliShop.",
      },
      { property: "og:title", content: "Métricas de vídeos | Admin AfiliShop" },
      {
        property: "og:description",
        content: "Painel administrativo de métricas dos vídeos da AfiliShop.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
});

type VideoRow = {
  id: string;
  user_id: string;
  description: string | null;
  thumbnail_url: string | null;
  video_url: string;
  views_count: number;
  likes_count: number;
  comments_count: number;
  shares_count: number;
  saves_count: number;
  created_at: string;
  author_name?: string;
};

const compact = new Intl.NumberFormat("pt-BR", {
  notation: "compact",
  maximumFractionDigits: 1,
});

function AdminVideoMetrics() {
  const { user, isAdmin, loading } = useAuth();
  const [scope, setScope] = useState<"mine" | "all">("all");
  const [page, setPage] = useState(0);
  const [totalVideos, setTotalVideos] = useState(0);
  const [searchTerm, setSearchTerm] = useState("");
  const [watchVideo, setWatchVideo] = useState<VideoRow | null>(null);
  const [rows, setRows] = useState<VideoRow[] | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [metricsVideo, setMetricsVideo] = useState<VideoRow | null>(null);
  const [metricsForm, setMetricsForm] = useState({
    views: 0,
    likes: 0,
    comments: 0,
    shares: 0,
    saves: 0,
  });
  const [savingMetrics, setSavingMetrics] = useState(false);

  const load = useCallback(async () => {
    if (!user || !isAdmin) return;
    setRefreshing(true);
    let query = supabase
      .from("social_videos")
      .select(
        "id,user_id,description,thumbnail_url,video_url,views_count,likes_count,comments_count,shares_count,saves_count,created_at",
        { count: "exact" },
      )
      .order("created_at", { ascending: false })
      .range(page * 30, page * 30 + 29);
    if (scope === "mine") query = query.eq("user_id", user.id);

    const { data, error, count } = await query;

    if (error) {
      toast.error(error.message);
      setRows([]);
      setRefreshing(false);
      return;
    }

    const list = ((data as VideoRow[] | null) ?? []).slice();
    const ids = Array.from(new Set(list.map((r) => r.user_id).filter(Boolean)));
    if (ids.length) {
      const { data: profs } = await supabase
        .from("profiles_public")
        .select("id,display_name")
        .in("id", ids);
      const map = new Map(
        (profs ?? []).map((p: any) => [p.id, p.display_name as string]),
      );
      list.forEach((r) => {
        r.author_name = map.get(r.user_id) || "Usuário";
      });
    }
    setRows(list);
    setTotalVideos(count ?? list.length);
    setRefreshing(false);
  }, [user, isAdmin, scope, page]);

  useEffect(() => {
    void load();
  }, [load]);

  const filteredRows = useMemo(() => {
    const needle = searchTerm.toLocaleLowerCase('pt-BR').trim();
    return (rows ?? []).filter(v => !needle || [v.description || '', v.author_name || '', v.id].some(text => text.toLocaleLowerCase('pt-BR').includes(needle)));
  }, [rows, searchTerm]);

  const totals = useMemo(
    () =>
      (rows ?? []).reduce(
        (sum, row) => ({
          views: sum.views + Number(row.views_count || 0),
          likes: sum.likes + Number(row.likes_count || 0),
          comments: sum.comments + Number(row.comments_count || 0),
          shares: sum.shares + Number(row.shares_count || 0),
          saves: sum.saves + Number(row.saves_count || 0),
        }),
        { views: 0, likes: 0, comments: 0, shares: 0, saves: 0 },
      ),
    [rows],
  );

  const openMetrics = (v: VideoRow) => {
    setMetricsVideo(v);
    setMetricsForm({
      views: Number(v.views_count || 0),
      likes: Number(v.likes_count || 0),
      comments: Number(v.comments_count || 0),
      shares: Number(v.shares_count || 0),
      saves: Number(v.saves_count || 0),
    });
  };

  const [deleteVideo, setDeleteVideo] = useState<VideoRow | null>(null);
  const [deleteReason, setDeleteReason] = useState("Conteúdo inadequado para a plataforma");
  const [deletingVideo, setDeletingVideo] = useState(false);

  const confirmDelete = async () => {
    if (!deleteVideo) return;
    const reason = deleteReason.trim();
    if (!reason) {
      toast.error("Informe o motivo da remoção");
      return;
    }
    setDeletingVideo(true);
    const { error } = await supabase.rpc("admin_delete_video", {
      _video_id: deleteVideo.id,
      _reason: reason,
    });
    if (error) {
      setDeletingVideo(false);
      toast.error(error.message);
      return;
    }
    const removed = deleteVideo;
    setRows((prev) => (prev ?? []).filter((item) => item.id !== removed.id));
    setDeleteVideo(null);
    try {
      const bucket = supabase.storage.from("videos");
      const base = new URL(bucket.getPublicUrl("object").data.publicUrl);
      const prefix = base.pathname.slice(0, base.pathname.lastIndexOf("/") + 1);
      const paths = new Set<string>();
      for (const source of [removed.video_url, removed.thumbnail_url]) {
        if (!source) continue;
        const url = new URL(source, base.origin);
        if (url.origin !== base.origin || !url.pathname.startsWith(prefix)) continue;
        const path = decodeURIComponent(url.pathname.slice(prefix.length));
        if (!path.startsWith(removed.user_id + "/") || path.split("/").some(p => !p || p === "." || p === "..")) continue;
        paths.add(path);
      }
      if (paths.size === 0) {
        toast.warning("Publicação removida. A exclusão da mídia na origem não foi confirmada.");
      } else {
        const cleanStorage = async () => {
          for (const path of paths) {
            const source = bucket.getPublicUrl(path).data.publicUrl;
            const checks = await Promise.all(
              (["video_url", "thumbnail_url"] as const).map(field =>
                supabase.from("social_videos").select("id").eq(field, source).limit(1)
              )
            );
            if (checks.some(check => check.error)) throw new Error("Falha ao verificar referências");
            if (checks.some(check => check.data?.length)) continue;
            const { error } = await bucket.remove([path]);
            if (error) throw error;
          }
        };
        const retryCleanup = async (): Promise<void> => {
          try {
            await cleanStorage();
            toast.success("Arquivos removidos do storage.");
          } catch {
            toast.error("Publicação removida. A limpeza do storage está pendente.", {
              duration: Infinity,
              action: { label: "Tentar novamente", onClick: () => void retryCleanup() },
            });
          }
        };
        await retryCleanup();
      }
    } catch {
      toast.warning("Publicação removida. Verifique os endereços das mídias no storage.");
    } finally {
      setDeletingVideo(false);
    }
  };

  const saveMetrics = async () => {
    if (!metricsVideo) return;
    setSavingMetrics(true);
    const { error } = await (supabase as any).rpc("admin_set_video_metrics_full", {
      _video_id: metricsVideo.id,
      _views: Math.max(0, Math.trunc(metricsForm.views)),
      _likes: Math.max(0, Math.trunc(metricsForm.likes)),
      _comments: Math.max(0, Math.trunc(metricsForm.comments)),
      _shares: Math.max(0, Math.trunc(metricsForm.shares)),
      _saves: Math.max(0, Math.trunc(metricsForm.saves)),
    });
    setSavingMetrics(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    setRows((prev) =>
      (prev ?? []).map((item) =>
        item.id === metricsVideo.id
          ? {
              ...item,
              views_count: metricsForm.views,
              likes_count: metricsForm.likes,
              comments_count: metricsForm.comments,
              shares_count: metricsForm.shares,
              saves_count: metricsForm.saves,
            }
          : item,
      ),
    );
    toast.success("Métricas atualizadas");
    setMetricsVideo(null);
  };

  if (loading) {
    return <div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>;
  }
  if (!isAdmin) {
    return (
      <div className="p-6 text-center text-sm text-muted-foreground">
        Acesso restrito a administradores.
      </div>
    );
  }

  return (
    <div className="container mx-auto max-w-3xl space-y-6 p-4 md:p-6">
      <div className="flex items-start gap-3">
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-primary/10">
          <BarChart3 className="h-5 w-5 text-primary" />
        </div>
        <div className="min-w-0 flex-1">
          <h1 className="text-2xl font-bold">Métricas dos vídeos</h1>
          <p className="text-sm text-muted-foreground">
            Visualize e ajuste visualizações, curtidas, comentários, compartilhamentos e
            salvamentos.
          </p>
        </div>
        <Button
          type="button"
          size="icon"
          variant="outline"
          onClick={() => void load()}
          disabled={refreshing}
          aria-label="Atualizar métricas"
        >
          <RefreshCw className={`h-4 w-4 ${refreshing ? "animate-spin" : ""}`} />
        </Button>
      </div>

      <VideoReviewQueue />

      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => { setScope("mine"); setPage(0); }}
          className={`h-8 rounded-full px-3 text-xs font-semibold transition ${scope === "mine" ? "bg-primary text-primary-foreground" : "bg-muted text-foreground/70"}`}
        >
          Meus vídeos
        </button>
        <button
          type="button"
          onClick={() => { setScope("all"); setPage(0); }}
          className={`h-8 rounded-full px-3 text-xs font-semibold transition ${scope === "all" ? "bg-primary text-primary-foreground" : "bg-muted text-foreground/70"}`}
        >
          Todos os usuários
        </button>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <Input aria-label="Buscar na página atual de vídeos" className="w-full sm:max-w-sm" placeholder="Buscar nesta página por autor, texto ou ID..." value={searchTerm} onChange={e => setSearchTerm(e.target.value)} />
        <span className="text-xs text-muted-foreground">Exibindo {rows?.length ?? 0} de {totalVideos} vídeos · Métricas da página atual</span>
      </div>

      <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
        <TotalCard icon={Eye} label="Views" value={totals.views} />
        <TotalCard icon={Heart} label="Curtidas" value={totals.likes} />
        <TotalCard icon={MessageCircle} label="Coment." value={totals.comments} />
        <TotalCard icon={Share2} label="Compart." value={totals.shares} />
        <TotalCard icon={Bookmark} label="Salvos" value={totals.saves} />
      </div>

      {rows === null || refreshing ? (
        <div className="flex justify-center py-10">
          <Loader2 className="h-6 w-6 animate-spin text-primary" />
        </div>
      ) : filteredRows.length === 0 ? (
        <div className="rounded-xl border border-dashed p-8 text-center text-sm text-muted-foreground">
          Nenhum vídeo encontrado.
        </div>
      ) : (
        <div className="space-y-3">
          {filteredRows.map((row) => (
            <article key={row.id} className="rounded-2xl border border-border bg-card p-3">
              <div className="flex gap-3">
                <div className="h-20 w-14 shrink-0 overflow-hidden rounded-lg bg-muted">
                  {row.thumbnail_url ? (
                    <img
                      src={row.thumbnail_url}
                      alt=""
                      loading="lazy"
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <video
                      src={row.video_url}
                      muted
                      playsInline
                      preload="metadata"
                      className="h-full w-full object-cover"
                    />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-semibold text-muted-foreground">
                    {row.author_name}
                  </p>
                  <p className="line-clamp-2 text-sm font-semibold">
                    {row.description?.trim() || "Sem descrição"}
                  </p>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    {new Date(row.created_at).toLocaleDateString("pt-BR")}
                  </p>
                  <div className="mt-3 grid grid-cols-5 gap-1.5">
                    <Metric icon={Eye} value={row.views_count} label="views" />
                    <Metric icon={Heart} value={row.likes_count} label="likes" />
                    <Metric icon={MessageCircle} value={row.comments_count} label="coment." />
                    <Metric icon={Share2} value={row.shares_count} label="compart." />
                    <Metric icon={Bookmark} value={row.saves_count} label="salvos" />
                  </div>
                </div>
                <Button
                  size="icon"
                  variant="outline"
                  className="shrink-0"
                  aria-label="Assistir ao vídeo"
                  onClick={() => setWatchVideo(row)}
                ><Play className="h-4 w-4" /></Button>
                <Button
                  size="icon"
                  variant="outline"
                  className="shrink-0"
                  aria-label="Editar métricas do vídeo"
                  onClick={() => openMetrics(row)}
                >
                  <BarChart3 className="h-4 w-4" />
                </Button>
                <Button
                  size="icon"
                  variant="destructive"
                  className="shrink-0"
                  aria-label="Excluir vídeo"
                  onClick={() => setDeleteVideo(row)}
                >
                  <Trash2 className="h-4 w-4" />
                </Button>
              </div>
            </article>
          ))}
        </div>
      )}

      <div className="flex items-center justify-between gap-3 text-xs text-muted-foreground">
        <span>Página {page + 1} · {totalVideos} vídeos no escopo selecionado</span>
        <div className="flex gap-2">
          <Button size="sm" variant="outline" disabled={page === 0 || refreshing} onClick={() => setPage(p => Math.max(0, p - 1))}>Anterior</Button>
          <Button size="sm" variant="outline" disabled={(page + 1) * 30 >= totalVideos || refreshing} onClick={() => setPage(p => p + 1)}>Próxima</Button>
        </div>
      </div>

      <Dialog open={!!watchVideo} onOpenChange={open => !open && setWatchVideo(null)}>
        <DialogContent className="sm:max-w-lg">
          <DialogHeader><DialogTitle>Assistir ao vídeo</DialogTitle></DialogHeader>
          {watchVideo && <div className="space-y-2"><video src={watchVideo.video_url} poster={watchVideo.thumbnail_url || undefined} key={watchVideo.id} controls playsInline preload="metadata" className="mx-auto max-h-[70vh] w-full rounded-lg bg-black object-contain" /><p className="text-sm font-semibold">{watchVideo.author_name || "Usuário"}</p><p className="text-sm text-muted-foreground">{watchVideo.description || "Sem descrição"}</p></div>}
        </DialogContent>
      </Dialog>

      <Dialog open={!!deleteVideo} onOpenChange={(o) => !o && !deletingVideo && setDeleteVideo(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Excluir vídeo?</DialogTitle>
          </DialogHeader>
          <p className="text-sm text-muted-foreground">
            O vídeo de {deleteVideo?.author_name || "usuário"} será removido do site e do aplicativo
            permanentemente. O autor será avisado com o motivo.
          </p>
          <div className="space-y-1.5">
            <Label htmlFor="delete-reason">Motivo</Label>
            <Input
              id="delete-reason"
              value={deleteReason}
              maxLength={500}
              onChange={(e) => setDeleteReason(e.target.value)}
            />
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" disabled={deletingVideo} onClick={() => setDeleteVideo(null)}>
              Cancelar
            </Button>
            <Button variant="destructive" disabled={deletingVideo} onClick={() => void confirmDelete()}>
              {deletingVideo ? "Excluindo..." : "Excluir"}
            </Button>
          </div>
        </DialogContent>
      </Dialog>

      <Dialog open={!!metricsVideo} onOpenChange={(o) => !o && setMetricsVideo(null)}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>Métricas do vídeo</DialogTitle>
          </DialogHeader>
          <div className="space-y-3">
            <div className="space-y-1">
              <Label className="text-xs">Visualizações</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.views}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, views: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Curtidas</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.likes}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, likes: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Compartilhamentos</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.shares}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, shares: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Comentários</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.comments}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, comments: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Salvamentos</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.saves}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, saves: Number(e.target.value) }))
                }
              />
            </div>
            <Button
              className="w-full"
              onClick={() => void saveMetrics()}
              disabled={savingMetrics}
            >
              {savingMetrics ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                "Salvar métricas"
              )}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}

function TotalCard({
  icon: Icon,
  label,
  value,
}: {
  icon: typeof Eye;
  label: string;
  value: number;
}) {
  return (
    <div className="rounded-2xl border border-border bg-card p-3">
      <div className="flex items-center gap-1.5 text-muted-foreground">
        <Icon className="h-3.5 w-3.5" />
        <span className="text-[10px] font-bold uppercase">{label}</span>
      </div>
      <p className="mt-1 text-xl font-black">{compact.format(value)}</p>
    </div>
  );
}

function Metric({
  icon: Icon,
  value,
  label,
}: {
  icon: typeof Eye;
  value: number;
  label: string;
}) {
  return (
    <div className="rounded-lg bg-muted/60 px-2 py-1.5 text-center">
      <span className="flex items-center justify-center gap-1 text-xs font-bold">
        <Icon className="h-3 w-3" /> {compact.format(Number(value || 0))}
      </span>
      <span className="block text-[9px] text-muted-foreground">{label}</span>
    </div>
  );
}
