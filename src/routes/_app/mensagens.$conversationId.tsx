import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useRef, useState, useCallback } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import {
  ArrowLeft,
  Loader2,
  Send,
  MoreVertical,
  Flag,
  Check,
  CheckCheck,
  Reply,
  Smile,
  Ban,
  Pin,
  X,
  Search,
  ImageIcon,
  Video,
  Paperclip,
  Lock,
  BellOff,
  Bell,
  Eraser,
  UserIcon,
  Star,
  EyeOff,
  Eye,
  ShieldAlert,
} from "lucide-react";

import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { ModerationNotice } from "@/components/moderation/ModerationNotice";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
} from "@/components/ui/dialog";
import { Textarea } from "@/components/ui/textarea";
import { useServerFn } from "@tanstack/react-start";
import { sendModeratedChatMessage } from "@/lib/srv/chat-moderation.functions";
import { SharedProductCard } from "@/components/chat/SharedProductCard";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";

// Lightweight ping using WebAudio — no asset needed
let _audioCtx: AudioContext | null = null;
function playNotificationSound() {
  try {
    if (typeof window === "undefined") return;
    const Ctx = (window.AudioContext || (window as any).webkitAudioContext) as typeof AudioContext | undefined;
    if (!Ctx) return;
    _audioCtx = _audioCtx || new Ctx();
    const ctx = _audioCtx;
    if (ctx.state === "suspended") ctx.resume().catch(() => {});
    const o = ctx.createOscillator();
    const g = ctx.createGain();
    o.type = "sine";
    o.frequency.setValueAtTime(880, ctx.currentTime);
    o.frequency.exponentialRampToValueAtTime(1320, ctx.currentTime + 0.12);
    g.gain.setValueAtTime(0.0001, ctx.currentTime);
    g.gain.exponentialRampToValueAtTime(0.18, ctx.currentTime + 0.02);
    g.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.25);
    o.connect(g).connect(ctx.destination);
    o.start();
    o.stop(ctx.currentTime + 0.26);
  } catch {
    /* noop */
  }
}

export const Route = createFileRoute("/_app/mensagens/$conversationId")({
  component: ChatPage,
});

type Msg = {
  id: string;
  sender_id: string;
  content: string;
  created_at: string;
  read_at: string | null;
  delivered_at: string | null;
  reply_to_id: string | null;
  attachment_type: string | null;
  attachment_url: string | null;

  is_flagged: boolean;
  flag_reason: string | null;
};

type Reaction = { id: string; message_id: string; user_id: string; emoji: string };

const REACTIONS = ["❤️", "😂", "😮", "😢", "👍", "🔥"];
const MESSAGE_PAGE_SIZE = 100;

function ChatPage() {
  const { conversationId } = Route.useParams();
  const { user, profile, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const sendModerated = useServerFn(sendModeratedChatMessage);

  const [conv, setConv] = useState<any>(null);
  const [other, setOther] = useState<any>(null);
  const [messages, setMessages] = useState<Msg[]>([]);
  const [reactions, setReactions] = useState<Reaction[]>([]);
  const [input, setInput] = useState("");
  const [sending, setSending] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [hasOlderMessages, setHasOlderMessages] = useState(false);
  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState("");
  const [replyTo, setReplyTo] = useState<Msg | null>(null);
  const [reactingFor, setReactingFor] = useState<string | null>(null);
  const [otherTyping, setOtherTyping] = useState(false);
  const [otherLastSeen, setOtherLastSeen] = useState<string | null>(null);
  const [otherPresent, setOtherPresent] = useState(false);
  const [blocked, setBlocked] = useState(false);
  const [ownCooldownUntil, setOwnCooldownUntil] = useState<string | null>(null);
  const [conversationPausedUntil, setConversationPausedUntil] = useState<string | null>(null);
  const [moderationClock, setModerationClock] = useState(0);
  const [moderationNotice, setModerationNotice] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [showSearch, setShowSearch] = useState(false);
  const scrollerRef = useRef<HTMLDivElement>(null);
  const channelRef = useRef<ReturnType<typeof supabase.channel> | null>(null);
  const typingTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const messageIdsRef = useRef<Set<string>>(new Set());
  const otherIdRef = useRef<string | null>(null);
  const [uploadingMedia, setUploadingMedia] = useState(false);
  const [muted, setMuted] = useState<boolean>(() => {
    if (typeof window === "undefined") return false;
    return localStorage.getItem(`chat-muted-${conversationId}`) === "1";
  });
  const [hideMyLastSeen, setHideMyLastSeen] = useState(false);
  const [clearedAt, setClearedAt] = useState<number>(() => {
    if (typeof window === "undefined") return 0;
    return Number(localStorage.getItem(`chat-cleared-${conversationId}`) || 0);
  });
  const mutedRef = useRef(muted);

  useEffect(() => {
    mutedRef.current = muted;
  }, [muted]);

  useEffect(() => {
    messageIdsRef.current = new Set(messages.map((message) => message.id));
  }, [messages]);

  const uploadMedia = useCallback(async (file: File) => {
    if (!user) return;
    if ([ownCooldownUntil, conversationPausedUntil].some((value) => value && new Date(value).getTime() > Date.now())) {
      toast.error("Aguarde a pausa de convivência terminar antes de enviar.");
      return;
    }
    const isImage = file.type.startsWith("image/");
    const isVideo = file.type.startsWith("video/");
    if (!isImage && !isVideo) {
      toast.error("Envie uma imagem ou vídeo");
      return;
    }
    const maxSize = isVideo ? 50 * 1024 * 1024 : 8 * 1024 * 1024;
    if (file.size > maxSize) {
      toast.error(isVideo ? "Vídeo muito grande (máx 50MB)" : "Imagem muito grande (máx 8MB)");
      return;
    }
    setUploadingMedia(true);
    const ext = file.name.split(".").pop()?.toLowerCase() || (isVideo ? "mp4" : "jpg");
    const path = `${conversationId}/${Date.now()}-${Math.random().toString(36).slice(2, 8)}.${ext}`;
    const { error: upErr } = await supabase.storage.from("chat-media").upload(path, file, {
      contentType: file.type,
      upsert: false,
    });
    if (upErr) {
      setUploadingMedia(false);
      toast.error(`Falha ao enviar: ${upErr.message}`);
      return;
    }
    const { error: insErr } = await supabase.from("messages").insert({
      conversation_id: conversationId,
      sender_id: user.id,
      content: "",
      attachment_type: isVideo ? "video" : "image",
      attachment_url: path,
    });
    setUploadingMedia(false);
    if (insErr) toast.error(insErr.message);
  }, [conversationId, user, ownCooldownUntil, conversationPausedUntil]);

  const refreshModeration = useCallback(async () => {
    if (!user) return;
    const [{ data: own }, { data: shared }] = await Promise.all([
      supabase.from("chat_user_moderation").select("cooldown_until").eq("user_id", user.id).maybeSingle(),
      supabase.from("chat_conversation_moderation").select("paused_until").eq("conversation_id", conversationId).maybeSingle(),
    ]);
    setOwnCooldownUntil(own?.cooldown_until ?? null);
    setConversationPausedUntil(shared?.paused_until ?? null);
  }, [conversationId, user]);

  useEffect(() => {
    setOwnCooldownUntil(null);
    setConversationPausedUntil(null);
    void refreshModeration();
    const interval = window.setInterval(() => void refreshModeration(), 4000);
    return () => window.clearInterval(interval);
  }, [refreshModeration]);

  useEffect(() => {
    if (!authLoading && !user) navigate({ to: "/login" });
  }, [authLoading, user, navigate]);

  const scrollToBottom = useCallback((smooth = true) => {
    const el = scrollerRef.current;
    if (!el) return;
    requestAnimationFrame(() => {
      el.scrollTo({ top: el.scrollHeight, behavior: smooth ? "smooth" : "auto" });
    });
  }, []);

  const isNearBottom = useCallback(() => {
    const el = scrollerRef.current;
    if (!el) return true;
    return el.scrollHeight - el.scrollTop - el.clientHeight < 160;
  }, []);

  const loadMessages = useCallback(async () => {
    const { data, error } = await supabase
      .from("messages")
      .select("id,sender_id,content,created_at,read_at,delivered_at,reply_to_id,is_flagged,flag_reason,attachment_type,attachment_url")
      .eq("conversation_id", conversationId)
      .order("created_at", { ascending: false })
      .limit(MESSAGE_PAGE_SIZE);
    if (error) {
      toast.error("Não foi possível carregar as mensagens");
      setMessages([]);
      setReactions([]);
      setHasOlderMessages(false);
      return;
    }

    const list = ((data || []) as Msg[]).reverse();
    messageIdsRef.current = new Set(list.map((message) => message.id));
    setMessages(list);
    setHasOlderMessages(list.length === MESSAGE_PAGE_SIZE);
    if (list.length) {
      const { data: rxs2 } = await supabase
        .from("message_reactions")
        .select("id,message_id,user_id,emoji")
        .in("message_id", list.map((m) => m.id));
      setReactions((rxs2 || []) as Reaction[]);
    } else {
      setReactions([]);
    }
    setTimeout(() => scrollToBottom(false), 50);
  }, [conversationId, scrollToBottom]);

  const loadOlderMessages = useCallback(async () => {
    if (loadingOlder || !hasOlderMessages || messages.length === 0) return;
    setLoadingOlder(true);
    const scroller = scrollerRef.current;
    const previousHeight = scroller?.scrollHeight ?? 0;
    const oldest = messages[0];

    const { data, error } = await supabase
      .from("messages")
      .select("id,sender_id,content,created_at,read_at,delivered_at,reply_to_id,is_flagged,flag_reason,attachment_type,attachment_url")
      .eq("conversation_id", conversationId)
      .lt("created_at", oldest.created_at)
      .order("created_at", { ascending: false })
      .limit(MESSAGE_PAGE_SIZE);

    if (error) {
      toast.error("Não foi possível carregar mensagens anteriores");
      setLoadingOlder(false);
      return;
    }

    const older = ((data || []) as Msg[]).reverse();
    setHasOlderMessages(older.length === MESSAGE_PAGE_SIZE);
    if (older.length) {
      older.forEach((message) => messageIdsRef.current.add(message.id));
      setMessages((current) => {
        const known = new Set(current.map((message) => message.id));
        return [...older.filter((message) => !known.has(message.id)), ...current];
      });
      const { data: olderReactions } = await supabase
        .from("message_reactions")
        .select("id,message_id,user_id,emoji")
        .in("message_id", older.map((message) => message.id));
      setReactions((current) => {
        const known = new Set(current.map((reaction) => reaction.id));
        return [
          ...((olderReactions || []) as Reaction[]).filter((reaction) => !known.has(reaction.id)),
          ...current,
        ];
      });
      requestAnimationFrame(() => {
        if (scroller) scroller.scrollTop += scroller.scrollHeight - previousHeight;
      });
    }
    setLoadingOlder(false);
  }, [conversationId, hasOlderMessages, loadingOlder, messages]);


  // Load conversation + messages + check block
  useEffect(() => {
    if (!user) return;
    let alive = true;
    setLoading(true);
    setMessages([]);
    setReactions([]);
    setHasOlderMessages(false);
    messageIdsRef.current.clear();
    otherIdRef.current = null;
    setOtherPresent(false);
    (async () => {
      const { data: c } = await supabase
        .from("conversations")
        .select("*")
        .eq("id", conversationId)
        .maybeSingle();
      if (!alive) return;
      if (!c) {
        toast.error("Conversa não encontrada");
        navigate({ to: "/mensagens" });
        return;
      }
      setConv(c);
      const otherId = c.user_a === user.id ? c.user_b : c.user_a;
      otherIdRef.current = otherId;
      setOtherPresent(false);

      const profileRequest = supabase
        .from("profiles_chat")
        .select("id,display_name,avatar_url,last_seen_at,bio,hide_last_seen,is_admin")
        .eq("id", otherId)
        .maybeSingle();
      const ownProfileRequest = supabase
        .from("profiles")
        .select("hide_last_seen")
        .eq("id", user.id)
        .maybeSingle();
      const blockRequest = supabase
        .from("blocked_users")
        .select("id")
        .eq("blocker_id", user.id)
        .eq("blocked_id", otherId)
        .maybeSingle();

      const [{ data: p }, { data: me }, { data: blk }] = await Promise.all([
        profileRequest,
        ownProfileRequest,
        blockRequest,
      ]);
      if (!alive) return;
      setOther(p);
      setOtherLastSeen(p?.last_seen_at ?? null);
      setHideMyLastSeen(!!me?.hide_last_seen);
      setBlocked(!!blk);

      await Promise.all([
        loadMessages(),
        Promise.resolve(supabase.rpc("mark_conversation_read", { conv_id: conversationId })),
      ]);
      if (alive) setLoading(false);
    })();

    // Realtime: messages + reactions + conversation + presence/typing
    const ch = supabase.channel(`chat-${conversationId}`, {
      config: { presence: { key: user.id } },
    });

    ch.on(
      "postgres_changes",
      { event: "INSERT", schema: "public", table: "messages", filter: `conversation_id=eq.${conversationId}` },
      (payload) => {
        const m = payload.new as Msg;
        messageIdsRef.current.add(m.id);
        const shouldScroll = m.sender_id === user.id || isNearBottom();
        setMessages((prev) => (prev.some((x) => x.id === m.id) ? prev : [...prev, m]));
        if (shouldScroll) setTimeout(() => scrollToBottom(true), 30);
        if (m.sender_id !== user.id) {
          if (!mutedRef.current) playNotificationSound();
          Promise.resolve(supabase.rpc("mark_conversation_read", { conv_id: conversationId })).catch(() => {});
        }
      },
    )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "messages", filter: `conversation_id=eq.${conversationId}` },
        (payload) => {
          const m = payload.new as Msg;
          setMessages((prev) => prev.map((x) => (x.id === m.id ? { ...x, ...m } : x)));
        },
      )
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "message_reactions" },
        async (payload: any) => {
          const row = (payload.new || payload.old) as Reaction;
          const inThis = messageIdsRef.current.has(row.message_id);
          if (!inThis) return;
          if (payload.eventType === "DELETE") {
            setReactions((r) => r.filter((x) => x.id !== row.id));
          } else {
            setReactions((r) => {
              const without = r.filter((x) => x.id !== row.id);
              return [...without, payload.new as Reaction];
            });
          }
        },
      )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "conversations", filter: `id=eq.${conversationId}` },
        (payload) => setConv(payload.new),
      )
      .on("broadcast", { event: "typing" }, (payload) => {
        const fromId = (payload.payload as any)?.userId;
        const stop = (payload.payload as any)?.stop;
        if (!fromId || fromId === user.id) return;
        if (typingTimerRef.current) clearTimeout(typingTimerRef.current);
        if (stop) {
          setOtherTyping(false);
          return;
        }
        setOtherTyping(true);
        if (isNearBottom()) setTimeout(() => scrollToBottom(true), 30);
        typingTimerRef.current = setTimeout(() => setOtherTyping(false), 3500);
      })
      .on("presence", { event: "sync" }, () => {
        const state = ch.presenceState();
        const otherId = otherIdRef.current;
        const present = !!(otherId && state[otherId]);
        setOtherPresent(present);
        if (present) setOtherLastSeen(new Date().toISOString());
      });

    ch.subscribe(async (status) => {
      if (status === "SUBSCRIBED") {
        await ch.track({ online_at: new Date().toISOString() });
      }
    });
    channelRef.current = ch;

    return () => {
      alive = false;
      if (typingTimerRef.current) clearTimeout(typingTimerRef.current);
      supabase.removeChannel(ch);
      channelRef.current = null;
      otherIdRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [conversationId, user?.id]);

  const isPending = conv?.status === "pending";
  const isRecipientOfRequest = isPending && conv?.requested_by !== user?.id;

  const lastTypingSentRef = useRef(0);
  const broadcastTyping = useCallback((stop = false) => {
    if (!channelRef.current || !user) return;
    const now = Date.now();
    if (!stop && now - lastTypingSentRef.current < 1200) return;
    lastTypingSentRef.current = now;
    channelRef.current.send({ type: "broadcast", event: "typing", payload: { userId: user.id, stop } });
  }, [user]);

  const send = async () => {
    if (!input.trim() || !user || sending) return;
    const now = Date.now();
    const recent = messages.filter((m) => m.sender_id === user.id && now - new Date(m.created_at).getTime() < 10_000);
    if (recent.length >= 5) {
      toast.error("Devagar! Aguarde alguns segundos.");
      return;
    }
    setSending(true);
    const content = input.trim().slice(0, 4000);
    try {
      const result = await sendModerated({
        data: { conversationId, content, replyToId: replyTo?.id ?? null },
      });
      if (!result.allowed) {
        setOwnCooldownUntil(result.cooldownUntil ?? null);
        setConversationPausedUntil(result.conversationPausedUntil ?? null);
        setModerationClock(Date.now());
        setModerationNotice(result.notice || "Sua mensagem não foi entregue por violar as diretrizes da comunidade. Mantenha um diálogo saudável e respeitoso.");
        return;
      }
      setInput("");
      setReplyTo(null);
      broadcastTyping(true);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Não foi possível enviar a mensagem.");
    } finally {
      setSending(false);
    }
  };

  const accept = async () => {
    const { error } = await supabase.rpc("accept_conversation", { conv_id: conversationId });
    if (error) toast.error(error.message);
    else toast.success("Solicitação aceita!");
  };

  const report = async () => {
    if (!reportReason.trim() || !user || !other) return;
    const { error } = await supabase.from("user_reports").insert({
      reporter_id: user.id,
      reported_user_id: other.id,
      conversation_id: conversationId,
      reason: reportReason.trim(),
    });
    if (error) toast.error(error.message);
    else {
      toast.success("Denúncia enviada. Obrigado!");
      setReportOpen(false);
      setReportReason("");
    }
  };

  const toggleBlock = async () => {
    if (!user || !other) return;
    if (blocked) {
      const { error } = await supabase.rpc("unblock_user", { target_user_id: other.id });
      if (error) toast.error(error.message);
      else {
        setBlocked(false);
        toast.success("Usuário desbloqueado");
      }
    } else {
      const { error } = await supabase.rpc("block_user", { target_user_id: other.id });
      if (error) toast.error(error.message);
      else {
        setBlocked(true);
        toast.success("Usuário bloqueado");
      }
    }
  };

  const togglePin = async () => {
    if (!user || !conv) return;
    const currentlyPinned = conv.user_a === user.id ? conv.pinned_by_a : conv.pinned_by_b;
    const { error } = await supabase.rpc("toggle_pin_conversation", {
      conv_id: conversationId,
      pin: !currentlyPinned,
    });
    if (error) toast.error(error.message);
    else toast.success(currentlyPinned ? "Desafixada" : "Fixada");
  };

  const addReaction = async (messageId: string, emoji: string) => {
    if (!user) return;
    const existing = reactions.find(
      (r) => r.message_id === messageId && r.user_id === user.id && r.emoji === emoji,
    );
    if (existing) {
      await supabase.from("message_reactions").delete().eq("id", existing.id);
    } else {
      await supabase.from("message_reactions").insert({ message_id: messageId, user_id: user.id, emoji });
    }
    setReactingFor(null);
  };

  const toggleMute = () => {
    const next = !muted;
    setMuted(next);
    if (typeof window !== "undefined") {
      if (next) localStorage.setItem(`chat-muted-${conversationId}`, "1");
      else localStorage.removeItem(`chat-muted-${conversationId}`);
    }
    toast.success(next ? "Som da conversa silenciado" : "Som da conversa ativado");
  };

  const clearChat = () => {
    if (!confirm("Limpar mensagens apenas para você? A outra pessoa continuará vendo.")) return;
    const ts = Date.now();
    setClearedAt(ts);
    if (typeof window !== "undefined") localStorage.setItem(`chat-cleared-${conversationId}`, String(ts));
    toast.success("Conversa limpa (só para você)");
  };

  const toggleHideLastSeen = async () => {
    if (!user) return;
    const next = !hideMyLastSeen;
    const { error } = await supabase.from("profiles").update({ hide_last_seen: next }).eq("id", user.id);
    if (error) { toast.error(error.message); return; }
    setHideMyLastSeen(next);
    toast.success(next ? "Seu visto por último foi ocultado" : "Visto por último visível novamente");
  };

  const onlineNow = useMemo(() => {
    if (otherPresent) return true;
    if (!otherLastSeen) return false;
    return Date.now() - new Date(otherLastSeen).getTime() < 90_000;
  }, [otherLastSeen, otherPresent]);

  const lastSeenLabel = useMemo(() => {
    if (!otherLastSeen) return "";
    const diff = Date.now() - new Date(otherLastSeen).getTime();
    const min = Math.floor(diff / 60000);
    if (min < 1) return "agora";
    if (min < 60) return `há ${min} min`;
    const h = Math.floor(min / 60);
    if (h < 24) return `há ${h}h`;
    const d = Math.floor(h / 24);
    if (d < 7) return `há ${d}d`;
    return new Date(otherLastSeen).toLocaleDateString("pt-BR");
  }, [otherLastSeen]);

  const filteredMessages = useMemo(() => {
    let list = messages;
    if (clearedAt) list = list.filter((m) => new Date(m.created_at).getTime() > clearedAt);
    if (search.trim()) {
      const q = search.toLowerCase();
      list = list.filter((m) => (m.content || "").toLowerCase().includes(q));
    }
    return list;
  }, [search, messages, clearedAt]);

  const messagesById = useMemo(
    () => new Map(messages.map((message) => [message.id, message])),
    [messages],
  );

  const reactionsByMessage = useMemo(() => {
    const map: Record<string, Reaction[]> = {};
    reactions.forEach((r) => {
      (map[r.message_id] ||= []).push(r);
    });
    return map;
  }, [reactions]);

  const moderationActive = [ownCooldownUntil, conversationPausedUntil]
    .some((value) => value && new Date(value).getTime() > moderationClock);
  useEffect(() => {
    if (!moderationActive) return;
    setModerationClock(Date.now());
    const interval = window.setInterval(() => setModerationClock(Date.now()), 1000);
    return () => window.clearInterval(interval);
  }, [moderationActive]);

  const effectiveModerationClock = moderationClock || Date.now();
  const secondsLeft = (value: string | null) => value
    ? Math.max(0, Math.ceil((new Date(value).getTime() - effectiveModerationClock) / 1000))
    : 0;
  const ownCooldownSeconds = secondsLeft(ownCooldownUntil);
  const conversationPauseSeconds = secondsLeft(conversationPausedUntil);
  const sendingPaused = ownCooldownSeconds > 0 || conversationPauseSeconds > 0;

  if (!user || loading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <Loader2 className="h-6 w-6 animate-spin text-[#FF6B00]" />
      </div>
    );
  }

  const myPinned = conv && (conv.user_a === user.id ? conv.pinned_by_a : conv.pinned_by_b);

  return (
    <div className="fixed inset-0 bg-[#F5F5F5] flex flex-col z-50" style={{ height: "100dvh" }}>

      <div className="bg-white border-b border-[#E5E7EB] flex-shrink-0">

        <div className="max-w-2xl mx-auto px-3 h-14 flex items-center gap-2">
          <button
            onClick={() => navigate({ to: "/mensagens" })}
            className="h-9 w-9 rounded-full hover:bg-[#FF6B00]/10 flex items-center justify-center"
            aria-label="Voltar"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          {other?.id ? (
            <Link
              to="/perfil/$userId"
              params={{ userId: other.id }}
              className="flex items-center gap-2 flex-1 min-w-0 hover:opacity-80 transition"
            >
              <div className="relative h-9 w-9 shrink-0 overflow-visible">
                <ProfileAvatar
                  avatarUrl={other?.avatar_url}
                  displayName={other?.display_name}
                  isAdmin={other?.is_admin}
                  className="h-9 w-9"
                />
                {onlineNow && (
                  <span className="absolute bottom-0 right-0 z-20 h-2.5 w-2.5 rounded-full bg-green-500 border-2 border-white" />
                )}
              </div>
              <div className="flex-1 min-w-0">
                <p className="font-semibold text-sm text-[#111827] truncate leading-tight">
                  {other?.display_name || "Usuário"}
                </p>
                <p className="text-[10px] text-[#6B7280] leading-tight truncate">
                  {otherTyping ? (
                    <span className="text-[#FF6B00] font-semibold">digitando…</span>
                  ) : onlineNow ? (
                    <span className="text-green-600 font-semibold">● online agora</span>
                  ) : isPending ? (
                    "Solicitação pendente"
                  ) : other?.hide_last_seen ? (
                    <>@{(other?.display_name || "user").toLowerCase().replace(/\s+/g, "")}</>
                  ) : lastSeenLabel ? (
                    <>visto por último {lastSeenLabel}</>
                  ) : (
                    <>@{(other?.display_name || "user").toLowerCase().replace(/\s+/g, "")}</>
                  )}
                </p>
              </div>
            </Link>
          ) : (
            <div className="flex-1" />
          )}
          <DropdownMenu>
            <DropdownMenuTrigger className="h-9 w-9 rounded-full hover:bg-[#FF6B00]/10 flex items-center justify-center">
              <MoreVertical className="h-5 w-5" />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-56">
              <DropdownMenuItem onClick={() => setShowSearch((s) => !s)}>
                <Search className="h-4 w-4 mr-2" /> Buscar na conversa
              </DropdownMenuItem>
              {other?.id && (
                <DropdownMenuItem asChild>
                  <Link to="/perfil/$userId" params={{ userId: other.id }}>
                    <UserIcon className="h-4 w-4 mr-2" /> Ver perfil
                  </Link>
                </DropdownMenuItem>
              )}
              <DropdownMenuItem onClick={togglePin}>
                <Pin className="h-4 w-4 mr-2" /> {myPinned ? "Desafixar conversa" : "Fixar conversa"}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={toggleMute}>
                {muted ? <Bell className="h-4 w-4 mr-2" /> : <BellOff className="h-4 w-4 mr-2" />}
                {muted ? "Ativar som" : "Silenciar som"}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={toggleHideLastSeen}>
                {hideMyLastSeen ? <Eye className="h-4 w-4 mr-2" /> : <EyeOff className="h-4 w-4 mr-2" />}
                {hideMyLastSeen ? "Mostrar meu visto" : "Ocultar meu visto"}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={toggleBlock}>
                <Ban className="h-4 w-4 mr-2" /> {blocked ? "Desbloquear usuário" : "Bloquear usuário"}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={clearChat}>
                <Eraser className="h-4 w-4 mr-2" /> Limpar conversa
              </DropdownMenuItem>
              <DropdownMenuItem onClick={() => setReportOpen(true)} className="text-red-600 focus:text-red-600">
                <Flag className="h-4 w-4 mr-2" /> Denunciar usuário
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>

        </div>
        {showSearch && (
          <div className="max-w-2xl mx-auto px-3 pb-2">
            <input
              autoFocus
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Buscar nesta conversa…"
              className="w-full h-9 px-3 rounded-full border border-[#E5E7EB] bg-[#F5F5F5] text-sm focus:outline-none focus:ring-2 focus:ring-[#FF6B00]/30"
            />
          </div>
        )}
      </div>

      <div ref={scrollerRef} className="flex-1 overflow-y-auto overscroll-contain max-w-2xl w-full mx-auto px-3 sm:px-4 py-4 space-y-2">
        {hasOlderMessages && (
          <div className="flex justify-center pb-2">
            <button
              type="button"
              onClick={loadOlderMessages}
              disabled={loadingOlder}
              className="inline-flex h-8 items-center gap-2 rounded-full border border-[#E5E7EB] bg-white px-3 text-xs font-semibold text-[#6B7280] shadow-sm transition hover:border-[#FF6B00]/40 hover:text-[#FF6B00] disabled:opacity-60"
            >
              {loadingOlder && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {loadingOlder ? "Carregando…" : "Carregar mensagens anteriores"}
            </button>
          </div>
        )}
        <div className="flex justify-center pt-1 pb-3">
          <div className="max-w-[85%] rounded-xl bg-[#FFF9E5] border border-[#FDE68A] text-[#92400E] text-[11px] leading-relaxed px-3 py-2 text-center shadow-sm flex items-start gap-2">
            <Lock className="h-3.5 w-3.5 mt-0.5 flex-shrink-0" />
            <span>
              As mensagens são privadas. Apenas você e{" "}
              <strong>{other?.display_name || "seu contato"}</strong> podem ler esta conversa. Não compartilhe dados sensíveis.
              Mantenha um diálogo saudável: ofensas podem pausar o envio para ambos.
            </span>
          </div>
        </div>
        {conversationPauseSeconds > 0 && (
          <div role="status" className="mb-3 flex justify-center">
            <div className="max-w-[90%] rounded-xl border border-border bg-secondary px-4 py-3 text-center text-xs text-secondary-foreground shadow-sm">
              <p className="font-semibold">Conversa pausada por {conversationPauseSeconds}s</p>
              <p className="mt-1">A pausa vale para ambos. Respirem fundo e retomem o diálogo com respeito.</p>
            </div>
          </div>
        )}
        {conversationPauseSeconds === 0 && ownCooldownSeconds > 0 && (
          <div role="status" className="mb-3 flex justify-center">
            <div className="max-w-[90%] rounded-xl border border-border bg-secondary px-4 py-3 text-center text-xs text-secondary-foreground shadow-sm">
              <p className="font-semibold">Envio pausado por {ownCooldownSeconds}s</p>
              <p className="mt-1">Use essa pausa para manter uma conversa saudável e respeitosa.</p>
            </div>
          </div>
        )}
        {filteredMessages.length === 0 && (
          <p className="text-center text-xs text-[#6B7280] py-8">
            {search ? "Nada encontrado" : "Nenhuma mensagem ainda. Diga olá! 👋"}
          </p>
        )}
        {filteredMessages.map((m, idx) => {
          const mine = m.sender_id === user.id;
          const parent = m.reply_to_id ? messagesById.get(m.reply_to_id) ?? null : null;
          const rxs = reactionsByMessage[m.id] || [];
          const grouped: Record<string, Reaction[]> = {};
          rxs.forEach((r) => ((grouped[r.emoji] ||= []).push(r)));
          const next = filteredMessages[idx + 1];
          const isLastOfRun = !next || next.sender_id !== m.sender_id;
          const avatarUrl = mine ? profile?.avatar_url : other?.avatar_url;
          const avatarUserId = mine ? user.id : other?.id;
          const avatarName = mine ? profile?.display_name : other?.display_name;
          const avatarIsAdmin = mine ? profile?.is_admin : other?.is_admin;
          return (
            <div key={m.id} className={`group flex ${mine ? "justify-end" : "justify-start"}`}>
              <div className={`flex items-end gap-2 max-w-[85%] ${mine ? "flex-row-reverse" : ""}`}>
                {isLastOfRun ? (
                  avatarUserId ? (
                    <Link
                      to="/perfil/$userId"
                      params={{ userId: avatarUserId }}
                      className="h-7 w-7 shrink-0 overflow-visible rounded-full hover:opacity-80 transition"
                      aria-label="Ver perfil"
                    >
                      <ProfileAvatar
                        avatarUrl={avatarUrl}
                        displayName={avatarName}
                        isAdmin={avatarIsAdmin}
                        className="h-7 w-7 text-[10px]"
                      />
                    </Link>
                  ) : (
                    <div className="h-7 w-7 flex-shrink-0" />
                  )
                ) : (
                  <div className="h-7 w-7 flex-shrink-0" />
                )}
                <div className="space-y-1 min-w-0">
                <div className={`flex items-end gap-1 ${mine ? "flex-row-reverse" : ""}`}>

                  <div
                    className={`relative rounded-2xl px-3.5 py-2 text-sm shadow-sm ${
                      mine
                        ? "bg-gradient-to-br from-[#FF6B00] to-[#FF7F24] text-white rounded-br-sm"
                        : "bg-white border border-[#E5E7EB] text-[#111827] rounded-bl-sm"
                    } ${m.is_flagged ? "ring-2 ring-yellow-400" : ""}`}
                  >
                    {parent && (
                      <div
                        className={`mb-1.5 text-[11px] px-2 py-1 rounded-lg border-l-2 ${
                          mine
                            ? "bg-white/15 border-white/60 text-white/90"
                            : "bg-[#F5F5F5] border-[#FF6B00] text-[#6B7280]"
                        }`}
                      >
                        ↪ {(parent.content || "").slice(0, 80)}
                      </div>
                    )}
                    {m.attachment_type === "image" && m.attachment_url && (
                      <ChatMedia path={m.attachment_url} kind="image" />
                    )}
                    {m.attachment_type === "video" && m.attachment_url && (
                      <ChatMedia path={m.attachment_url} kind="video" />
                    )}
                    {m.attachment_type === "product" && m.attachment_url && (
                      <div className="my-1">
                        <SharedProductCard productId={m.attachment_url} mine={mine} />
                      </div>
                    )}
                    {m.content && (
                      <p className="whitespace-pre-wrap break-words">{m.content}</p>
                    )}
                    <span className="block text-[10px] opacity-70 mt-1">
                      {new Date(m.created_at).toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" })}
                    </span>
                    {mine && (
                      <span className="ml-2 inline-flex items-center text-[10px] opacity-80">
                        {m.read_at ? <CheckCheck className="h-3 w-3" /> : <Check className="h-3 w-3" />}
                      </span>
                    )}
                  </div>
                  <button
                    onClick={() => setReactingFor(reactingFor === m.id ? null : m.id)}
                    className="opacity-100 sm:opacity-0 sm:group-hover:opacity-100 transition h-7 w-7 rounded-full bg-white border border-[#E5E7EB] flex items-center justify-center"
                    aria-label="Reagir"
                  >
                    <Smile className="h-3.5 w-3.5" />
                  </button>
                  <button
                    onClick={() => setReplyTo(m)}
                    className="opacity-100 sm:opacity-0 sm:group-hover:opacity-100 transition h-7 w-7 rounded-full bg-white border border-[#E5E7EB] flex items-center justify-center"
                    aria-label="Responder"
                  >
                    <Reply className="h-3.5 w-3.5" />
                  </button>
                </div>

                {!mine && m.is_flagged && (
                  <div role="alert" className="rounded-xl border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900 max-w-xs">
                    <p className="flex items-center gap-1.5 font-semibold">
                      <ShieldAlert className="h-4 w-4 shrink-0" /> Aviso de segurança AfiliShop
                    </p>
                    <p className="mt-1">
                      Esta mensagem parece suspeita{m.flag_reason ? `: ${m.flag_reason}` : "."}
                    </p>
                    <ul className="mt-1 list-disc pl-4 space-y-0.5">
                      <li>Nunca faça PIX ou pagamento por fora da plataforma.</li>
                      <li>Não informe senhas, códigos ou dados bancários.</li>
                      <li>Desconfie de links e de pedidos para ir ao WhatsApp.</li>
                    </ul>
                    <div className="mt-2 flex flex-wrap gap-2">
                      {!blocked && (
                        <button onClick={toggleBlock} className="inline-flex items-center gap-1 rounded-full bg-white border border-amber-300 px-2.5 py-1 font-medium">
                          <Ban className="h-3 w-3" /> Bloquear usuário
                        </button>
                      )}
                      <button
                        onClick={() => { setReportReason(`Mensagem suspeita de golpe: "${(m.content || "").slice(0, 200)}"`); setReportOpen(true); }}
                        className="inline-flex items-center gap-1 rounded-full bg-white border border-amber-300 px-2.5 py-1 font-medium"
                      >
                        <Flag className="h-3 w-3" /> Denunciar
                      </button>
                    </div>
                  </div>
                )}

                {reactingFor === m.id && (
                  <div className={`flex gap-1 ${mine ? "justify-end" : ""}`}>
                    {REACTIONS.map((e) => (
                      <button
                        key={e}
                        onClick={() => addReaction(m.id, e)}
                        className="h-8 w-8 rounded-full bg-white border border-[#E5E7EB] shadow-sm hover:scale-110 transition"
                      >
                        {e}
                      </button>
                    ))}
                  </div>
                )}

                {Object.keys(grouped).length > 0 && (
                  <div className={`flex gap-1 flex-wrap ${mine ? "justify-end" : ""}`}>
                    {Object.entries(grouped).map(([emoji, list]) => (
                      <button
                        key={emoji}
                        onClick={() => addReaction(m.id, emoji)}
                        className={`text-xs px-2 py-0.5 rounded-full border ${
                          list.some((r) => r.user_id === user.id)
                            ? "bg-[#FFF1E6] border-[#FF6B00]"
                            : "bg-white border-[#E5E7EB]"
                        }`}
                      >
                        {emoji} {list.length}
                      </button>
                    ))}
                  </div>
                )}
              </div>
              </div>
            </div>
          );

        })}
        {otherTyping && (
          <div className="flex justify-start animate-in fade-in slide-in-from-bottom-2 duration-200">
            <div className="flex items-end gap-2">
              <ProfileAvatar
                avatarUrl={other?.avatar_url}
                displayName={other?.display_name}
                isAdmin={other?.is_admin}
                className="h-7 w-7"
              />
              <div className="bg-white border border-[#E5E7EB] rounded-2xl rounded-bl-sm px-4 py-2.5 shadow-sm flex items-center gap-1">
                <span className="h-2 w-2 rounded-full bg-[#FF6B00] animate-typing-dot" style={{ animationDelay: "0ms" }} />
                <span className="h-2 w-2 rounded-full bg-[#FF6B00] animate-typing-dot" style={{ animationDelay: "150ms" }} />
                <span className="h-2 w-2 rounded-full bg-[#FF6B00] animate-typing-dot" style={{ animationDelay: "300ms" }} />
              </div>
            </div>
          </div>
        )}
      </div>

      {isRecipientOfRequest ? (
        <div className="bg-white border-t border-[#E5E7EB] p-3">
          <div className="max-w-2xl mx-auto text-center space-y-2">
            <p className="text-xs text-[#6B7280]">Esta pessoa quer conversar com você</p>
            <Button onClick={accept} className="rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white">
              <Check className="h-4 w-4 mr-2" /> Aceitar conversa
            </Button>
          </div>
        </div>
      ) : isPending ? (
        <div className="bg-white border-t border-[#E5E7EB] p-3 text-center">
          <p className="text-xs text-[#6B7280]">Aguardando aceitação do destinatário…</p>
        </div>
      ) : blocked ? (
        <div className="bg-white border-t border-[#E5E7EB] p-3 text-center">
          <p className="text-xs text-[#6B7280]">Você bloqueou este usuário. Desbloqueie para enviar mensagens.</p>
        </div>
      ) : (
        <div className="bg-white border-t border-[#E5E7EB] flex-shrink-0 pb-[env(safe-area-inset-bottom)]">
          {moderationNotice && (
            <div className="max-w-2xl mx-auto px-3 pt-2">
              <ModerationNotice message={moderationNotice} onClose={() => setModerationNotice(null)} />
            </div>
          )}
          {replyTo && (
            <div className="max-w-2xl mx-auto mx-3 mt-2 flex items-center gap-2 bg-[#FFF1E6] border-l-2 border-[#FF6B00] px-3 py-1.5 rounded-r-lg">
              <Reply className="h-3.5 w-3.5 text-[#FF6B00] flex-shrink-0" />
              <p className="text-xs text-[#6B7280] flex-1 truncate">{replyTo.content}</p>
              <button onClick={() => setReplyTo(null)} className="text-[#6B7280] hover:text-[#111827]">
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          )}
          <div className="max-w-2xl mx-auto px-3 pt-2 flex items-center gap-2 overflow-x-auto no-scrollbar">
            {["❤️","😂","👍","🔥","😮","🎁"].map((e) => (
              <button
                key={e}
                type="button"
                onClick={() => setInput((v) => v + e)}
                className="h-9 min-w-9 px-2 rounded-full bg-[#F5F5F5] hover:bg-[#FFF1E6] active:scale-95 transition text-lg flex items-center justify-center flex-shrink-0"
              >
                {e}
              </button>
            ))}
          </div>
          <div className="max-w-2xl mx-auto flex gap-2 items-end p-2">
            <input
              ref={fileInputRef}
              type="file"
              accept="image/*,video/*"
              className="hidden"
              onChange={(e) => {
                const f = e.target.files?.[0];
                e.target.value = "";
                if (f) uploadMedia(f);
              }}
            />
            <DropdownMenu>
              <DropdownMenuTrigger
                disabled={uploadingMedia || sendingPaused}
                className="h-10 w-10 rounded-full bg-[#FFF1E6] hover:bg-[#FF6B00]/20 text-[#FF6B00] flex items-center justify-center flex-shrink-0 disabled:opacity-50"
                aria-label="Anexar"
              >
                {uploadingMedia ? <Loader2 className="h-4 w-4 animate-spin" /> : <Paperclip className="h-5 w-5" />}
              </DropdownMenuTrigger>
              <DropdownMenuContent align="start" side="top">
                <DropdownMenuItem onClick={() => { if (fileInputRef.current) { fileInputRef.current.accept = "video/*"; fileInputRef.current.click(); } }}>
                  <Video className="h-4 w-4 mr-2 text-[#FF6B00]" /> Enviar vídeo
                </DropdownMenuItem>
                <DropdownMenuItem onClick={() => { if (fileInputRef.current) { fileInputRef.current.accept = "image/*"; fileInputRef.current.click(); } }}>
                  <ImageIcon className="h-4 w-4 mr-2 text-[#FF6B00]" /> Enviar foto
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>

            <Textarea
              value={input}
              onChange={(e) => {
                setInput(e.target.value);
                broadcastTyping();
              }}
              placeholder={conversationPauseSeconds > 0
                ? `Conversa pausada: ${conversationPauseSeconds}s`
                : ownCooldownSeconds > 0
                  ? `Envio pausado: ${ownCooldownSeconds}s`
                  : "Mensagem…"}
              disabled={sendingPaused}
              rows={1}
              maxLength={4000}
              className="flex-1 resize-none rounded-2xl bg-[#F5F5F5] border-transparent focus-visible:ring-[#FF6B00] focus-visible:bg-white min-h-10 max-h-32"
              onKeyDown={(e) => {
                if (e.key === "Enter" && !e.shiftKey) {
                  e.preventDefault();
                  send();
                }
              }}
            />
            <Button
              onClick={send}
              disabled={sending || sendingPaused || !input.trim()}
              className="h-10 w-10 p-0 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] disabled:opacity-40"
            >
              {sending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />}
            </Button>
          </div>
        </div>
      )}


      <Dialog open={reportOpen} onOpenChange={setReportOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Denunciar usuário</DialogTitle>
          </DialogHeader>
          <Textarea
            value={reportReason}
            onChange={(e) => setReportReason(e.target.value)}
            placeholder="Descreva o motivo (assédio, spam, golpe, comportamento inadequado…)"
            rows={4}
            maxLength={1000}
          />
          <DialogFooter>
            <Button variant="outline" onClick={() => setReportOpen(false)}>
              Cancelar
            </Button>
            <Button onClick={report} className="bg-[#FF6B00] hover:bg-[#FF7F24] text-white">
              Enviar denúncia
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

const _imgUrlCache = new Map<string, { url: string; expires: number }>();

function ChatMedia({ path, kind }: { path: string; kind: "image" | "video" }) {
  const [url, setUrl] = useState<string | null>(() => {
    const c = _imgUrlCache.get(path);
    return c && c.expires > Date.now() ? c.url : null;
  });

  useEffect(() => {
    if (url) return;
    let alive = true;
    supabase.storage
      .from("chat-media")
      .createSignedUrl(path, 3600)
      .then(({ data }) => {
        if (!alive || !data?.signedUrl) return;
        _imgUrlCache.set(path, { url: data.signedUrl, expires: Date.now() + 3500_000 });
        setUrl(data.signedUrl);
      });
    return () => {
      alive = false;
    };
  }, [path, url]);

  if (!url) {
    return <div className="w-48 h-48 rounded-lg bg-black/10 animate-pulse" />;
  }
  if (kind === "video") {
    return (
      <video
        src={url}
        controls
        playsInline
        preload="metadata"
        className="rounded-lg max-h-80 w-full max-w-xs bg-black my-1"
      />
    );
  }
  return (
    <a href={url} target="_blank" rel="noreferrer" className="block my-1">
      <img
        src={url}
        alt="Imagem enviada"
        loading="lazy"
        decoding="async"
        className="rounded-lg max-h-72 object-cover"
      />
    </a>
  );
}
