import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useRef, useState, useCallback } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { ArrowLeft, Loader2, MessageCircle, Inbox, Pin, Search, Users, PenSquare } from "lucide-react";
import { UserPickerDialog } from "@/components/chat/UserPickerDialog";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";

export const Route = createFileRoute("/_app/mensagens/")({
  component: ComunidadePage,
});

type Conv = {
  id: string;
  user_a: string;
  user_b: string;
  status: "pending" | "accepted";
  requested_by: string;
  last_message_at: string;
  last_message_preview: string | null;
  last_message_sender: string | null;
  pinned_by_a: boolean;
  pinned_by_b: boolean;
  unread_a: number;
  unread_b: number;
};

type Profile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  last_seen_at: string | null;
  is_admin: boolean | null;
};

function timeAgo(iso: string | null) {
  if (!iso) return "";
  const d = new Date(iso).getTime();
  const diff = Date.now() - d;
  const m = Math.floor(diff / 60000);
  if (m < 1) return "agora";
  if (m < 60) return `${m}m`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h}h`;
  return `${Math.floor(h / 24)}d`;
}

function isOnline(lastSeen: string | null) {
  if (!lastSeen) return false;
  return Date.now() - new Date(lastSeen).getTime() < 90_000;
}

function ComunidadePage() {
  const { user, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const [convs, setConvs] = useState<Conv[]>([]);
  const [profiles, setProfiles] = useState<Record<string, Profile>>({});
  const [tab, setTab] = useState<"accepted" | "pending">("accepted");
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [newChatOpen, setNewChatOpen] = useState(false);
  const reloadTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    if (!authLoading && !user) navigate({ to: "/login" });
  }, [authLoading, user, navigate]);

  const load = useCallback(async () => {
    if (!user) return;
    const { data } = await supabase
      .from("conversations")
      .select(
        "id,user_a,user_b,status,requested_by,last_message_at,last_message_preview,last_message_sender,pinned_by_a,pinned_by_b,unread_a,unread_b",
      )
      .or(`user_a.eq.${user.id},user_b.eq.${user.id}`)
      .order("last_message_at", { ascending: false });
    const list = (data || []) as Conv[];
    setConvs(list);
    const others = Array.from(new Set(list.map((c) => (c.user_a === user.id ? c.user_b : c.user_a))));
    if (others.length) {
      const { data: profs } = await supabase
        .from("profiles_chat")
        .select("id,display_name,avatar_url,last_seen_at,is_admin")
        .in("id", others);
      const map: Record<string, Profile> = {};
      (profs || []).forEach((p: any) => (map[p.id] = p));
      setProfiles(map);
    } else {
      setProfiles({});
    }
    setLoading(false);
  }, [user]);

  useEffect(() => {
    if (!user) return;
    void load();
    const scheduleLoad = () => {
      if (reloadTimerRef.current) clearTimeout(reloadTimerRef.current);
      reloadTimerRef.current = setTimeout(() => void load(), 120);
    };
    const channel = supabase
      .channel(`comm-list-${user.id}`)
      .on(
        "postgres_changes",
        {
          event: "*",
          schema: "public",
          table: "conversations",
          filter: `user_a=eq.${user.id}`,
        },
        scheduleLoad,
      )
      .on(
        "postgres_changes",
        {
          event: "*",
          schema: "public",
          table: "conversations",
          filter: `user_b=eq.${user.id}`,
        },
        scheduleLoad,
      )
      .subscribe();
    const tick = () => {
      if (document.visibilityState !== "visible") return;
      return Promise.resolve(supabase.rpc("touch_last_seen")).catch(() => {});
    };
    tick();
    const id = setInterval(tick, 60_000);
    return () => {
      supabase.removeChannel(channel);
      clearInterval(id);
      if (reloadTimerRef.current) clearTimeout(reloadTimerRef.current);
    };
  }, [user?.id, load]);

  const accepted = useMemo(() => convs.filter((c) => c.status === "accepted"), [convs]);
  const pending = useMemo(
    () => convs.filter((c) => c.status === "pending" && c.requested_by !== user?.id),
    [convs, user?.id],
  );

  const filtered = useMemo(() => {
    const base = tab === "accepted" ? accepted : pending;
    const q = search.trim().toLowerCase();
    const matched = q
      ? base.filter((c) => {
          const o = profiles[c.user_a === user?.id ? c.user_b : c.user_a];
          return (
            (o?.display_name || "").toLowerCase().includes(q) ||
            (c.last_message_preview || "").toLowerCase().includes(q)
          );
        })
      : base;
    return [...matched].sort((a, b) => {
      const pa = (a.user_a === user?.id ? a.pinned_by_a : a.pinned_by_b) ? 1 : 0;
      const pb = (b.user_a === user?.id ? b.pinned_by_a : b.pinned_by_b) ? 1 : 0;
      if (pa !== pb) return pb - pa;
      return new Date(b.last_message_at).getTime() - new Date(a.last_message_at).getTime();
    });
  }, [tab, accepted, pending, search, profiles, user?.id]);

  if (!user) return null;

  return (
    <div className="min-h-screen bg-[#F5F5F5] pb-24">
      <div className="sticky top-0 z-20 bg-white/95 backdrop-blur border-b border-[#E5E7EB]">
        <div className="max-w-2xl mx-auto px-4 h-14 flex items-center gap-3">
          <button
            onClick={() => navigate({ to: "/conta" })}
            className="h-9 w-9 rounded-full hover:bg-[#FF6B00]/10 flex items-center justify-center"
            aria-label="Voltar"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <Users className="h-5 w-5 text-[#FF6B00]" />
          <h1 className="font-bold text-[#111827] flex-1">Comunidade</h1>
          <button
            onClick={() => setNewChatOpen(true)}
            className="h-9 px-3 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white text-xs font-semibold flex items-center gap-1.5 shadow-sm"
            aria-label="Nova conversa"
          >
            <PenSquare className="h-3.5 w-3.5" />
            Nova
          </button>
        </div>
        <div className="max-w-2xl mx-auto px-4 pb-2">
          <div className="relative">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[#6B7280]" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Buscar conversas e mensagens"
              className="w-full h-9 pl-9 pr-3 rounded-full border border-[#E5E7EB] bg-[#F5F5F5] text-sm focus:outline-none focus:ring-2 focus:ring-[#FF6B00]/30"
            />
          </div>
        </div>
        <div className="max-w-2xl mx-auto px-4 flex gap-1">
          {(["accepted", "pending"] as const).map((t) => (
            <button
              key={t}
              onClick={() => setTab(t)}
              className={`flex-1 py-2.5 text-sm font-semibold transition relative ${
                tab === t ? "text-[#FF6B00]" : "text-[#6B7280]"
              }`}
            >
              {t === "accepted" ? `Conversas (${accepted.length})` : `Solicitações (${pending.length})`}
              {tab === t && (
                <span className="absolute bottom-0 left-1/2 -translate-x-1/2 h-0.5 w-12 bg-[#FF6B00] rounded-full" />
              )}
            </button>
          ))}
        </div>
      </div>

      <div className="max-w-2xl mx-auto px-4 pt-3">
        {loading ? (
          <div className="flex justify-center py-12">
            <Loader2 className="h-6 w-6 animate-spin text-[#FF6B00]" />
          </div>
        ) : filtered.length === 0 ? (
          <div className="text-center py-16 text-[#6B7280]">
            <Inbox className="h-10 w-10 mx-auto mb-3 text-[#FF6B00]/50" />
            <p className="text-sm">
              {search
                ? "Nada encontrado"
                : tab === "accepted"
                ? "Nenhuma conversa ainda"
                : "Nenhuma solicitação pendente"}
            </p>
          </div>
        ) : (
          <div className="space-y-2">
            {filtered.map((c) => {
              const otherId = c.user_a === user.id ? c.user_b : c.user_a;
              const p = profiles[otherId];
              const unread = c.user_a === user.id ? c.unread_a : c.unread_b;
              const pinned = c.user_a === user.id ? c.pinned_by_a : c.pinned_by_b;
              const online = isOnline(p?.last_seen_at ?? null);
              const meSentLast = c.last_message_sender === user.id;
              return (
                <Link
                  key={c.id}
                  to="/mensagens/$conversationId"
                  params={{ conversationId: c.id }}
                  className="flex items-center gap-3 bg-white rounded-2xl p-3 border border-[#E5E7EB] hover:border-[#FF6B00]/40 hover:shadow-md transition"
                >
                  <div className="relative h-12 w-12 shrink-0 overflow-visible">
                    <ProfileAvatar
                      avatarUrl={p?.avatar_url}
                      displayName={p?.display_name}
                      isAdmin={p?.is_admin}
                      className="h-12 w-12"
                      fallback={<MessageCircle className="h-5 w-5 text-[#FF6B00]" />}
                    />
                    {online && (
                      <span className="absolute bottom-0 right-0 z-20 h-3 w-3 rounded-full bg-green-500 border-2 border-white" />
                    )}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-1.5">
                      {pinned && <Pin className="h-3 w-3 text-[#FF6B00]" />}
                      <p className="font-semibold text-[#111827] truncate flex-1">
                        {p?.display_name || "Usuário"}
                      </p>
                      <span className="text-[10px] text-[#9CA3AF] flex-shrink-0">
                        {timeAgo(c.last_message_at)}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <p
                        className={`text-xs truncate flex-1 ${
                          unread > 0 && !meSentLast
                            ? "text-[#111827] font-semibold"
                            : "text-[#6B7280]"
                        }`}
                      >
                        {c.status === "pending"
                          ? "Quer conversar com você"
                          : meSentLast
                          ? `Você: ${c.last_message_preview || "…"}`
                          : c.last_message_preview || "Toque para abrir"}
                      </p>
                      {unread > 0 && !meSentLast && (
                        <span className="text-[10px] font-bold text-white bg-[#FF6B00] px-2 py-0.5 rounded-full">
                          {unread > 99 ? "99+" : unread}
                        </span>
                      )}
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        )}
      </div>

      <UserPickerDialog
        open={newChatOpen}
        onOpenChange={setNewChatOpen}
        onPick={(conversationId) => navigate({ to: "/mensagens/$conversationId", params: { conversationId } })}
      />
    </div>
  );
}
