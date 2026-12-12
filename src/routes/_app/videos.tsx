import { createFileRoute, Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { useEffect, useMemo, useRef, useState } from "react";
import { motion } from "framer-motion";
import { z } from "zod";
import { supabase } from "@/integrations/supabase/client";
import { VideoFeedItem, type SocialVideo } from "@/components/social/VideoFeedItem";
import { CommentsSheet } from "@/components/social/CommentsSheet";
import { VideoTopBar, type FeedTab } from "@/components/social/VideoTopBar";
import { VideoSearchPanel } from "@/components/social/VideoSearchPanel";
import { getPersonalizedFeed, indexPendingVideoSearch, searchVideoTopics } from "@/lib/srv/video-search.functions";
import { SOCIAL_VIDEO_FEED_COLUMNS, normalizeVideoQuery, type VideoCreatorResult } from "@/lib/video-search";
import { Crown, Film, Home, Loader2, Plus, Settings2, User as UserIcon } from "lucide-react";
import { useAuth } from "@/hooks/useAuth";
import { profileCache } from "@/lib/cache/profileCache";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/components/ui/sheet";
import { Switch } from "@/components/ui/switch";
import { Label } from "@/components/ui/label";
import { toast } from "sonner";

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
        { name: "twitter:card", content: "summary" },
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
  validateSearch: z.object({ v: z.string().min(1).optional() }),
  component: VideosFeed,
});

const AUTOSCROLL_KEY = "videos.autoscroll";
const PAGE_SIZE = 5; // Carregar 5 vídeos de cada vez

function VideosFeed() {
  const navigate = useNavigate();
  const runVideoSearch = useServerFn(searchVideoTopics);
  const runPendingVideoIndex = useServerFn(indexPendingVideoSearch);
  const { v: sharedVideoId } = Route.useSearch();
  const { user } = useAuth();
  const fetchPersonalizedFeed = useServerFn(getPersonalizedFeed);

  // "Para você": signed-in users get SQL affinity ranking (likes + watched videos,
  // no AI per view); visitors and any failure fall back to the newest videos.
  const loadFeedPage = async (offset: number): Promise<{ data: SocialVideo[] | null; error: unknown }> => {
    if (user) {
      try {
        const { ids } = await fetchPersonalizedFeed({ data: { limit: PAGE_SIZE, offset } });
        if (ids.length) {
          const { data, error } = await supabase.from("social_videos").select(SOCIAL_VIDEO_FEED_COLUMNS).in("id", ids).eq("is_active", true);
          if (!error && data) {
            const byId = new Map((data as SocialVideo[]).map((video) => [video.id, video]));
            return { data: ids.map((id) => byId.get(id)).filter((v): v is SocialVideo => Boolean(v)), error: null };
          }
        } else if (offset > 0) {
          return { data: [], error: null };
        }
      } catch {
        /* cai no feed cronológico */
      }
    }
    const { data, error } = await supabase
      .from("social_videos")
      .select(SOCIAL_VIDEO_FEED_COLUMNS)
      .eq("is_active", true)
      .order("created_at", { ascending: false })
      .range(offset, offset + PAGE_SIZE - 1);
    return { data: (data as SocialVideo[] | null) ?? null, error };
  };
  const path = useRouterState({ select: (state) => state.location.pathname });
  const [allVideos, setAllVideos] = useState<SocialVideo[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [hasMore, setHasMore] = useState(true);
  const [activeIdx, setActiveIdx] = useState(0);
  const [commentsFor, setCommentsFor] = useState<string | null>(null);
  const [tab, setTab] = useState<FeedTab>("para-voce");
  const [followingIds, setFollowingIds] = useState<Set<string>>(new Set());
  const [searchOpen, setSearchOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");
  const [activeSearch, setActiveSearch] = useState("");
  const [searchResults, setSearchResults] = useState<SocialVideo[]>([]);
  const [searchCreators, setSearchCreators] = useState<VideoCreatorResult[]>([]);
  const [searching, setSearching] = useState(false);
  const [searchSemantic, setSearchSemantic] = useState(true);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [autoScroll, setAutoScroll] = useState<boolean>(() => {
    if (typeof window === "undefined") return true;
    const value = localStorage.getItem(AUTOSCROLL_KEY);
    return value === null ? true : value === "1";
  });
  const containerRef = useRef<HTMLDivElement>(null);
  const itemRefs = useRef<(HTMLDivElement | null)[]>([]);
  const lastLoadRef = useRef(0);
  const indexRequestedRef = useRef(false);

  useEffect(() => {
    localStorage.setItem(AUTOSCROLL_KEY, autoScroll ? "1" : "0");
  }, [autoScroll]);

  useEffect(() => {
    if (!user || indexRequestedRef.current) return;
    indexRequestedRef.current = true;
    void runPendingVideoIndex().catch((error) => {
      console.warn("Falha na indexação automática de vídeos:", error);
      // A busca textual continua disponível quando a indexação estiver indisponível.
    });
  }, [user, runPendingVideoIndex]);

  // Carregar vídeos iniciais
  useEffect(() => {
    let alive = true;
    setLoading(true);

    void (async () => {
      try {
        try {
          await (supabase as any).rpc("tick_video_auto_metrics");
        } catch {
          /* métricas automáticas não podem bloquear o feed */
        }

        const { data, error } = await loadFeedPage(0);

        if (error) throw error;

        let list = [...((data || []) as SocialVideo[])];

        // Indicar se há mais vídeos disponíveis
        setHasMore((list?.length || 0) === PAGE_SIZE);

        if (sharedVideoId) {
          const sharedIndex = list.findIndex((video) => video.id === sharedVideoId);
          if (sharedIndex > 0) {
            const [sharedVideo] = list.splice(sharedIndex, 1);
            if (sharedVideo) list.unshift(sharedVideo);
          } else if (sharedIndex === -1) {
            const { data: sharedVideo } = await supabase
              .from("social_videos")
              .select(SOCIAL_VIDEO_FEED_COLUMNS)
              .eq("id", sharedVideoId)
              .eq("is_active", true)
              .maybeSingle();
            if (sharedVideo) list.unshift(sharedVideo as SocialVideo);
          }
        }

        // Usar cache de perfis
        const userIds = Array.from(new Set(list.map((video) => video.user_id)));
        if (userIds.length) {
          const profiles = await profileCache.getBatch(userIds, supabase);
          const profileMap = new Map<string, SocialVideo["profile"]>();
          profiles.forEach((p, i) => {
            const id = userIds[i];
            if (id && p) profileMap.set(id, p as SocialVideo["profile"]);
          });
          list = list.map((video) => ({
            ...video,
            profile: profileMap.get(video.user_id) || null,
          }));
        }

        if (!alive) return;
        setAllVideos(list);
        setActiveIdx(0);
        containerRef.current?.scrollTo({ top: 0 });
      } catch (err) {
        if (!alive) return;
        console.warn("Erro ao carregar vídeos iniciais:", err);
        setAllVideos([]);
        toast.error("Não foi possível carregar os vídeos");
      } finally {
        if (alive) setLoading(false);
      }
    })();

    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sharedVideoId, user?.id]);

  // Carregar mais vídeos (infinite scroll)
  const loadMoreVideos = async () => {
    // Debounce: evitar múltiplas requisições simultâneas
    const now = Date.now();
    if (now - lastLoadRef.current < 500) return;
    lastLoadRef.current = now;

    if (!hasMore || loadingMore) return;

    setLoadingMore(true);
    try {
      const { data: rawData, error } = await loadFeedPage(allVideos.length);
      const known = new Set(allVideos.map((video) => video.id));
      const data = rawData?.filter((video) => !known.has(video.id)) ?? null;
      if (rawData && rawData.length > 0 && data && data.length === 0) return;

      if (error) throw error;

      if (!data || data.length === 0) {
        setHasMore(false);
        return;
      }

      // Usar cache de perfis para os novos vídeos
      const userIds = Array.from(new Set((data as SocialVideo[]).map((video) => video.user_id)));
      if (userIds.length) {
        const profiles = await profileCache.getBatch(userIds, supabase);
        const profileMap = new Map<string, SocialVideo["profile"]>();
        profiles.forEach((p, i) => {
          const id = userIds[i];
          if (id && p) profileMap.set(id, p as SocialVideo["profile"]);
        });
        data.forEach((video: any) => {
          video.profile = profileMap.get(video.user_id) || null;
        });
      }

      setAllVideos((prev) => [...prev, ...(data as SocialVideo[])]);
      setHasMore(data.length === PAGE_SIZE);
    } catch (err) {
      console.warn("Erro ao carregar mais vídeos:", err);
      // Falhar silenciosamente - não quebra a UX
    } finally {
      setLoadingMore(false);
    }
  };

  useEffect(() => {
    if (!user) {
      setFollowingIds(new Set());
      return;
    }
    supabase
      .from("user_follows")
      .select("following_id")
      .eq("follower_id", user.id)
      .then(({ data }) =>
        setFollowingIds(new Set((data || []).map((row: any) => row.following_id)))
      );
  }, [user]);

  const clearSearch = () => {
    setActiveSearch("");
    setSearchResults([]);
    setSearchCreators([]);
    setSearchError(null);
    setSearchOpen(false);
    setActiveIdx(0);
    containerRef.current?.scrollTo({ top: 0 });
  };

  const runSearch = async () => {
    const query = normalizeVideoQuery(searchQuery);
    if (query.length < 2) {
      setSearchError("Digite pelo menos duas letras para pesquisar.");
      return;
    }
    if (!user) {
      setSearchError("Entre na sua conta para usar a pesquisa inteligente de vídeos.");
      return;
    }

    setSearching(true);
    setSearchError(null);
    try {
      const result = await runVideoSearch({ data: { query } });
      setSearchResults(result.videos as SocialVideo[]);
      setSearchCreators(result.creators);
      setSearchSemantic(result.semantic);
      setActiveSearch(query);
      setActiveIdx(0);
      containerRef.current?.scrollTo({ top: 0 });
    } catch {
      setSearchError("Não foi possível pesquisar agora. Tente novamente em instantes.");
    } finally {
      setSearching(false);
    }
  };

  const filtered = useMemo(() => {
    if (activeSearch) return searchResults;
    switch (tab) {
      case "seguindo":
        return allVideos.filter((video) => followingIds.has(video.user_id));
      case "produtos":
        return allVideos.filter((video) => video.product_id || video.product_external_url);
      case "promocoes":
        return allVideos.filter((video) => video.product_price != null);
      case "cupons":
        return allVideos.filter((video) => /cupom|cupons|coupon/i.test(video.description || ""));
      default:
        return allVideos;
    }
  }, [activeSearch, searchResults, allVideos, tab, followingIds]);

  useEffect(() => {
    setActiveIdx(0);
    containerRef.current?.scrollTo({ top: 0 });
  }, [tab]);

  useEffect(() => {
    setActiveIdx((index) => Math.min(index, Math.max(filtered.length - 1, 0)));
  }, [filtered.length]);

  // Intersection Observer para detectar quando chegar ao final e carregar mais
  useEffect(() => {
    if (!containerRef.current || filtered.length === 0) return;

    itemRefs.current.length = filtered.length;

    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting && entry.intersectionRatio > 0.6) {
            const index = Number((entry.target as HTMLElement).dataset.idx);
            setActiveIdx(index);

            // Se estamos perto do final, carregar mais vídeos
            if (!activeSearch && index >= filtered.length - 2 && hasMore && !loadingMore) {
              loadMoreVideos();
            }
          }
        });
      },
      { threshold: [0.6], root: containerRef.current }
    );

    itemRefs.current.forEach((element) => element && observer.observe(element));

    return () => observer.disconnect();
  }, [filtered, hasMore, loadingMore, activeSearch]);

  const goToNext = () => {
    const next = itemRefs.current[activeIdx + 1];
    if (next) next.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  const onTab = (nextTab: FeedTab) => {
    if (nextTab === "lives") {
      navigate({ to: "/lives" });
      return;
    }
    if (activeSearch) clearSearch();
    setTab(nextTab);
  };

  const navTab = (
    to: string,
    Icon: typeof Home,
    label: string,
    active: boolean,
    featured = false
  ) => (
    <Link
      key={to}
      to={to}
      className={`group relative flex h-full flex-1 flex-col items-center justify-center gap-0.5 text-[10px] font-semibold transition-opacity active:opacity-60 ${
        active ? "text-white" : "text-white/55"
      }`}
    >
      {featured ? (
        <motion.span whileTap={{ scale: 0.88 }} className="relative grid h-8 w-12 place-items-center">
          <span className="absolute left-0 h-7 w-7 rounded-l-md bg-primary" />
          <span className="absolute right-0 h-7 w-7 rounded-r-md bg-orange-300" />
          <span className="relative grid h-8 w-10 place-items-center rounded-md bg-white text-black">
            <Icon className="h-6 w-6" strokeWidth={2.5} />
          </span>
        </motion.span>
      ) : (
        <motion.span whileTap={{ scale: 0.86 }} className="grid h-8 w-10 place-items-center">
          <Icon
            className="h-[23px] w-[23px]"
            strokeWidth={active ? 2.5 : 2}
            fill={active ? "currentColor" : "none"}
          />
        </motion.span>
      )}
      <span className={active ? "font-black" : ""}>{label}</span>
      {active && !featured && (
        <motion.span
          layoutId="videos-bottom-nav"
          transition={{ type: "spring", stiffness: 480, damping: 34 }}
          className="absolute bottom-0 h-0.5 w-6 rounded-full bg-primary"
        />
      )}
    </Link>
  );

  const settingsControl = (
    <Sheet>
      <SheetTrigger asChild>
        <button
          type="button"
          aria-label="Configurações do feed"
          className="grid h-10 w-9 place-items-center text-white transition-opacity active:opacity-60"
        >
          <Settings2 className="h-5 w-5" strokeWidth={2.1} />
        </button>
      </SheetTrigger>
      <SheetContent side="bottom" className="rounded-t-2xl">
        <SheetHeader>
          <SheetTitle>Configurações do feed</SheetTitle>
        </SheetHeader>
        <div className="space-y-4 py-4">
          <div className="flex items-center justify-between gap-4">
            <div className="space-y-0.5">
              <Label className="text-sm font-semibold">Rolagem automática</Label>
              <p className="text-xs text-muted-foreground">Ir para o próximo vídeo ao finalizar.</p>
            </div>
            <Switch checked={autoScroll} onCheckedChange={setAutoScroll} />
          </div>
          <p className="text-xs text-muted-foreground">
            Um toque pausa ou reproduz. Dois toques alteram a velocidade (1x → 1.5x → 2x → 3x).
          </p>
        </div>
      </SheetContent>
    </Sheet>
  );

  return (
    <div className="fixed inset-0 z-30 bg-black">
      {loading ? (
        <div className="flex h-full items-center justify-center text-white">
          <Loader2 className="h-7 w-7 animate-spin" />
        </div>
      ) : filtered.length === 0 ? (
        <div className="flex h-full flex-col items-center justify-center gap-3 px-6 text-center text-white">
          <Film className="h-14 w-14 text-white/70" />
          <h2 className="text-xl font-bold">{activeSearch ? "Nenhum vídeo encontrado" : "Nenhum vídeo por aqui"}</h2>
          <p className="text-sm text-white/60">
            {activeSearch ? `Tente outro assunto ou termo relacionado a “${activeSearch}”.` : "Tente outra categoria ou publique o primeiro."}
          </p>
          {activeSearch && (
            <button type="button" onClick={clearSearch} className="rounded-full bg-primary px-5 py-2 text-sm font-semibold text-primary-foreground">
              Voltar ao feed
            </button>
          )}
        </div>
      ) : (
        <div
          ref={containerRef}
          className="h-full touch-pan-y snap-y snap-mandatory overflow-y-auto overscroll-y-contain scrollbar-hide"
          style={{ scrollSnapType: "y mandatory" }}
        >
          {filtered.map((video, index) => (
            <div
              key={video.id}
              data-idx={index}
              ref={(element) => {
                itemRefs.current[index] = element;
              }}
              className="w-full snap-start"
              style={{ height: "100dvh" }}
            >
              {Math.abs(index - activeIdx) <= 1 ? (
                <VideoFeedItem
                  video={video}
                  isActive={index === activeIdx}
                  autoScroll={autoScroll}
                  onEnded={goToNext}
                  onOpenComments={setCommentsFor}
                  onDeleted={(id) => {
                    setAllVideos((current) => current.filter((item) => item.id !== id));
                    setSearchResults((current) => current.filter((item) => item.id !== id));
                  }}
                />
              ) : (
                <div className="h-full w-full bg-black" />
              )}
            </div>
          ))}

          {/* Loading indicator quando carregando mais vídeos */}
          {loadingMore && (
            <div className="flex h-[100dvh] items-center justify-center bg-black">
              <Loader2 className="h-7 w-7 animate-spin text-white" />
            </div>
          )}
        </div>
      )}

      {/* Prefetch do próximo vídeo */}
      {filtered[activeIdx + 1] && (
        <link rel="prefetch" as="video" href={filtered[activeIdx + 1].video_url} />
      )}

      <VideoTopBar tab={tab} onTab={onTab} onSearch={() => setSearchOpen(true)} rightSlot={settingsControl} />
      <VideoSearchPanel
        open={searchOpen}
        query={searchQuery}
        activeQuery={activeSearch}
        searching={searching}
        resultCount={searchResults.length}
        creators={searchCreators}
        semantic={searchSemantic}
        error={searchError}
        onQueryChange={setSearchQuery}
        onSearch={() => void runSearch()}
        onOpen={() => setSearchOpen(true)}
        onClose={() => setSearchOpen(false)}
        onClear={clearSearch}
      />

      <div className="absolute inset-x-0 bottom-0 z-40 bg-black">
        <nav className="flex h-[calc(64px+env(safe-area-inset-bottom))] items-start justify-around px-1 pb-[env(safe-area-inset-bottom)] pt-1">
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
        onOpenChange={(open) => !open && setCommentsFor(null)}
      />
    </div>
  );
}
