import { createFileRoute, Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { supabase } from "@/integrations/supabase/client";
import { VideoFeedItem, type SocialVideo } from "@/components/social/VideoFeedItem";
import { CommentsSheet } from "@/components/social/CommentsSheet";
import { Loader2, Film, Search, Home, Plus, Crown, User as UserIcon, Settings2 } from "lucide-react";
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
  const [q, setQ] = useState("");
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
  }, [videos]);

  const goToNext = () => {
    const next = itemRefs.current[activeIdx + 1];
    if (next) next.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    if (q.trim()) navigate({ to: "/busca", search: { q: q.trim() } });
  };

  const navTab = (to: string, Icon: typeof Home, label: string, active: boolean, featured = false) => (
    <Link
      key={to}
      to={to}
      className={`group flex flex-1 flex-col items-center justify-end gap-1 text-[10px] font-semibold transition-all duration-200 active:scale-95 ${active ? "text-white" : "text-white/60"}`}
    >
      <span
        className={
          featured
            ? `-mt-6 flex h-14 w-14 items-center justify-center rounded-full bg-gradient-primary text-primary-foreground shadow-pop ring-4 ring-black transition-transform duration-200 ${active ? "animate-nav-pop scale-105" : "group-hover:-translate-y-0.5"}`
            : `flex h-8 w-11 items-center justify-center rounded-full transition-all duration-200 ${active ? "bg-white/15 animate-nav-pop" : "group-hover:bg-white/10"}`
        }
      >
        <Icon
          className={featured ? "h-7 w-7" : "h-[22px] w-[22px]"}
          strokeWidth={active || featured ? 2.45 : 1.9}
          fill={active && !featured ? "currentColor" : "none"}
        />
      </span>
      <span className={active ? "font-black" : ""}>{label}</span>
    </Link>
  );

  return (
    <div className="fixed inset-0 z-30 bg-black">
      {loading ? (
        <div className="h-full flex items-center justify-center text-white">
          <Loader2 className="h-8 w-8 animate-spin" />
        </div>
      ) : videos.length === 0 ? (
        <div className="h-full flex flex-col items-center justify-center text-white gap-4">
          <Film className="h-16 w-16 text-orange-500" />
          <h2 className="text-xl font-bold">Nenhum vídeo ainda</h2>
          <p className="text-sm text-white/60">Seja o primeiro a postar!</p>
        </div>
      ) : (
        <div
          ref={containerRef}
          className="h-full overflow-y-auto snap-y snap-mandatory"
          style={{ scrollSnapType: "y mandatory" }}
        >
          {videos.map((v, i) => (
            <div
              key={v.id}
              data-idx={i}
              ref={(el) => {
                itemRefs.current[i] = el;
              }}
              className="h-full w-full snap-start"
              style={{ height: "100dvh" }}
            >
              <VideoFeedItem
                video={v}
                isActive={i === activeIdx}
                autoScroll={autoScroll}
                onEnded={goToNext}
                onOpenComments={setCommentsFor}
                onDeleted={(id) => setVideos((prev) => prev.filter((x) => x.id !== id))}
              />
            </div>
          ))}
        </div>
      )}

      {/* LIVE badge — top left */}
      <Link
        to="/lives"
        className="absolute top-3 left-3 z-50 group flex items-center gap-1.5 rounded-full bg-gradient-to-r from-amber-400 via-yellow-300 to-amber-500 px-3 py-1 text-[11px] font-black text-black shadow-lg shadow-amber-500/40 border border-amber-200/60 animate-[pulse_2.4s_ease-in-out_infinite]"
        aria-label="Ver lives"
      >
        <span className="relative inline-flex h-1.5 w-1.5">
          <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-red-600 opacity-80" />
          <span className="relative inline-flex h-1.5 w-1.5 rounded-full bg-red-600" />
        </span>
        LIVE
      </Link>

      {/* Settings button */}
      <div className="absolute top-3 right-3 z-50">
        <Sheet>
          <SheetTrigger asChild>
            <button
              aria-label="Configurações"
              className="h-9 w-9 rounded-full bg-black/40 backdrop-blur text-white flex items-center justify-center border border-white/15"
            >
              <Settings2 className="h-4 w-4" />
            </button>
          </SheetTrigger>
          <SheetContent side="bottom" className="rounded-t-2xl">
            <SheetHeader>
              <SheetTitle>Configurações do feed</SheetTitle>
            </SheetHeader>
            <div className="py-4 space-y-4">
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


      {/* Bottom bar: search + nav */}
      <div className="absolute bottom-0 inset-x-0 z-40 px-3 pt-2 pb-3 bg-gradient-to-t from-black via-black/85 to-transparent">
        <form onSubmit={onSearch} className="relative mb-2 mx-auto max-w-md">
          <Search className="absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-white/60" />
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Buscar"
            className="w-full h-8 rounded-full bg-white/10 backdrop-blur border border-white/15 pl-8 pr-3 text-xs text-white placeholder:text-white/50 focus:outline-none focus:ring-1 focus:ring-white/30"
          />
        </form>
        <nav className="flex min-h-[72px] items-end justify-around px-1 pb-[env(safe-area-inset-bottom)]">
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
