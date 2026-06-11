import { useEffect, useRef, useState, type FormEvent } from "react";
import { Send } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { toast } from "sonner";

type Msg = {
  id: string;
  user_id: string;
  message: string;
  created_at: string;
  display_name?: string | null;
  avatar_url?: string | null;
};

export function LiveChat({ liveId }: { liveId: string }) {
  const { user } = useAuth();
  const [msgs, setMsgs] = useState<Msg[]>([]);
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const listRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let mounted = true;
    (async () => {
      const { data } = await supabase
        .from("live_chat_messages")
        .select("id,user_id,message,created_at")
        .eq("live_id", liveId)
        .order("created_at", { ascending: false })
        .limit(50);
      if (!mounted || !data) return;
      const ids = Array.from(new Set(data.map((m: any) => m.user_id)));
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .in("id", ids);
      const pmap = new Map((profs || []).map((p: any) => [p.id, p]));
      setMsgs(
        data
          .slice()
          .reverse()
          .map((m: any) => ({
            ...m,
            display_name: pmap.get(m.user_id)?.display_name,
            avatar_url: pmap.get(m.user_id)?.avatar_url,
          })),
      );
    })();

    const ch = supabase
      .channel(`live-chat-${liveId}`)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "live_chat_messages", filter: `live_id=eq.${liveId}` },
        async (payload) => {
          const m = payload.new as any;
          let prof: any = null;
          const { data } = await supabase
            .from("profiles")
            .select("id,display_name,avatar_url")
            .eq("id", m.user_id)
            .maybeSingle();
          prof = data;
          setMsgs((prev) => [
            ...prev.slice(-99),
            { ...m, display_name: prof?.display_name, avatar_url: prof?.avatar_url },
          ]);
        },
      )
      .subscribe();
    return () => {
      mounted = false;
      supabase.removeChannel(ch);
    };
  }, [liveId]);

  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight, behavior: "smooth" });
  }, [msgs.length]);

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

  return (
    <div className="absolute left-0 right-0 bottom-24 top-1/3 z-10 flex flex-col pointer-events-none">
      <div
        ref={listRef}
        className="flex-1 overflow-y-auto no-scrollbar px-3 pb-2 space-y-1.5 mask-fade-top pointer-events-auto"
        style={{ maskImage: "linear-gradient(to bottom, transparent, black 25%)", WebkitMaskImage: "linear-gradient(to bottom, transparent, black 25%)" }}
      >
        {msgs.map((m) => (
          <div key={m.id} className="flex items-start gap-2 max-w-[80%]">
            {m.avatar_url ? (
              <img src={m.avatar_url} alt="" className="h-7 w-7 rounded-full object-cover shrink-0 ring-1 ring-white/20" />
            ) : (
              <div className="h-7 w-7 rounded-full bg-gradient-to-br from-amber-400 to-orange-600 shrink-0 ring-1 ring-white/20 grid place-items-center text-[10px] font-black text-black">
                {(m.display_name || "?").slice(0, 1).toUpperCase()}
              </div>
            )}
            <div className="rounded-2xl rounded-tl-sm bg-black/55 backdrop-blur-md px-3 py-1.5 text-[13px] leading-snug">
              <p className="text-[10px] font-bold text-amber-300/90">{m.display_name || "Usuário"}</p>
              <p className="text-white break-words">{m.message}</p>
            </div>
          </div>
        ))}
      </div>
      <form
        onSubmit={send}
        className="pointer-events-auto px-3 pt-2 flex items-center gap-2"
      >
        <div className="flex-1 flex items-center rounded-full bg-black/55 backdrop-blur-md ring-1 ring-white/15 pl-4 pr-1 py-1">
          <input
            value={text}
            onChange={(e) => setText(e.target.value)}
            maxLength={300}
            placeholder={user ? "Diga algo legal…" : "Entre para conversar"}
            disabled={!user || sending}
            className="flex-1 bg-transparent text-sm text-white placeholder-white/50 outline-none"
          />
          <button
            type="submit"
            disabled={!text.trim() || sending || !user}
            className="h-8 w-8 grid place-items-center rounded-full bg-gradient-to-br from-amber-400 to-orange-500 text-black disabled:opacity-40"
          >
            <Send className="h-4 w-4" />
          </button>
        </div>
      </form>
    </div>
  );
}
