import { useEffect, useRef, useState } from "react";
import { supabase } from "@/integrations/supabase/client";

type GiftAsset = {
  id: string;
  name: string;
  video_url: string | null;
  image_url: string | null;
  emoji: string | null;
};

type QueueItem = {
  key: string;
  gift: GiftAsset;
  senderName: string;
  senderAvatar: string | null;
  quantity: number;
};

type Props = { liveId: string };

/**
 * TikTok-style fullscreen gift overlay.
 *
 * - Listens to INSERT on live_gift_sends for this live.
 * - Queues gifts and plays one at a time fullscreen above the live.
 * - Smooth fade + zoom + bounce in/out (400ms).
 * - Transparent to pointer events so chat/UI underneath stay interactive.
 * - Preloads media; falls back to image/emoji when video missing.
 */
export function GiftOverlay({ liveId }: Props) {
  const [assets, setAssets] = useState<Map<string, GiftAsset>>(new Map());
  const [queue, setQueue] = useState<QueueItem[]>([]);
  const [current, setCurrent] = useState<QueueItem | null>(null);
  const [phase, setPhase] = useState<"in" | "out">("in");
  const [resolvedVideoUrl, setResolvedVideoUrl] = useState<string | null>(null);
  const senderCache = useRef<Map<string, { name: string; avatar: string | null }>>(new Map());
  const signedUrlCache = useRef<Map<string, string>>(new Map());

  // Resolve a possibly-private storage URL to a playable URL (signed if needed).
  const resolveMediaUrl = async (url: string): Promise<string> => {
    if (signedUrlCache.current.has(url)) return signedUrlCache.current.get(url)!;
    // Extract path inside the "gifts" bucket from either public or sign URL.
    const m = url.match(/\/storage\/v1\/object\/(?:public|sign)\/gifts\/([^?]+)/);
    if (!m) {
      signedUrlCache.current.set(url, url);
      return url;
    }
    const path = decodeURIComponent(m[1]);
    const { data, error } = await supabase.storage
      .from("gifts")
      .createSignedUrl(path, 60 * 60);
    const finalUrl = !error && data?.signedUrl ? data.signedUrl : url;
    signedUrlCache.current.set(url, finalUrl);
    return finalUrl;
  };

  // Catalog
  useEffect(() => {
    let active = true;
    (async () => {
      const { data } = await supabase
        .from("live_gifts")
        .select("id,name,video_url,image_url,emoji")
        .eq("is_active", true);
      if (!active || !data) return;
      const map = new Map<string, GiftAsset>();
      data.forEach((g: any) => {
        map.set(g.id, g);
      });
      setAssets(map);
    })();
    return () => { active = false; };
  }, []);


  // Realtime subscription
  useEffect(() => {
    if (!liveId) return;
    const channel = supabase
      .channel(`gift-overlay-${liveId}`)
      .on(
        "postgres_changes",
        {
          event: "INSERT",
          schema: "public",
          table: "live_gift_sends",
          filter: `live_id=eq.${liveId}`,
        },
        async (payload) => {
          const send = payload.new as { gift_id: string; sender_id: string; quantity: number };

          let asset = assets.get(send.gift_id);
          if (!asset) {
            const { data } = await supabase
              .from("live_gifts")
              .select("id,name,video_url,image_url,emoji")
              .eq("id", send.gift_id)
              .maybeSingle();
            if (data) {
              asset = data as GiftAsset;
              setAssets((prev) => new Map(prev).set(asset!.id, asset!));
            }
          }
          if (!asset) return;

          let sender = senderCache.current.get(send.sender_id);
          if (!sender) {
            const { data: p } = await supabase
              .from("profiles")
              .select("display_name,avatar_url")
              .eq("id", send.sender_id)
              .maybeSingle();
            sender = {
              name: p?.display_name || "Alguém",
              avatar: p?.avatar_url || null,
            };
            senderCache.current.set(send.sender_id, sender);
          }

          const item: QueueItem = {
            key: `${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
            gift: asset,
            senderName: sender.name,
            senderAvatar: sender.avatar,
            quantity: send.quantity || 1,
          };
          setQueue((prev) => [...prev, item]);
        },
      )
      .subscribe();
    return () => { supabase.removeChannel(channel); };
  }, [liveId, assets]);

  // Dequeue → play (resolves signed URL for video before showing)
  useEffect(() => {
    if (current || queue.length === 0) return;
    const next = queue[0];
    setQueue((q) => q.slice(1));
    setResolvedVideoUrl(null);
    if (next.gift.video_url) {
      resolveMediaUrl(next.gift.video_url).then((u) => setResolvedVideoUrl(u));
    }
    setCurrent(next);
    setPhase("in");
  }, [queue, current]);

  // Auto-end timer (fallback) — videos call onEnded; images/emoji use this
  useEffect(() => {
    if (!current) return;
    const hasVideo = !!current.gift.video_url;
    // Default duration: 3.5s for static, 8s ceiling for video failsafe
    const total = hasVideo ? 8000 : 3500;
    const outAt = setTimeout(() => setPhase("out"), total - 400);
    const done = setTimeout(() => setCurrent(null), total);
    return () => { clearTimeout(outAt); clearTimeout(done); };
  }, [current]);

  const handleVideoEnded = () => {
    setPhase("out");
    setTimeout(() => setCurrent(null), 400);
  };


  return (
    <div
      className="pointer-events-none absolute inset-0 overflow-hidden"
      style={{ zIndex: 9999 }}
      aria-hidden
    >
      {current && (
        <div
          key={current.key}
          className="absolute inset-0 flex items-center justify-center"
          style={{
            animation: `${phase === "in" ? "gift-enter" : "gift-exit"} 400ms cubic-bezier(0.34, 1.56, 0.64, 1) forwards`,
          }}
        >
          {/* Sender banner */}
          <div
            className="absolute left-1/2 -translate-x-1/2 flex items-center gap-3 px-4 py-2 rounded-full backdrop-blur-md bg-black/40 border border-white/15 shadow-2xl"
            style={{ top: "14%", maxWidth: "82%" }}
          >
            {current.senderAvatar ? (
              <img
                src={current.senderAvatar}
                alt=""
                className="w-9 h-9 rounded-full object-cover ring-2 ring-white/40"
              />
            ) : (
              <div className="w-9 h-9 rounded-full bg-gradient-to-br from-pink-500 to-orange-500 grid place-items-center text-white font-bold text-sm">
                {current.senderName.charAt(0).toUpperCase()}
              </div>
            )}
            <div className="flex flex-col leading-tight min-w-0">
              <span className="text-white font-semibold text-sm truncate">{current.senderName}</span>
              <span className="text-white/85 text-xs truncate">
                enviou <span className="font-semibold text-yellow-300">{current.gift.name}</span>
                {current.quantity > 1 && (
                  <span className="ml-1 text-pink-300 font-bold">×{current.quantity}</span>
                )}
              </span>
            </div>
          </div>

          {/* Sparkle backdrop */}
          <div
            className="absolute inset-0"
            style={{
              background:
                "radial-gradient(circle at 50% 55%, rgba(255,200,80,0.18) 0%, rgba(255,80,180,0.10) 35%, transparent 65%)",
            }}
          />

          {/* Gift media — fullscreen */}
          <div
            className="relative flex items-center justify-center"
            style={{ width: "92vw", height: "70vh", maxWidth: 720 }}
          >
            {current.gift.video_url ? (
              resolvedVideoUrl ? (
                <video
                  key={resolvedVideoUrl}
                  src={resolvedVideoUrl}
                  autoPlay
                  muted
                  playsInline
                  onEnded={handleVideoEnded}
                  onError={(e) => console.warn("[GiftOverlay] video error", e)}
                  style={{
                    width: "100%",
                    height: "100%",
                    objectFit: "contain",
                    background: "transparent",
                    filter: "drop-shadow(0 12px 40px rgba(0,0,0,0.55))",
                  }}
                />
              ) : null
            ) : current.gift.image_url ? (

              <img
                src={current.gift.image_url}
                alt={current.gift.name}
                style={{
                  width: "100%",
                  height: "100%",
                  objectFit: "contain",
                  filter: "drop-shadow(0 12px 40px rgba(0,0,0,0.55))",
                  animation: "gift-float 3s ease-in-out infinite",
                }}
              />
            ) : (
              <div
                className="drop-shadow-2xl"
                style={{
                  fontSize: "min(45vw, 280px)",
                  animation: "gift-float 3s ease-in-out infinite",
                  filter: "drop-shadow(0 12px 40px rgba(0,0,0,0.5))",
                }}
              >
                {current.gift.emoji || "🎁"}
              </div>
            )}
          </div>

          <style>{`
            @keyframes gift-enter {
              0% { opacity: 0; transform: scale(0.8); }
              60% { opacity: 1; transform: scale(1.04); }
              100% { opacity: 1; transform: scale(1); }
            }
            @keyframes gift-exit {
              0% { opacity: 1; transform: scale(1); }
              100% { opacity: 0; transform: scale(0.9); }
            }
            @keyframes gift-float {
              0%, 100% { transform: translateY(0) scale(1); }
              50% { transform: translateY(-12px) scale(1.03); }
            }
          `}</style>
        </div>
      )}
    </div>
  );
}
