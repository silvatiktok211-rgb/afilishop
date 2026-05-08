import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { Plus, Edit, Trash2, FolderTree, ImageIcon, Bell, Users, Image as BannerIcon } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useAuth } from "@/hooks/useAuth";

type Row = { id: string; title: string; price: number | null; currency: string; image_url: string | null };

export const Route = createFileRoute("/_app/admin/")({
  component: AdminDashboard,
});

function AdminDashboard() {
  const [rows, setRows] = useState<Row[] | null>(null);
  const { isAdmin } = useAuth();

  const load = async () => {
    const { data } = await supabase.from("products").select("id,title,price,currency,image_url").order("created_at", { ascending: false });
    setRows(data ?? []);
  };
  useEffect(() => { load(); }, []);

  const onDelete = async (id: string) => {
    if (!confirm("Remover este produto?")) return;
    const { error } = await supabase.from("products").delete().eq("id", id);
    if (error) { toast.error(error.message); return; }
    toast.success("Produto removido");
    load();
  };

  return (
    <div className="px-4 py-4">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-display font-bold">Painel Admin</h1>
        <div className="flex flex-wrap gap-2">
          <Button asChild variant="outline" size="sm" className="rounded-full">
            <Link to="/admin/categorias"><FolderTree className="mr-1.5 h-4 w-4" /> Categorias</Link>
          </Button>
          <Button asChild variant="outline" size="sm" className="rounded-full">
            <Link to="/admin/banners"><BannerIcon className="mr-1.5 h-4 w-4" /> Banners</Link>
          </Button>
          {isAdmin && (
            <>
              <Button asChild variant="outline" size="sm" className="rounded-full">
                <Link to="/admin/notificacoes"><Bell className="mr-1.5 h-4 w-4" /> Notificações</Link>
              </Button>
              <Button asChild variant="outline" size="sm" className="rounded-full">
                <Link to="/admin/usuarios"><Users className="mr-1.5 h-4 w-4" /> Usuários</Link>
              </Button>
            </>
          )}
          <Button asChild size="sm" className="rounded-full">
            <Link to="/admin/novo"><Plus className="mr-1.5 h-4 w-4" /> Novo produto</Link>
          </Button>
        </div>
      </div>

      {rows === null ? (
        <p className="text-sm text-muted-foreground">Carregando...</p>
      ) : rows.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-10 text-center">
          <p className="text-sm text-muted-foreground">Nenhum produto cadastrado.</p>
          <Button asChild className="mt-4 rounded-full"><Link to="/admin/novo">Adicionar primeiro produto</Link></Button>
        </div>
      ) : (
        <div className="space-y-2">
          {rows.map((r) => (
            <div key={r.id} className="flex items-center gap-3 rounded-2xl border border-border bg-card p-3">
              <div className="h-14 w-14 shrink-0 overflow-hidden rounded-xl bg-muted flex items-center justify-center">
                {r.image_url ? <img src={r.image_url} alt="" className="h-full w-full object-contain p-1" /> : <ImageIcon className="h-6 w-6 text-muted-foreground" />}
              </div>
              <div className="flex-1 min-w-0">
                <p className="line-clamp-1 text-sm font-medium">{r.title}</p>
                <p className="text-sm price-text">{formatPrice(r.price, r.currency)}</p>
              </div>
              <Button asChild variant="ghost" size="icon"><Link to="/admin/produto/$id" params={{ id: r.id }}><Edit className="h-4 w-4" /></Link></Button>
              {isAdmin && (
                <Button variant="ghost" size="icon" onClick={() => onDelete(r.id)}><Trash2 className="h-4 w-4 text-destructive" /></Button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
