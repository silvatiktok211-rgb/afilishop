import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { ArrowLeft, Plus, Trash2, ImageIcon, Video, Upload, Loader2, Pencil, X, ArrowUp, ArrowDown, Save } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { useAuth } from "@/hooks/useAuth";

type Banner = {
  id: string;
  type: string;
  media_url: string;
  title: string | null;
  subtitle: string | null;
  link_url: string | null;
  sort_order: number;
  is_active: boolean;
};

export const Route = createFileRoute("/_app/admin/banners")({
  component: BannersAdmin,
});

const ALLOWED = ["image/jpeg", "image/png", "image/webp", "image/gif", "video/mp4", "video/webm"];
const MAX_BYTES = 50 * 1024 * 1024;

const EMPTY_FORM = {
  type: "image" as "image" | "video",
  media_url: "",
  title: "",
  subtitle: "",
  link_url: "",
  sort_order: 0,
  is_active: true,
};

function BannersAdmin() {
  const { user, isAdmin } = useAuth();
  const [rows, setRows] = useState<Banner[] | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [form, setForm] = useState({ ...EMPTY_FORM });
  const [saving, setSaving] = useState(false);

  const load = async () => {
    try {
      const { data, error } = await supabase
        .from("banners")
        .select("*")
        .order("sort_order", { ascending: true });
      if (error) throw error;
      setRows((data as Banner[]) ?? []);
    } catch (err) {
      console.error("[BannersAdmin] Error loading:", err);
      toast.error("Erro ao carregar banners");
      setRows([]);
    }
  };
  useEffect(() => { load(); }, []);

  const resetForm = () => {
    setForm({ ...EMPTY_FORM });
    setEditingId(null);
    if (fileRef.current) fileRef.current.value = "";
  };

  const startEdit = (b: Banner) => {
    setEditingId(b.id);
    setForm({
      type: b.type === "video" ? "video" : "image",
      media_url: b.media_url ?? "",
      title: b.title ?? "",
      subtitle: b.subtitle ?? "",
      link_url: b.link_url ?? "",
      sort_order: b.sort_order ?? 0,
      is_active: b.is_active,
    });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const handleFile = async (file: File) => {
    if (!ALLOWED.includes(file.type)) {
      toast.error("Formato não suportado. Use JPG, PNG, WebP, GIF ou MP4.");
      return;
    }
    if (file.size > MAX_BYTES) {
      toast.error("Arquivo muito grande (máx. 50MB)");
      return;
    }
    setUploading(true);
    try {
      const ext = file.name.split(".").pop() || "bin";
      const path = `${user?.id ?? "anon"}/${Date.now()}-${Math.random().toString(36).slice(2)}.${ext}`;
      const { error } = await supabase.storage.from("banners").upload(path, file, {
        contentType: file.type,
        upsert: false,
        cacheControl: "31536000",
      });
      if (error) throw error;
      const { data: pub } = supabase.storage.from("banners").getPublicUrl(path);
      const type: "image" | "video" = file.type.startsWith("video/") ? "video" : "image";
      setForm((f) => ({ ...f, media_url: pub.publicUrl, type }));
      toast.success("Mídia enviada");
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha no upload");
    } finally {
      setUploading(false);
    }
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!form.media_url.trim() && !form.title.trim()) {
      toast.error("Envie uma mídia ou informe um título");
      return;
    }
    setSaving(true);
    const payload = {
      type: form.type,
      media_url: form.media_url.trim(),
      title: form.title.trim() || null,
      subtitle: form.subtitle.trim() || null,
      link_url: form.link_url.trim() || null,
      sort_order: Number(form.sort_order) || 0,
      is_active: form.is_active,
    };

    const { error } = editingId
      ? await supabase.from("banners").update(payload).eq("id", editingId)
      : await supabase.from("banners").insert({ ...payload, created_by: user?.id ?? null });

    setSaving(false);
    if (error) { toast.error(error.message); return; }
    toast.success(editingId ? "Banner atualizado!" : "Banner publicado com sucesso!");
    resetForm();
    load();
  };

  const toggleActive = async (b: Banner) => {
    const { error } = await supabase.from("banners").update({ is_active: !b.is_active }).eq("id", b.id);
    if (error) toast.error(error.message);
    else load();
  };

  const move = async (b: Banner, dir: -1 | 1) => {
    if (!rows) return;
    const i = rows.findIndex((r) => r.id === b.id);
    const j = i + dir;
    if (j < 0 || j >= rows.length) return;
    const other = rows[j];
    const [a, c] = [b.sort_order, other.sort_order];
    await Promise.all([
      supabase.from("banners").update({ sort_order: c }).eq("id", b.id),
      supabase.from("banners").update({ sort_order: a }).eq("id", other.id),
    ]);
    load();
  };

  const onDelete = async (id: string) => {
    if (!confirm("Remover este banner?")) return;
    const { error } = await supabase.from("banners").delete().eq("id", id);
    if (error) { toast.error(error.message); return; }
    toast.success("Banner removido");
    if (editingId === id) resetForm();
    load();
  };

  return (
    <div className="px-4 py-4 max-w-3xl mx-auto">
      <div className="mb-4 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon"><Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link></Button>
        <div>
          <h1 className="text-2xl font-display font-bold">Banner da Home</h1>
          <p className="text-xs text-muted-foreground">Imagem ou vídeo exibido acima das categorias</p>
        </div>
      </div>

      <form onSubmit={onSubmit} className="rounded-2xl border border-border bg-card p-4 space-y-3 mb-6">
        <div className="flex items-center justify-between">
          <p className="text-sm font-semibold">{editingId ? "Editando banner" : "Novo banner"}</p>
          {editingId && (
            <Button type="button" variant="ghost" size="sm" onClick={resetForm} className="gap-1 text-xs">
              <X className="h-3.5 w-3.5" /> Cancelar edição
            </Button>
          )}
        </div>

        {/* Pré-visualização com o tamanho real da home */}
        <div className="relative min-h-[220px] overflow-hidden rounded-[24px] bg-muted">
          {form.media_url ? (
            form.type === "video" ? (
              <video src={form.media_url} autoPlay muted loop playsInline className="absolute inset-0 h-full w-full object-cover" />
            ) : (
              <img src={form.media_url} alt="Pré-visualização" className="absolute inset-0 h-full w-full object-cover" />
            )
          ) : (
            <div className="absolute inset-0 bg-gradient-to-br from-[#FF7A1A] via-[#FF6A00] to-[#FF9A3D]" />
          )}
          {(form.title || form.subtitle) && (
            <div className="absolute inset-0 flex flex-col justify-end bg-gradient-to-t from-black/75 via-black/25 to-transparent p-5">
              {form.title && <h2 className="font-display text-[24px] font-black leading-tight text-white">{form.title}</h2>}
              {form.subtitle && <p className="mt-1 text-[13px] text-white/90 line-clamp-2">{form.subtitle}</p>}
            </div>
          )}
          <div className="min-h-[220px] w-full" />
        </div>

        <div>
          <Label>Mídia do banner</Label>
          <input
            ref={fileRef}
            type="file"
            accept="image/jpeg,image/png,image/webp,image/gif,video/mp4,video/webm"
            className="hidden"
            onChange={(e) => { const f = e.target.files?.[0]; if (f) handleFile(f); }}
          />
          <button
            type="button"
            onClick={() => fileRef.current?.click()}
            disabled={uploading}
            className="mt-1 flex w-full flex-col items-center justify-center gap-2 rounded-xl border-2 border-dashed border-border bg-background py-6 text-sm text-muted-foreground hover:bg-secondary/50 transition-colors disabled:opacity-50"
          >
            {uploading ? <Loader2 className="h-5 w-5 animate-spin" /> : <Upload className="h-5 w-5" />}
            <span>{uploading ? "Enviando..." : "Selecionar imagem ou vídeo"}</span>
            <span className="text-[10px]">JPG, PNG, WebP, GIF, MP4 · até 50MB · recomendado 1200×520</span>
          </button>
        </div>

        <div>
          <Label>Ou cole uma URL</Label>
          <Input
            value={form.media_url}
            onChange={(e) => setForm({ ...form, media_url: e.target.value })}
            placeholder="https://..."
            className="mt-1"
          />
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div>
            <Label>Tipo</Label>
            <select
              value={form.type}
              onChange={(e) => setForm({ ...form, type: e.target.value as "image" | "video" })}
              className="mt-1 w-full h-10 rounded-md border border-input bg-background px-3 text-sm"
            >
              <option value="image">Imagem</option>
              <option value="video">Vídeo</option>
            </select>
          </div>
          <div>
            <Label>Ordem</Label>
            <Input type="number" value={form.sort_order} onChange={(e) => setForm({ ...form, sort_order: Number(e.target.value) })} className="mt-1" />
          </div>
        </div>

        <div>
          <Label>Título</Label>
          <Input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="mt-1" />
        </div>
        <div>
          <Label>Subtítulo</Label>
          <Input value={form.subtitle} onChange={(e) => setForm({ ...form, subtitle: e.target.value })} className="mt-1" />
        </div>
        <div>
          <Label>Link de destino</Label>
          <Input value={form.link_url} onChange={(e) => setForm({ ...form, link_url: e.target.value })} placeholder="/planos ou https://..." className="mt-1" />
        </div>
        <div className="flex items-center gap-2">
          <Switch checked={form.is_active} onCheckedChange={(v) => setForm({ ...form, is_active: v })} />
          <Label>Ativo</Label>
        </div>
        <Button type="submit" disabled={saving || uploading} className="rounded-full">
          {editingId ? <><Save className="mr-1.5 h-4 w-4" /> Salvar alterações</> : <><Plus className="mr-1.5 h-4 w-4" /> Publicar banner</>}
        </Button>
      </form>

      {rows === null ? (
        <p className="text-sm text-muted-foreground">Carregando...</p>
      ) : rows.length === 0 ? (
        <p className="text-sm text-muted-foreground text-center py-8">Nenhum banner cadastrado.</p>
      ) : (
        <div className="space-y-2">
          {rows.map((b, i) => (
            <div key={b.id} className={`flex items-center gap-3 rounded-2xl border bg-card p-3 ${editingId === b.id ? "border-primary" : "border-border"}`}>
              <div className="h-14 w-20 shrink-0 overflow-hidden rounded-xl bg-muted flex items-center justify-center">
                {b.type === "video" ? (
                  b.media_url ? <video src={b.media_url} muted className="h-full w-full object-cover" /> : <Video className="h-5 w-5 text-muted-foreground" />
                ) : b.media_url ? (
                  <img src={b.media_url} alt="" className="h-full w-full object-cover" />
                ) : (
                  <ImageIcon className="h-5 w-5 text-muted-foreground" />
                )}
              </div>
              <div className="flex-1 min-w-0">
                <p className="line-clamp-1 text-sm font-medium">{b.title || "(sem título)"}</p>
                <p className="line-clamp-1 text-xs text-muted-foreground">#{b.sort_order} · {b.type} · {b.is_active ? "ativo" : "inativo"}</p>
              </div>
              <div className="flex flex-col">
                <button type="button" onClick={() => move(b, -1)} disabled={i === 0} className="p-0.5 disabled:opacity-30" aria-label="Subir"><ArrowUp className="h-3.5 w-3.5" /></button>
                <button type="button" onClick={() => move(b, 1)} disabled={i === rows.length - 1} className="p-0.5 disabled:opacity-30" aria-label="Descer"><ArrowDown className="h-3.5 w-3.5" /></button>
              </div>
              <Switch checked={b.is_active} onCheckedChange={() => toggleActive(b)} />
              <Button variant="ghost" size="icon" onClick={() => startEdit(b)} aria-label="Editar"><Pencil className="h-4 w-4" /></Button>
              {isAdmin && (
                <Button variant="ghost" size="icon" onClick={() => onDelete(b.id)}><Trash2 className="h-4 w-4 text-destructive" /></Button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
