import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useState, useRef } from "react";
import { useAuth } from "@/hooks/useAuth";
import { useVip } from "@/hooks/useVip";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Crown, Upload, Film, Loader2, X } from "lucide-react";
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
  const [description, setDescription] = useState("");
  const [productTitle, setProductTitle] = useState("");
  const [productImage, setProductImage] = useState("");
  const [productPrice, setProductPrice] = useState("");
  const [productUrl, setProductUrl] = useState("");
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);

  if (authLoading || vipLoading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <Loader2 className="h-8 w-8 animate-spin text-orange-500" />
      </div>
    );
  }

  if (!user) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center gap-4 p-6 text-center">
        <Film className="h-16 w-16 text-orange-500" />
        <h2 className="text-xl font-bold">Entre para postar vídeos</h2>
        <Link to="/login" className="rounded-full bg-orange-500 px-6 py-2 text-white font-semibold">
          Entrar
        </Link>
      </div>
    );
  }

  if (!isVip) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center gap-4 p-6 text-center bg-gradient-to-b from-white to-orange-50">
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
    setPreview(URL.createObjectURL(f));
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
      const { error: insErr } = await supabase.from("social_videos").insert({
        user_id: user.id,
        video_url: pub.publicUrl,
        description: description.trim(),
        product_title: productTitle.trim() || null,
        product_image: productImage.trim() || null,
        product_price: productPrice ? Number(productPrice) : null,
        product_external_url: productUrl.trim() || null,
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

  return (
    <div className="max-w-xl mx-auto p-4 pb-24 space-y-5">
      <div className="flex items-center gap-2">
        <div className="h-9 w-9 rounded-xl bg-gradient-to-br from-orange-500 to-orange-600 flex items-center justify-center">
          <Film className="h-5 w-5 text-white" />
        </div>
        <h1 className="text-2xl font-black">Postar Vídeo</h1>
      </div>

      <Link
        to="/lives"
        className="group relative flex items-center gap-3 rounded-2xl border border-amber-300 bg-gradient-to-r from-amber-50 via-yellow-50 to-orange-50 p-3 overflow-hidden"
      >
        <div className="h-11 w-11 rounded-xl bg-gradient-to-br from-amber-400 to-orange-500 flex items-center justify-center shadow-lg shadow-amber-400/40">
          <span className="relative inline-flex h-2 w-2">
            <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-white opacity-80" />
            <span className="relative inline-flex h-2 w-2 rounded-full bg-white" />
          </span>
        </div>
        <div className="flex-1 min-w-0">
          <p className="font-black text-sm flex items-center gap-1.5">
            Iniciar Live
            <span className="text-[9px] uppercase tracking-wider font-bold bg-amber-500 text-white px-1.5 py-0.5 rounded">
              Em breve
            </span>
          </p>
          <p className="text-[11px] text-muted-foreground">
            Transmita ao vivo (requer 500 seguidores)
          </p>
        </div>
        <span className="text-amber-600 font-bold text-lg">→</span>
      </Link>


      {!preview ? (
        <button
          onClick={() => inputRef.current?.click()}
          className="w-full aspect-[9/14] rounded-3xl border-2 border-dashed border-orange-300 bg-orange-50/50 flex flex-col items-center justify-center gap-3 text-orange-600 hover:bg-orange-50"
        >
          <Upload className="h-10 w-10" />
          <p className="font-bold">Selecionar vídeo</p>
          <p className="text-xs text-muted-foreground">MP4 vertical · até 100MB</p>
        </button>
      ) : (
        <div className="relative">
          <video src={preview} controls className="w-full aspect-[9/14] rounded-3xl bg-black object-contain" />
          <button
            onClick={() => {
              setFile(null);
              setPreview(null);
            }}
            className="absolute top-2 right-2 h-8 w-8 rounded-full bg-black/60 text-white flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      <input
        ref={inputRef}
        type="file"
        accept="video/*"
        className="hidden"
        onChange={(e) => onPick(e.target.files?.[0] || null)}
      />

      <Textarea
        placeholder="Descrição do vídeo..."
        value={description}
        onChange={(e) => setDescription(e.target.value)}
        rows={3}
        maxLength={500}
      />

      <div className="rounded-2xl border border-orange-100 bg-orange-50/40 p-4 space-y-3">
        <h3 className="font-bold text-sm flex items-center gap-2">
          <span className="h-2 w-2 rounded-full bg-orange-500" /> Produto vinculado (opcional)
        </h3>
        <Input
          placeholder="Nome do produto"
          value={productTitle}
          onChange={(e) => setProductTitle(e.target.value)}
        />
        <Input
          placeholder="URL da imagem do produto"
          value={productImage}
          onChange={(e) => setProductImage(e.target.value)}
        />
        <div className="grid grid-cols-2 gap-2">
          <Input
            type="number"
            step="0.01"
            placeholder="Preço (R$)"
            value={productPrice}
            onChange={(e) => setProductPrice(e.target.value)}
          />
          <Input
            placeholder="Link de afiliado"
            value={productUrl}
            onChange={(e) => setProductUrl(e.target.value)}
          />
        </div>
      </div>

      <Button
        onClick={submit}
        disabled={!file || uploading}
        className="w-full h-12 text-base font-bold bg-gradient-to-r from-orange-500 to-orange-600 hover:opacity-90"
      >
        {uploading ? (
          <>
            <Loader2 className="h-5 w-5 animate-spin mr-2" /> Publicando... {progress}%
          </>
        ) : (
          "Publicar vídeo"
        )}
      </Button>
    </div>
  );
}
