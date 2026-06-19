import { memo, useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type ReactNode } from "react";
import { Send, Heart, ArrowDown, Gift as GiftIcon, UserPlus, LogIn } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { toast } from "sonner";

type BaseEvt = {
  id: string;
  ts: number;
  user_id: string;
  display_name?: string | null;
  avatar_url?: string | null;
};
type ChatEvt = BaseEvt & { kind: "chat"; message: string };
type JoinEvt = BaseEvt & { kind: "join" };
type LikeEvt = BaseEvt & { kind: "like" };
type FollowEvt = BaseEvt & { kind: "follow" };
type GiftEvt = BaseEvt & { kind: "gift"; gift_name: string; gift_emoji?: string | null; gift_image?: string | null; quantity: number };
type Evt = ChatEvt | JoinEvt | LikeEvt | FollowEvt | GiftEvt;

// Hash → vibrant HSL color for username
function colorFor(seed: string) {
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) >>> 0;
  return `hsl(${h % 360} 90% 68%)`;
}

const MAX_KEEP = 60;

export function LiveChat({ liveId, extraTools, totalLikes }: { liveId: string; extraTools?: ReactNode; totalLikes?: number }) {
  const { user, profile } = useAuth();
  const [evts, setEvts] = useState<Evt[]>([]);
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const [autoScroll, setAutoScroll] = useState(true);
  const [unread, setUnread] = useState(0);
  const [liking, setLiking] = useState(false);
  const listRef = useRef<HTMLDivElement>(null);
  const broadcastRef = useRef<ReturnType<typeof supabase.channel> | null>(null);
  const profileCache = useRef(new Map<string, { display_name?: string | null; avatar_url?: string | null }>());

  const pushEvt = (e: Evt) => {
    setEvts((prev) => {
      const next = [...prev, e];
      return next.length > MAX_KEEP ? next.slice(-MAX_KEEP) : next;
    });
  };

  const fetchProfile = async (uid: string) => {
    if (profileCache.current.has(uid)) return profileCache.current.get(uid)!;
    const { data } = await supabase
      .from("profiles")
      .select("display_name,avatar_url")
      .eq("id", uid)
      .maybeSingle();
    const p = { display_name: data?.display_name, avatar_url: data?.avatar_url };
    profileCache.current.set(uid, p);
    return p;
  };

  // Load history + subscribe to postgres + broadcast
  useEffect(() => {
    let mounted = true;
    (async () => {
      const { data } = await supabase
        .from("live_chat_messages")
        .select("id,user_id,message,created_at")
        .eq("live_id", liveId)
        .order("created_at", { ascending: false })
        .limit(30);
      if (!mounted || !data) return;
      const ids = Array.from(new Set(data.map((m: any) => m.user_id)));
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .in("id", ids);
      (profs || []).forEach((p: any) =>
        profileCache.current.set(p.id, { display_name: p.display_name, avatar_url: p.avatar_url }),
      );
      const initial: Evt[] = data
        .slice()
        .reverse()
        .map((m: any) => {
          const p = profileCache.current.get(m.user_id);
          return {
            kind: "chat" as const,
            id: m.id,
            ts: new Date(m.created_at).getTime(),
            user_id: m.user_id,
            message: m.message,
            display_name: p?.display_name,
            avatar_url: p?.avatar_url,
          };
        });
      setEvts(initial);
    })();

    // Postgres realtime: chat messages
    const pg = supabase
      .channel(`live-chat-pg-${liveId}`)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "live_chat_messages", filter: `live_id=eq.${liveId}` },
        async (payload) => {
          const m = payload.new as any;
          const p = await fetchProfile(m.user_id);
          pushEvt({
            kind: "chat",
            id: m.id,
            ts: Date.now(),
            user_id: m.user_id,
            message: m.message,
            display_name: p.display_name,
            avatar_url: p.avatar_url,
          });
        },
      )
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "live_gift_sends", filter: `live_id=eq.${liveId}` },
        async (payload) => {
          const g = payload.new as any;
          const [p, { data: gift }] = await Promise.all([
            fetchProfile(g.sender_id),
            supabase.from("live_gifts").select("name,emoji,image_url").eq("id", g.gift_id).maybeSingle(),
          ]);
          pushEvt({
            kind: "gift",
            id: g.id,
            ts: Date.now(),
            user_id: g.sender_id,
            quantity: g.quantity || 1,
            gift_name: gift?.name || "Presente",
            gift_emoji: gift?.emoji,
            gift_image: (gift as any)?.image_url,
            display_name: p.display_name,
            avatar_url: p.avatar_url,
          });
        },
      )
      .subscribe();

    // Broadcast: join + like + follow (ephemeral, no DB)
    const bc = supabase.channel(`live-bc-${liveId}`, { config: { broadcast: { self: false } } });
    bc.on("broadcast", { event: "join" }, ({ payload }) => {
      pushEvt({
        kind: "join",
        id: `${payload.user_id}-${payload.ts}-j`,
        ts: payload.ts,
        user_id: payload.user_id,
        display_name: payload.display_name,
        avatar_url: payload.avatar_url,
      });
    })
      .on("broadcast", { event: "like" }, ({ payload }) => {
        pushEvt({
          kind: "like",
          id: `${payload.user_id}-${payload.ts}-l-${Math.random().toString(36).slice(2, 6)}`,
          ts: payload.ts,
          user_id: payload.user_id,
          display_name: payload.display_name,
          avatar_url: payload.avatar_url,
        });
      })
      .on("broadcast", { event: "follow" }, ({ payload }) => {
        pushEvt({
          kind: "follow",
          id: `${payload.user_id}-${payload.ts}-f`,
          ts: payload.ts,
          user_id: payload.user_id,
          display_name: payload.display_name,
          avatar_url: payload.avatar_url,
        });
      })
      .subscribe((status) => {
        if (status === "SUBSCRIBED" && user) {
          bc.send({
            type: "broadcast",
            event: "join",
            payload: {
              user_id: user.id,
              ts: Date.now(),
              display_name: profile?.display_name,
              avatar_url: profile?.avatar_url,
            },
          });
        }
      });
    broadcastRef.current = bc;

    return () => {
      mounted = false;
      supabase.removeChannel(pg);
      supabase.removeChannel(bc);
      broadcastRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [liveId, user?.id]);

  // Auto-scroll handling
  useEffect(() => {
    if (!autoScroll) {
      setUnread((u) => u + 1);
      return;
    }
    const el = listRef.current;
    if (el) el.scrollTo({ top: el.scrollHeight, behavior: "smooth" });
  }, [evts.length, autoScroll]);

  const onScroll = () => {
    const el = listRef.current;
    if (!el) return;
    const nearBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 40;
    if (nearBottom !== autoScroll) {
      setAutoScroll(nearBottom);
      if (nearBottom) setUnread(0);
    }
  };

  const jumpDown = () => {
    const el = listRef.current;
    if (!el) return;
    el.scrollTo({ top: el.scrollHeight, behavior: "smooth" });
    setAutoScroll(true);
    setUnread(0);
  };

  const send = async (e: FormEvent) => {
    e.preventDefault();
    const t = text.trim();
    if (!t || sending) return;
    if (!user) {
      toast.error("Faça login para conversar");
      return;
    }
    setSending(true);
    const { error } = await supabase
      .from("live_chat_messages")
      .insert({ live_id: liveId, user_id: user.id, message: t.slice(0, 300) });
    setSending(false);
    if (error) {
      toast.error("Não foi possível enviar");
      return;
    }
    setText("");
  };

  const sendLike = async () => {
    if (!user || liking) return;
    setLiking(true);
    broadcastRef.current?.send({
      type: "broadcast",
      event: "like",
      payload: {
        user_id: user.id,
        ts: Date.now(),
        display_name: profile?.display_name,
        avatar_url: profile?.avatar_url,
      },
    });
    // local echo (self:false above)
    pushEvt({
      kind: "like",
      id: `me-${Date.now()}`,
      ts: Date.now(),
      user_id: user.id,
      display_name: profile?.display_name,
      avatar_url: profile?.avatar_url,
    });
    setTimeout(() => setLiking(false), 250);
  };

  const visible = useMemo(() => evts.slice(-30), [evts]);

  return (
    <div className="absolute left-0 right-0 bottom-2 z-10 flex flex-col pointer-events-none max-h-[32vh]">
      <div
        ref={listRef}
        onScroll={onScroll}
        className="max-h-[22vh] overflow-y-auto no-scrollbar px-3 pb-1 space-y-1 pointer-events-auto"
        style={{
          maskImage: "linear-gradient(to bottom, transparent, black 30%)",
          WebkitMaskImage: "linear-gradient(to bottom, transparent, black 30%)",
        }}
      >
        {visible.map((e) => (
          <EventRow key={e.id} e={e} />
        ))}
      </div>

      {!autoScroll && unread > 0 && (
        <div className="pointer-events-auto flex justify-center mb-1">
          <button
            onClick={jumpDown}
            className="flex items-center gap-1 rounded-full bg-amber-500 text-black px-3 py-1 text-[11px] font-black shadow-lg shadow-amber-500/40 animate-fade-in"
          >
            <ArrowDown className="h-3 w-3" /> {unread} novas
          </button>
        </div>
      )}

      <form onSubmit={send} className="pointer-events-auto px-2 pt-2 flex items-center gap-1.5">
        <div className="flex-1 min-w-0 flex items-center rounded-full bg-black/45 backdrop-blur-md ring-1 ring-white/10 pl-4 pr-2 py-1.5">
          <input
            value={text}
            onChange={(ev) => setText(ev.target.value)}
            maxLength={300}
            placeholder={user ? "Tipo..." : "Entre para conversar"}
            disabled={!user || sending}
            className="flex-1 min-w-0 bg-transparent text-[13px] text-white placeholder-white/60 outline-none"
          />
          {text.trim() ? (
            <button
              type="submit"
              disabled={sending || !user}
              className="h-7 w-7 grid place-items-center rounded-full bg-gradient-to-br from-amber-400 to-orange-500 text-black disabled:opacity-40"
              aria-label="Enviar"
            >
              <Send className="h-3.5 w-3.5" />
            </button>
          ) : (
            <span className="h-7 w-7 grid place-items-center rounded-full bg-white/15 text-white/85" aria-hidden>
              <span className="text-base leading-none">😊</span>
            </span>
          )}
        </div>
        {extraTools}
        <button
          type="button"
          onClick={sendLike}
          disabled={!user}
          aria-label="Curtir"
          className={`relative h-10 w-10 grid place-items-center rounded-full bg-black/45 backdrop-blur-md ring-1 ring-white/10 text-rose-400 active:scale-90 transition ${liking ? "scale-110" : ""}`}
        >
          <Heart className="h-5 w-5 fill-rose-500 text-rose-500" />
          {typeof totalLikes === "number" && totalLikes > 0 && (
            <span className="absolute -bottom-1 left-1/2 -translate-x-1/2 text-[9px] font-black text-white drop-shadow">{formatCount(totalLikes)}</span>
          )}
        </button>
      </form>
    </div>
  );
}

function formatCount(n: number) {
  if (n >= 1000) return `${(n / 1000).toFixed(1).replace(/\.0$/, "")}K`;
  return `${n}`;
}

const EventRow = memo(function EventRow({ e }: { e: Evt }) {
  const name = e.display_name || "Usuário";
  const color = colorFor(e.user_id);
  const initial = name.slice(0, 1).toUpperCase();

  const Avatar = e.avatar_url ? (
    <img src={e.avatar_url} alt="" className="h-7 w-7 rounded-full object-cover shrink-0 ring-1 ring-white/20" />
  ) : (
    <div
      className="h-7 w-7 rounded-full shrink-0 ring-1 ring-white/20 grid place-items-center text-[10px] font-black text-black"
      style={{ background: color }}
    >
      {initial}
    </div>
  );

  if (e.kind === "gift") {
    return (
      <div className="flex items-center gap-2 max-w-[88%] animate-scale-in">
        {Avatar}
        <div className="flex items-center gap-2 rounded-2xl rounded-tl-sm px-3 py-1.5 text-[13px] leading-snug shadow-lg shadow-fuchsia-500/30 bg-gradient-to-r from-fuchsia-600/85 via-purple-600/85 to-rose-500/85 backdrop-blur-md ring-1 ring-white/20">
          <div className="min-w-0">
            <p className="text-[10px] font-black uppercase tracking-wide text-white/90 truncate">{name}</p>
            <p className="text-white font-bold text-[12px]">enviou {e.gift_name}</p>
          </div>
          {e.gift_image ? (
            <img src={e.gift_image} alt="" className="h-10 w-10 rounded-md object-contain shrink-0 drop-shadow-lg" />
          ) : (
            <span className="text-2xl shrink-0">{e.gift_emoji || "🎁"}</span>
          )}
          {e.quantity > 1 && (
            <span className="font-black text-white text-base italic shrink-0 drop-shadow">×{e.quantity}</span>
          )}
        </div>
      </div>
    );
  }

  if (e.kind === "join") {
    return (
      <div className="flex items-center gap-2 max-w-[80%] animate-fade-in">
        {Avatar}
        <div className="rounded-full bg-white/10 backdrop-blur px-3 py-1 text-[11px] text-white/85 flex items-center gap-1">
          <LogIn className="h-3 w-3 text-amber-300" />
          <span className="font-bold" style={{ color }}>{name}</span>
          <span className="text-white/60">entrou</span>
        </div>
      </div>
    );
  }

  if (e.kind === "follow") {
    return (
      <div className="flex items-center gap-2 max-w-[85%] animate-fade-in">
        {Avatar}
        <div className="rounded-full px-3 py-1 text-[11px] flex items-center gap-1 bg-gradient-to-r from-fuchsia-500/80 to-rose-500/80 text-white font-bold ring-1 ring-white/20">
          <UserPlus className="h-3 w-3" />
          <span style={{ color: "#fff" }}>{name}</span>
          <span className="opacity-90">começou a seguir</span>
        </div>
      </div>
    );
  }

  if (e.kind === "like") {
    return (
      <div className="flex items-center gap-2 max-w-[80%] animate-fade-in">
        {Avatar}
        <div className="rounded-full bg-black/40 backdrop-blur px-3 py-1 text-[11px] text-white/90 flex items-center gap-1">
          <Heart className="h-3 w-3 fill-rose-500 text-rose-500 animate-scale-in" />
          <span className="font-bold" style={{ color }}>{name}</span>
          <span className="text-white/60">curtiu</span>
        </div>
      </div>
    );
  }

  // chat
  return (
    <div className="flex items-start gap-2 max-w-[85%] animate-fade-in">
      {Avatar}
      <div className="rounded-2xl rounded-tl-sm bg-black/55 backdrop-blur-md px-3 py-1.5 text-[13px] leading-snug">
        <p className="text-[10px] font-black" style={{ color }}>{name}</p>
        <p className="text-white break-words">{e.message}</p>
      </div>
    </div>
  );
});
