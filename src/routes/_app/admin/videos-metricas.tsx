import { createFileRoute } from "@tanstack/react-router";
import { useCallback, useEffect, useMemo, useState } from "react";
import {
  BarChart3,
  Eye,
  Heart,
  MessageCircle,
  RefreshCw,
  Share2,
  ShieldCheck,
} from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";

export const Route = createFileRoute("/_app/admin/videos-metricas")({
  component: AdminVideoMetrics,
  head: () => ({
    meta: [
      { title: "Métricas reais de vídeos | Admin AfiliShop" },
      {
        name: "description",
        content: "Acompanhe as interações realmente registradas nos vídeos da AfiliShop.",
      },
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
  comments_count: number;
  shares_count: number;
  created_at: string;
};

const compact = new Intl.NumberFormat("pt-BR", {
  notation: "compact",
  maximumFractionDigits: 1,
});

function AdminVideoMetrics() {
  const { user, isAdmin, loading } = useAuth();
  const [rows, setRows] = useState<VideoRow[] | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    if (!user || !isAdmin) return;
    setRefreshing(true);
    const { data, error } = await supabase
      .from("social_videos")
      .select(
        "id,description,thumbnail_url,video_url,views_count,likes_count,comments_count,shares_count,created_at",
      )
      .eq("user_id", user.id)
      .order("created_at", { ascending: false });

    if (error) {
      toast.error(error.message);
      setRows([]);
    } else {
      setRows((data as VideoRow[] | null) ?? []);
    }
    setRefreshing(false);
  }, [user, isAdmin]);

  useEffect(() => {
    void load();
  }, [load]);

  const totals = useMemo(
    () =>
      (rows ?? []).reduce(
        (sum, row) => ({
          views: sum.views + Number(row.views_count || 0),
          likes: sum.likes + Number(row.likes_count || 0),
          comments: sum.comments + Number(row.comments_count || 0),
          shares: sum.shares + Number(row.shares_count || 0),
        }),
        { views: 0, likes: 0, comments: 0, shares: 0 },
      ),
    [rows],
  );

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
          <h1 className="text-2xl font-bold">Métricas reais dos vídeos</h1>
          <p className="text-sm text-muted-foreground">
            Somente visualizações, curtidas, comentários e compartilhamentos registrados.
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

      <div className="flex items-start gap-2 rounded-2xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-sm">
        <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
        <p className="text-muted-foreground">
          Os números são calculados pelas interações registradas e não podem ser editados ou programados.
        </p>
      </div>

      <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        <TotalCard icon={Eye} label="Visualizações" value={totals.views} />
        <TotalCard icon={Heart} label="Curtidas" value={totals.likes} />
        <TotalCard icon={MessageCircle} label="Comentários" value={totals.comments} />
        <TotalCard icon={Share2} label="Compartilhamentos" value={totals.shares} />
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
            <article key={row.id} className="rounded-2xl border border-border bg-card p-3">
              <div className="flex gap-3">
                <div className="h-20 w-14 shrink-0 overflow-hidden rounded-lg bg-muted">
                  {row.thumbnail_url ? (
                    <img
                      src={row.thumbnail_url}
                      alt=""
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <video
                      src={row.video_url}
                      muted
                      playsInline
                      className="h-full w-full object-cover"
                    />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="line-clamp-2 text-sm font-semibold">
                    {row.description?.trim() || "Sem descrição"}
                  </p>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    {new Date(row.created_at).toLocaleDateString("pt-BR")}
                  </p>
                  <div className="mt-3 grid grid-cols-4 gap-1.5">
                    <Metric icon={Eye} value={row.views_count} label="views" />
                    <Metric icon={Heart} value={row.likes_count} label="likes" />
                    <Metric icon={MessageCircle} value={row.comments_count} label="coment." />
                    <Metric icon={Share2} value={row.shares_count} label="compart." />
                  </div>
                </div>
              </div>
            </article>
          ))}
        </div>
      )}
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
