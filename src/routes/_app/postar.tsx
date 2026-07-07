import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useState, useEffect, useRef } from "react";
import { useAuth } from "@/hooks/useAuth";
import { useVip } from "@/hooks/useVip";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Crown, Upload, Film, Loader2, X, ArrowLeft, Play, Link2, ChevronRight } from "lucide-react";
import { toast } from "sonner";

export const Route = createFileRoute("/_app/postar")({
  component: PostarPage,
});

function PostarPage() {
  const { user, loading: authLoading } = useAuth();
  const { isVip, loading: vipLoading } = useVip();
  const navigate = useNavigate();
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [duration, setDuration] = useState<string>("0:00");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [hashtags, setHashtags] = useState("#afiliado #promoção #oferta #achadinhos");
  const [productPickerOpen, setProductPickerOpen] = useState(false);
  const [linkedProduct, setLinkedProduct] = useState<any>(null);
  const [myProducts, setMyProducts] = useState<any[]>([]);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!user) return;
    supabase
      .from("products")
      .select("id,title,price,image_url")
      .eq("created_by", user.id)
      .order("created_at", { ascending: false })
      .limit(30)
      .then(({ data }) => setMyProducts(data || []));
  }, [user]);

  if (authLoading || vipLoading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <Loader2 className="h-8 w-8 animate-spin text-primary" />
      </div>
    );
  }

  if (!user) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center gap-4 p-6 text-center">
        <Film className="h-16 w-16 text-primary" />
        <h2 className="text-xl font-bold">Entre para postar vídeos</h2>
        <Link to="/login" className="rounded-full bg-primary px-6 py-2 text-white font-semibold">
          Entrar
        </Link>
      </div>
    );
  }

  if (!isVip) {
    return (
      <div className="min-h-[70vh] flex flex-col items-center justify-center gap-4 p-6 text-center bg-gradient-to-b from-white to-orange-50">
        <div className="h-20 w-20 rounded-full bg-gradient-to-br from-orange-400 to-orange-600 flex items-center justify-center shadow-xl shadow-orange-500/40">
          <Crown className="h-10 w-10 text-white" />
        </div>
        <h2 className="text-2xl font-black tracking-tight">Função exclusiva VIP</h2>
        <p className="text-sm text-muted-foreground max-w-xs">
          Apenas usuários VIP podem postar vídeos e divulgar produtos no feed.
        </p>
        <Link
          to="/planos"
          className="rounded-full bg-gradient-to-r from-orange-500 to-orange-600 px-8 py-3 text-white font-bold shadow-lg shadow-orange-500/40 hover:scale-105 transition-transform"
        >
          Ver planos VIP
        </Link>
      </div>
    );
  }

  const onPick = (f: File | null) => {
    if (!f) return;
    if (!f.type.startsWith("video/")) return toast.error("Selecione um vídeo");
    if (f.size > 100 * 1024 * 1024) return toast.error("Máximo 100MB");
    setFile(f);
    const url = URL.createObjectURL(f);
    setPreview(url);

    // get duration
    const v = document.createElement("video");
    v.preload = "metadata";
    v.onloadedmetadata = () => {
      const s = Math.round(v.duration);
      setDuration(`${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`);
    };
    v.src = url;
  };

  const submit = async () => {
    if (!file || !user) return toast.error("Selecione um vídeo");
    setUploading(true);
    try {
      const ext = file.name.split(".").pop() || "mp4";
      const path = `${user.id}/${Date.now()}.${ext}`;
      setProgress(20);
      const { error: upErr } = await supabase.storage.from("videos").upload(path, file, {
        cacheControl: "3600",
        upsert: false,
      });
      if (upErr) throw upErr;
      setProgress(70);
      const { data: pub } = supabase.storage.from("videos").getPublicUrl(path);
      const fullDesc = [description.trim(), hashtags.trim()].filter(Boolean).join("\n\n");
      const { error: insErr } = await supabase.from("social_videos").insert({
        user_id: user.id,
        video_url: pub.publicUrl,
        description: fullDesc,
        product_title: linkedProduct?.title || title.trim() || null,
        product_image: linkedProduct?.image_url || null,
        product_price: linkedProduct?.price ? Number(linkedProduct.price) : null,
      });
      if (insErr) throw insErr;
      setProgress(100);
      toast.success("Vídeo publicado!");
      navigate({ to: "/videos" });
    } catch (e: any) {
      toast.error(e.message || "Erro ao publicar");
    } finally {
      setUploading(false);
    }
  };

  const fileSize = file ? `${(file.size / (1024 * 1024)).toFixed(1)}MB` : "";

  return (
    <div className="min-h-screen bg-white pb-32">
      {/* Top bar */}
      <div className="sticky top-0 z-30 bg-white/95 backdrop-blur-md border-b border-zinc-100">
        <div className="max-w-xl mx-auto px-4 h-14 flex items-center gap-3">
          <button
            onClick={() => navigate({ to: "/" })}
            className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-zinc-100"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <h1 className="text-lg font-bold flex-1">Postar</h1>
        </div>
        {/* Vídeo / Live segmented tabs */}
        <div className="max-w-xl mx-auto px-4 pb-3 flex gap-2">
          <button
            className="flex-1 h-10 rounded-full bg-primary text-white font-bold text-sm shadow-sm"
            aria-current="page"
          >
            Vídeo
          </button>
          <Link
            to="/lives"
            className="flex-1 h-10 rounded-full bg-zinc-100 text-zinc-700 font-bold text-sm flex items-center justify-center gap-1.5 hover:bg-zinc-200"
          >
            <span className="relative inline-flex h-2 w-2">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-red-500 opacity-70" />
              <span className="relative inline-flex h-2 w-2 rounded-full bg-red-500" />
            </span>
            Live
          </Link>
        </div>
      </div>


      <div className="max-w-xl mx-auto p-4 space-y-4">
        {/* Video area */}
        <div className="relative rounded-3xl border-2 border-dashed border-primary/40 bg-orange-50/40 p-3">
          {!preview ? (
            <button
              onClick={() => inputRef.current?.click()}
              className="w-full aspect-[4/5] rounded-2xl bg-white flex flex-col items-center justify-center gap-3 text-primary hover:bg-orange-50/60 transition"
            >
              <div className="h-16 w-16 rounded-full bg-primary/10 flex items-center justify-center">
                <Upload className="h-7 w-7" />
              </div>
              <p className="font-bold">Selecionar vídeo</p>
              <p className="text-xs text-muted-foreground">MP4 vertical · até 100MB</p>
            </button>
          ) : (
            <div className="relative">
              <video
                src={preview}
                controls
                className="w-full aspect-[4/5] rounded-2xl bg-black object-contain"
              />
              <button
                onClick={() => {
                  setFile(null);
                  setPreview(null);
                }}
                className="absolute top-2 right-2 h-8 w-8 rounded-full bg-black/60 text-white flex items-center justify-center"
              >
                <X className="h-4 w-4" />
              </button>
              <div className="absolute bottom-3 left-3 inline-flex items-center gap-1 rounded-full bg-black/60 text-white text-[11px] px-2 py-0.5 font-medium">
                <Play className="h-3 w-3 fill-white" /> {duration}
              </div>
              <div className="absolute bottom-3 right-3 rounded-full bg-black/60 text-white text-[11px] px-2 py-0.5 font-medium">
                {fileSize}
              </div>
            </div>
          )}

          {preview && (
            <button
              onClick={() => inputRef.current?.click()}
              className="mt-3 w-full h-11 rounded-full bg-primary text-white font-bold text-sm hover:bg-orange-600 active:scale-[0.98] transition"
            >
              Trocar vídeo
            </button>
          )}
        </div>

        <input
          ref={inputRef}
          type="file"
          accept="video/*"
          className="hidden"
          onChange={(e) => onPick(e.target.files?.[0] || null)}
        />

        {/* Title */}
        <div className="rounded-2xl border border-zinc-200 bg-white p-3">
          <label className="text-xs font-semibold text-zinc-500">
            Título <span className="text-zinc-400 font-normal">(opcional)</span>
          </label>
          <Input
            placeholder="Unboxing desse produto incrível 😍"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            className="border-0 px-0 h-9 mt-0.5 text-sm focus-visible:ring-0 shadow-none"
          />
        </div>

        {/* Description */}
        <div className="rounded-2xl border border-zinc-200 bg-white p-3">
          <label className="text-xs font-semibold text-zinc-500">Descrição</label>
          <Textarea
            placeholder="Produto de alta qualidade e com ótimo custo benefício! Super recomendo 🔥"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            rows={2}
            maxLength={500}
            className="border-0 px-0 mt-0.5 text-sm resize-none focus-visible:ring-0 shadow-none"
          />
        </div>

        {/* Hashtags */}
        <div className="rounded-2xl border border-zinc-200 bg-white p-3">
          <label className="text-xs font-semibold text-zinc-500">Hashtags</label>
          <Input
            value={hashtags}
            onChange={(e) => setHashtags(e.target.value)}
            className="border-0 px-0 h-9 mt-0.5 text-sm text-primary font-medium focus-visible:ring-0 shadow-none"
          />
        </div>

        {/* Linked product */}
        <button
          onClick={() => setProductPickerOpen((v) => !v)}
          className="w-full rounded-2xl border border-zinc-200 bg-white p-3 flex items-center gap-3 text-left hover:border-primary/40 transition"
        >
          <div className="h-12 w-12 shrink-0 rounded-xl bg-orange-50 overflow-hidden flex items-center justify-center">
            {linkedProduct?.image_url ? (
              <img src={linkedProduct.image_url} className="h-full w-full object-cover" />
            ) : (
              <Link2 className="h-5 w-5 text-primary" />
            )}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-xs font-semibold text-zinc-500">Vincular produto</p>
            {linkedProduct ? (
              <>
                <p className="text-sm font-medium truncate">{linkedProduct.title}</p>
                <p className="text-xs text-muted-foreground">
                  R$ {Number(linkedProduct.price || 0).toFixed(2)}
                </p>
              </>
            ) : (
              <p className="text-sm text-zinc-400">Selecione um dos seus produtos</p>
            )}
          </div>
          <span className="text-primary text-xs font-bold">
            {linkedProduct ? "Alterar" : <ChevronRight className="h-4 w-4" />}
          </span>
        </button>

        {productPickerOpen && (
          <div className="rounded-2xl border border-zinc-200 bg-white p-2 max-h-72 overflow-y-auto space-y-1 animate-fade-in">
            {myProducts.length === 0 && (
              <p className="text-xs text-center text-muted-foreground p-4">
                Nenhum produto cadastrado.
              </p>
            )}
            {myProducts.map((p) => (
              <button
                key={p.id}
                onClick={() => {
                  setLinkedProduct(p);
                  setProductPickerOpen(false);
                }}
                className="w-full flex items-center gap-3 p-2 rounded-xl hover:bg-orange-50 transition text-left"
              >
                <div className="h-10 w-10 rounded-lg bg-zinc-100 overflow-hidden shrink-0">
                  {p.image_url && <img src={p.image_url} className="h-full w-full object-cover" />}
                </div>
                <div className="flex-1 min-w-0">
                  <p className="text-sm font-medium truncate">{p.title}</p>
                  <p className="text-xs text-primary font-bold">
                    R$ {Number(p.price || 0).toFixed(2)}
                  </p>
                </div>
              </button>
            ))}
          </div>
        )}
      </div>

      {/* Sticky publish */}
      <div className="fixed bottom-0 left-0 right-0 z-30 bg-white/95 backdrop-blur-md border-t border-zinc-100 pb-[env(safe-area-inset-bottom)]">
        <div className="max-w-xl mx-auto p-4 space-y-2">
          <Button
            onClick={submit}
            disabled={!file || uploading}
            className="w-full h-12 text-base font-bold rounded-full bg-primary hover:bg-orange-600 shadow-lg shadow-orange-500/30"
          >
            {uploading ? (
              <>
                <Loader2 className="h-5 w-5 animate-spin mr-2" /> Publicando... {progress}%
              </>
            ) : (
              "Publicar vídeo"
            )}
          </Button>
          <p className="text-[11px] text-center text-muted-foreground">
            Seu vídeo ficará visível para todos
          </p>
        </div>
      </div>
    </div>
  );
}
