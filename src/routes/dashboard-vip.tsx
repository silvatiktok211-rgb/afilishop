import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { useQuery } from "@tanstack/react-query";
import { getDashboardStats } from "@/lib/srv/dashboard.functions";
import { useAuth } from "@/hooks/useAuth";
import { Eye, MousePointer2, Play, AlertTriangle, Share2, Users, RefreshCw, ExternalLink, Trophy, Flame } from "lucide-react";
import { Button } from "@/components/ui/button";
import { formatDistanceToNow } from "date-fns";
import { ptBR } from "date-fns/locale";

export const Route = createFileRoute("/dashboard-vip")({
  head: () => {
    const url = "https://afilishop.lovable.app/dashboard-vip";
    const title = "Painel VIP — AfiliShop";
    const desc = "Área VIP da AfiliShop: gerencie seus links de afiliado, acompanhe desempenho e publique produtos com o assistente inteligente.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { name: "robots", content: "noindex, follow" },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
      ],
      links: [{ rel: "canonical", href: url }],
    };
  },
  component: DashboardVip,
});


function DashboardVip() {
  const { user, isAdmin, loading } = useAuth();
  const navigate = useNavigate();
  const fetchStats = useServerFn(getDashboardStats);

  useEffect(() => {
    if (loading) return;
    if (!user) navigate({ to: "/login" });
    else if (!isAdmin) navigate({ to: "/" });
  }, [user, isAdmin, loading, navigate]);

  const { data, isLoading, refetch, isFetching } = useQuery({
    queryKey: ["dashboard-vip-stats"],
    queryFn: () => fetchStats({}),
    enabled: !!user && isAdmin,
    refetchInterval: 60 * 60 * 1000, // 1h
    staleTime: 60 * 60 * 1000,
  });

  if (!user || !isAdmin) return null;

  return (
    <div className="px-4 py-6 max-w-7xl mx-auto space-y-8">
      <header className="flex flex-col md:flex-row md:items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-display font-black tracking-tight flex items-center gap-2">
            <Trophy className="h-7 w-7 text-primary" /> Dashboard de Inteligência
          </h1>
          <p className="text-sm text-muted-foreground font-medium mt-1">
            Atualiza automaticamente a cada 1h ·{" "}
            {data?.generated_at ? `Última: ${formatDistanceToNow(new Date(data.generated_at), { addSuffix: true, locale: ptBR })}` : "carregando…"}
          </p>
        </div>
        <Button onClick={() => refetch()} disabled={isFetching} variant="outline" className="rounded-2xl">
          <RefreshCw className={`mr-2 h-4 w-4 ${isFetching ? "animate-spin" : ""}`} /> Atualizar agora
        </Button>
      </header>

      {isLoading ? (
        <div className="flex items-center justify-center py-20">
          <div className="h-8 w-8 border-4 border-primary border-t-transparent animate-spin rounded-full" />
        </div>
      ) : (
        <>
          {/* TOP 10 produtos */}
          <Section icon={<Eye className="h-5 w-5 text-primary" />} title="TOP 10 produtos mais visualizados" subtitle="Últimos 7 dias">
            <div className="space-y-2">
              {data?.topProducts.map((p, i) => (
                <div key={p.id} className="flex items-center gap-3 rounded-xl border bg-card p-3">
                  <span className="text-lg font-display font-black text-muted-foreground w-6">{i + 1}</span>
                  <div className="h-12 w-12 rounded-lg bg-muted overflow-hidden shrink-0">
                    {p.image_url && <img src={p.image_url} alt="" className="h-full w-full object-contain p-1" />}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-medium line-clamp-1">{p.title}</p>
                    <div className="flex gap-3 text-xs text-muted-foreground mt-0.5">
                      <span><Eye className="inline h-3 w-3 mr-0.5" /> {p.views}</span>
                      <span><MousePointer2 className="inline h-3 w-3 mr-0.5" /> {p.clicks}</span>
                      <span className="text-primary font-semibold">CTR {p.ctr_pct}%</span>
                    </div>
                  </div>
                  {p.url && (
                    <a href={p.url} target="_blank" rel="noopener noreferrer" className="text-muted-foreground hover:text-primary">
                      <ExternalLink className="h-4 w-4" />
                    </a>
                  )}
                </div>
              ))}
              {!data?.topProducts.length && <Empty>Sem visualizações nos últimos 7 dias.</Empty>}
            </div>
          </Section>

          {/* TOP 5 vídeos */}
          <Section icon={<Play className="h-5 w-5 text-primary" />} title="TOP 5 vídeos mais assistidos" subtitle="Por retenção (≥80%)">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {data?.topVideos.map((v, i) => (
                <div key={v.id} className="rounded-xl border bg-card p-3 flex gap-3">
                  <div className="h-20 w-14 rounded-lg bg-muted overflow-hidden shrink-0">
                    {v.thumbnail_url && <img src={v.thumbnail_url} alt="" className="h-full w-full object-cover" />}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="text-sm font-display font-black text-primary">#{i + 1}</span>
                      <p className="text-sm font-semibold line-clamp-1">{v.creator?.display_name ?? "—"}</p>
                    </div>
                    <p className="text-xs text-muted-foreground line-clamp-1 mt-0.5">{v.description ?? v.product_title ?? "—"}</p>
                    <div className="grid grid-cols-2 gap-x-3 gap-y-1 mt-2 text-xs">
                      <span className="text-primary font-bold">{v.retention_pct}% retenção</span>
                      <span className="text-muted-foreground">{v.completed_views} assistiram</span>
                      <span className="text-muted-foreground">❤️ {v.likes}</span>
                      <span className="text-muted-foreground">💬 {v.comments}</span>
                    </div>
                  </div>
                </div>
              ))}
              {!data?.topVideos.length && <Empty>Sem dados de retenção ainda.</Empty>}
            </div>
          </Section>

          {/* Produtos parados */}
          <Section icon={<AlertTriangle className="h-5 w-5 text-amber-500" />} title="Produtos parados" subtitle="< 50 views em 7 dias = em risco">
            <div className="space-y-2">
              {data?.stalled.map((p) => (
                <div key={p.id} className="flex items-center gap-3 rounded-xl border bg-card p-3">
                  <div className="h-10 w-10 rounded-lg bg-muted overflow-hidden shrink-0">
                    {p.image_url && <img src={p.image_url} alt="" className="h-full w-full object-contain p-1" />}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-medium line-clamp-1">{p.title}</p>
                    <p className="text-xs text-muted-foreground">
                      {p.views_7d} views (7d) ·{" "}
                      {p.last_view
                        ? `última ${formatDistanceToNow(new Date(p.last_view), { addSuffix: true, locale: ptBR })}`
                        : "nunca visto"}
                    </p>
                  </div>
                  {p.at_risk && (
                    <span className="text-[10px] font-bold uppercase px-2 py-1 rounded-full bg-amber-100 text-amber-700">
                      Em risco
                    </span>
                  )}
                </div>
              ))}
              {!data?.stalled.length && <Empty>Nenhum produto cadastrado.</Empty>}
            </div>
          </Section>

          {/* TOP 3 compartilhamentos */}
          <Section icon={<Share2 className="h-5 w-5 text-blue-500" />} title="TOP 3 vídeos mais compartilhados" subtitle="Últimos 14 dias">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              {data?.topShares.map((v, i) => (
                <div key={v.id} className="rounded-xl border bg-card p-3">
                  <div className="flex items-center gap-2 mb-2">
                    <span className="text-2xl font-display font-black text-primary">#{i + 1}</span>
                    <Flame className="h-5 w-5 text-orange-500" />
                    <span className="text-lg font-bold">{v.shares}</span>
                  </div>
                  <p className="text-sm font-semibold line-clamp-1">{v.creator?.display_name ?? "—"}</p>
                  <p className="text-xs text-muted-foreground line-clamp-2 mt-1">{v.description ?? "—"}</p>
                </div>
              ))}
              {!data?.topShares.length && <Empty>Sem compartilhamentos registrados ainda.</Empty>}
            </div>
          </Section>

          {/* TOP 3 criadores */}
          <Section icon={<Users className="h-5 w-5 text-green-500" />} title="TOP 3 criadores de vídeo" subtitle="Por volume de vídeos publicados">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              {data?.topCreators.map((c, i) => (
                <div key={c.id} className="rounded-xl border bg-card p-4 flex items-center gap-3">
                  <span className="text-2xl font-display font-black text-primary w-8">#{i + 1}</span>
                  <div className="h-12 w-12 rounded-full bg-muted overflow-hidden shrink-0">
                    {c.avatar_url && <img src={c.avatar_url} alt="" className="h-full w-full object-cover" />}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-semibold line-clamp-1">{c.display_name}</p>
                    <p className="text-xs text-muted-foreground">
                      {c.video_count} vídeos · {c.click_count} cliques gerados
                    </p>
                  </div>
                </div>
              ))}
              {!data?.topCreators.length && <Empty>Sem criadores ainda.</Empty>}
            </div>
          </Section>

          <div className="text-center pt-4">
            <Link to="/admin" className="text-sm text-muted-foreground hover:text-primary">
              ← Voltar ao painel admin
            </Link>
          </div>
        </>
      )}
    </div>
  );
}

function Section({ icon, title, subtitle, children }: { icon: React.ReactNode; title: string; subtitle?: string; children: React.ReactNode }) {
  return (
    <section className="rounded-2xl border bg-card p-5">
      <header className="mb-4">
        <h2 className="text-lg font-display font-bold flex items-center gap-2">
          {icon} {title}
        </h2>
        {subtitle && <p className="text-xs text-muted-foreground mt-0.5">{subtitle}</p>}
      </header>
      {children}
    </section>
  );
}

function Empty({ children }: { children: React.ReactNode }) {
  return <p className="text-sm text-muted-foreground text-center py-6">{children}</p>;
}
