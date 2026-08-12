import { createFileRoute, Link } from "@tanstack/react-router";
import { lazy, Suspense, useCallback, useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useServerFn } from "@tanstack/react-start";
import {
  startLive,
  endLive,
  listActiveLives,
  joinLive,
  leaveLive,
} from "@/lib/srv/lives.functions";
import { Loader2, Radio, Users, ArrowLeft, Sparkles, Play } from "lucide-react";
const AgoraLive = lazy(async () => ({ default: (await import("@/components/live/AgoraLive")).AgoraLive }));
import { toast } from "sonner";
import { Input } from "@/components/ui/input";

export const Route = createFileRoute("/_app/lives")({
  head: () => {
    const url = "https://afilishop.lovable.app/lives";
    const title = "Lives de compras ao vivo | AfiliShop";
    const desc =
      "Acompanhe transmissões ao vivo de criadores e vendedores mostrando ofertas em tempo real, com links de compra direto na live.";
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
    };
  },
  component: LivesPage,
});


const MIN_FOLLOWERS = 500;

type LiveRow = {
  id: string;
  host_id: string;
  channel: string;
  title: string | null;
  cover_url: string | null;
  is_live: boolean;
  viewers_count: number;
  started_at: string;
  host?: { id: string; display_name: string | null; avatar_url: string | null } | null;
};

type ActiveSession = {
  appId: string;
  channel: string;
  token: string | null;
  uid: number;
  role: "host" | "viewer";
  liveId: string;
  title?: string;
  hostName?: string;
  hostId?: string;
  hostAvatar?: string | null;
};

function LivesPage() {
  const { user, isAdmin } = useAuth();
  const [livePermission, setLivePermission] = useState(false);
  const [followers, setFollowers] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [lives, setLives] = useState<LiveRow[]>([]);
  const [title, setTitle] = useState("");
  const [starting, setStarting] = useState(false);
  const [session, setSession] = useState<ActiveSession | null>(null);

  const fnStart = useServerFn(startLive);
  const fnEnd = useServerFn(endLive);
  const fnList = useServerFn(listActiveLives);
  const fnJoin = useServerFn(joinLive);
  const fnLeave = useServerFn(leaveLive);

  const refreshLives = useCallback(async () => {
    try {
      const { lives } = await fnList();
      setLives(lives as LiveRow[]);
    } catch (e) {
      console.error(e);
    }
  }, [fnList]);

  useEffect(() => {
    (async () => {
      if (user) {
        const [{ count }, { data: prof }] = await Promise.all([
          supabase
            .from("user_follows")
            .select("id", { count: "exact", head: true })
            .eq("following_id", user.id),
          supabase
            .from("profiles")
            .select("live_permission")
            .eq("id", user.id)
            .maybeSingle(),
        ]);
        setFollowers(count || 0);
        setLivePermission(Boolean((prof as { live_permission?: boolean } | null)?.live_permission));
      }
      await refreshLives();
      setLoading(false);
    })();
    const it = setInterval(() => {
      if (document.visibilityState !== "visible") return;
      void refreshLives();
    }, 15000);
    return () => clearInterval(it);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  const eligible = isAdmin || livePermission || (followers ?? 0) >= MIN_FOLLOWERS;

  const handleStart = async () => {
    if (!user) return;
    setStarting(true);
    try {
      const res = await fnStart({ data: { title: title || "Live" } });
      setSession({
        appId: res.appId,
        channel: res.channel,
        token: res.token,
        uid: res.uid,
        role: "host",
        liveId: res.live.id,
        title: res.live.title || undefined,
        hostName: "Você",
        hostId: user.id,
        hostAvatar: null,
      });
    } catch (e: any) {
      toast.error(e?.message || "Falha ao iniciar live");
    } finally {
      setStarting(false);
    }
  };

  const handleJoin = async (live: LiveRow) => {
    if (!user) {
      toast.error("Entre para assistir lives");
      return;
    }
    try {
      const res = await fnJoin({ data: { liveId: live.id } });
      setSession({
        appId: res.appId,
        channel: res.channel,
        token: res.token,
        uid: res.uid,
        role: "viewer",
        liveId: live.id,
        title: live.title || undefined,
        hostName: live.host?.display_name || "Anfitrião",
        hostId: live.host_id,
        hostAvatar: live.host?.avatar_url || null,
      });
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível entrar");
    }
  };

  const handleLeave = async () => {
    if (!session) return;
    const s = session;
    setSession(null);
    try {
      if (s.role === "host") {
        await fnEnd({ data: { liveId: s.liveId } });
      } else {
        await fnLeave({ data: { liveId: s.liveId } });
      }
    } catch (e) {
      console.error(e);
    }
    refreshLives();
  };

  if (session) {
    return (
      <Suspense fallback={<div className="grid min-h-[70vh] place-items-center bg-black"><Loader2 className="h-8 w-8 animate-spin text-white" /></div>}>
        <AgoraLive
          appId={session.appId}
          channel={session.channel}
          token={session.token}
          uid={session.uid}
          role={session.role}
          liveTitle={session.title}
          hostName={session.hostName}
          hostId={session.hostId}
          hostAvatar={session.hostAvatar}
          liveId={session.liveId}
          onLeave={handleLeave}
        />
      </Suspense>
    );
  }

  return (
    <div className="min-h-[80vh] bg-gradient-to-b from-black via-zinc-900 to-black text-white">
      <div className="max-w-2xl mx-auto px-4 pt-4 pb-24">
        <div className="flex items-center gap-3 mb-6">
          <Link
            to="/videos"
            className="h-9 w-9 rounded-full bg-white/10 backdrop-blur flex items-center justify-center"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div className="flex items-center gap-2">
            <span className="relative inline-flex h-2.5 w-2.5">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-amber-400 opacity-75" />
              <span className="relative inline-flex h-2.5 w-2.5 rounded-full bg-amber-400" />
            </span>
            <h1 className="text-xl font-black tracking-tight">Lives</h1>
          </div>
        </div>

        {!user ? (
          <Link
            to="/login"
            className="block w-full text-center rounded-full bg-gradient-to-r from-amber-500 to-orange-600 py-3 font-bold"
          >
            Entrar para participar
          </Link>
        ) : loading ? (
          <div className="py-10 flex justify-center">
            <Loader2 className="h-6 w-6 animate-spin text-amber-400" />
          </div>
        ) : eligible ? (
          <div className="rounded-3xl border border-amber-400/30 bg-gradient-to-br from-amber-500/15 via-orange-500/5 to-transparent p-5 mb-6">
            <div className="flex items-center gap-3 mb-3">
              <div className="h-12 w-12 rounded-2xl bg-gradient-to-br from-amber-400 to-orange-500 flex items-center justify-center shadow-2xl shadow-amber-500/40">
                <Radio className="h-6 w-6 text-white" />
              </div>
              <div>
                <p className="font-black">Você está habilitado!</p>
                <p className="text-xs text-white/70">Inicie sua transmissão agora.</p>
              </div>
              <Sparkles className="ml-auto h-5 w-5 text-amber-300" />
            </div>
            <Input
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="Título da live (opcional)"
              maxLength={120}
              className="bg-white/10 border-white/15 text-white placeholder:text-white/50 mb-3"
            />
            <button
              onClick={handleStart}
              disabled={starting}
              className="w-full rounded-full bg-gradient-to-r from-amber-500 to-orange-600 py-3 font-black text-black disabled:opacity-60 flex items-center justify-center gap-2"
            >
              {starting ? (
                <Loader2 className="h-5 w-5 animate-spin" />
              ) : (
                <>
                  <Radio className="h-4 w-4" /> Iniciar Live
                </>
              )}
            </button>
          </div>
        ) : (
          <div className="rounded-2xl border border-white/15 bg-white/5 p-5 mb-6">
            <div className="flex items-center gap-3 mb-3">
              <Users className="h-6 w-6 text-amber-400" />
              <p className="font-bold">Ainda não habilitado para transmitir.</p>
            </div>
            <p className="text-sm text-white/70 mb-4">
              Alcance {MIN_FOLLOWERS} seguidores e libere as lives.
            </p>
            <div className="w-full h-2 rounded-full bg-white/10 overflow-hidden mb-2">
              <div
                className="h-full bg-gradient-to-r from-amber-400 to-orange-500"
                style={{
                  width: `${Math.min(100, ((followers ?? 0) / MIN_FOLLOWERS) * 100)}%`,
                }}
              />
            </div>
            <p className="text-xs text-white/60">
              {followers ?? 0} / {MIN_FOLLOWERS} seguidores
            </p>
          </div>
        )}

        <h3 className="text-sm font-bold text-white/70 uppercase tracking-wider mb-3">
          No ar agora
        </h3>
        {lives.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-white/15 p-8 text-center text-sm text-white/50">
            Nenhuma live no ar.
          </div>
        ) : (
          <div className="grid grid-cols-2 gap-3">
            {lives.map((l) => (
              <button
                key={l.id}
                onClick={() => handleJoin(l)}
                className="group relative aspect-[3/4] rounded-2xl overflow-hidden bg-zinc-800 text-left"
              >
                {l.cover_url ? (
                  <img
                    src={l.cover_url}
                    alt={l.title || "Live"}
                    className="absolute inset-0 h-full w-full object-cover"
                  />
                ) : l.host?.avatar_url ? (
                  <img
                    src={l.host.avatar_url}
                    alt=""
                    className="absolute inset-0 h-full w-full object-cover blur-xl scale-110 opacity-60"
                  />
                ) : null}
                <div className="absolute inset-0 bg-gradient-to-t from-black via-black/30 to-transparent" />
                <span className="absolute top-2 left-2 flex items-center gap-1 rounded-full bg-red-600 px-2 py-0.5 text-[10px] font-black">
                  AO VIVO
                </span>
                <span className="absolute top-2 right-2 flex items-center gap-1 rounded-full bg-black/60 px-2 py-0.5 text-[10px] font-bold">
                  <Users className="h-3 w-3" /> {l.viewers_count}
                </span>
                <div className="absolute inset-x-0 bottom-0 p-3">
                  <p className="text-sm font-bold line-clamp-2 drop-shadow">
                    {l.title || "Live"}
                  </p>
                  <p className="text-[11px] text-white/70">
                    {l.host?.display_name || "Anfitrião"}
                  </p>
                </div>
                <div className="absolute inset-0 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity">
                  <div className="h-12 w-12 rounded-full bg-white/90 text-black flex items-center justify-center">
                    <Play className="h-5 w-5 ml-0.5" />
                  </div>
                </div>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
