import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo, Suspense } from "react";
import { Plus, Edit, Trash2, FolderTree, ImageIcon, Bell, Users, Image as BannerIcon, BarChart3, TrendingUp, MousePointer2, Settings as SettingsIcon, Type, Megaphone, Link as LinkIcon, Sparkles, LogOut } from "lucide-react";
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
  const { isAdmin, signOut } = useAuth();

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
  useEffect(() => { 
    load();
    const interval = setInterval(load, 30000); // Auto refresh every 30s
    return () => clearInterval(interval);
  }, []);

  const onDelete = async (id: string) => {
    if (!confirm("Remover este produto?")) return;
    const { error } = await supabase.from("products").delete().eq("id", id);
    if (error) { toast.error(error.message); return; }
    toast.success("Produto removido");
    load();
  };

  return (
    <div className="px-4 py-6 max-w-6xl mx-auto">
      <div className="mb-8 flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-display font-black tracking-tight">Painel de Controle</h1>
          <p className="text-sm text-muted-foreground font-medium">Gestão centralizada da plataforma AfiliShop</p>
        </div>
        <div className="flex gap-2">
          <Button 
            variant="outline" 
            size="lg" 
            className="rounded-2xl border-red-200 text-red-600 hover:bg-red-50 hover:text-red-700 font-bold px-6 h-14"
            onClick={() => signOut()}
          >
            <LogOut className="mr-2 h-5 w-5" /> Sair
          </Button>
          <Button asChild size="lg" className="rounded-2xl shadow-lg shadow-primary/25 font-bold px-6 h-14 bg-primary hover:bg-orange-600 border-none">
            <Link to="/admin/novo"><Sparkles className="mr-2 h-5 w-5" /> Novo via Link</Link>
          </Button>
        </div>
      </div>

      {/* Primary Navigation Grid */}
      <div className="grid grid-cols-2 md:grid-cols-4 lg:grid-cols-7 gap-4 mb-8">
        <Link to="/admin/novo" className="group p-4 rounded-2xl border-2 border-primary/20 bg-primary/5 hover:border-primary transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Sparkles className="h-6 w-6" />
          </div>
          <p className="font-bold">Novo Produto</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Link Inteligente</p>
        </Link>
        <Link to="/admin/categorias" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-green-500/10 text-green-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <FolderTree className="h-6 w-6" />
          </div>
          <p className="font-bold">Categorias</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Organização</p>
        </Link>
        <Link to="/admin/usuarios" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-blue-500/10 text-blue-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Users className="h-6 w-6" />
          </div>
          <p className="font-bold">Usuários</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Gestão e Bans</p>
        </Link>
        <Link to="/admin/mensagens" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-orange-500/10 text-orange-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Megaphone className="h-6 w-6" />
          </div>
          <p className="font-bold">Mensagens</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Push e Globais</p>
        </Link>
        <Link to="/admin/configuracoes" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <SettingsIcon className="h-6 w-6" />
          </div>
          <p className="font-bold">Geral</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Links e Logo</p>
        </Link>
        <Link to="/admin/banners" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-purple-500/10 text-purple-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <BannerIcon className="h-6 w-6" />
          </div>
          <p className="font-bold">Banners</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Home Rotativa</p>
        </Link>
        <Link to="/admin/conteudo" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-orange-500/10 text-orange-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Type className="h-6 w-6" />
          </div>
          <p className="font-bold">Conteúdo</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Textos e Alertas</p>
        </Link>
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
          <div className="text-2xl font-display font-bold text-blue-500">
            {rows && rows.length > 0 ? (
              ((rows.reduce((acc, curr) => acc + (curr.clicks_count || 0), 0) / (rows.length * 100)) * 100).toFixed(1)
            ) : "0"}%
          </div>
        </motion.div>
      </div>

      <div className="mb-4 flex items-center justify-between">
        <h2 className="text-lg font-display font-bold">Gerenciar Produtos</h2>
      </div>

      {rows === null ? (
        <div className="flex flex-col items-center justify-center py-12 space-y-4">
          <div className="h-8 w-8 border-4 border-primary border-t-transparent animate-spin rounded-full" />
          <p className="text-sm text-muted-foreground font-medium">Sincronizando com o banco de dados...</p>
        </div>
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
