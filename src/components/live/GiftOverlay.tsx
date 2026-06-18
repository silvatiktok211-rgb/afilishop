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
 * - Queues gifts and plays one at a time as a transparent fullscreen layer above the live.
 * - Smooth fade + cinematic zoom in/out.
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

  // Auto-end timer only for static fallbacks; videos remain visible until playback finishes.
  useEffect(() => {
    if (!current) return;
    const hasVideo = !!current.gift.video_url;
    if (hasVideo) return;
    const total = 3500;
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
      className="pointer-events-none fixed left-0 top-0 h-screen w-screen overflow-hidden bg-transparent"
      style={{ zIndex: 2147483647 }}
      aria-hidden
    >
      {current && (
        <div
          key={current.key}
          className="absolute inset-0 flex h-screen w-screen items-center justify-center bg-transparent"
          style={{
            animation: `${phase === "in" ? "gift-enter" : "gift-exit"} ${phase === "in" ? 460 : 420}ms cubic-bezier(0.22, 1, 0.36, 1) forwards`,
            willChange: "opacity, transform",
          }}
        >
          {/* Gift media — fullscreen cinematic overlay, no card/window/frame */}
          <div
            className="absolute inset-0 flex h-screen w-screen items-center justify-center bg-transparent"
            style={{
              contain: "layout paint size",
              transform: "translateZ(0)",
            }}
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
                    width: "100vw",
                    height: "100vh",
                    maxWidth: "100vw",
                    maxHeight: "100vh",
                    objectFit: "contain",
                    background: "transparent",
                    border: 0,
                    outline: "none",
                    display: "block",
                    filter: "drop-shadow(0 18px 56px rgba(0,0,0,0.42))",
                    transform: "translateZ(0)",
                  }}
                />
              ) : null
            ) : current.gift.image_url ? (

              <img
                src={current.gift.image_url}
                alt={current.gift.name}
                style={{
                  width: "100vw",
                  height: "100vh",
                  maxWidth: "100vw",
                  maxHeight: "100vh",
                  objectFit: "contain",
                  border: 0,
                  filter: "drop-shadow(0 18px 56px rgba(0,0,0,0.42))",
                  animation: "gift-float 3s ease-in-out infinite",
                  transform: "translateZ(0)",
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
