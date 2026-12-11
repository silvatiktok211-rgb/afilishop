import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import {
  ArrowLeft,
  ChevronRight,
  CircleHelp,
  FileText,
  Film,
  Globe2,
  Hash,
  Loader2,
  MessageSquare,
  Play,
  Radio,
  Rocket,
  Share2,
  ShoppingBag,
  Trash2,
  Type,
  Upload,
  Video,
  X,
} from "lucide-react";
import { toast } from "sonner";
import { useAuth } from "@/hooks/useAuth";
import { useVip } from "@/hooks/useVip";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Switch } from "@/components/ui/switch";
import { useServerFn } from "@tanstack/react-start";
import { checkVideoBeforePublish } from "@/lib/srv/ai-moderation.functions";
import { indexVideoForSearch } from "@/lib/srv/video-search.functions";

/** Grabs up to three small JPEG frames so a violation in the middle/end is not missed. */
async function captureFrames(src: string): Promise<string[]> {
  const video = document.createElement("video");
  video.muted = true;
  video.playsInline = true;
  video.preload = "auto";
  video.src = src;
  try {
    await new Promise<void>((resolve, reject) => {
      const timer = window.setTimeout(() => reject(new Error("metadata timeout")), 8000);
      video.onloadedmetadata = () => { window.clearTimeout(timer); resolve(); };
      video.onerror = () => { window.clearTimeout(timer); reject(new Error("video error")); };
    });
    const duration = Number.isFinite(video.duration) ? video.duration : 2;
    const times = [...new Set([0.2, duration / 2, Math.max(0.2, duration - 0.5)].map((time) => time.toFixed(2)))].map(Number);
    const frames: string[] = [];
    for (const time of times) {
      await new Promise<void>((resolve) => {
        const timer = window.setTimeout(resolve, 4000);
        video.onseeked = () => { window.clearTimeout(timer); resolve(); };
        video.currentTime = time;
      });
      const scale = Math.min(1, 512 / Math.max(video.videoWidth, video.videoHeight));
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(video.videoWidth * scale));
      canvas.height = Math.max(1, Math.round(video.videoHeight * scale));
      canvas.getContext("2d")?.drawImage(video, 0, 0, canvas.width, canvas.height);
      const frame = canvas.toDataURL("image/jpeg", 0.7);
      if (frame.length > 100) frames.push(frame);
    }
    return frames;
  } catch {
    return [];
  } finally {
    video.removeAttribute("src");
  }
}

export const Route = createFileRoute("/_app/postar")({
  component: PostarPage,
  head: () => ({
    meta: [
      { title: "Criar publicação | AfiliShop" },
      { name: "description", content: "Crie uma publicação em vídeo para compartilhar produtos na AfiliShop." },
      { property: "og:title", content: "Criar publicação | AfiliShop" },
      { property: "og:description", content: "Compartilhe um vídeo e conecte produtos da AfiliShop." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
});

type Product = {
  id: string;
  title: string;
  price: number | string | null;
  image_url: string | null;
  /** "catalog" = produto próprio na AfiliShop, "vip" = slot de afiliado VIP do usuário */
  source: "catalog" | "vip";
  affiliate_url: string | null;
};


type FieldRowProps = {
  icon: React.ElementType;
  label: string;
  hint?: string;
  children?: React.ReactNode;
  onClick?: () => void;
};

function FieldRow({ icon: Icon, label, hint, children, onClick }: FieldRowProps) {
  const content = (
    <>
      <span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-primary/10 text-primary">
        <Icon className="h-5 w-5" strokeWidth={2.1} />
      </span>
      <span className="min-w-0 flex-1 text-left">
        <span className="block text-sm font-semibold text-foreground">{label}</span>
        {hint && <span className="block truncate text-sm text-muted-foreground">{hint}</span>}
        {children}
      </span>
      {onClick && <ChevronRight className="h-5 w-5 shrink-0 text-muted-foreground" />}
    </>
  );

  if (onClick) {
    return (
      <Button
        type="button"
        variant="ghost"
        onClick={onClick}
        className="h-auto w-full justify-start gap-3 rounded-xl border border-border bg-card px-3 py-2.5 text-left hover:border-primary/40 hover:bg-accent"
      >
        {content}
      </Button>
    );
  }

  return <div className="flex items-start gap-3 rounded-xl border border-border bg-card px-3 py-2.5">{content}</div>;
}

function PostarPage() {
  const { user, loading: authLoading } = useAuth();
  const { isVip, loading: vipLoading } = useVip();
  const navigate = useNavigate();
  const checkVideo = useServerFn(checkVideoBeforePublish);
  const inputRef = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [duration, setDuration] = useState("0:00");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [hashtags, setHashtags] = useState("#promoção #achadinhos #ofertas");
  const [productPickerOpen, setProductPickerOpen] = useState(false);
  const [linkedProduct, setLinkedProduct] = useState<Product | null>(null);
  const [myProducts, setMyProducts] = useState<Product[]>([]);
  const [allowComments, setAllowComments] = useState(true);
  const [allowShares, setAllowShares] = useState(true);
  const [showLikes, setShowLikes] = useState(true);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);

  useEffect(() => {
    if (!user) return;
    // Somente produtos do próprio usuário: catálogo criado por ele + slots VIP dele.
    void (async () => {
      const [catalog, vip] = await Promise.all([
        supabase
          .from("products")
          .select("id,title,price,image_url,affiliate_url")
          .eq("created_by", user.id)
          .order("created_at", { ascending: false })
          .limit(30),
        supabase
          .from("ml_products")
          .select("id,title,current_price,thumbnail,affiliate_link")
          .eq("user_id", user.id)
          .order("created_at", { ascending: false })
          .limit(30),
      ]);

      const catalogItems: Product[] = (catalog.data || []).map((p) => ({
        id: p.id,
        title: p.title,
        price: p.price,
        image_url: p.image_url,
        source: "catalog",
        affiliate_url: p.affiliate_url,
      }));
      const vipItems: Product[] = (vip.data || []).map((p) => ({
        id: p.id,
        title: p.title,
        price: p.current_price,
        image_url: p.thumbnail,
        source: "vip",
        affiliate_url: p.affiliate_link,
      }));
      setMyProducts([...vipItems, ...catalogItems]);
    })();
  }, [user]);


  useEffect(() => {
    return () => {
      if (preview) URL.revokeObjectURL(preview);
    };
  }, [preview]);

  const onPick = (nextFile: File | null) => {
    if (!nextFile) return;
    if (!nextFile.type.startsWith("video/")) return toast.error("Selecione um vídeo");
    if (nextFile.size > 500 * 1024 * 1024) return toast.error("Máximo 500MB");

    if (preview) URL.revokeObjectURL(preview);
    const url = URL.createObjectURL(nextFile);
    setFile(nextFile);
    setPreview(url);

    const video = document.createElement("video");
    video.preload = "metadata";
    video.onloadedmetadata = () => {
      const seconds = Math.round(video.duration);
      setDuration(`${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`);
      const shortSide = Math.min(video.videoWidth, video.videoHeight);
      if (shortSide && shortSide < 720) {
        toast.warning("Vídeo abaixo de HD (720p). Exporte em 1080p ou 4K para melhor nitidez.");
      }
    };
    video.src = url;
  };

  const clearVideo = () => {
    if (preview) URL.revokeObjectURL(preview);
    setFile(null);
    setPreview(null);
    setDuration("0:00");
    if (inputRef.current) inputRef.current.value = "";
  };

  const submit = async () => {
    if (!file || !user) return toast.error("Selecione um vídeo");

    setUploading(true);
    try {
      setProgress(5);
      const fullText = [title.trim(), description.trim(), hashtags.trim()].filter(Boolean).join("\n");
      const frames = preview ? await captureFrames(preview) : [];
      const verdict = await checkVideo({ data: { text: fullText, images: frames } });
      if (verdict.adult) {
        toast.error(verdict.reason || "Este vídeo viola as diretrizes da comunidade e não foi publicado.");
        return;
      }
      const ext = file.name.split(".").pop() || "mp4";
      const path = `${user.id}/${Date.now()}.${ext}`;
      setProgress(20);
      const { error: uploadError } = await supabase.storage.from("videos").upload(path, file, {
        contentType: file.type || "video/mp4",
        cacheControl: "31536000",
        upsert: false,
      });
      if (uploadError) throw uploadError;

      setProgress(70);
      const { data: publicVideo } = supabase.storage.from("videos").getPublicUrl(path);
      const fullDescription = [description.trim(), hashtags.trim()].filter(Boolean).join("\n\n");
      const { data: insertedVideo, error: insertError } = await supabase
        .from("social_videos")
        .insert({
          user_id: user.id,
          video_url: publicVideo.publicUrl,
          description: fullDescription,
          product_id: linkedProduct?.source === "catalog" ? linkedProduct.id : null,
          product_external_url: linkedProduct?.affiliate_url ?? null,
          product_title: linkedProduct ? linkedProduct.title || title.trim() || null : null,
          product_image: linkedProduct?.image_url ?? null,
          product_price: linkedProduct?.price ? Number(linkedProduct.price) : null,
        })
        .select("id")
        .single();
      if (insertError) throw insertError;

      if (insertedVideo) {
        try {
          await indexVideoForSearch({
            data: { videoId: insertedVideo.id, topics: "topics" in verdict && Array.isArray(verdict.topics) ? verdict.topics : [] },
          });
        } catch {
          // O feed tenta indexar novamente em segundo plano; a publicação não falha por isso.
        }
      }

      setProgress(100);
      toast.success("Vídeo publicado!");
      navigate({ to: "/videos" });
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Erro ao publicar");
    } finally {
      setUploading(false);
    }
  };

  if (authLoading || vipLoading) {
    return <div className="grid min-h-[60vh] place-items-center"><Loader2 className="h-8 w-8 animate-spin text-primary" /></div>;
  }

  if (!user) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center gap-4 p-6 text-center">
        <Film className="h-16 w-16 text-primary" />
        <h1 className="text-xl font-bold">Entre para postar vídeos</h1>
        <Button asChild className="rounded-full px-6"><Link to="/login">Entrar</Link></Button>
      </div>
    );
  }

  if (!isVip) {
    return (
      <div className="flex min-h-[70vh] flex-col items-center justify-center gap-4 bg-accent/40 p-6 text-center">
        <div className="grid h-20 w-20 place-items-center rounded-full bg-gradient-primary shadow-pop"><CrownIcon /></div>
        <h1 className="text-2xl font-black tracking-tight">Função exclusiva VIP</h1>
        <p className="max-w-xs text-sm text-muted-foreground">Apenas usuários VIP podem postar vídeos e divulgar produtos no feed.</p>
        <Button asChild className="rounded-full px-8"><Link to="/planos">Ver planos VIP</Link></Button>
      </div>
    );
  }

  const fileSize = file ? `${(file.size / (1024 * 1024)).toFixed(1)} MB` : "";
  const resetField = () => setProductPickerOpen(false);

  return (
    <div className="min-h-screen bg-background pb-28">
      <header className="sticky top-0 z-30 border-b border-border/70 bg-background/95 backdrop-blur-xl">
        <div className="mx-auto flex h-[72px] max-w-2xl items-center gap-3 px-4 sm:px-6">
          <Button type="button" variant="ghost" size="icon" onClick={() => navigate({ to: "/" })} className="h-10 w-10 shrink-0 rounded-full">
            <ArrowLeft className="h-5 w-5" />
          </Button>
          <div className="min-w-0 flex-1">
            <h1 className="truncate text-xl font-bold tracking-tight">Criar publicação</h1>
            <p className="truncate text-sm text-muted-foreground">Compartilhe seu vídeo ou faça uma live e ganhe mais alcance!</p>
          </div>
          <Button type="button" variant="outline" onClick={() => toast.info("Seus rascunhos aparecerão aqui.")} className="shrink-0 rounded-full px-3 text-sm font-semibold sm:px-4">
            <FileText className="h-4 w-4" /> <span className="hidden sm:inline">Rascunhos</span>
          </Button>
        </div>
        <div className="mx-auto grid max-w-2xl grid-cols-2 gap-3 px-4 pb-3 sm:px-6">
          <Button type="button" aria-current="page" className="h-16 justify-start rounded-2xl bg-gradient-primary px-4 text-left text-primary-foreground shadow-pop hover:opacity-95 sm:px-6">
            <Video className="h-6 w-6 shrink-0" />
            <span><strong className="block text-base">Vídeo</strong><small className="block text-xs font-medium opacity-90">Grave ou envie um vídeo</small></span>
          </Button>
          <Button asChild type="button" variant="secondary" className="h-16 justify-start rounded-2xl px-4 text-left sm:px-6">
            <Link to="/lives">
              <span className="grid h-6 w-6 shrink-0 place-items-center text-destructive"><Radio className="h-6 w-6" /></span>
              <span><strong className="block text-base">Live</strong><small className="block text-xs font-medium text-muted-foreground">Transmita ao vivo</small></span>
            </Link>
          </Button>
        </div>
      </header>

      <main className="mx-auto max-w-2xl space-y-5 px-4 py-5 sm:px-6">
        <section className="rounded-[22px] border-2 border-dashed border-primary/45 bg-accent/20 p-3 sm:p-4">
          {!preview ? (
            <Button type="button" variant="ghost" onClick={() => inputRef.current?.click()} className="h-[292px] w-full flex-col gap-3 rounded-2xl bg-card text-primary hover:bg-accent/60 sm:h-[320px]">
              <span className="grid h-20 w-20 place-items-center rounded-full bg-primary/10 shadow-pop/20"><Upload className="h-9 w-9" strokeWidth={2.2} /></span>
              <span className="text-base font-bold text-foreground">Toque para selecionar um vídeo</span>
              <span className="text-sm font-medium text-muted-foreground">MP4 <span className="text-primary">•</span> Vertical <span className="text-primary">•</span> até 100 MB</span>
            </Button>
          ) : (
            <div className="rounded-2xl bg-card p-3">
              <div className="grid grid-cols-[112px_minmax(0,1fr)_auto] items-center gap-3">
                <div className="relative aspect-video overflow-hidden rounded-xl bg-foreground">
                  <video src={preview} muted playsInline className="h-full w-full object-cover" />
                  <span className="absolute bottom-1.5 left-1.5 inline-flex items-center gap-1 rounded-md bg-foreground/75 px-1.5 py-0.5 text-[10px] font-semibold text-background"><Play className="h-2.5 w-2.5 fill-current" />{duration}</span>
                </div>
                <div className="min-w-0 text-left">
                  <p className="truncate text-sm font-semibold text-foreground">{file?.name}</p>
                  <p className="mt-1 text-sm text-muted-foreground">{fileSize}</p>
                </div>
                <div className="flex shrink-0 items-center gap-1">
                  <Button type="button" variant="ghost" size="icon" onClick={() => inputRef.current?.click()} className="h-9 w-9 rounded-full" aria-label="Trocar vídeo"><Upload className="h-4 w-4" /></Button>
                  <Button type="button" variant="ghost" size="icon" onClick={clearVideo} className="h-9 w-9 rounded-full text-destructive hover:bg-destructive/10" aria-label="Remover vídeo"><Trash2 className="h-4 w-4" /></Button>
                </div>
              </div>
            </div>
          )}
          <input ref={inputRef} type="file" accept="video/*" className="hidden" onChange={(event) => onPick(event.target.files?.[0] || null)} />
        </section>

        <section className="space-y-2">
          <h2 className="px-1 text-lg font-bold">Informações do vídeo</h2>
          <FieldRow icon={Type} label="Título" hint={`${title.length}/100`}>
            <Input value={title} onChange={(event) => setTitle(event.target.value)} maxLength={100} placeholder="Digite um título chamativo..." className="mt-0.5 h-7 border-0 bg-transparent p-0 text-sm shadow-none focus-visible:ring-0" />
          </FieldRow>
          <FieldRow icon={FileText} label="Descrição" hint={`${description.length}/500`}>
            <Textarea value={description} onChange={(event) => setDescription(event.target.value)} maxLength={500} rows={1} placeholder="Fale sobre o seu vídeo..." className="mt-0.5 min-h-7 resize-none border-0 bg-transparent p-0 text-sm shadow-none focus-visible:ring-0" />
          </FieldRow>
          <FieldRow icon={Hash} label="Hashtags" hint={hashtags || "Ex: #promoção #achadinhos #ofertas"}>
            <Input value={hashtags} onChange={(event) => setHashtags(event.target.value)} placeholder="Ex: #promoção #achadinhos #ofertas" className="mt-0.5 h-7 border-0 bg-transparent p-0 text-sm font-medium text-primary shadow-none focus-visible:ring-0" />
          </FieldRow>
          <FieldRow icon={ShoppingBag} label="Produto vinculado (opcional)" hint={linkedProduct?.title || "Selecione um produto seu (VIP ou catálogo)"} onClick={() => setProductPickerOpen((value) => !value)}>
            {linkedProduct && <span className="mt-0.5 block text-xs font-semibold text-primary">R$ {Number(linkedProduct.price || 0).toFixed(2)}</span>}
          </FieldRow>
          {productPickerOpen && (
            <div className="rounded-xl border border-border bg-card p-2 shadow-card">
              {myProducts.length === 0 ? (
                <div className="p-4 text-center text-sm text-muted-foreground">
                  <p>Você ainda não tem produtos próprios.</p>
                  <Button asChild variant="link" className="mt-1 h-auto p-0 text-primary"><Link to="/planos">Adicionar produtos nos seus slots VIP</Link></Button>
                </div>
              ) : myProducts.map((product) => (
                <Button key={`${product.source}-${product.id}`} type="button" variant="ghost" onClick={() => { setLinkedProduct(product); resetField(); }} className="h-auto w-full justify-start gap-3 rounded-lg p-2 text-left hover:bg-accent">
                  <span className="h-10 w-10 shrink-0 overflow-hidden rounded-lg bg-accent">{product.image_url && <img src={product.image_url} alt="" className="h-full w-full object-contain" />}</span>
                  <span className="min-w-0">
                    <span className="block truncate text-sm font-medium">{product.title}</span>
                    <span className="block text-xs font-bold text-primary">R$ {Number(product.price || 0).toFixed(2)} <span className="font-semibold text-muted-foreground">· {product.source === "vip" ? "Slot VIP" : "Catálogo"}</span></span>
                  </span>
                </Button>
              ))}
            </div>
          )}
          {linkedProduct && (
            <Button type="button" variant="ghost" size="sm" onClick={() => setLinkedProduct(null)} className="h-auto px-1 py-0.5 text-xs text-destructive">Remover produto vinculado</Button>
          )}
          <p className="px-1 text-xs text-muted-foreground">Vincular produto é opcional. Só é possível divulgar produtos da sua própria conta.</p>

        </section>

        <section className="space-y-2">
          <div className="flex items-center gap-2 px-1"><h2 className="text-lg font-bold">Configurações</h2><CircleHelp className="h-4 w-4 text-muted-foreground" /></div>
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
            <div className="rounded-xl border border-border bg-card p-3"><Globe2 className="h-5 w-5" /><p className="mt-2 text-sm font-semibold">Público</p><p className="text-xs font-semibold text-primary">Todos</p></div>
            <SettingToggle icon={MessageSquare} label="Permitir comentários" checked={allowComments} onCheckedChange={setAllowComments} />
            <SettingToggle icon={Share2} label="Permitir compartilhamentos" checked={allowShares} onCheckedChange={setAllowShares} />
          </div>
          <SettingToggle icon={Rocket} label="Mostrar curtidas" description="Exibir o número de curtidas no seu vídeo" checked={showLikes} onCheckedChange={setShowLikes} highlighted />
        </section>

        <section className="rounded-2xl border border-border bg-card p-4 shadow-soft">
          <div className="grid grid-cols-[minmax(0,1fr)_150px] items-center gap-4">
            <div><h2 className="text-base font-bold">Pré-visualização</h2><p className="mt-1 text-sm text-muted-foreground">Veja como seu vídeo aparecerá no feed</p></div>
            <div className="relative aspect-[4/3] overflow-hidden rounded-xl bg-foreground">
              {preview ? <video src={preview} muted playsInline className="h-full w-full object-cover" /> : <div className="grid h-full place-items-center text-primary"><Film className="h-8 w-8" /></div>}
              <div className="absolute inset-x-2 bottom-2"><p className="truncate text-xs font-bold text-background">{title || "Título do seu vídeo"}</p><p className="truncate text-[10px] text-background/80">@seuusuario</p></div>
              {showLikes && <span className="absolute right-2 top-2 rounded-full bg-foreground/70 px-2 py-1 text-[10px] font-semibold text-background">♥ 256</span>}
            </div>
          </div>
        </section>
      </main>

      <div className="fixed bottom-0 left-0 right-0 z-30 border-t border-border/70 bg-background/95 px-4 pb-[env(safe-area-inset-bottom)] pt-3 backdrop-blur-xl">
        <div className="mx-auto max-w-2xl"><Button onClick={submit} disabled={!file || uploading} className="h-14 w-full rounded-2xl bg-gradient-primary text-base font-bold text-primary-foreground shadow-pop hover:opacity-95">{uploading ? <><Loader2 className="h-5 w-5 animate-spin" /> Publicando... {progress}%</> : <><Rocket className="h-5 w-5" /> Publicar Agora</>}</Button><p className="mt-1.5 text-center text-[11px] text-muted-foreground">Seu vídeo será publicado no feed</p></div>
      </div>
    </div>
  );
}

function SettingToggle({ icon: Icon, label, description, checked, onCheckedChange, highlighted = false }: { icon: React.ElementType; label: string; description?: string; checked: boolean; onCheckedChange: (value: boolean) => void; highlighted?: boolean }) {
  return (
    <div className={`flex items-center gap-3 rounded-xl border bg-card p-3 ${highlighted ? "border-primary/25 bg-accent/30" : "border-border"}`}>
      <Icon className="h-5 w-5 shrink-0 text-foreground" />
      <div className="min-w-0 flex-1"><p className="text-sm font-semibold text-foreground">{label}</p>{description && <p className="text-xs text-muted-foreground">{description}</p>}</div>
      <Switch checked={checked} onCheckedChange={onCheckedChange} aria-label={label} />
    </div>
  );
}

function CrownIcon() {
  return <span className="text-3xl" aria-hidden="true">♛</span>;
}
