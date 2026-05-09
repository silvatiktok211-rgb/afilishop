import { createFileRoute } from "@tanstack/react-router";
import { useState, useMemo, Suspense } from "react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { Checkbox } from "@/components/ui/checkbox";
import { Search, User, Users, CheckSquare } from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { sendAdminNotification, listUsersWithRoles } from "@/server/notifications.functions";

export const Route = createFileRoute("/_app/admin/notificacoes")({
  component: () => (
    <Suspense fallback={<div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>}>
      <AdminNotifPage />
    </Suspense>
  ),
});

function AdminNotifPage() {
  const send = useServerFn(sendAdminNotification);
  const { data: usersData, isLoading: usersLoading } = useQuery({ 
    queryKey: ["admin_users"], 
    queryFn: () => listUsersWithRoles(),
    staleTime: 60 * 1000,
  });
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [target, setTarget] = useState<"all" | "user" | "multiple">("all");
  const [email, setEmail] = useState("");
  const [selectedUserIds, setSelectedUserIds] = useState<string[]>([]);
  const [link, setLink] = useState("");
  const [searchTerm, setSearchTerm] = useState("");
  const [type, setType] = useState<"admin" | "promo" | "new_product" | "price_reduction" | "abandoned_cart" | "favorite_discount">("admin");
  const [loading, setLoading] = useState(false);

  const filteredUsers = useMemo(() => {
    if (!usersData?.users) return [];
    const term = searchTerm.toLowerCase();
    return usersData.users.filter((u: any) => 
      (u.display_name?.toLowerCase().includes(term)) || 
      (u.email?.toLowerCase().includes(term))
    );
  }, [usersData, searchTerm]);

  const toggleUser = (id: string) => {
    setSelectedUserIds(prev => 
      prev.includes(id) ? prev.filter(i => i !== id) : [...prev, id]
    );
  };

  const selectAllFiltered = () => {
    const allIds = filteredUsers.map((u: any) => u.id);
    setSelectedUserIds(allIds);
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    setLoading(true);
    try {
      await send({ data: { 
        title, 
        body: body || undefined, 
        target, 
        userEmail: target === "user" ? email : undefined, 
        userIds: target === "multiple" ? selectedUserIds : undefined,
        type,
        link: link || undefined
      } });
      toast.success("Notificação enviada");
      setTitle(""); setBody(""); setEmail(""); setSelectedUserIds([]); setLink("");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Falha ao enviar");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="px-4 py-4 max-w-xl mx-auto">
      <h1 className="text-2xl font-display font-bold mb-4">Enviar notificação</h1>
      <form onSubmit={submit} className="space-y-4">
        <div>
          <Label>Tipo</Label>
          <div className="mt-1 flex gap-2">
            {(["admin", "promo", "new_product", "price_reduction", "abandoned_cart", "favorite_discount"] as const).map((t) => (
              <button
                type="button"
                key={t}
                onClick={() => setType(t)}
                className={`rounded-full px-3 py-1.5 text-xs font-semibold border transition-colors ${type === t ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}
              >
                {t === "admin" ? "Aviso" : 
                 t === "promo" ? "Promoção" : 
                 t === "new_product" ? "Novo produto" :
                 t === "price_reduction" ? "Preço reduzido" :
                 t === "abandoned_cart" ? "Carrinho" : "Favorito"}
              </button>
            ))}
          </div>
        </div>

        <div>
          <Label>Destino</Label>
          <div className="mt-1 flex flex-wrap gap-2">
            <button 
              type="button" 
              onClick={() => setTarget("all")} 
              className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold border transition-all ${target === "all" ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}
            >
              <Users className="h-3.5 w-3.5" /> Enviar para Todos
            </button>
            <button 
              type="button" 
              onClick={() => setTarget("user")} 
              className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold border transition-all ${target === "user" ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}
            >
              <User className="h-3.5 w-3.5" /> Usuário específico
            </button>
            <button 
              type="button" 
              onClick={() => setTarget("multiple")} 
              className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold border transition-all ${target === "multiple" ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}
            >
              <CheckSquare className="h-3.5 w-3.5" /> Selecionar Múltiplos
            </button>
          </div>
        </div>

        {target === "multiple" && (
          <div className="space-y-3 border rounded-xl p-4 bg-card/50">
            <div className="flex items-center gap-2 justify-between">
              <div className="relative flex-1">
                <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground" />
                <Input 
                  placeholder="Buscar por nome ou email..." 
                  value={searchTerm}
                  onChange={(e) => setSearchTerm(e.target.value)}
                  className="pl-9 h-9 rounded-full bg-background"
                />
              </div>
              <Button 
                type="button" 
                variant="outline" 
                size="sm" 
                onClick={selectAllFiltered}
                className="rounded-full text-xs h-9"
              >
                Marcar Filtro ({filteredUsers.length})
              </Button>
            </div>
            
            <div className="max-h-60 overflow-y-auto space-y-1 pr-1 custom-scrollbar">
              {usersLoading ? (
                <div className="py-10 text-center">
                  <div className="h-5 w-5 border-2 border-primary border-t-transparent animate-spin rounded-full mx-auto mb-2" />
                  <p className="text-xs text-muted-foreground">Carregando usuários...</p>
                </div>
              ) : filteredUsers.map((u: any) => {
                const isSelected = selectedUserIds.includes(u.id);
                return (
                  <div 
                    key={u.id} 
                    className="flex items-center justify-between p-2 hover:bg-muted/50 rounded-lg cursor-pointer transition-colors"
                    onClick={(e) => {
                      e.preventDefault();
                      toggleUser(u.id);
                    }}
                  >
                    <div className="flex items-center gap-3">
                      <div className={`h-4 w-4 rounded border flex items-center justify-center transition-colors ${isSelected ? "bg-primary border-primary" : "border-input"}`}>
                        {isSelected && <div className="h-2 w-2 bg-primary-foreground rounded-full" />}
                      </div>
                      <Avatar className="h-8 w-8 border">
                        <AvatarFallback className="text-[10px] bg-primary/10 text-primary">
                          {u.display_name?.slice(0, 2).toUpperCase() || "U"}
                        </AvatarFallback>
                      </Avatar>
                      <div className="flex flex-col">
                        <span className="text-sm font-medium leading-none">{u.display_name || "Sem nome"}</span>
                        <span className="text-[10px] text-muted-foreground">{u.email || "Sem email"}</span>
                      </div>
                    </div>
                  </div>
                );
              })}
              {!usersLoading && filteredUsers.length === 0 && (
                <div className="py-6 text-center text-muted-foreground text-sm">
                  Nenhum usuário encontrado
                </div>
              )}
            </div>
            <div className="text-[10px] text-muted-foreground font-medium uppercase tracking-wider px-1">
              {selectedUserIds.length} selecionado(s)
            </div>
          </div>
        )}

        {target === "user" && (
          <div>
            <Label htmlFor="email">Email do destinatário</Label>
            <Input id="email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          </div>
        )}

        <div>
          <Label htmlFor="title">Título</Label>
          <Input id="title" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={120} required />
        </div>

        <div>
          <Label htmlFor="link">Link de destino (Opcional)</Label>
          <Input id="link" value={link} onChange={(e) => setLink(e.target.value)} placeholder="https://..." />
        </div>

        <div>
          <Label htmlFor="body">Mensagem</Label>
          <Textarea id="body" value={body} onChange={(e) => setBody(e.target.value)} maxLength={500} rows={4} />
        </div>

        <Button type="submit" disabled={loading} className="w-full rounded-full">
          {loading ? "Enviando..." : "Enviar notificação"}
        </Button>
      </form>
    </div>
  );
}
