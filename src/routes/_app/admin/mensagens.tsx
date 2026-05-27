
import { createFileRoute, Link } from "@tanstack/react-router";
import { Suspense } from "react";
import { ArrowLeft, Megaphone, UserPlus, Send, Trash2, Bell } from "lucide-react";
import { useState, useEffect } from "react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { sendAdminNotification, deleteGlobalNotification } from "@/lib/server/notifications.functions";
import { supabase } from "@/integrations/supabase/client";

export const Route = createFileRoute("/_app/admin/mensagens")({
  component: () => (
    <Suspense fallback={<div className="p-8 text-center text-sm text-muted-foreground">Carregando...</div>}>
      <AdminMessagesPage />
    </Suspense>
  ),
});

function AdminMessagesPage() {
  const send = useServerFn(sendAdminNotification);
  const deleteGlobal = useServerFn(deleteGlobalNotification);
  
  const [target, setTarget] = useState<"all" | "user">("all");
  const [email, setEmail] = useState("");
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [link, setLink] = useState("");
  const [sending, setSending] = useState(false);
  
  const [globals, setGlobals] = useState<any[]>([]);
  const [loadingGlobals, setLoadingGlobals] = useState(true);

  const loadGlobals = async () => {
    setLoadingGlobals(true);
    const { data } = await supabase
      .from("notifications")
      .select("*")
      .is("user_id", null)
      .order("created_at", { ascending: false });
    setGlobals(data || []);
    setLoadingGlobals(false);
  };

  useEffect(() => { loadGlobals(); }, []);

  const onSend = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) { toast.error("Título é obrigatório"); return; }
    
    setSending(true);
    try {
      await send({ 
        data: { 
          title: title.trim(), 
          body: body.trim() || undefined, 
          target: target,
          userEmail: target === "user" ? email.trim() : undefined,
          link: link.trim() || undefined,
          type: "admin"
        } 
      });
      toast.success("Mensagem enviada com sucesso!");
      // Instant clear and reload
      setTitle("");
      setBody("");
      setLink("");
      setEmail("");
      loadGlobals();
    } catch (err: any) {
      toast.error(err.message || "Erro ao enviar mensagem");
    } finally {
      setSending(false);
    }
  };

  const onDeleteGlobal = async (id: string) => {
    if (!confirm("Remover esta mensagem global? ela sumirá para todos os usuários.")) return;
    try {
      await deleteGlobal({ data: { id } });
      toast.success("Removida");
      loadGlobals();
    } catch (err: any) {
      toast.error(err.message);
    }
  };

  return (
    <div className="px-4 py-6 max-w-2xl mx-auto">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon"><Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link></Button>
        <div>
          <h1 className="text-2xl font-display font-bold leading-none mb-1">Central de Mensagens</h1>
          <p className="text-sm text-muted-foreground">Envie comunicados globais ou mensagens diretas</p>
        </div>
      </div>

      <Tabs defaultValue="new" className="space-y-6">
        <TabsList className="grid w-full grid-cols-2 rounded-full h-11 p-1 bg-secondary">
          <TabsTrigger value="new" className="rounded-full data-[state=active]:bg-background data-[state=active]:shadow-sm">Nova Mensagem</TabsTrigger>
          <TabsTrigger value="history" className="rounded-full data-[state=active]:bg-background data-[state=active]:shadow-sm">Mensagens Globais</TabsTrigger>
        </TabsList>

        <TabsContent value="new" className="space-y-4">
          <form onSubmit={onSend} className="rounded-2xl border bg-card p-6 shadow-sm space-y-4">
            <div className="grid grid-cols-2 gap-2 p-1 bg-secondary rounded-xl">
              <button 
                type="button"
                onClick={() => setTarget("all")}
                className={`flex items-center justify-center gap-2 py-2 text-sm font-bold rounded-lg transition-all ${target === "all" ? "bg-background shadow-sm text-primary" : "text-muted-foreground"}`}
              >
                <Megaphone className="h-4 w-4" /> Global (Todos)
              </button>
              <button 
                type="button"
                onClick={() => setTarget("user")}
                className={`flex items-center justify-center gap-2 py-2 text-sm font-bold rounded-lg transition-all ${target === "user" ? "bg-background shadow-sm text-primary" : "text-muted-foreground"}`}
              >
                <UserPlus className="h-4 w-4" /> Específica
              </button>
            </div>

            {target === "user" && (
              <div className="space-y-2">
                <Label>E-mail do destinatário</Label>
                <Input 
                  placeholder="exemplo@email.com" 
                  value={email}
                  onChange={e => setEmail(e.target.value)}
                  required
                />
              </div>
            )}

            <div className="space-y-2">
              <Label>Título da Notificação</Label>
              <Input 
                placeholder="Ex: Nova atualização disponível!" 
                value={title}
                onChange={e => setTitle(e.target.value)}
                required
              />
            </div>

            <div className="space-y-2">
              <Label>Mensagem (Opcional)</Label>
              <Textarea 
                placeholder="Escreva os detalhes aqui..."
                rows={4}
                value={body}
                onChange={e => setBody(e.target.value)}
              />
            </div>

            <div className="space-y-2">
              <Label>Link de Ação (Opcional)</Label>
              <Input 
                placeholder="https://..." 
                value={link}
                onChange={e => setLink(e.target.value)}
              />
            </div>

            <Button type="submit" disabled={sending} className="w-full rounded-full h-11 font-bold">
              {sending ? "Enviando..." : (
                <>
                  <Send className="mr-2 h-4 w-4" /> 
                  {target === "all" ? "Disparar para TODOS" : "Enviar mensagem direta"}
                </>
              )}
            </Button>
          </form>
        </TabsContent>

        <TabsContent value="history" className="space-y-3">
          {loadingGlobals ? (
             <p className="text-center py-8 text-sm text-muted-foreground">Carregando...</p>
          ) : globals.length === 0 ? (
             <p className="text-center py-8 text-sm text-muted-foreground">Nenhuma mensagem global enviada ainda.</p>
          ) : (
            globals.map((g) => (
              <div key={g.id} className="rounded-2xl border bg-card p-4 space-y-2">
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <div className="h-8 w-8 rounded-full bg-primary/10 flex items-center justify-center">
                      <Bell className="h-4 w-4 text-primary" />
                    </div>
                    <span className="font-bold text-sm">{g.title}</span>
                  </div>
                  <Button variant="ghost" size="icon" className="h-8 w-8 text-destructive" onClick={() => onDeleteGlobal(g.id)}>
                    <Trash2 className="h-4 w-4" />
                  </Button>
                </div>
                {g.body && <p className="text-xs text-muted-foreground line-clamp-2">{g.body}</p>}
                <div className="flex items-center justify-between pt-2">
                   <span className="text-[10px] text-muted-foreground">{new Date(g.created_at).toLocaleString()}</span>
                   {g.link && <span className="text-[10px] text-primary font-bold truncate max-w-[150px]">{g.link}</span>}
                </div>
              </div>
            ))
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}
