import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Loader2,
  MicOff,
  Mic,
  VideoOff,
  Video as VideoIcon,
  X,
  Gift as GiftIcon,
  Send,
  Users2,
  CheckCircle2,
  Crown,
  Heart,
} from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useServerFn } from "@tanstack/react-start";
import { listGifts, sendGift } from "@/lib/srv/lives.functions";
import { toast } from "sonner";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { LiveChat } from "@/components/live/LiveChat";
import { GiftOverlay } from "@/components/live/GiftOverlay";
import { FollowButton } from "@/components/social/FollowButton";
import { useAuth } from "@/hooks/useAuth";

type Props = {
  appId: string;
  channel: string;
  token: string | null;
  uid: number;
  role: "host" | "viewer";
  onLeave?: () => void;
  liveTitle?: string;
  hostName?: string;
  hostAvatar?: string | null;
  hostId?: string;
  liveId: string;
};

type Gift = {
  id: string;
  name: string;
  emoji: string | null;
  image_url?: string | null;
  video_url: string | null;
  cost_points: number;
  is_active: boolean;
};

type TickerEvt = { id: string; sender: string; giftName: string; giftEmoji?: string | null; giftImage?: string | null; ts: number };

const agoraCleanupLocks = new Map<string, Promise<void>>();

function formatCount(n: number) {
  if (n >= 1000) return `${(n / 1000).toFixed(1).replace(/\.0$/, "")}K`;
  return `${n}`;
}

export function AgoraLive({
  appId,
  channel,
  token,
  uid,
  role,
  onLeave,
  liveTitle,
  hostName,
  hostAvatar,
  hostId,
  liveId,
}: Props) {
  const localRef = useRef<HTMLDivElement>(null);
  const remoteRef = useRef<HTMLDivElement>(null);
  const clientRef = useRef<any>(null);
  const tracksRef = useRef<any[]>([]);
  const [status, setStatus] = useState<"connecting" | "live" | "error">("connecting");
  const [error, setError] = useState<string | null>(null);
  const [micOn, setMicOn] = useState(true);
  const [camOn, setCamOn] = useState(true);
  const [viewers, setViewers] = useState(0);
  const [likes, setLikes] = useState(0);
  const [gifts, setGifts] = useState<Gift[]>([]);
  const [sending, setSending] = useState<string | null>(null);
  const [giftSheetOpen, setGiftSheetOpen] = useState(false);
  const [ticker, setTicker] = useState<TickerEvt | null>(null);
  const [recentViewers, setRecentViewers] = useState<
    { user_id: string; display_name: string | null; avatar_url: string | null; is_admin?: boolean }[]
  >([]);
  const [floatingHearts, setFloatingHearts] = useState<
    { id: number; x: number; y: number; hue: number }[]
  >([]);
  const [adminWelcome, setAdminWelcome] = useState<
    null | { name: string; avatar: string | null; videoUrl?: string | null }
  >(null);
  const bcRef = useRef<ReturnType<typeof supabase.channel> | null>(null);
  const heartIdRef = useRef(0);
  const pendingLikesRef = useRef(0);
  const flushTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const welcomeVideoRef = useRef<HTMLVideoElement | null>(null);
  const { user, profile, isAdmin: viewerIsAdmin } = useAuth();
  const fnListGifts = useServerFn(listGifts);
  const fnSendGift = useServerFn(sendGift);

  // Agora connect
  useEffect(() => {
    let cancelled = false;
    let client: any = null;
    let localTracks: any[] = [];
    const connectionKey = `${appId}:${channel}:${uid}`;

    const closeConnection = async () => {
      localTracks.forEach((t) => { try { t.stop(); t.close(); } catch {} });
      if (tracksRef.current === localTracks) tracksRef.current = [];
      localTracks = [];
      try { await client?.leave(); } catch {}
      if (clientRef.current === client) clientRef.current = null;
    };

    const joinTask = (async () => {
      try {
        const previousCleanup = agoraCleanupLocks.get(connectionKey);
        if (previousCleanup) await previousCleanup.catch(() => {});
        if (cancelled) return;

        const AgoraRTC = (await import("agora-rtc-sdk-ng")).default;
        AgoraRTC.setLogLevel(4);
        client = AgoraRTC.createClient({ mode: "live", codec: "vp8" });
        clientRef.current = client;
        await client.setClientRole(role === "host" ? "host" : "audience");

        client.on("user-published", async (user: any, mediaType: any) => {
          await client.subscribe(user, mediaType);
          if (mediaType === "video" && remoteRef.current) user.videoTrack?.play(remoteRef.current);
          if (mediaType === "audio") user.audioTrack?.play();
        });
        client.on("user-unpublished", () => {
          if (remoteRef.current) remoteRef.current.innerHTML = "";
        });

        await client.join(appId, channel, token || null, token ? uid : null);
        if (cancelled) { await closeConnection(); return; }
        if (role === "host") {
          const [mic, cam] = await AgoraRTC.createMicrophoneAndCameraTracks(
            { encoderConfig: "music_standard" },
            { encoderConfig: "720p_2", optimizationMode: "motion" },
          );
          localTracks = [mic, cam];
          tracksRef.current = localTracks;
          if (cancelled) { await closeConnection(); return; }
          if (localRef.current) cam.play(localRef.current);
          await client.publish([mic, cam]);
        }
        if (!cancelled) setStatus("live");
      } catch (e: any) {
        console.error("[AgoraLive]", e);
        await closeConnection();
        if (!cancelled) {
          setError(e?.message || "Falha ao conectar");
          setStatus("error");
        }
      }
    })();
    return () => {
      cancelled = true;
      const cleanup = joinTask
        .catch(() => {})
        .then(closeConnection)
        .finally(() => {
          if (agoraCleanupLocks.get(connectionKey) === cleanup) agoraCleanupLocks.delete(connectionKey);
        });
      agoraCleanupLocks.set(connectionKey, cleanup);
    };
  }, [appId, channel, role, token, uid]);

  // Load gifts catalog
  useEffect(() => {
    fnListGifts()
      .then((r) => setGifts(((r as any).gifts || []).filter((g: Gift) => g.is_active)))
      .catch(() => {});
  }, [fnListGifts]);

  // Realtime: viewers + total likes + gift ticker
  useEffect(() => {
    // Fetch initial totals so the counter is populated on join
    (async () => {
      const { data } = await supabase
        .from("lives")
        .select("viewers_count,total_likes")
        .eq("id", liveId)
        .maybeSingle();
      if (data) {
        setViewers(((data as any).viewers_count) || 0);
        setLikes(Number((data as any).total_likes) || 0);
      }
    })();

    const ch = supabase
      .channel(`live-${liveId}`)
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "lives", filter: `id=eq.${liveId}` },
        (payload) => {
          const row = payload.new as any;
          setViewers(row?.viewers_count || 0);
          if (typeof row?.total_likes === "number") setLikes(row.total_likes);
        },
      )
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "live_gift_sends", filter: `live_id=eq.${liveId}` },
        async (payload) => {
          const g = payload.new as any;
          const [{ data: prof }, { data: gift }] = await Promise.all([
            supabase.from("profiles_public").select("display_name").eq("id", g.sender_id).maybeSingle(),
            supabase.from("live_gifts").select("name,emoji,image_url").eq("id", g.gift_id).maybeSingle(),
          ]);
          setTicker({
            id: g.id,
            sender: prof?.display_name || "Alguém",
            giftName: gift?.name || "Presente",
            giftEmoji: gift?.emoji,
            giftImage: (gift as any)?.image_url,
            ts: Date.now(),
          });
        },
      )
      .subscribe();
    return () => {
      supabase.removeChannel(ch);
    };
  }, [liveId]);

  // Broadcast: likes counter (visual burst) + real viewer avatars + admin welcome
  useEffect(() => {
    const bc = supabase.channel(`live-bc-${liveId}`, { config: { broadcast: { self: true } } });
    bc.on("broadcast", { event: "join" }, ({ payload }) => {
        if (!payload?.user_id) return;
        setRecentViewers((prev) => {
          if (prev.some((p) => p.user_id === payload.user_id)) return prev;
          const next = [
            {
              user_id: payload.user_id,
              display_name: payload.display_name ?? null,
              avatar_url: payload.avatar_url ?? null,
              is_admin: !!payload.is_admin,
            },
            ...prev,
          ];
          return next.slice(0, 6);
        });
        // Premium welcome: honor per-user preference (any user, not only admins)
        const wtype = payload.welcome_type as string | undefined;
        const wurl = payload.welcome_video_url as string | undefined;
        if (payload.user_id === hostId) return;
        if (wtype === "off") return;
        if (wtype === "video" && wurl) {
          setAdminWelcome({
            name: payload.display_name || "Visitante",
            avatar: payload.avatar_url || null,
            videoUrl: wurl,
          });
          return;
        }
        if (payload.is_admin) {
          setAdminWelcome({
            name: payload.display_name || "Administrador",
            avatar: payload.avatar_url || null,
            videoUrl: null,
          });
        }
      })
      .subscribe(async (status) => {
        if (status === "SUBSCRIBED" && user) {
          // Read the user's welcome preferences from their profile
          const { data: myProf } = await supabase
            .from("profiles")
            .select("welcome_type,welcome_video_url")
            .eq("id", user.id)
            .maybeSingle();
          bc.send({
            type: "broadcast",
            event: "join",
            payload: {
              user_id: user.id,
              ts: Date.now(),
              display_name: profile?.display_name,
              avatar_url: profile?.avatar_url,
              is_admin: viewerIsAdmin,
              welcome_type: (myProf as any)?.welcome_type ?? "animation",
              welcome_video_url: (myProf as any)?.welcome_video_url ?? null,
            },
          });
        }
      });
    bcRef.current = bc;
    return () => {
      supabase.removeChannel(bc);
      bcRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [liveId, user?.id]);

  // Auto-hide admin welcome (longer if video)
  useEffect(() => {
    if (!adminWelcome) return;
    const dur = adminWelcome.videoUrl ? 8000 : 4500;
    const t = setTimeout(() => setAdminWelcome(null), dur);
    return () => clearTimeout(t);
  }, [adminWelcome]);

  // Try to play welcome video with sound (may be muted by autoplay policy)
  useEffect(() => {
    const v = welcomeVideoRef.current;
    if (!v || !adminWelcome?.videoUrl) return;
    v.muted = false;
    v.volume = 1;
    v.play().catch(() => {
      v.muted = true;
      v.play().catch(() => {});
    });
  }, [adminWelcome]);

  // Auto-hide ticker after some seconds
  useEffect(() => {
    if (!ticker) return;
    const t = setTimeout(() => setTicker(null), 5500);
    return () => clearTimeout(t);
  }, [ticker]);

  const toggleMic = useCallback(async () => {
    const mic = tracksRef.current[0];
    if (!mic) return;
    await mic.setEnabled(!micOn);
    setMicOn(!micOn);
  }, [micOn]);

  const toggleCam = useCallback(async () => {
    const cam = tracksRef.current[1];
    if (!cam) return;
    await cam.setEnabled(!camOn);
    setCamOn(!camOn);
  }, [camOn]);

  const giftBusy = useRef(false);
  const giftRetry = useRef(new Map<string, string>());
  const handleSend = useCallback(async (g: Gift) => {
    if (giftBusy.current) return;
    const key = [liveId, g.id, g.cost_points].join(":");
    const requestId = giftRetry.current.get(key) ?? crypto.randomUUID();
    giftRetry.current.set(key, requestId);
    giftBusy.current = true;
    setSending(g.id);
    try {
      await fnSendGift({ data: { liveId, giftId: g.id, quantity: 1, requestId, expectedPrice: g.cost_points } });
      giftRetry.current.delete(key);
      setGiftSheetOpen(false);
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível enviar");
    } finally {
      giftBusy.current = false;
      setSending(null);
    }
  }, [fnSendGift, liveId]);

  const quickRose = useMemo(() => gifts.find((g) => /rosa|rose/i.test(g.name)), [gifts]);

  const sendQuickRose = useCallback(async () => {
    if (!quickRose) {
      toast.info("Nenhum presente rápido configurado");
      return;
    }
    await handleSend(quickRose);
  }, [quickRose, handleSend]);

  const shareLive = useCallback(async () => {
    const url = typeof window !== "undefined" ? window.location.href : "";
    try {
      if (navigator.share) await navigator.share({ title: liveTitle || "Live", url });
      else {
        await navigator.clipboard.writeText(url);
        toast.success("Link copiado");
      }
    } catch {}
  }, [liveTitle]);

  const openGiftSheet = useCallback(() => setGiftSheetOpen(true), []);

  const spawnHeart = useCallback((x: number, y: number) => {
    const id = ++heartIdRef.current;
    const hue = Math.floor(Math.random() * 40) + 330; // pinks/reds
    setFloatingHearts((prev) => [...prev.slice(-19), { id, x, y, hue }]);
    setTimeout(() => {
      setFloatingHearts((prev) => prev.filter((h) => h.id !== id));
    }, 1400);
  }, []);

  const handleTapLike = useCallback(
    (e: React.MouseEvent<HTMLDivElement> | React.TouchEvent<HTMLDivElement>) => {
      const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
      let clientX = 0;
      let clientY = 0;
      if ("touches" in e && e.touches.length) {
        clientX = e.touches[0].clientX;
        clientY = e.touches[0].clientY;
      } else if ("changedTouches" in e && e.changedTouches.length) {
        clientX = e.changedTouches[0].clientX;
        clientY = e.changedTouches[0].clientY;
      } else if ("clientX" in e) {
        clientX = (e as React.MouseEvent).clientX;
        clientY = (e as React.MouseEvent).clientY;
      }
      spawnHeart(clientX - rect.left, clientY - rect.top);
      // Optimistic bump + debounced persistence via RPC (broadcast to postgres UPDATE will sync all clients)
      setLikes((l) => l + 1);
      pendingLikesRef.current += 1;
      if (flushTimerRef.current) clearTimeout(flushTimerRef.current);
      flushTimerRef.current = setTimeout(() => {
        const delta = pendingLikesRef.current;
        pendingLikesRef.current = 0;
        if (delta > 0) {
          supabase.rpc("increment_live_likes", { _live_id: liveId, _delta: delta }).then(() => {});
        }
      }, 900);
    },
    [spawnHeart, liveId],
  );


  const extraTools = useMemo(() => {
    if (role !== "viewer") return null;
    return (
      <>
        <button
          type="button"
          aria-label="Co-host"
          className="h-10 w-10 grid place-items-center rounded-full bg-gradient-to-br from-fuchsia-500 to-rose-500 ring-1 ring-white/20 active:scale-90 transition"
        >
          <Users2 className="h-5 w-5 text-white" />
        </button>
        {quickRose && (
          <button
            type="button"
            onClick={sendQuickRose}
            aria-label="Enviar rosa"
            className="h-10 w-10 grid place-items-center rounded-full bg-black/45 backdrop-blur-md ring-1 ring-white/10 active:scale-90 transition text-xl"
          >
            🌹
          </button>
        )}
        <button
          type="button"
          onClick={openGiftSheet}
          aria-label="Presentes"
          className="h-11 w-11 grid place-items-center rounded-full bg-gradient-to-br from-pink-500 via-rose-500 to-red-500 ring-1 ring-white/20 shadow-lg shadow-rose-500/40 active:scale-90 transition"
        >
          <GiftIcon className="h-5 w-5 text-white" />
        </button>
        <button
          type="button"
          onClick={shareLive}
          aria-label="Compartilhar"
          className="h-10 w-10 grid place-items-center rounded-full bg-black/45 backdrop-blur-md ring-1 ring-white/10 active:scale-90 transition"
        >
          <Send className="h-5 w-5 text-white" />
        </button>
      </>
    );
  }, [role, quickRose, sendQuickRose, openGiftSheet, shareLive]);

  const hostInitial = (hostName || "L").slice(0, 1).toUpperCase();

  return (
    <div className="fixed inset-0 z-50 bg-black text-white overflow-hidden select-none">
      <div ref={role === "host" ? localRef : remoteRef} className="absolute inset-0 bg-black" />

      {/* Tap-to-like transparent overlay (viewers only) */}
      {role === "viewer" && status === "live" && (
        <div
          onClick={handleTapLike}
          onTouchStart={handleTapLike}
          className="absolute inset-x-0 top-16 bottom-40 z-[8] cursor-pointer"
          aria-label="Toque para curtir"
        />
      )}

      {/* Floating hearts */}
      <div className="absolute inset-0 z-[9] pointer-events-none overflow-hidden">
        {floatingHearts.map((h) => (
          <span
            key={h.id}
            className="absolute animate-[floatUp_1.4s_ease-out_forwards]"
            style={{
              left: h.x - 14,
              top: h.y - 14,
              color: `hsl(${h.hue} 90% 60%)`,
            }}
          >
            <Heart className="h-7 w-7 fill-current drop-shadow-[0_0_8px_rgba(255,80,120,0.6)]" />
          </span>
        ))}
      </div>

      {/* Premium welcome overlay: video (with sound) OR default animation */}
      {adminWelcome && adminWelcome.videoUrl ? (
        <div className="absolute inset-0 z-30 flex items-center justify-center bg-black/60 backdrop-blur-sm pointer-events-none animate-fade-in">
          <div className="relative w-[86%] max-w-[420px] aspect-[9/16] rounded-3xl overflow-hidden ring-4 ring-amber-300 shadow-2xl shadow-fuchsia-500/40">
            <video
              ref={welcomeVideoRef}
              src={adminWelcome.videoUrl}
              className="absolute inset-0 h-full w-full object-cover"
              autoPlay
              playsInline
            />
            <div className="absolute inset-x-0 bottom-0 p-3 bg-gradient-to-t from-black/80 to-transparent flex items-center gap-2">
              <div className="h-9 w-9 rounded-full overflow-hidden ring-2 ring-white bg-black">
                {adminWelcome.avatar ? (
                  <img src={adminWelcome.avatar} alt="" className="h-full w-full object-cover" />
                ) : (
                  <Crown className="h-4 w-4 text-amber-200 m-auto mt-2.5" />
                )}
              </div>
              <p className="text-white text-sm font-black drop-shadow">
                {adminWelcome.name} entrou ✨
              </p>
            </div>
          </div>
        </div>
      ) : adminWelcome ? (
        <div className="absolute inset-x-0 top-24 z-30 flex justify-center pointer-events-none">
          <div className="animate-scale-in flex items-center gap-3 rounded-full pl-1 pr-4 py-1 bg-gradient-to-r from-amber-300 via-fuchsia-500 to-rose-500 ring-2 ring-white/40 shadow-2xl shadow-fuchsia-500/50">
            <div className="h-9 w-9 rounded-full overflow-hidden ring-2 ring-white bg-black grid place-items-center">
              {adminWelcome.avatar ? (
                <img src={adminWelcome.avatar} alt="" className="h-full w-full object-cover" />
              ) : (
                <Crown className="h-4 w-4 text-amber-200" />
              )}
            </div>
            <div className="leading-tight text-white">
              <p className="text-[10px] font-black uppercase tracking-wider flex items-center gap-1">
                <Crown className="h-3 w-3" /> Admin
              </p>
              <p className="text-[13px] font-black drop-shadow">{adminWelcome.name} entrou ✨</p>
            </div>
          </div>
        </div>
      ) : null}

      {/* Gift video overlay */}
      <GiftOverlay liveId={liveId} />

      {/* === TOP CHROME === */}
      <div className="absolute top-0 inset-x-0 pt-2 px-2 z-20 pointer-events-none">
        {/* Row 1: host pill + follow + viewers + close */}
        <div className="flex items-center gap-2 pointer-events-auto">
          <div className="flex items-center gap-2 rounded-full bg-black/45 backdrop-blur-md pr-2 pl-1 py-1 max-w-[58%]">
            <div className="h-9 w-9 rounded-full overflow-hidden ring-2 ring-white/40 shrink-0 bg-gradient-to-br from-fuchsia-500 to-orange-500 grid place-items-center text-sm font-black">
              {hostAvatar ? (
                <img src={hostAvatar} alt="" className="h-full w-full object-cover" />
              ) : (
                hostInitial
              )}
            </div>
            <div className="min-w-0 leading-tight">
              <div className="flex items-center gap-1 min-w-0">
                <p className="text-[13px] font-black truncate">{hostName || "Live"}</p>
                <CheckCircle2 className="h-3.5 w-3.5 text-sky-400 shrink-0 fill-sky-400/20" />
              </div>
              <p className="text-[10px] text-amber-300 font-bold flex items-center gap-1">
                <span className="inline-block">✦</span> LIVE Pro
              </p>
            </div>
          </div>

          {role === "viewer" && hostId ? (
            <FollowButton targetUserId={hostId} size="sm" compact hideWhenFollowing />
          ) : null}

          <div className="ml-auto flex items-center gap-1.5">
            {recentViewers.length > 0 && (
              <div className="flex items-center -space-x-2">
                {recentViewers.slice(0, 3).map((v) => (
                  <div
                    key={v.user_id}
                    className={`h-7 w-7 rounded-full ring-2 ring-black overflow-hidden bg-gradient-to-br from-amber-400 to-rose-500 grid place-items-center text-[9px] font-black ${
                      v.is_admin ? "ring-amber-400" : ""
                    }`}
                    title={v.display_name || "Espectador"}
                  >
                    {v.avatar_url ? (
                      <img src={v.avatar_url} alt="" className="h-full w-full object-cover" />
                    ) : (
                      (v.display_name || "U").slice(0, 1).toUpperCase()
                    )}
                  </div>
                ))}
              </div>
            )}
            <span className="text-[12px] font-black drop-shadow">{formatCount(viewers || 0)}</span>
            <span
              key={likes}
              className="flex items-center gap-0.5 rounded-full bg-gradient-to-r from-pink-500/80 to-rose-600/80 ring-1 ring-white/30 px-2 py-0.5 text-[12px] font-black text-white drop-shadow animate-scale-in"
              aria-label={`${likes} curtidas na live`}
            >
              <Heart className="h-3.5 w-3.5 fill-white text-white" /> {formatCount(likes)}
            </span>
            <button onClick={onLeave} className="h-8 w-8 rounded-full bg-black/40 backdrop-blur grid place-items-center" aria-label="Sair">
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>


        {/* Row 3: gift ticker */}
        {ticker && (
          <div key={ticker.id} className="mt-2 pointer-events-auto animate-fade-in">
            <div className="flex items-center gap-2 rounded-full pl-1 pr-2 py-1 bg-gradient-to-r from-amber-400/90 via-orange-500/90 to-rose-500/90 ring-1 ring-white/30 shadow-lg shadow-orange-500/30 overflow-hidden">
              <div className="h-7 w-7 rounded-full bg-white/30 grid place-items-center shrink-0">
                <GiftIcon className="h-4 w-4 text-white" />
              </div>
              <p className="text-[12px] font-bold text-white truncate flex-1">
                <span className="font-black">{ticker.sender}</span> enviou {ticker.giftName}
              </p>
              {ticker.giftImage ? (
                <img src={ticker.giftImage} alt="" className="h-6 w-6 object-contain shrink-0" />
              ) : (
                <span className="text-base shrink-0">{ticker.giftEmoji || "🎁"}</span>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Live chat overlay with TikTok-style toolbar */}
      {status === "live" && (
        <LiveChat
          liveId={liveId}
          totalLikes={likes}
          extraTools={extraTools}
        />
      )}

      {status === "connecting" && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-black/70 z-30">
          <Loader2 className="h-8 w-8 animate-spin text-amber-400" />
          <p className="text-sm">Conectando à live…</p>
        </div>
      )}
      {status === "error" && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-black/80 p-6 text-center z-30">
          <p className="font-bold text-red-400">Erro ao conectar</p>
          <p className="text-sm text-white/70">{error}</p>
          <button onClick={onLeave} className="mt-2 rounded-full bg-white text-black px-5 py-2 font-bold">Voltar</button>
        </div>
      )}

      {/* Host bottom controls */}
      {status === "live" && role === "host" && (
        <div className="absolute bottom-6 inset-x-0 flex items-center justify-center gap-3 px-4 z-20">
          <button onClick={toggleMic} className={`h-12 w-12 rounded-full flex items-center justify-center ${micOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}>
            {micOn ? <Mic className="h-5 w-5" /> : <MicOff className="h-5 w-5" />}
          </button>
          <button onClick={toggleCam} className={`h-12 w-12 rounded-full flex items-center justify-center ${camOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}>
            {camOn ? <VideoIcon className="h-5 w-5" /> : <VideoOff className="h-5 w-5" />}
          </button>
          <button onClick={onLeave} className="h-12 px-6 rounded-full bg-red-600 font-black text-sm">Encerrar Live</button>
        </div>
      )}

      {/* Gift sheet (viewer) */}
      <Sheet open={giftSheetOpen} onOpenChange={setGiftSheetOpen}>
        <SheetContent side="bottom" className="rounded-t-3xl bg-zinc-950 border-zinc-800 text-white">
          <SheetHeader>
            <SheetTitle className="text-white flex items-center gap-2">
              <GiftIcon className="h-5 w-5 text-rose-400" /> Presentes
            </SheetTitle>
          </SheetHeader>
          {gifts.length === 0 ? (
            <p className="py-6 text-center text-sm text-white/60">Nenhum presente disponível ainda.</p>
          ) : (
            <div className="grid grid-cols-4 gap-2 py-4 max-h-[55vh] overflow-y-auto">
              {gifts.map((g) => (
                <button
                  key={g.id}
                  onClick={() => handleSend(g)}
                  disabled={sending === g.id}
                  className="rounded-xl border border-white/10 bg-white/5 p-2 flex flex-col items-center gap-0.5 active:scale-95 transition disabled:opacity-50"
                >
                  {g.image_url ? (
                    <img src={g.image_url} alt="" className="h-10 w-10 rounded-lg object-contain" />
                  ) : g.video_url ? (
                    <video src={g.video_url} className="h-10 w-10 rounded-lg object-cover bg-black" muted autoPlay loop playsInline />
                  ) : (
                    <div className="h-10 w-10 rounded-lg bg-rose-500/20 flex items-center justify-center text-xl">{g.emoji || "🎁"}</div>
                  )}
                  <p className="text-[10px] font-bold truncate w-full text-center">{g.name}</p>
                  <p className="text-[9px] text-amber-300 font-bold">{g.cost_points} pts</p>
                </button>
              ))}
            </div>
          )}
        </SheetContent>
      </Sheet>

      {/* Optional title */}
      {liveTitle && role === "host" && (
        <div className="absolute top-[120px] left-3 right-3 text-[11px] text-white/70 font-semibold drop-shadow z-10">{liveTitle}</div>
      )}
    </div>
  );
}
