import { createFileRoute, Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useEffect, useMemo, useRef, useState } from "react";
import { motion } from "framer-motion";
import { supabase } from "@/integrations/supabase/client";
import { VideoFeedItem, type SocialVideo } from "@/components/social/VideoFeedItem";
import { CommentsSheet } from "@/components/social/CommentsSheet";
import { VideoTopBar, type FeedTab } from "@/components/social/VideoTopBar";
import { Loader2, Film, Home, Plus, Crown, User as UserIcon, Settings2 } from "lucide-react";
import { useAuth } from "@/hooks/useAuth";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/components/ui/sheet";
import { Switch } from "@/components/ui/switch";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/_app/videos")({
  head: () => {
    const url = "https://afilishop.lovable.app/videos";
    const title = "Vídeos de produtos e ofertas | AfiliShop";
    const desc =
      "Assista vídeos curtos de criadores mostrando produtos reais, com link direto para a oferta. Descubra achados, cupons e promoções.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
      scripts: [
        {
          type: "application/ld+json",
          children: JSON.stringify({
            "@context": "https://schema.org",
            "@type": "CollectionPage",
            name: title,
            url,
            description: desc,
          }),
        },
      ],
    };
  },
  component: VideosFeed,
});


const AUTOSCROLL_KEY = "videos.autoscroll";

function VideosFeed() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const path = useRouterState({ select: (s) => s.location.pathname });
  const [videos, setVideos] = useState<SocialVideo[]>([]);
  const [loading, setLoading] = useState(true);
  const [activeIdx, setActiveIdx] = useState(0);
  const [commentsFor, setCommentsFor] = useState<string | null>(null);
  const [tab, setTab] = useState<FeedTab>("para-voce");
  const [followingIds, setFollowingIds] = useState<Set<string>>(new Set());
  const [autoScroll, setAutoScroll] = useState<boolean>(() => {
    if (typeof window === "undefined") return true;
    const v = localStorage.getItem(AUTOSCROLL_KEY);
    return v === null ? true : v === "1";
  });
  const containerRef = useRef<HTMLDivElement>(null);
  const itemRefs = useRef<(HTMLDivElement | null)[]>([]);

  useEffect(() => {
    localStorage.setItem(AUTOSCROLL_KEY, autoScroll ? "1" : "0");
  }, [autoScroll]);

  useEffect(() => {
    (async () => {
      // Avança métricas programadas (crescimento orgânico) antes de carregar o feed
      try {
        await (supabase as any).rpc("tick_video_auto_metrics");
      } catch {
        /* ignora falhas do crescimento automático */
      }
      const { data } = await supabase
        .from("social_videos")
        .select("*")
        .eq("is_active", true)
        .order("created_at", { ascending: false })
        .limit(30);
      const list = (data || []) as SocialVideo[];
      const userIds = Array.from(new Set(list.map((v) => v.user_id)));
      if (userIds.length) {
        const { data: profs } = await supabase
          .from("profiles")
          .select("id,display_name,avatar_url")
          .in("id", userIds);
        const map = new Map((profs || []).map((p: any) => [p.id, p]));
        list.forEach((v) => (v.profile = map.get(v.user_id) || null));
      }
      setVideos(list);
      setLoading(false);
    })();
  }, []);

  // Criadores seguidos (usado apenas para filtrar a aba "Seguindo")
  useEffect(() => {
    if (!user) {
      setFollowingIds(new Set());
      return;
    }
    supabase
      .from("user_follows")
      .select("following_id")
      .eq("follower_id", user.id)
      .then(({ data }) => setFollowingIds(new Set((data || []).map((r: any) => r.following_id))));
  }, [user]);

  const filtered = useMemo(() => {
    switch (tab) {
      case "seguindo":
        return videos.filter((v) => followingIds.has(v.user_id));
      case "produtos":
        return videos.filter((v) => v.product_id || v.product_external_url);
      case "promocoes":
        return videos.filter((v) => v.product_price != null);
      default:
        return videos;
    }
  }, [videos, tab, followingIds]);

  useEffect(() => {
    setActiveIdx(0);
    itemRefs.current = [];
    containerRef.current?.scrollTo({ top: 0 });
  }, [tab]);

  useEffect(() => {
    if (!containerRef.current) return;
    const obs = new IntersectionObserver(
      (entries) => {
        entries.forEach((e) => {
          if (e.isIntersecting && e.intersectionRatio > 0.6) {
            const idx = Number((e.target as HTMLElement).dataset.idx);
            setActiveIdx(idx);
          }
        });
      },
      { threshold: [0.6], root: containerRef.current },
    );
    itemRefs.current.forEach((el) => el && obs.observe(el));
    return () => obs.disconnect();
  }, [filtered]);

  const goToNext = () => {
    const next = itemRefs.current[activeIdx + 1];
    if (next) next.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  const onTab = (t: FeedTab) => {
    if (t === "lives") {
      navigate({ to: "/lives" });
      return;
    }
    setTab(t);
  };

  const navTab = (to: string, Icon: typeof Home, label: string, active: boolean, featured = false) => (
    <Link
      key={to}
      to={to}
      className={`group relative flex flex-1 flex-col items-center justify-end gap-1 text-[10px] font-semibold transition-all duration-200 active:scale-95 ${active ? "text-primary" : "text-white/60"}`}
    >
      <motion.span
        whileTap={{ scale: 0.88 }}
        transition={{ type: "spring", stiffness: 500, damping: 20 }}
        className={
          featured
            ? `-mt-6 flex h-14 w-14 items-center justify-center rounded-full bg-gradient-primary text-primary-foreground shadow-pop ring-4 ring-black`
            : `flex h-8 w-11 items-center justify-center rounded-full transition-all duration-200 ${active ? "bg-primary/15" : "group-hover:bg-white/10"}`
        }
      >
        <Icon
          className={featured ? "h-7 w-7" : "h-[22px] w-[22px]"}
          strokeWidth={active || featured ? 2.45 : 1.9}
          fill={active && !featured ? "currentColor" : "none"}
        />
      </motion.span>
      <span className={active ? "font-black" : ""}>{label}</span>
      {active && !featured && (
        <motion.span
          layoutId="videos-bottom-nav"
          transition={{ type: "spring", stiffness: 480, damping: 34 }}
          className="absolute -bottom-0.5 h-[3px] w-7 rounded-full bg-primary"
        />
      )}
    </Link>
  );

  return (
    <div className="fixed inset-0 z-30 bg-black">
      {loading ? (
        <div className="flex h-full items-center justify-center text-white">
          <Loader2 className="h-8 w-8 animate-spin" />
        </div>
      ) : filtered.length === 0 ? (
        <div className="flex h-full flex-col items-center justify-center gap-4 text-white">
          <Film className="h-16 w-16 text-primary" />
          <h2 className="text-xl font-bold">Nenhum vídeo por aqui</h2>
          <p className="text-sm text-white/60">Tente outra categoria ou publique o primeiro!</p>
        </div>
      ) : (
        <div
          ref={containerRef}
          className="h-full snap-y snap-mandatory overflow-y-auto overscroll-y-contain"
          style={{ scrollSnapType: "y mandatory" }}
        >
          {filtered.map((v, i) => (
            <div
              key={v.id}
              data-idx={i}
              ref={(el) => {
                itemRefs.current[i] = el;
              }}
              className="w-full snap-start"
              style={{ height: "100dvh" }}
            >
              {/* Renderiza apenas a janela ativa (± 1) para manter 60 FPS */}
              {Math.abs(i - activeIdx) <= 1 ? (
                <VideoFeedItem
                  video={v}
                  isActive={i === activeIdx}
                  autoScroll={autoScroll}
                  onEnded={goToNext}
                  onOpenComments={setCommentsFor}
                  onDeleted={(id) => setVideos((prev) => prev.filter((x) => x.id !== id))}
                />
              ) : (
                <div className="h-full w-full bg-black" />
              )}
            </div>
          ))}
        </div>
      )}

      {/* Pré-carregamento do próximo vídeo */}
      {filtered[activeIdx + 1] && (
        <link rel="prefetch" as="video" href={filtered[activeIdx + 1].video_url} />
      )}

      <VideoTopBar tab={tab} onTab={onTab} />

      {/* Configurações do feed */}
      <div className="absolute right-3 top-[calc(env(safe-area-inset-top)+96px)] z-50">
        <Sheet>
          <SheetTrigger asChild>
            <button
              aria-label="Configurações"
              className="flex h-9 w-9 items-center justify-center rounded-full border border-white/15 bg-black/40 text-white backdrop-blur"
            >
              <Settings2 className="h-4 w-4" />
            </button>
          </SheetTrigger>
          <SheetContent side="bottom" className="rounded-t-2xl">
            <SheetHeader>
              <SheetTitle>Configurações do feed</SheetTitle>
            </SheetHeader>
            <div className="space-y-4 py-4">
              <div className="flex items-center justify-between">
                <div className="space-y-0.5">
                  <Label className="text-sm font-semibold">Rolagem automática</Label>
                  <p className="text-xs text-muted-foreground">
                    Ir para o próximo vídeo ao finalizar.
                  </p>
                </div>
                <Switch checked={autoScroll} onCheckedChange={setAutoScroll} />
              </div>
              <p className="text-xs text-muted-foreground">
                Toque duas vezes no vídeo para alterar a velocidade (1x → 1.5x → 2x → 3x).
              </p>
            </div>
          </SheetContent>
        </Sheet>
      </div>

      {/* Barra inferior */}
      <div className="absolute inset-x-0 bottom-0 z-40 bg-gradient-to-t from-black via-black/85 to-transparent px-3 pb-2 pt-3">
        <nav className="flex min-h-[68px] items-end justify-around px-1 pb-[env(safe-area-inset-bottom)]">
          {navTab("/", Home, "Início", false)}
          {navTab("/videos", Film, "Vídeos", path.startsWith("/videos"))}
          {navTab("/postar", Plus, "Postar", false, true)}
          {navTab("/planos", Crown, "VIP", false)}
          {navTab(user ? "/conta" : "/login", UserIcon, user ? "Conta" : "Entrar", false)}
        </nav>
      </div>

      <CommentsSheet
        videoId={commentsFor}
        open={!!commentsFor}
        onOpenChange={(o) => !o && setCommentsFor(null)}
      />
    </div>
  );
}
