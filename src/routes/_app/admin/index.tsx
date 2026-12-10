import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo, Suspense, useRef } from "react";
import { Plus, Edit, Trash2, FolderTree, ImageIcon, Bell, Users, Image as BannerIcon, BarChart3, TrendingUp, MousePointer2, Settings as SettingsIcon, Type, Megaphone, Link as LinkIcon, Sparkles, LogOut, Crown, Bot, Gift, ClipboardCheck } from "lucide-react";
import { Label } from "@/components/ui/label";
import { Input } from "@/components/ui/input";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useAuth } from "@/hooks/useAuth";
import { motion } from "framer-motion";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";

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
  const [slots, setSlots] = useState<any[] | null>(null);
  const [slotForm, setSlotForm] = useState({ slot_type: 'image' as 'image' | 'video', media_url: '', title: '', link_url: '', sort_order: 0 });
  const [savingSlot, setSavingSlot] = useState(false);
  const [uploadingSlot, setUploadingSlot] = useState(false);
  const [slotToDelete, setSlotToDelete] = useState<string | null>(null);
  const slotFileRef = useRef<HTMLInputElement>(null);
  const { isAdmin, signOut, user } = useAuth();

  const loadSlots = async () => {
    const { data } = await supabase.from('home_slots').select('*').order('sort_order', { ascending: true }).order('created_at', { ascending: false });
    setSlots(data || []);
  };

  const onAddSlot = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!slotForm.media_url) return;
    setSavingSlot(true);
    const { error } = await supabase.from('home_slots').insert(slotForm);
    setSavingSlot(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Slot adicionado");
    setSlotForm({ slot_type: 'image', media_url: '', title: '', link_url: '', sort_order: 0 });
    loadSlots();
  };

  const confirmDeleteSlot = async () => {
    if (!slotToDelete) return;
    const { error } = await supabase.from('home_slots').delete().eq('id', slotToDelete);
    if (error) toast.error(error.message);
    else { toast.success("Slot removido"); loadSlots(); }
    setSlotToDelete(null);
  };

  const handleSlotUpload = async (file: File) => {
    setUploadingSlot(true);
    try {
      const ext = file.name.split('.').pop();
      const path = `slots/${Date.now()}.${ext}`;
      const { error } = await supabase.storage.from('banners').upload(path, file);
      if (error) throw error;
      const { data: pub } = supabase.storage.from('banners').getPublicUrl(path);
      setSlotForm(f => ({ ...f, media_url: pub.publicUrl, slot_type: file.type.startsWith('video/') ? 'video' : 'image' }));
    } catch (e: any) { toast.error(e.message); }
    finally { setUploadingSlot(false); }
  };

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
    loadSlots();
    // Refresh less aggressively and only while the tab is visible: this screen
    // aggregates the whole clicks table and was hitting the database every 30s
    // even in background tabs.
    const interval = setInterval(() => {
      if (document.visibilityState !== "visible") return;
      load();
      loadSlots();
    }, 120000);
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
        <Link to="/admin/moderacao-ia" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Megaphone className="h-6 w-6" />
          </div>
          <p className="font-bold">Moderação IA</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Comentários e chat</p>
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
        <Link to="/admin/videos-metricas" hash="revisao" className="group p-4 rounded-2xl border-2 border-primary/20 bg-primary/5 hover:border-primary transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-3">
            <ClipboardCheck className="h-6 w-6" />
          </div>
          <p className="font-bold">Revisão de Vídeos</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Assistir · Decidir · Auditoria</p>
        </Link>
        <Link to="/admin/videos-metricas" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <BarChart3 className="h-6 w-6" />
          </div>
          <p className="font-bold">Métricas de Vídeos</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Meus vídeos</p>
        </Link>
        <Link to="/admin/conteudo" className="group p-4 rounded-2xl border bg-card hover:border-primary/50 transition-all shadow-sm">
          <div className="h-10 w-10 rounded-xl bg-orange-500/10 text-orange-500 flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Type className="h-6 w-6" />
          </div>
          <p className="font-bold">Conteúdo</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Textos e Alertas</p>
        </Link>
        <Link to="/admin/planos" className="group p-4 rounded-2xl border-2 border-yellow-300 bg-gradient-to-br from-yellow-50 to-orange-50 hover:border-yellow-500 transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-yellow-400 to-orange-500 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Crown className="h-6 w-6" />
          </div>
          <p className="font-bold">Planos Premium</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Solicitações e Slots</p>
        </Link>
        <Link to="/admin/integracoes/ml" className="group p-4 rounded-2xl border-2 border-yellow-400 bg-gradient-to-br from-yellow-100 to-amber-50 hover:border-yellow-600 transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-yellow-500 to-amber-500 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <LinkIcon className="h-6 w-6" />
          </div>
          <p className="font-bold">Mercado Livre</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Integração API</p>
        </Link>
        <Link to="/dashboard-vip" className="group p-4 rounded-2xl border-2 border-primary/30 bg-gradient-to-br from-primary/5 to-orange-50 hover:border-primary transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-primary to-orange-500 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <BarChart3 className="h-6 w-6" />
          </div>
          <p className="font-bold">Dashboard VIP</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Inteligência</p>
        </Link>
        <Link to="/admin/ai-strategy" className="group p-4 rounded-2xl border-2 border-purple-300 bg-gradient-to-br from-purple-50 to-indigo-50 hover:border-purple-500 transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-purple-500 to-indigo-600 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Bot className="h-6 w-6" />
          </div>
          <p className="font-bold">AI Strategy</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Gemini + Groq</p>
        </Link>
        <Link to="/admin/ia-diretora" className="group p-4 rounded-2xl border-2 border-violet-300 bg-gradient-to-br from-violet-50 to-fuchsia-50 hover:border-violet-500 transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-violet-500 to-fuchsia-600 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Bot className="h-6 w-6" />
          </div>
          <p className="font-bold">IA Diretora</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">SEO · Tendências · Moderação</p>
        </Link>

        <Link to="/admin/gifts" className="group p-4 rounded-2xl border-2 border-amber-300 bg-gradient-to-br from-amber-50 to-orange-50 hover:border-amber-500 transition-all shadow-md">
          <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-amber-400 to-orange-500 text-white flex items-center justify-center mb-3 group-hover:scale-110 transition-transform">
            <Gift className="h-6 w-6" />
          </div>
          <p className="font-bold">Presentes</p>
          <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-wider">Lives · Gifts</p>
        </Link>
      </div>
      
      {/* Home Slots Management */}
      <div className="mb-8 rounded-2xl border bg-card p-6">
        <h2 className="text-xl font-display font-bold mb-4 flex items-center gap-2">
          <ImageIcon className="h-5 w-5 text-primary" /> Slots da Área Amarela (Topo)
        </h2>
        <form onSubmit={onAddSlot} className="space-y-4 mb-6">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div className="space-y-2">
              <Label>Mídia (URL ou Upload)</Label>
              <Input value={slotForm.media_url} onChange={e => setSlotForm({...slotForm, media_url: e.target.value})} placeholder="URL da imagem ou vídeo..." />
              <input type="file" ref={slotFileRef} className="hidden" accept="image/*,video/*" onChange={e => e.target.files?.[0] && handleSlotUpload(e.target.files[0])} />
              <Button type="button" variant="outline" className="w-full rounded-xl" onClick={() => slotFileRef.current?.click()} disabled={uploadingSlot}>
                {uploadingSlot ? "Enviando..." : "Fazer Upload"}
              </Button>
            </div>
            <div className="space-y-2">
              <Label>Link de Destino (Opcional)</Label>
              <Input value={slotForm.link_url} onChange={e => setSlotForm({...slotForm, link_url: e.target.value})} placeholder="https://..." />
            </div>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div className="space-y-2">
              <Label>Título / Alt Text</Label>
              <Input value={slotForm.title} onChange={e => setSlotForm({...slotForm, title: e.target.value})} placeholder="Título do slot..." />
            </div>
            <div className="space-y-2">
              <Label>Tipo</Label>
              <select className="w-full h-10 rounded-xl border bg-background px-3" value={slotForm.slot_type} onChange={e => setSlotForm({...slotForm, slot_type: e.target.value as any})}>
                <option value="image">Imagem</option>
                <option value="video">Vídeo</option>
              </select>
            </div>
          </div>
          <Button type="submit" disabled={savingSlot || uploadingSlot || !slotForm.media_url} className="w-full rounded-full">Adicionar Slot Fixo</Button>
        </form>

        <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
          {slots?.map(s => (
            <div key={s.id} className="relative group rounded-xl overflow-hidden aspect-video bg-muted border">
              {s.slot_type === 'video' ? <video src={s.media_url} className="w-full h-full object-cover" /> : <img src={s.media_url} className="w-full h-full object-cover" />}
              <button
                onClick={() => setSlotToDelete(s.id)}
                aria-label="Remover slot"
                className="absolute top-2 right-2 h-8 w-8 bg-destructive text-white rounded-full flex items-center justify-center shadow-lg hover:scale-110 transition-transform"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))}
        </div>

        <AlertDialog open={!!slotToDelete} onOpenChange={(o) => !o && setSlotToDelete(null)}>
          <AlertDialogContent className="rounded-2xl">
            <AlertDialogHeader>
              <AlertDialogTitle>Deseja remover este conteúdo?</AlertDialogTitle>
              <AlertDialogDescription>
                O slot ficará vazio e disponível novamente. Esta ação não afeta os outros slots.
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter>
              <AlertDialogCancel>Cancelar</AlertDialogCancel>
              <AlertDialogAction onClick={confirmDeleteSlot} className="bg-destructive text-white hover:bg-destructive/90">
                Confirmar
              </AlertDialogAction>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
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
