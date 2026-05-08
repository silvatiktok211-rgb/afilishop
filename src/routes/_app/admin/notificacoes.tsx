import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { sendAdminNotification } from "@/server/notifications.functions";

export const Route = createFileRoute("/_app/admin/notificacoes")({
  component: AdminNotifPage,
});

function AdminNotifPage() {
  const send = useServerFn(sendAdminNotification);
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");
  const [target, setTarget] = useState<"all" | "user">("all");
  const [email, setEmail] = useState("");
  const [type, setType] = useState<"admin" | "promo" | "new_product" | "price_reduction" | "abandoned_cart" | "favorite_discount">("admin");
  const [loading, setLoading] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    setLoading(true);
    try {
      await send({ data: { title, body: body || undefined, target, userEmail: target === "user" ? email : undefined, type } });
      toast.success("Notificação enviada");
      setTitle(""); setBody(""); setEmail("");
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
          <div className="mt-1 flex gap-2">
            <button type="button" onClick={() => setTarget("all")} className={`rounded-full px-3 py-1.5 text-xs font-semibold border ${target === "all" ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}>Todos</button>
            <button type="button" onClick={() => setTarget("user")} className={`rounded-full px-3 py-1.5 text-xs font-semibold border ${target === "user" ? "bg-primary text-primary-foreground border-primary" : "border-border bg-card"}`}>Usuário específico</button>
          </div>
        </div>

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
