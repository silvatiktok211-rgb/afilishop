import { useEffect, useRef, useState } from "react";
import { Loader2, MicOff, Mic, VideoOff, Video as VideoIcon, X, Users } from "lucide-react";

type Props = {
  appId: string;
  channel: string;
  token: string | null;
  uid: number;
  role: "host" | "viewer";
  onLeave?: () => void;
  liveTitle?: string;
  hostName?: string;
  viewers?: number;
};

export function AgoraLive({
  appId,
  channel,
  token,
  uid,
  role,
  onLeave,
  liveTitle,
  hostName,
  viewers,
}: Props) {
  const localRef = useRef<HTMLDivElement>(null);
  const remoteRef = useRef<HTMLDivElement>(null);
  const clientRef = useRef<any>(null);
  const tracksRef = useRef<any[]>([]);
  const [status, setStatus] = useState<"connecting" | "live" | "error">("connecting");
  const [error, setError] = useState<string | null>(null);
  const [micOn, setMicOn] = useState(true);
  const [camOn, setCamOn] = useState(true);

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
          if (mediaType === "video" && remoteRef.current) {
            user.videoTrack?.play(remoteRef.current);
          }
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
          tracksRef.current.forEach((t) => {
            try {
              t.stop();
              t.close();
            } catch {}
          });
          tracksRef.current = [];
          await clientRef.current?.leave();
        } catch {}
      })();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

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

  return (
    <div className="fixed inset-0 z-50 bg-black text-white">
      <div ref={role === "host" ? localRef : remoteRef} className="absolute inset-0 bg-black" />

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
          {typeof viewers === "number" && (
            <span className="flex items-center gap-1 rounded-full bg-black/50 backdrop-blur px-2.5 py-1 text-xs font-bold">
              <Users className="h-3.5 w-3.5" /> {viewers}
            </span>
          )}
          <button
            onClick={onLeave}
            className="h-9 w-9 rounded-full bg-black/60 backdrop-blur flex items-center justify-center"
            aria-label="Sair"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
      </div>

      {liveTitle && (
        <div className="absolute top-14 left-3 right-14 text-sm font-semibold drop-shadow">
          {liveTitle}
        </div>
      )}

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
          <button
            onClick={onLeave}
            className="mt-2 rounded-full bg-white text-black px-5 py-2 font-bold"
          >
            Voltar
          </button>
        </div>
      )}

      {/* Host controls */}
      {role === "host" && status === "live" && (
        <div className="absolute bottom-6 inset-x-0 flex items-center justify-center gap-4">
          <button
            onClick={toggleMic}
            className={`h-12 w-12 rounded-full flex items-center justify-center ${micOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}
          >
            {micOn ? <Mic className="h-5 w-5" /> : <MicOff className="h-5 w-5" />}
          </button>
          <button
            onClick={toggleCam}
            className={`h-12 w-12 rounded-full flex items-center justify-center ${camOn ? "bg-white/15 backdrop-blur" : "bg-red-600"}`}
          >
            {camOn ? <VideoIcon className="h-5 w-5" /> : <VideoOff className="h-5 w-5" />}
          </button>
          <button
            onClick={onLeave}
            className="h-12 px-6 rounded-full bg-red-600 font-black text-sm"
          >
            Encerrar Live
          </button>
        </div>
      )}
    </div>
  );
}
