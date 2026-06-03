import { createFileRoute } from "@tanstack/react-router";
import { useState, useMemo, useRef, Suspense } from "react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useServerFn } from "@tanstack/react-start";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Switch } from "@/components/ui/switch";
import {
  Search, Trash2, Bell, Flame, ShoppingBag, Megaphone, MessageCircle,
  Clock, CheckCircle2, Loader2, Send, Smile, Calendar,
} from "lucide-react";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { sendAdminNotification, listUsersWithRoles, deleteNotification } from "@/lib/server-functions";

export const Route = createFileRoute("/_app/admin/notificacoes")({
  component: () => (
    <Suspense fallback={<div className="p-6 text-center text-sm text-white/60">Carregando...</div>}>
      <AdminNotifPage />
    </Suspense>
  ),
});

type TypeKey = "promo" | "new_product" | "admin" | "user_msg";

const TYPES: Record<TypeKey, {
  label: string; subtitle: string; emoji: string; icon: any; color: string; glow: string;
}> = {
  promo:       { label: "Promoção",       subtitle: "Oferta especial",         emoji: "🔥",  icon: Flame,         color: "#FF6B00", glow: "rgba(255,107,0,0.45)" },
  new_product: { label: "Novo Produto",   subtitle: "Produto adicionado",      emoji: "🛍️",  icon: ShoppingBag,   color: "#00C853", glow: "rgba(0,200,83,0.45)" },
  admin:       { label: "Alerta Geral",   subtitle: "Para todos",              emoji: "📢",  icon: Megaphone,     color: "#FF1744", glow: "rgba(255,23,68,0.45)" },
  user_msg:    { label: "Mensagem",       subtitle: "Usuário específico",      emoji: "💬",  icon: MessageCircle, color: "#2979FF", glow: "rgba(41,121,255,0.45)" },
};

const EMOJIS = ["🔥","💥","🛍️","⚡","🎁","💰","🚨","✅","🆕","👀","💎","🏆"];

function AdminNotifPage() {
  const send = useServerFn(sendAdminNotification);
  const del = useServerFn(deleteNotification);

  const { data: usersData } = useQuery({
    queryKey: ["admin_users"],
    queryFn: () => listUsersWithRoles(),
    staleTime: 60_000,
  });

  const { data: recentNotifs, refetch: refetchNotifs } = useQuery({
    queryKey: ["recent_notifications"],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("notifications").select("*")
        .order("created_at", { ascending: false }).limit(20);
      if (error) throw error;
      return data;
    },
  });

  const [type, setType] = useState<TypeKey>("promo");
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [link, setLink] = useState("");
  const [userQuery, setUserQuery] = useState("");
  const [selectedUser, setSelectedUser] = useState<any>(null);
  const [scheduleOn, setScheduleOn] = useState(false);
  const [scheduleAt, setScheduleAt] = useState("");
  const [loading, setLoading] = useState(false);
  const [justSent, setJustSent] = useState(false);
  const titleRef = useRef<HTMLInputElement>(null);

  const cfg = TYPES[type];
  const isUserMsg = type === "user_msg";

  const filteredUsers = useMemo(() => {
    if (!userQuery || !usersData?.users) return [];
    const t = userQuery.toLowerCase();
    return usersData.users.filter((u: any) =>
      u.display_name?.toLowerCase().includes(t) || u.email?.toLowerCase().includes(t),
    ).slice(0, 6);
  }, [userQuery, usersData]);

  const todayCount = useMemo(() => {
    if (!recentNotifs) return 0;
    const today = new Date().toDateString();
    return recentNotifs.filter((n: any) => new Date(n.created_at).toDateString() === today).length;
  }, [recentNotifs]);

  const insertEmoji = (e: string) => {
    const el = titleRef.current;
    if (!el) { setTitle(t => t + e); return; }
    const start = el.selectionStart ?? title.length;
    const end = el.selectionEnd ?? title.length;
    const next = title.slice(0, start) + e + title.slice(end);
    setTitle(next);
    requestAnimationFrame(() => {
      el.focus();
      el.selectionStart = el.selectionEnd = start + e.length;
    });
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) { toast.error("Digite um título"); return; }
    if (isUserMsg && !selectedUser) { toast.error("Selecione um usuário"); return; }
    setLoading(true);
    try {
      await send({ data: {
        title,
        body: body || undefined,
        target: isUserMsg ? "user" : "all",
        userEmail: isUserMsg ? selectedUser.email : undefined,
        type: type === "user_msg" ? "admin" : type,
        link: link || undefined,
      } });
      setJustSent(true);
      setTimeout(() => setJustSent(false), 3000);
      setTitle(""); setBody(""); setLink(""); setSelectedUser(null); setUserQuery("");
      refetchNotifs();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Falha ao enviar");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#0f0f0f] text-white">
      <style>{`
        @keyframes fadeInUp { from { opacity:0; transform:translateY(12px);} to {opacity:1; transform:translateY(0);} }
        @keyframes slideDown { from { opacity:0; transform:translateY(-10px);} to {opacity:1; transform:translateY(0);} }
        @keyframes fadeInRight { from { opacity:0; transform:translateX(10px);} to {opacity:1; transform:translateX(0);} }
        @keyframes pulseDot { 0%,100%{transform:scale(1);opacity:1;} 50%{transform:scale(1.15);opacity:.75;} }
        .anim-up { animation: fadeInUp .4s ease both; }
        .anim-down { animation: slideDown .4s ease both; }
        .anim-right { animation: fadeInRight .35s ease both; }
        .pulse-dot { animation: pulseDot 1.5s ease-in-out infinite; }
        .press:active { transform: scale(.97); }
      `}</style>

      <div className="max-w-6xl mx-auto px-4 py-6 md:py-8">
        {/* Header */}
        <div className="flex items-start justify-between gap-4 mb-6">
          <div>
            <h1
              className="text-3xl md:text-4xl font-extrabold tracking-tight bg-clip-text text-transparent"
              style={{ backgroundImage: "linear-gradient(90deg,#FF6B00,#FFD700)" }}
            >
              📣 Central de Notificações
            </h1>
            <p className="text-[#aaaaaa] text-sm mt-1">Envie alertas, promoções e mensagens para seus usuários</p>
          </div>
          <div className="relative shrink-0">
            <div className="h-11 w-11 rounded-full bg-[#1a1a1a] border border-[#333] flex items-center justify-center">
              <Bell className="h-5 w-5 text-white/80" />
            </div>
            {todayCount > 0 && (
              <div className="pulse-dot absolute -top-1 -right-1 min-w-[20px] h-5 px-1 rounded-full bg-[#FF1744] text-[10px] font-bold flex items-center justify-center shadow-[0_0_10px_rgba(255,23,68,0.7)]">
                {todayCount}
              </div>
            )}
          </div>
        </div>

        <div className="grid md:grid-cols-[1fr_380px] gap-6">
          {/* LEFT — Form */}
          <form onSubmit={submit} className="anim-down space-y-5">
            {/* Type cards */}
            <div className="grid grid-cols-2 gap-3">
              {(Object.keys(TYPES) as TypeKey[]).map((k, i) => {
                const t = TYPES[k];
                const Icon = t.icon;
                const active = k === type;
                return (
                  <button
                    key={k}
                    type="button"
                    onClick={() => setType(k)}
                    className="anim-up press text-left rounded-2xl p-4 border-2 transition-all duration-200"
                    style={{
                      animationDelay: `${i * 100}ms`,
                      background: active ? `linear-gradient(135deg, ${t.color}22, #1a1a1a)` : "#1a1a1a",
                      borderColor: active ? t.color : "#333",
                      boxShadow: active ? `0 0 22px ${t.glow}` : "none",
                      transform: active ? "scale(1.03)" : "scale(1)",
                    }}
                  >
                    <div className="flex items-center gap-3">
                      <div
                        className="h-10 w-10 rounded-xl flex items-center justify-center text-xl"
                        style={{ background: `${t.color}22`, color: t.color }}
                      >
                        <Icon className="h-5 w-5" />
                      </div>
                      <div>
                        <div className="flex items-center gap-1.5">
                          <span className="text-lg leading-none">{t.emoji}</span>
                          <span className="font-bold text-sm">{t.label}</span>
                        </div>
                        <div className="text-[11px] text-white/50 mt-0.5">{t.subtitle}</div>
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>

            {/* Title */}
            <div>
              <label className="text-sm font-medium text-white flex items-center justify-between mb-1.5">
                <span>✏️ Título</span>
                <span className={`text-[11px] ${title.length > 55 ? "text-[#FF1744]" : "text-white/40"}`}>
                  {title.length}/60
                </span>
              </label>
              <Input
                ref={titleRef}
                value={title}
                onChange={(e) => setTitle(e.target.value.slice(0, 60))}
                placeholder="Ex: 🔥 Oferta imperdível por tempo limitado!"
                className="bg-[#1e1e1e] border-[#444] text-white placeholder:text-white/30 h-11 rounded-xl focus-visible:ring-0 transition-all"
                style={{
                  boxShadow: titleRef.current === document.activeElement ? `0 0 0 2px ${cfg.color}, 0 0 14px ${cfg.glow}` : undefined,
                }}
                onFocus={(e) => (e.currentTarget.style.boxShadow = `0 0 0 2px ${cfg.color}, 0 0 14px ${cfg.glow}`)}
                onBlur={(e) => (e.currentTarget.style.boxShadow = "")}
              />
            </div>

            {/* Body */}
            <div>
              <label className="text-sm font-medium text-white flex items-center justify-between mb-1.5">
                <span>💬 Mensagem</span>
                <span className={`text-[11px] ${body.length > 190 ? "text-[#FF1744]" : "text-white/40"}`}>
                  {body.length}/200
                </span>
              </label>
              <Textarea
                value={body}
                onChange={(e) => setBody(e.target.value.slice(0, 200))}
                rows={4}
                placeholder="Escreva aqui o detalhe da notificação..."
                className="bg-[#1e1e1e] border-[#444] text-white placeholder:text-white/30 rounded-xl focus-visible:ring-0 resize-none"
              />
            </div>

            {/* Emojis */}
            <div>
              <label className="text-sm font-medium text-white mb-1.5 flex items-center gap-1.5">
                <Smile className="h-4 w-4" /> Adicionar Emoji
              </label>
              <div className="flex flex-wrap gap-1.5">
                {EMOJIS.map((e) => (
                  <button
                    key={e}
                    type="button"
                    onClick={() => insertEmoji(e)}
                    className="press h-9 w-9 rounded-lg bg-[#1e1e1e] border border-[#333] text-lg hover:bg-[#2a2a2a] hover:border-[#555] transition-all"
                  >
                    {e}
                  </button>
                ))}
              </div>
            </div>

            {/* Link */}
            <div>
              <label className="text-sm font-medium text-white mb-1.5 block">🔗 Link (opcional)</label>
              <Input
                value={link}
                onChange={(e) => setLink(e.target.value)}
                placeholder="https://..."
                className="bg-[#1e1e1e] border-[#444] text-white placeholder:text-white/30 h-11 rounded-xl focus-visible:ring-0"
              />
            </div>

            {/* User selector */}
            {isUserMsg && (
              <div className="anim-down space-y-2">
                <label className="text-sm font-medium text-white mb-1.5 block">👤 Usuário</label>
                {selectedUser ? (
                  <div className="flex items-center justify-between p-3 rounded-xl bg-[#1e1e1e] border border-[#2979FF]/50">
                    <div className="flex items-center gap-3">
                      <Avatar className="h-9 w-9">
                        <AvatarFallback className="bg-[#2979FF]/20 text-[#2979FF] text-xs">
                          {(selectedUser.display_name || "U").slice(0, 2).toUpperCase()}
                        </AvatarFallback>
                      </Avatar>
                      <div>
                        <div className="text-sm font-medium">{selectedUser.display_name || "Sem nome"}</div>
                        <div className="text-[11px] text-white/50">{selectedUser.email}</div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => { setSelectedUser(null); setUserQuery(""); }}
                      className="text-xs text-white/60 hover:text-white px-2"
                    >
                      Trocar
                    </button>
                  </div>
                ) : (
                  <div className="relative">
                    <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-white/40" />
                    <Input
                      value={userQuery}
                      onChange={(e) => setUserQuery(e.target.value)}
                      placeholder="Buscar por nome ou email..."
                      className="pl-9 bg-[#1e1e1e] border-[#444] text-white placeholder:text-white/30 h-11 rounded-xl focus-visible:ring-0"
                    />
                    {filteredUsers.length > 0 && (
                      <div className="absolute z-10 left-0 right-0 mt-1 rounded-xl bg-[#1a1a1a] border border-[#333] shadow-xl overflow-hidden">
                        {filteredUsers.map((u: any) => (
                          <button
                            key={u.id}
                            type="button"
                            onClick={() => { setSelectedUser(u); setUserQuery(""); }}
                            className="w-full flex items-center gap-3 p-3 hover:bg-[#252525] transition-colors text-left"
                          >
                            <Avatar className="h-8 w-8">
                              <AvatarFallback className="bg-[#2979FF]/20 text-[#2979FF] text-[10px]">
                                {(u.display_name || "U").slice(0, 2).toUpperCase()}
                              </AvatarFallback>
                            </Avatar>
                            <div className="min-w-0">
                              <div className="text-sm truncate">{u.display_name || "Sem nome"}</div>
                              <div className="text-[11px] text-white/50 truncate">{u.email}</div>
                            </div>
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}

            {/* Schedule */}
            <div className="rounded-xl border border-[#333] bg-[#161616] p-3">
              <div className="flex items-center justify-between">
                <label className="text-sm font-medium flex items-center gap-1.5">
                  <Clock className="h-4 w-4" /> Agendar para depois
                </label>
                <Switch checked={scheduleOn} onCheckedChange={setScheduleOn} />
              </div>
              {scheduleOn && (
                <div className="mt-3 anim-down">
                  <div className="relative">
                    <Calendar className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-white/40 pointer-events-none" />
                    <Input
                      type="datetime-local"
                      value={scheduleAt}
                      onChange={(e) => setScheduleAt(e.target.value)}
                      className="pl-9 bg-[#1e1e1e] border-[#444] text-white h-11 rounded-xl focus-visible:ring-0 [color-scheme:dark]"
                    />
                  </div>
                  <p className="text-[11px] text-white/40 mt-1.5">Agendamento será suportado em breve — por ora, envio imediato.</p>
                </div>
              )}
            </div>

            {/* Preview */}
            <div>
              <div className="text-xs text-white/50 mb-2 flex items-center gap-1.5">📱 Prévia no celular</div>
              <div className="rounded-2xl bg-gradient-to-b from-[#1c1c1e] to-[#0e0e0e] border border-[#2a2a2a] p-3">
                <div className="rounded-xl bg-[#2a2a2c] p-3 shadow-inner">
                  <div className="flex items-center gap-2 mb-1">
                    <div
                      className="h-6 w-6 rounded-md flex items-center justify-center text-xs"
                      style={{ background: cfg.color }}
                    >
                      🛒
                    </div>
                    <span className="text-[11px] font-semibold text-white/90">Afilishop</span>
                    <span className="text-[10px] text-white/40 ml-auto">agora</span>
                  </div>
                  <div className="text-sm font-semibold text-white truncate">
                    {title || <span className="text-white/40">Título da notificação…</span>}
                  </div>
                  <div className="text-xs text-white/70 line-clamp-2 mt-0.5">
                    {body || <span className="text-white/30">A mensagem aparecerá aqui…</span>}
                  </div>
                </div>
              </div>
            </div>

            {/* Submit */}
            <button
              type="submit"
              disabled={loading}
              className="press w-full h-14 rounded-2xl text-base font-bold transition-all disabled:opacity-70 flex items-center justify-center gap-2"
              style={
                isUserMsg
                  ? { background: "#2979FF", color: "#fff", boxShadow: "0 8px 24px rgba(41,121,255,0.35)" }
                  : { background: "linear-gradient(135deg,#FF6B00,#FFD700)", color: "#111", boxShadow: "0 8px 24px rgba(255,107,0,0.35)" }
              }
            >
              {loading ? (
                <><Loader2 className="h-5 w-5 animate-spin" /> Enviando...</>
              ) : justSent ? (
                <><CheckCircle2 className="h-5 w-5" /> Notificação enviada!</>
              ) : isUserMsg ? (
                <><Send className="h-5 w-5" /> Enviar mensagem</>
              ) : (
                <><Megaphone className="h-5 w-5" /> Enviar para todos</>
              )}
            </button>
          </form>

          {/* RIGHT — History */}
          <aside className="anim-right">
            <div className="rounded-2xl bg-[#141414] border border-[#262626] p-4 md:sticky md:top-4">
              <div className="flex items-center justify-between mb-3">
                <h2 className="font-bold text-base">📋 Histórico de Envios</h2>
                <span className="text-[10px] text-white/50">{recentNotifs?.length || 0} itens</span>
              </div>
              <div className="space-y-2 max-h-[70vh] overflow-y-auto pr-1">
                {recentNotifs?.length ? recentNotifs.map((n: any, i: number) => {
                  const t = TYPES[(n.type as TypeKey) in TYPES ? (n.type as TypeKey) : "admin"];
                  return (
                    <div
                      key={n.id}
                      className="anim-up group rounded-xl bg-[#1a1a1a] hover:bg-[#222] transition-colors p-3 pl-4 relative"
                      style={{ animationDelay: `${i * 40}ms`, borderLeft: `4px solid ${t.color}` }}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-1.5">
                            <span className="text-base leading-none">{t.emoji}</span>
                            <span className="font-bold text-sm truncate">{n.title}</span>
                          </div>
                          {n.body && <p className="text-xs text-white/55 mt-1 line-clamp-2">{n.body}</p>}
                          <div className="flex flex-wrap gap-1.5 mt-2">
                            <span
                              className="text-[10px] px-2 py-0.5 rounded-full font-semibold"
                              style={{ background: `${t.color}22`, color: t.color }}
                            >
                              {n.user_id ? "👤 Individual" : "👥 Todos"}
                            </span>
                            <span className="text-[10px] px-2 py-0.5 rounded-full font-semibold bg-[#00C853]/20 text-[#00C853]">
                              ✅ Enviada
                            </span>
                            <span className="text-[10px] text-white/40 ml-auto">
                              {new Date(n.created_at).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}
                            </span>
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={async () => {
                            if (!confirm("Excluir esta notificação?")) return;
                            try {
                              await del({ data: { id: n.id } });
                              toast.success("Excluída");
                              refetchNotifs();
                            } catch { toast.error("Falha ao excluir"); }
                          }}
                          className="opacity-0 group-hover:opacity-100 transition-opacity h-7 w-7 rounded-md flex items-center justify-center text-white/40 hover:text-[#FF1744] hover:bg-[#FF1744]/10 shrink-0"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                }) : (
                  <p className="text-sm text-white/40 text-center py-10 border border-dashed border-[#333] rounded-xl">
                    Nenhum envio ainda.
                  </p>
                )}
              </div>
            </div>
          </aside>
        </div>
      </div>
    </div>
  );
}
