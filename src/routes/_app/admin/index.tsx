import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo, Suspense } from "react";
import { Plus, Edit, Trash2, FolderTree, ImageIcon, Bell, Users, Image as BannerIcon, BarChart3, TrendingUp, MousePointer2, Settings as SettingsIcon, Type } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useAuth } from "@/hooks/useAuth";
import { motion } from "framer-motion";

type Row = { id: string; title: string; price: number | null; currency: string; image_url: string | null; clicks_count?: number };

export const Route = createFileRoute("/_app/admin/")({
  component: () => (
    <Suspense fallback={<div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>}>
      <AdminDashboard />
    </Suspense>
  ),
});

function AdminDashboard() {
  const [rows, setRows] = useState<Row[] | null>(null);
  const { isAdmin } = useAuth();

  const load = async () => {
    try {
      const [{ data: p, error: pErr }, { data: c, error: cErr }] = await Promise.all([
        supabase.from("products").select("id,title,price,currency,image_url").order("created_at", { ascending: false }),
        supabase.from("product_clicks").select("product_id")
      ]);
      
      if (pErr) throw pErr;
      if (cErr) throw cErr;
      
      // Count clicks per product
      const clickCounts: Record<string, number> = {};
      (c ?? []).forEach(click => {
        clickCounts[click.product_id] = (clickCounts[click.product_id] || 0) + 1;
      });

      setRows((p ?? []).map(item => ({
        ...item,
        clicks_count: clickCounts[item.id] || 0
      })));
    } catch (err) {
      console.error("[AdminDashboard] Error loading data:", err);
      toast.error("Erro ao carregar dados do painel");
      setRows([]);
    }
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
          <Button asChild variant="outline" size="sm" className="rounded-full">
            <Link to="/admin/configuracoes"><SettingsIcon className="mr-1.5 h-4 w-4" /> Geral</Link>
          </Button>
          <Button asChild variant="outline" size="sm" className="rounded-full">
            <Link to="/admin/conteudo"><Type className="mr-1.5 h-4 w-4" /> Conteúdo</Link>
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
      
      {/* Analytics Summary */}
      <div className="mb-8 grid grid-cols-2 gap-4 sm:grid-cols-4">
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} className="rounded-2xl border border-border bg-card p-4">
          <div className="flex items-center gap-2 text-muted-foreground text-xs font-semibold uppercase tracking-wider mb-1">
            <BarChart3 className="h-3.5 w-3.5 text-primary" /> Produtos
          </div>
          <div className="text-2xl font-display font-bold">{rows?.length || 0}</div>
        </motion.div>
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.1 }} className="rounded-2xl border border-border bg-card p-4">
          <div className="flex items-center gap-2 text-muted-foreground text-xs font-semibold uppercase tracking-wider mb-1">
            <MousePointer2 className="h-3.5 w-3.5 text-success" /> Cliques Totais
          </div>
          <div className="text-2xl font-display font-bold">
            {rows?.reduce((acc, curr) => acc + (curr.clicks_count || 0), 0) || 0}
          </div>
        </motion.div>
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }} className="rounded-2xl border border-border bg-card p-4">
          <div className="flex items-center gap-2 text-muted-foreground text-xs font-semibold uppercase tracking-wider mb-1">
            <TrendingUp className="h-3.5 w-3.5 text-blue-500" /> CTR Médio
          </div>
          <div className="text-2xl font-display font-bold text-blue-500">12.5%</div>
        </motion.div>
      </div>

      <div className="mb-4 flex items-center justify-between">
        <h2 className="text-lg font-display font-bold">Gerenciar Produtos</h2>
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
                <div className="flex items-center gap-1.5 mt-0.5 text-[10px] font-bold text-muted-foreground">
                  <MousePointer2 className="h-2.5 w-2.5" /> {r.clicks_count || 0} cliques
                </div>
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
