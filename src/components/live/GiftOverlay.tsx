import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";

type GiftAsset = {
  id: string;
  name: string;
  video_url: string | null;
  image_url: string | null;
  emoji: string | null;
};

type Playing = {
  key: string;
  gift: GiftAsset;
  left: number;
};

type Props = {
  liveId: string;
};

/**
 * Renderiza presentes em tempo real sobre o player da live.
 *
 * - Escuta INSERT em `live_gift_sends` filtrado por `live_id`
 * - Renderiza WebM transparente com object-fit:contain
 * - Remove o nó do DOM no onEnded (ou após fallback de 8s)
 * - pointer-events:none para não bloquear cliques na live
 */
export function GiftOverlay({ liveId }: Props) {
  const [assets, setAssets] = useState<Map<string, GiftAsset>>(new Map());
  const [playing, setPlaying] = useState<Playing[]>([]);

  // Carrega catálogo de presentes (id -> asset) uma vez
  useEffect(() => {
    let active = true;
    (async () => {
      const { data } = await supabase
        .from("live_gifts")
        .select("id,name,video_url,image_url,emoji")
        .eq("is_active", true);
      if (!active || !data) return;
      const map = new Map<string, GiftAsset>();
      data.forEach((g: any) => map.set(g.id, g));
      setAssets(map);
    })();
    return () => {
      active = false;
    };
  }, []);

  // Realtime: escuta envios de presentes desta live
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
          const send = payload.new as { gift_id: string; quantity: number };
          let asset = assets.get(send.gift_id);
          if (!asset) {
            // fallback: presente recém-criado fora do snapshot inicial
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
          const qty = Math.min(send.quantity || 1, 5);
          for (let i = 0; i < qty; i++) {
            const key = `${Date.now()}_${Math.random().toString(36).slice(2, 7)}_${i}`;
            const left = Math.random() * 60 + 20;
            setPlaying((prev) => [...prev, { key, gift: asset!, left }]);
          }
        },
      )
      .subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
  }, [liveId, assets]);

  const remove = (key: string) =>
    setPlaying((prev) => prev.filter((p) => p.key !== key));

  return (
    <div
      className="absolute inset-0 overflow-hidden"
      style={{ pointerEvents: "none", zIndex: 1000 }}
      aria-hidden
    >
      {playing.map((p) => (
        <GiftNode key={p.key} item={p} onEnd={() => remove(p.key)} />
      ))}
    </div>
  );
}

function GiftNode({ item, onEnd }: { item: Playing; onEnd: () => void }) {
  // Failsafe — se o vídeo não disparar onEnded (autoplay bloqueado, erro
  // de rede), remove após 8s para não acumular nós no DOM.
  useEffect(() => {
    const t = setTimeout(onEnd, 8000);
    return () => clearTimeout(t);
  }, [onEnd]);

  return (
    <div
      className="absolute"
      style={{
        left: `${item.left}%`,
        bottom: "12%",
        transform: "translateX(-50%)",
      }}
    >
      {item.gift.video_url ? (
        <video
          src={item.gift.video_url}
          autoPlay
          muted
          playsInline
          onEnded={onEnd}
          onError={onEnd}
          style={{
            width: "min(60vw, 320px)",
            height: "min(60vw, 320px)",
            objectFit: "contain",
            background: "transparent",
            border: "none",
            outline: "none",
          }}
        />
      ) : item.gift.image_url ? (
        <img
          src={item.gift.image_url}
          alt={item.gift.name}
          onError={onEnd}
          style={{
            width: "min(50vw, 260px)",
            height: "min(50vw, 260px)",
            objectFit: "contain",
            animation: "gift-pop 2.5s ease-out forwards",
            filter: "drop-shadow(0 8px 24px rgba(0,0,0,0.5))",
          }}
        />
      ) : (
        <div
          className="text-7xl drop-shadow-2xl"
          style={{ animation: "gift-pop 2.5s ease-out forwards" }}
        >
          {item.gift.emoji || "🎁"}
        </div>
      )}
      <style>{`
        @keyframes gift-pop {
          0% { transform: scale(0.4); opacity: 0; }
          20% { transform: scale(1.15); opacity: 1; }
          80% { transform: scale(1); opacity: 1; }
          100% { transform: scale(0.9); opacity: 0; }
        }
      `}</style>
    </div>
  );
}
