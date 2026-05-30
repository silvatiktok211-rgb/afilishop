import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { ArrowLeft, Loader2, Send, MoreVertical, Flag, Check } from "lucide-react";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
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

export const Route = createFileRoute("/_app/mensagens/$conversationId")({
  component: ChatPage,
});

type Msg = { id: string; sender_id: string; content: string; created_at: string };

function ChatPage() {
  const { conversationId } = Route.useParams();
  const { user, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const [conv, setConv] = useState<any>(null);
  const [other, setOther] = useState<any>(null);
  const [messages, setMessages] = useState<Msg[]>([]);
  const [input, setInput] = useState("");
  const [sending, setSending] = useState(false);
  const [loading, setLoading] = useState(true);
  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState("");
  const scrollerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!authLoading && !user) navigate({ to: "/login" });
  }, [authLoading, user, navigate]);

  const loadMessages = async () => {
    const { data } = await supabase
      .from("messages")
      .select("*")
      .eq("conversation_id", conversationId)
      .order("created_at", { ascending: true });
    setMessages((data || []) as Msg[]);
    setTimeout(() => scrollerRef.current?.scrollTo(0, scrollerRef.current.scrollHeight), 50);
  };

  useEffect(() => {
    if (!user) return;
    (async () => {
      const { data: c } = await supabase
        .from("conversations")
        .select("*")
        .eq("id", conversationId)
        .maybeSingle();
      if (!c) {
        toast.error("Conversa não encontrada");
        navigate({ to: "/mensagens" });
        return;
      }
      setConv(c);
      const otherId = c.user_a === user.id ? c.user_b : c.user_a;
      const { data: p } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .eq("id", otherId)
        .maybeSingle();
      setOther(p);
      await loadMessages();
      setLoading(false);
    })();

    const channel = supabase
      .channel(`msgs-${conversationId}`)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "messages", filter: `conversation_id=eq.${conversationId}` },
        (payload) => {
          setMessages((m) => [...m, payload.new as Msg]);
          setTimeout(() => scrollerRef.current?.scrollTo(0, scrollerRef.current.scrollHeight), 50);
        },
      )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "conversations", filter: `id=eq.${conversationId}` },
        (payload) => setConv(payload.new),
      )
      .subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [conversationId, user?.id]);

  const isPending = conv?.status === "pending";
  const isRecipientOfRequest = isPending && conv?.requested_by !== user?.id;

  const send = async () => {
    if (!input.trim() || !user) return;
    setSending(true);
    const { error } = await supabase
      .from("messages")
      .insert({ conversation_id: conversationId, sender_id: user.id, content: input.trim() });
    if (error) toast.error(error.message);
    else setInput("");
    setSending(false);
  };

  const accept = async () => {
    const { error } = await supabase.rpc("accept_conversation", { conv_id: conversationId });
    if (error) toast.error(error.message);
    else toast.success("Solicitação aceita!");
  };

  const report = async () => {
    if (!reportReason.trim() || !user) return;
    const { error } = await supabase.from("conversation_reports").insert({
      conversation_id: conversationId,
      reporter_id: user.id,
      reason: reportReason.trim(),
    });
    if (error) toast.error(error.message);
    else {
      toast.success("Denúncia enviada. Obrigado!");
      setReportOpen(false);
      setReportReason("");
    }
  };

  if (!user || loading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <Loader2 className="h-6 w-6 animate-spin text-[#FF6B00]" />
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-[#F5F5F5] flex flex-col">
      <div className="sticky top-0 z-20 bg-white border-b border-[#E5E7EB]">
        <div className="max-w-2xl mx-auto px-3 h-14 flex items-center gap-2">
          <button
            onClick={() => navigate({ to: "/mensagens" })}
            className="h-9 w-9 rounded-full hover:bg-[#FF6B00]/10 flex items-center justify-center"
            aria-label="Voltar"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <div className="h-9 w-9 rounded-full bg-[#FFF1E6] overflow-hidden flex-shrink-0">
            {other?.avatar_url && <img src={other.avatar_url} className="h-full w-full object-cover" />}
          </div>
          <div className="flex-1 min-w-0">
            <p className="font-semibold text-sm text-[#111827] truncate">
              {other?.display_name || "Usuário"}
            </p>
            <p className="text-[10px] text-[#6B7280]">{isPending ? "Solicitação pendente" : "Conversa"}</p>
          </div>
          <DropdownMenu>
            <DropdownMenuTrigger className="h-9 w-9 rounded-full hover:bg-[#FF6B00]/10 flex items-center justify-center">
              <MoreVertical className="h-5 w-5" />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem onClick={() => setReportOpen(true)}>
                <Flag className="h-4 w-4 mr-2" /> Denunciar conversa
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </div>

      <div ref={scrollerRef} className="flex-1 overflow-y-auto max-w-2xl w-full mx-auto px-4 py-4 space-y-2">
        {messages.length === 0 && (
          <p className="text-center text-xs text-[#6B7280] py-8">
            Nenhuma mensagem ainda. Diga olá! 👋
          </p>
        )}
        {messages.map((m) => {
          const mine = m.sender_id === user.id;
          return (
            <div key={m.id} className={`flex ${mine ? "justify-end" : "justify-start"}`}>
              <div
                className={`max-w-[80%] rounded-2xl px-3.5 py-2 text-sm ${
                  mine
                    ? "bg-[#FF6B00] text-white rounded-br-sm"
                    : "bg-white border border-[#E5E7EB] text-[#111827] rounded-bl-sm"
                }`}
              >
                {m.content}
              </div>
            </div>
          );
        })}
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
      ) : (
        <div className="bg-white border-t border-[#E5E7EB] p-2 sticky bottom-0">
          <div className="max-w-2xl mx-auto flex gap-2 items-end">
            <Textarea
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Mensagem…"
              rows={1}
              className="flex-1 resize-none rounded-2xl border-[#E5E7EB] focus-visible:ring-[#FF6B00] min-h-10 max-h-32"
              onKeyDown={(e) => {
                if (e.key === "Enter" && !e.shiftKey) {
                  e.preventDefault();
                  send();
                }
              }}
            />
            <Button
              onClick={send}
              disabled={sending || !input.trim()}
              className="h-10 w-10 p-0 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24]"
            >
              <Send className="h-4 w-4" />
            </Button>
          </div>
        </div>
      )}

      <Dialog open={reportOpen} onOpenChange={setReportOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Denunciar conversa</DialogTitle>
          </DialogHeader>
          <Textarea
            value={reportReason}
            onChange={(e) => setReportReason(e.target.value)}
            placeholder="Descreva o motivo (assédio, spam, comportamento inadequado…)"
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
