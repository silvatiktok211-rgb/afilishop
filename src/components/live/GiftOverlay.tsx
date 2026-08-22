import { memo, useCallback, useEffect, useRef, useState } from "react";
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
  resolvedUrl: string | null; // pre-resolved playable URL when video
  senderName: string;
  senderAvatar: string | null;
  quantity: number;
};

type Props = { liveId: string };

/* ------------------------------------------------------------------ */
/* Module-level keyframes (injected once, shared across all instances) */
/* ------------------------------------------------------------------ */
const STYLE_ID = "gift-overlay-keyframes";
function ensureKeyframes() {
  if (typeof document === "undefined") return;
  if (document.getElementById(STYLE_ID)) return;
  const el = document.createElement("style");
  el.id = STYLE_ID;
  el.textContent = `
@keyframes gift-enter { 0%{opacity:0;transform:scale(.86)} 100%{opacity:1;transform:scale(1)} }
@keyframes gift-exit  { 0%{opacity:1;transform:scale(1)}   100%{opacity:0;transform:scale(1.04)} }
@keyframes gift-float { 0%,100%{transform:translateY(0) scale(1)} 50%{transform:translateY(-12px) scale(1.03)} }
`;
  document.head.appendChild(el);
}

/* ------------------------------------------------------------------ */
/* Static style objects (avoid re-allocating on every render)         */
/* ------------------------------------------------------------------ */
const OVERLAY_STYLE: React.CSSProperties = { zIndex: 5, contain: "strict" };
const MEDIA_WRAP_STYLE: React.CSSProperties = {
  contain: "layout paint size",
  transform: "translateZ(0)",
};
const VIDEO_STYLE: React.CSSProperties = {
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
};
const IMG_STYLE: React.CSSProperties = {
  ...VIDEO_STYLE,
  animation: "gift-float 3s ease-in-out infinite",
};
const EMOJI_STYLE: React.CSSProperties = {
  fontSize: "min(45vw, 280px)",
  animation: "gift-float 3s ease-in-out infinite",
  filter: "drop-shadow(0 12px 40px rgba(0,0,0,0.5))",
};

/* ------------------------------------------------------------------ */
/* Shared URL cache across mounts (signed URLs survive remounts)      */
/* ------------------------------------------------------------------ */
const signedUrlCache = new Map<string, string>();

async function resolveMediaUrl(url: string): Promise<string> {
  const cached = signedUrlCache.get(url);
  if (cached) return cached;
  const m = url.match(/\/storage\/v1\/object\/(?:public|sign)\/gifts\/([^?]+)/);
  if (!m) {
    signedUrlCache.set(url, url);
    return url;
  }
  const path = decodeURIComponent(m[1]);
  const { data, error } = await supabase.storage.from("gifts").createSignedUrl(path, 60 * 60);
  const finalUrl = !error && data?.signedUrl ? data.signedUrl : url;
  signedUrlCache.set(url, finalUrl);
  return finalUrl;
}

/* Warm the browser cache without keeping a decoded frame in memory. */
function prefetchVideo(url: string) {
  try {
    fetch(url, { method: "GET", mode: "cors", credentials: "omit" }).catch(() => {});
  } catch {
    /* ignore */
  }
}

/* ------------------------------------------------------------------ */
/* Component                                                          */
/* ------------------------------------------------------------------ */
function GiftOverlayImpl({ liveId }: Props) {
  // Only `current` drives renders. Queue/caches live in refs.
  const [current, setCurrent] = useState<QueueItem | null>(null);
  const [phase, setPhase] = useState<"in" | "out">("in");

  const queueRef = useRef<QueueItem[]>([]);
  const playingRef = useRef(false);
  const assetsRef = useRef<Map<string, GiftAsset>>(new Map());
  const senderCache = useRef<Map<string, { name: string; avatar: string | null }>>(new Map());
  const videoElRef = useRef<HTMLVideoElement | null>(null);
  const timersRef = useRef<Set<ReturnType<typeof setTimeout>>>(new Set());

  const addTimer = useCallback((t: ReturnType<typeof setTimeout>) => {
    timersRef.current.add(t);
    return t;
  }, []);
  const clearTimers = useCallback(() => {
    timersRef.current.forEach((t) => clearTimeout(t));
    timersRef.current.clear();
  }, []);

  /* Inject keyframes once */
  useEffect(() => {
    ensureKeyframes();
  }, []);

  /* Drain queue → set `current` */
  const tryPlayNext = useCallback(() => {
    if (playingRef.current) return;
    const next = queueRef.current.shift();
    if (!next) return;
    playingRef.current = true;
    setPhase("in");
    setCurrent(next);
  }, []);

  const endCurrent = useCallback(() => {
    setPhase("out");
    addTimer(
      setTimeout(() => {
        // Free the <video> element resources before unmount
        const v = videoElRef.current;
        if (v) {
          try {
            v.pause();
            v.removeAttribute("src");
            v.load();
          } catch {
            /* ignore */
          }
        }
        setCurrent(null);
        playingRef.current = false;
        // Defer to next frame to let React unmount the old node
        requestAnimationFrame(tryPlayNext);
      }, 420),
    );
  }, [addTimer, tryPlayNext]);

  /* Enqueue + combo-merge identical consecutive gifts from same sender */
  const enqueue = useCallback(
    (item: QueueItem) => {
      const q = queueRef.current;
      const last = q[q.length - 1];
      if (
        last &&
        last.gift.id === item.gift.id &&
        last.senderName === item.senderName
      ) {
        last.quantity += item.quantity;
      } else {
        q.push(item);
      }
      tryPlayNext();
    },
    [tryPlayNext],
  );

  /* Catalog — load once, store in ref */
  useEffect(() => {
    let active = true;
    (async () => {
      const { data } = await supabase
        .from("live_gifts")
        .select("id,name,video_url,image_url,emoji")
        .eq("is_active", true);
      if (!active || !data) return;
      const map = assetsRef.current;
      data.forEach((g: any) => map.set(g.id, g));
      // Warm signed URLs + HTTP cache in the background for likely gifts
      data.forEach((g: any) => {
        if (g.video_url) {
          resolveMediaUrl(g.video_url).then(prefetchVideo).catch(() => {});
        }
      });
    })();
    return () => {
      active = false;
    };
  }, []);

  /* Realtime — depends ONLY on liveId so the channel is created once */
  useEffect(() => {
    if (!liveId) return;
    const seen = new Set<string>(); // dedupe by row id

    const channel = supabase
      .channel(`gift-overlay-${liveId}`, { config: { broadcast: { self: false } } })
      .on(
        "postgres_changes",
        {
          event: "INSERT",
          schema: "public",
          table: "live_gift_sends",
          filter: `live_id=eq.${liveId}`,
        },
        async (payload) => {
          const send = payload.new as {
            id?: string;
            gift_id: string;
            sender_id: string;
            quantity: number;
          };
          if (send.id) {
            if (seen.has(send.id)) return;
            seen.add(send.id);
            if (seen.size > 500) {
              // Drop oldest entries to keep the set bounded
              const first = seen.values().next().value;
              if (first) seen.delete(first);
            }
          }

          let asset = assetsRef.current.get(send.gift_id);
          if (!asset) {
            const { data } = await supabase
              .from("live_gifts")
              .select("id,name,video_url,image_url,emoji")
              .eq("id", send.gift_id)
              .maybeSingle();
            if (!data) return;
            asset = data as GiftAsset;
            assetsRef.current.set(asset.id, asset);
          }

          let sender = senderCache.current.get(send.sender_id);
          if (!sender) {
            const { data: p } = await supabase
              .from("profiles_public")
              .select("display_name,avatar_url")
              .eq("id", send.sender_id)
              .maybeSingle();
            sender = {
              name: p?.display_name || "Alguém",
              avatar: p?.avatar_url || null,
            };
            senderCache.current.set(send.sender_id, sender);
          }

          // Pre-resolve URL BEFORE enqueue → playback is instant
          let resolvedUrl: string | null = null;
          if (asset.video_url) {
            try {
              resolvedUrl = await resolveMediaUrl(asset.video_url);
            } catch {
              resolvedUrl = asset.video_url;
            }
          }

          enqueue({
            key: `${send.id ?? Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
            gift: asset,
            resolvedUrl,
            senderName: sender.name,
            senderAvatar: sender.avatar,
            quantity: send.quantity || 1,
          });
        },
      )
      .subscribe();

    return () => {
      supabase.removeChannel(channel);
    };
  }, [liveId, enqueue]);

  /* Auto-end for static fallbacks (no video) */
  useEffect(() => {
    if (!current || current.gift.video_url) return;
    const t = addTimer(setTimeout(() => endCurrent(), 3100));
    return () => clearTimeout(t);
  }, [current, addTimer, endCurrent]);

  /* Unmount cleanup */
  useEffect(() => {
    return () => {
      clearTimers();
      const v = videoElRef.current;
      if (v) {
        try {
          v.pause();
          v.removeAttribute("src");
          v.load();
        } catch {
          /* ignore */
        }
      }
    };
  }, [clearTimers]);

  if (!current) {
    return (
      <div
        className="pointer-events-none fixed inset-0 overflow-hidden bg-transparent"
        style={OVERLAY_STYLE}
        aria-hidden
      />
    );
  }

  return (
    <div
      className="pointer-events-none fixed inset-0 overflow-hidden bg-transparent"
      style={OVERLAY_STYLE}
      aria-hidden
    >
      <div
        key={current.key}
        className="absolute inset-0 flex items-center justify-center bg-transparent"
        style={{
          animation: `${phase === "in" ? "gift-enter" : "gift-exit"} ${
            phase === "in" ? 460 : 420
          }ms cubic-bezier(0.22, 1, 0.36, 1) forwards`,
          willChange: "opacity, transform",
        }}
      >
        <div
          className="absolute inset-0 flex items-center justify-center bg-transparent"
          style={MEDIA_WRAP_STYLE}
        >
          {current.gift.video_url ? (
            current.resolvedUrl ? (
              <video
                ref={videoElRef}
                key={current.resolvedUrl}
                src={current.resolvedUrl}
                autoPlay
                muted
                playsInline
                preload="auto"
                onEnded={endCurrent}
                onError={endCurrent}
                style={VIDEO_STYLE}
              />
            ) : null
          ) : current.gift.image_url ? (
            <img
              src={current.gift.image_url}
              alt={current.gift.name}
              decoding="async"
              loading="eager"
              style={IMG_STYLE}
            />
          ) : (
            <div className="drop-shadow-2xl" style={EMOJI_STYLE}>
              {current.gift.emoji || "🎁"}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export const GiftOverlay = memo(GiftOverlayImpl);
