import { useEffect, useRef, useState } from "react";
import { Loader2, MicOff, Mic, VideoOff, Video as VideoIcon, X, Users, Gift as GiftIcon } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useServerFn } from "@tanstack/react-start";
import { listGifts, sendGift } from "@/lib/srv/lives.functions";
import { toast } from "sonner";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/components/ui/sheet";
import { LiveChat } from "@/components/live/LiveChat";

type Props = {
  appId: string;
  channel: string;
  token: string | null;
  uid: number;
  role: "host" | "viewer";
  onLeave?: () => void;
  liveTitle?: string;
  hostName?: string;
  liveId: string;
};

type Gift = {
  id: string;
  name: string;
  emoji: string | null;
  video_url: string | null;
  cost_points: number;
  is_active: boolean;
};

type FloatingGift = { key: string; gift: Gift };

export function AgoraLive({
  appId,
  channel,
  token,
  uid,
  role,
  onLeave,
  liveTitle,
  hostName,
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
  const [gifts, setGifts] = useState<Gift[]>([]);
  const [floating, setFloating] = useState<FloatingGift[]>([]);
  const [sending, setSending] = useState<string | null>(null);
  const fnListGifts = useServerFn(listGifts);
  const fnSendGift = useServerFn(sendGift);

  // Agora connect
  useEffect(() => {
    let mounted = true;
    (async () => {
      try {
        const AgoraRTC = (await import("agora-rtc-sdk-ng")).default;
        AgoraRTC.setLogLevel(4);
        const client = AgoraRTC.createClient({ mode: "live", codec: "vp8" });
        clientRef.current = client;
        await client.setClientRole(role === "host" ? "host" : "audience");

        client.on("user-published", async (user, mediaType) => {
          await client.subscribe(user, mediaType);
          if (mediaType === "video" && remoteRef.current) user.videoTrack?.play(remoteRef.current);
          if (mediaType === "audio") user.audioTrack?.play();
        });
        client.on("user-unpublished", () => {
          if (remoteRef.current) remoteRef.current.innerHTML = "";
        });

        await client.join(appId, channel, token || null, uid);
        if (role === "host") {
          const [mic, cam] = await AgoraRTC.createMicrophoneAndCameraTracks(
            { encoderConfig: "music_standard" },
            { encoderConfig: "720p_2", optimizationMode: "motion" },
          );
          tracksRef.current = [mic, cam];
          if (localRef.current) cam.play(localRef.current);
          await client.publish([mic, cam]);
        }
        if (mounted) setStatus("live");
      } catch (e: any) {
        console.error("[AgoraLive]", e);
        if (mounted) {
          setError(e?.message || "Falha ao conectar");
          setStatus("error");
        }
      }
    })();
    return () => {
      mounted = false;
      (async () => {
        try {
          tracksRef.current.forEach((t) => { try { t.stop(); t.close(); } catch {} });
          tracksRef.current = [];
          await clientRef.current?.leave();
        } catch {}
      })();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Load gifts
  useEffect(() => {
    fnListGifts()
      .then((r) => setGifts(((r as any).gifts || []).filter((g: Gift) => g.is_active)))
      .catch(() => {});
  }, [fnListGifts]);

  // Realtime: viewers + gift sends
  useEffect(() => {
    const giftMap = new Map<string, Gift>();
    const ch = supabase
      .channel(`live-${liveId}`)
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "lives", filter: `id=eq.${liveId}` },
        (payload) => setViewers(((payload.new as any)?.viewers_count) || 0),
      )
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "live_gift_sends", filter: `live_id=eq.${liveId}` },
        (payload) => {
          const send = payload.new as any;
          const g = gifts.find((x) => x.id === send.gift_id) || giftMap.get(send.gift_id);
          if (g) showGift(g, send.quantity || 1);
        },
      )
      .subscribe();
    gifts.forEach((g) => giftMap.set(g.id, g));
    return () => {
      supabase.removeChannel(ch);
    };
  }, [liveId, gifts]);

  const showGift = (g: Gift, qty: number) => {
    for (let i = 0; i < Math.min(qty, 5); i++) {
      const key = `${Date.now()}_${Math.random()}_${i}`;
      setFloating((prev) => [...prev, { key, gift: g }]);
      setTimeout(() => setFloating((prev) => prev.filter((f) => f.key !== key)), 4500);
    }
  };

  const toggleMic = async () => {
    const mic = tracksRef.current[0];
    if (!mic) return;
    await mic.setEnabled(!micOn);
    setMicOn(!micOn);
  };
  const toggleCam = async () => {
    const cam = tracksRef.current[1];
    if (!cam) return;
    await cam.setEnabled(!camOn);
    setCamOn(!camOn);
  };

  const handleSend = async (g: Gift) => {
    setSending(g.id);
    try {
      await fnSendGift({ data: { liveId, giftId: g.id, quantity: 1 } });
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível enviar");
    } finally {
      setSending(null);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black text-white">
      <div ref={role === "host" ? localRef : remoteRef} className="absolute inset-0 bg-black" />

      {/* Floating gifts overlay */}
      <div className="pointer-events-none absolute inset-0 overflow-hidden">
        {floating.map((f) => (
          <FloatingGiftView key={f.key} gift={f.gift} />
        ))}
      </div>

      {/* Top bar */}
      <div className="absolute top-0 inset-x-0 p-3 flex items-center justify-between bg-gradient-to-b from-black/80 to-transparent">
        <div className="flex items-center gap-2">
          <span className="flex items-center gap-1.5 rounded-full bg-red-600 px-2.5 py-1 text-[11px] font-black">
            <span className="relative inline-flex h-1.5 w-1.5">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-white opacity-80" />
              <span className="relative inline-flex h-1.5 w-1.5 rounded-full bg-white" />
            </span>
            AO VIVO
          </span>
          {hostName && <span className="text-sm font-semibold drop-shadow">{hostName}</span>}
        </div>
        <div className="flex items-center gap-2">
          <span className="flex items-center gap-1 rounded-full bg-black/50 backdrop-blur px-2.5 py-1 text-xs font-bold">
            <Users className="h-3.5 w-3.5" /> {viewers}
          </span>
          <button onClick={onLeave} className="h-9 w-9 rounded-full bg-black/60 backdrop-blur flex items-center justify-center" aria-label="Sair">
            <X className="h-5 w-5" />
          </button>
        </div>
      </div>

      {liveTitle && (
        <div className="absolute top-14 left-3 right-14 text-sm font-semibold drop-shadow">{liveTitle}</div>
      )}

      {/* Live chat overlay */}
      {status === "live" && <LiveChat liveId={liveId} />}

      {status === "connecting" && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-black/70">
          <Loader2 className="h-8 w-8 animate-spin text-amber-400" />
          <p className="text-sm">Conectando à live…</p>
        </div>
      )}
      {status === "error" && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-black/80 p-6 text-center">
          <p className="font-bold text-red-400">Erro ao conectar</p>
          <p className="text-sm text-white/70">{error}</p>
          <button onClick={onLeave} className="mt-2 rounded-full bg-white text-black px-5 py-2 font-bold">Voltar</button>
        </div>
      )}

      {/* Bottom controls */}
      {status === "live" && (
        <div className="absolute bottom-6 inset-x-0 flex items-center justify-center gap-3 px-4">
          {role === "host" ? (
            <>
              <button onClick={toggleMic} className={`h-12 w-12 rounded-full flex items-center justify-center ${micOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}>
                {micOn ? <Mic className="h-5 w-5" /> : <MicOff className="h-5 w-5" />}
              </button>
              <button onClick={toggleCam} className={`h-12 w-12 rounded-full flex items-center justify-center ${camOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}>
                {camOn ? <VideoIcon className="h-5 w-5" /> : <VideoOff className="h-5 w-5" />}
              </button>
              <button onClick={onLeave} className="h-12 px-6 rounded-full bg-red-600 font-black text-sm">Encerrar Live</button>
            </>
          ) : (
            <Sheet>
              <SheetTrigger asChild>
                <button className="h-12 px-5 rounded-full bg-gradient-to-r from-amber-400 to-orange-500 text-black font-black flex items-center gap-2 shadow-2xl shadow-amber-500/40">
                  <GiftIcon className="h-5 w-5" /> Enviar presente
                </button>
              </SheetTrigger>
              <SheetContent side="bottom" className="rounded-t-3xl bg-zinc-950 border-zinc-800 text-white">
                <SheetHeader>
                  <SheetTitle className="text-white flex items-center gap-2">
                    <GiftIcon className="h-5 w-5 text-amber-400" /> Presentes
                  </SheetTitle>
                </SheetHeader>
                {gifts.length === 0 ? (
                  <p className="py-6 text-center text-sm text-white/60">Nenhum presente disponível ainda.</p>
                ) : (
                  <div className="grid grid-cols-3 gap-3 py-4 max-h-[55vh] overflow-y-auto">
                    {gifts.map((g) => (
                      <button
                        key={g.id}
                        onClick={() => handleSend(g)}
                        disabled={sending === g.id}
                        className="rounded-2xl border border-white/10 bg-white/5 p-3 flex flex-col items-center gap-1 active:scale-95 transition disabled:opacity-50"
                      >
                        {g.video_url ? (
                          <video src={g.video_url} className="h-14 w-14 rounded-xl object-cover bg-black" muted autoPlay loop playsInline />
                        ) : (
                          <div className="h-14 w-14 rounded-xl bg-amber-500/20 flex items-center justify-center text-3xl">{g.emoji || "🎁"}</div>
                        )}
                        <p className="text-xs font-bold truncate w-full text-center">{g.name}</p>
                        <p className="text-[10px] text-amber-300 font-bold">{g.cost_points} pts</p>
                      </button>
                    ))}
                  </div>
                )}
              </SheetContent>
            </Sheet>
          )}
        </div>
      )}
    </div>
  );
}

function FloatingGiftView({ gift }: { gift: Gift }) {
  const left = Math.random() * 70 + 10;
  return (
    <div
      className="absolute"
      style={{
        left: `${left}%`,
        bottom: "10%",
        animation: "gift-float 4.5s ease-out forwards",
      }}
    >
      {gift.video_url ? (
        <video src={gift.video_url} className="h-32 w-32 object-contain" muted autoPlay playsInline />
      ) : (
        <div className="text-6xl drop-shadow-2xl">{gift.emoji || "🎁"}</div>
      )}
      <style>{`
        @keyframes gift-float {
          0% { transform: translateY(0) scale(0.5); opacity: 0; }
          15% { transform: translateY(-40px) scale(1.1); opacity: 1; }
          80% { transform: translateY(-280px) scale(1); opacity: 1; }
          100% { transform: translateY(-420px) scale(0.8); opacity: 0; }
        }
      `}</style>
    </div>
  );
}
