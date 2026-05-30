import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { ArrowLeft, Loader2, MessageCircle, Inbox } from "lucide-react";

export const Route = createFileRoute("/_app/mensagens")({
  component: MessagesPage,
});

type Conv = {
  id: string;
  user_a: string;
  user_b: string;
  status: "pending" | "accepted";
  requested_by: string;
  last_message_at: string;
};

type Profile = { id: string; display_name: string | null; avatar_url: string | null };

function MessagesPage() {
  const { user, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const [convs, setConvs] = useState<Conv[]>([]);
  const [profiles, setProfiles] = useState<Record<string, Profile>>({});
  const [tab, setTab] = useState<"accepted" | "pending">("accepted");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!authLoading && !user) navigate({ to: "/login" });
  }, [authLoading, user, navigate]);

  const load = async () => {
    if (!user) return;
    const { data } = await supabase
      .from("conversations")
      .select("*")
      .or(`user_a.eq.${user.id},user_b.eq.${user.id}`)
      .order("last_message_at", { ascending: false });
    const list = (data || []) as Conv[];
    setConvs(list);
    const others = Array.from(new Set(list.map((c) => (c.user_a === user.id ? c.user_b : c.user_a))));
    if (others.length) {
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .in("id", others);
      const map: Record<string, Profile> = {};
      (profs || []).forEach((p: any) => (map[p.id] = p));
      setProfiles(map);
    }
    setLoading(false);
  };

  useEffect(() => {
    if (user) load();
    const channel = supabase
      .channel("conv-list")
      .on("postgres_changes", { event: "*", schema: "public", table: "conversations" }, () => load())
      .subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user?.id]);

  if (!user) return null;

  const accepted = convs.filter((c) => c.status === "accepted");
  const pending = convs.filter((c) => c.status === "pending" && c.requested_by !== user.id);
  const visible = tab === "accepted" ? accepted : pending;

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
          <h1 className="font-bold text-[#111827]">Mensagens</h1>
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
        ) : visible.length === 0 ? (
          <div className="text-center py-16 text-[#6B7280]">
            <Inbox className="h-10 w-10 mx-auto mb-3 text-[#FF6B00]/50" />
            <p className="text-sm">
              {tab === "accepted" ? "Nenhuma conversa ainda" : "Nenhuma solicitação pendente"}
            </p>
          </div>
        ) : (
          <div className="space-y-2">
            {visible.map((c) => {
              const otherId = c.user_a === user.id ? c.user_b : c.user_a;
              const p = profiles[otherId];
              return (
                <Link
                  key={c.id}
                  to="/mensagens/$conversationId"
                  params={{ conversationId: c.id }}
                  className="flex items-center gap-3 bg-white rounded-2xl p-3 border border-[#E5E7EB] hover:border-[#FF6B00]/40 hover:shadow-md transition"
                >
                  <div className="h-12 w-12 rounded-full bg-[#FFF1E6] overflow-hidden flex items-center justify-center flex-shrink-0">
                    {p?.avatar_url ? (
                      <img src={p.avatar_url} className="h-full w-full object-cover" />
                    ) : (
                      <MessageCircle className="h-5 w-5 text-[#FF6B00]" />
                    )}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-[#111827] truncate">
                      {p?.display_name || "Usuário"}
                    </p>
                    <p className="text-xs text-[#6B7280] truncate">
                      {c.status === "pending" ? "Quer conversar com você" : "Toque para abrir"}
                    </p>
                  </div>
                  {c.status === "pending" && (
                    <span className="text-[10px] font-bold text-white bg-[#FF6B00] px-2 py-0.5 rounded-full">
                      NOVO
                    </span>
                  )}
                </Link>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
