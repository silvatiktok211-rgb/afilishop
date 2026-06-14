import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { listGiftsAdmin, upsertGift, deleteGift } from "@/lib/srv/lives.functions";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Loader2, ArrowLeft, Gift, Plus, Trash2, Upload, Save } from "lucide-react";
import { toast } from "sonner";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";

export const Route = createFileRoute("/_app/admin/gifts")({
  component: AdminGifts,
});

type GiftRow = {
  id?: string;
  name: string;
  emoji?: string | null;
  image_url?: string | null;
  video_url?: string | null;
  cost_points: number;
  sort_order: number;
  is_active: boolean;
};

const empty: GiftRow = { name: "", emoji: "🎁", image_url: "", video_url: "", cost_points: 0, sort_order: 0, is_active: true };

function AdminGifts() {
  const { isAdmin, loading: authLoading } = useAuth();
  const [items, setItems] = useState<GiftRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState<GiftRow>(empty);
  const [uploading, setUploading] = useState(false);
  const [uploadingImg, setUploadingImg] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const imgRef = useRef<HTMLInputElement>(null);
  const fnList = useServerFn(listGiftsAdmin);
  const fnUpsert = useServerFn(upsertGift);
  const fnDel = useServerFn(deleteGift);

  const refresh = async () => {
    try {
      const { gifts } = await fnList();
      setItems(gifts as GiftRow[]);
    } catch (e: any) {
      toast.error(e?.message || "Erro");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (!authLoading && isAdmin) refresh();
    else if (!authLoading) setLoading(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authLoading, isAdmin]);

  if (authLoading) {
    return <div className="p-10 flex justify-center"><Loader2 className="h-6 w-6 animate-spin" /></div>;
  }
  if (!isAdmin) {
    return <div className="p-10 text-center text-muted-foreground">Acesso restrito a administradores.</div>;
  }

  const onUploadVideo = async (file: File) => {
    const ext = (file.name.split(".").pop() || "").toLowerCase();
    const allowed = ["webm", "mp4", "mov", "m4v"];
    if (!allowed.includes(ext)) {
      return toast.error("Formato não suportado. Use .webm (transparente), .mp4 ou .mov");
    }
    if (file.size > 25 * 1024 * 1024) return toast.error("Máx 25MB");
    const dur = await new Promise<number>((resolve) => {
      const v = document.createElement("video");
      v.preload = "metadata";
      v.onloadedmetadata = () => resolve(v.duration);
      v.onerror = () => resolve(0);
      v.src = URL.createObjectURL(file);
    });
    if (dur > 10.5) return toast.error("Vídeo deve ter no máximo 10 segundos");
    setUploading(true);
    try {
      const path = `gift_${Date.now()}_${Math.random().toString(36).slice(2, 7)}.${ext}`;
      const contentType =
        file.type ||
        (ext === "webm"
          ? "video/webm"
          : ext === "mov"
            ? "video/quicktime"
            : "video/mp4");
      const { error } = await supabase.storage
        .from("gifts")
        .upload(path, file, { upsert: false, contentType });
      if (error) throw error;
      const { data } = supabase.storage.from("gifts").getPublicUrl(path);
      setEditing((e) => ({ ...e, video_url: data.publicUrl }));
      toast.success("Vídeo enviado");
    } catch (e: any) {
      toast.error(e?.message || "Falha no upload");
    } finally {
      setUploading(false);
    }
  };

  const onUploadImage = async (file: File) => {
    const ext = (file.name.split(".").pop() || "").toLowerCase();
    const allowed = ["png", "jpg", "jpeg", "webp", "gif"];
    if (!allowed.includes(ext)) {
      return toast.error("Use PNG, JPG, WEBP ou GIF");
    }
    if (file.size > 5 * 1024 * 1024) return toast.error("Máx 5MB");
    setUploadingImg(true);
    try {
      const path = `gift_img_${Date.now()}_${Math.random().toString(36).slice(2, 7)}.${ext}`;
      const contentType = file.type || (ext === "png" ? "image/png" : ext === "webp" ? "image/webp" : ext === "gif" ? "image/gif" : "image/jpeg");
      const { error } = await supabase.storage.from("gifts").upload(path, file, { upsert: false, contentType });
      if (error) throw error;
      const { data } = supabase.storage.from("gifts").getPublicUrl(path);
      setEditing((e) => ({ ...e, image_url: data.publicUrl }));
      toast.success("Imagem enviada");
    } catch (e: any) {
      toast.error(e?.message || "Falha no upload");
    } finally {
      setUploadingImg(false);
    }
  };

  const save = async () => {
    if (!editing.name.trim()) return toast.error("Nome obrigatório");
    try {
      await fnUpsert({ data: editing as any });
      toast.success("Salvo");
      setEditing(empty);
      refresh();
    } catch (e: any) {
      toast.error(e?.message || "Erro");
    }
  };

  const remove = async (id?: string) => {
    if (!id) return;
    if (!confirm("Remover este presente?")) return;
    try {
      await fnDel({ data: { id } });
      refresh();
    } catch (e: any) {
      toast.error(e?.message || "Erro");
    }
  };

  return (
    <div className="max-w-3xl mx-auto p-4 pb-24 space-y-6">
      <div className="flex items-center gap-3">
        <Link to="/admin" className="h-9 w-9 rounded-full bg-muted flex items-center justify-center">
          <ArrowLeft className="h-4 w-4" />
        </Link>
        <div className="flex items-center gap-2">
          <Gift className="h-5 w-5 text-amber-500" />
          <h1 className="text-xl font-black">Presentes das Lives</h1>
        </div>
      </div>

      <div className="rounded-2xl border bg-card p-4 space-y-3">
        <h2 className="font-bold flex items-center gap-2">
          {editing.id ? "Editar presente" : <><Plus className="h-4 w-4" /> Novo presente</>}
        </h2>
        <div className="grid grid-cols-2 gap-3">
          <div className="col-span-2">
            <Label className="text-xs">Nome</Label>
            <Input value={editing.name} onChange={(e) => setEditing({ ...editing, name: e.target.value })} />
          </div>
          <div>
            <Label className="text-xs">Emoji</Label>
            <Input value={editing.emoji || ""} onChange={(e) => setEditing({ ...editing, emoji: e.target.value })} maxLength={4} />
          </div>
          <div>
            <Label className="text-xs">Custo (pontos)</Label>
            <Input type="number" value={editing.cost_points} onChange={(e) => setEditing({ ...editing, cost_points: Number(e.target.value) || 0 })} />
          </div>
          <div>
            <Label className="text-xs">Ordem</Label>
            <Input type="number" value={editing.sort_order} onChange={(e) => setEditing({ ...editing, sort_order: Number(e.target.value) || 0 })} />
          </div>
          <div className="flex items-center gap-2 pt-5">
            <Switch checked={editing.is_active} onCheckedChange={(v) => setEditing({ ...editing, is_active: v })} />
            <Label className="text-xs">Ativo</Label>
          </div>
        </div>
        <div className="space-y-2">
          <Label className="text-xs">Capa do presente (imagem) — PNG/JPG/WEBP/GIF até 5MB</Label>
          <div className="flex items-center gap-2">
            <input ref={imgRef} type="file" accept="image/png,image/jpeg,image/webp,image/gif" className="hidden" onChange={(e) => e.target.files?.[0] && onUploadImage(e.target.files[0])} />
            <Button type="button" variant="outline" size="sm" onClick={() => imgRef.current?.click()} disabled={uploadingImg}>
              {uploadingImg ? <Loader2 className="h-4 w-4 animate-spin" /> : <Upload className="h-4 w-4 mr-1" />} Enviar capa
            </Button>
            {editing.image_url && (
              <img src={editing.image_url} alt="" className="h-16 w-16 rounded-md object-cover bg-muted" />
            )}
          </div>
          <Input
            placeholder="URL da imagem (opcional)"
            value={editing.image_url || ""}
            onChange={(e) => setEditing({ ...editing, image_url: e.target.value })}
          />
        </div>

        <div className="space-y-2">
          <Label className="text-xs">Vídeo do presente (opcional, ≤ 10s, até 25MB)</Label>
          <p className="text-[11px] text-muted-foreground">
            Aceita <strong>.webm</strong> (recomendado, fundo transparente), <strong>.mp4</strong> ou <strong>.mov</strong>. Vídeos do Canva geralmente são .mp4 — funcionam normalmente.
          </p>
          <div className="flex items-center gap-2">
            <input ref={fileRef} type="file" accept="video/webm,video/mp4,video/quicktime,.webm,.mp4,.mov,.m4v" className="hidden" onChange={(e) => e.target.files?.[0] && onUploadVideo(e.target.files[0])} />
            <Button type="button" variant="outline" size="sm" onClick={() => fileRef.current?.click()} disabled={uploading}>
              {uploading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Upload className="h-4 w-4 mr-1" />} Enviar vídeo
            </Button>
            {editing.video_url && (
              <video src={editing.video_url} className="h-16 w-16 rounded-md object-cover bg-black" muted />
            )}
          </div>
          <Input
            placeholder="URL do vídeo (opcional)"
            value={editing.video_url || ""}
            onChange={(e) => setEditing({ ...editing, video_url: e.target.value })}
          />
        </div>
        <div className="flex gap-2">
          <Button onClick={save}><Save className="h-4 w-4 mr-1" /> Salvar</Button>
          {editing.id && <Button variant="ghost" onClick={() => setEditing(empty)}>Cancelar</Button>}
        </div>
      </div>

      <div className="space-y-2">
        <h2 className="font-bold">Catálogo</h2>
        {loading ? (
          <Loader2 className="h-5 w-5 animate-spin" />
        ) : items.length === 0 ? (
          <p className="text-sm text-muted-foreground">Nenhum presente cadastrado.</p>
        ) : (
          items.map((g) => (
            <div key={g.id} className="flex items-center gap-3 rounded-xl border bg-card p-3">
              {g.image_url ? (
                <img src={g.image_url} alt="" className="h-12 w-12 rounded-md object-cover bg-muted" />
              ) : g.video_url ? (
                <video src={g.video_url} className="h-12 w-12 rounded-md object-cover bg-black" muted />
              ) : (
                <div className="h-12 w-12 rounded-md bg-amber-100 flex items-center justify-center text-2xl">{g.emoji || "🎁"}</div>
              )}
              <div className="flex-1 min-w-0">
                <p className="font-bold text-sm truncate">{g.name}</p>
                <p className="text-xs text-muted-foreground">{g.cost_points} pts · ordem {g.sort_order} {g.is_active ? "" : "· inativo"}</p>
              </div>
              <Button size="sm" variant="ghost" onClick={() => setEditing(g)}>Editar</Button>
              <Button size="sm" variant="ghost" onClick={() => remove(g.id)}>
                <Trash2 className="h-4 w-4 text-red-500" />
              </Button>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
