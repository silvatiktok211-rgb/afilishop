import { useRef, useState } from "react";
import { motion } from "framer-motion";
import { Camera, Heart, Trash2, ImagePlus } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import { toast } from "sonner";
import { uploadProductMedia } from "@/lib/product-media";

export type ProductPhoto = {
  id: string;
  user_id: string;
  image_url: string;
  caption: string | null;
  likes_count: number;
  created_at: string;
  profile?: { display_name: string | null; avatar_url: string | null } | null;
};

export function ProductPhotosStrip({
  productId,
  photos,
  likedIds,
  onChanged,
}: {
  productId: string;
  photos: ProductPhoto[];
  likedIds: Set<string>;
  onChanged: () => void;
}) {
  const { user, isAdmin } = useAuth();
  const fileRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const [zoom, setZoom] = useState<ProductPhoto | null>(null);

  const onPick = async (file: File | undefined) => {
    if (!file || !user) return;
    setUploading(true);
    try {
      const url = await uploadProductMedia(file, user.id);
      const { error } = await supabase
        .from("product_photos")
        .insert({ product_id: productId, user_id: user.id, image_url: url });
      if (error) throw new Error(error.message);
      toast.success("Foto publicada!");
      onChanged();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha ao enviar a foto");
    } finally {
      setUploading(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  };

  const toggleLike = async (photo: ProductPhoto) => {
    if (!user) return toast.error("Entre para curtir");
    if (likedIds.has(photo.id)) {
      await supabase.from("product_photo_likes").delete().eq("photo_id", photo.id).eq("user_id", user.id);
    } else {
      await supabase.from("product_photo_likes").insert({ photo_id: photo.id, user_id: user.id });
    }
    onChanged();
  };

  const remove = async (photo: ProductPhoto) => {
    if (!confirm("Remover esta foto?")) return;
    const { error } = await supabase.from("product_photos").delete().eq("id", photo.id);
    if (error) toast.error(error.message);
    else {
      toast.success("Foto removida");
      onChanged();
    }
  };

  return (
    <section className="mt-8">
      <div className="mb-3 flex items-center justify-between gap-3">
        <h2 className="flex items-center gap-2 text-lg font-display font-bold">
          <Camera className="h-5 w-5 text-primary" /> Fotos de quem comprou
          <span className="rounded-full bg-muted px-2 py-0.5 text-xs font-semibold text-muted-foreground">
            {photos.length}
          </span>
        </h2>
        {user && (
          <>
            <input
              ref={fileRef}
              type="file"
              accept="image/*"
              hidden
              onChange={(e) => onPick(e.target.files?.[0])}
            />
            <Button
              size="sm"
              variant="outline"
              className="rounded-full"
              disabled={uploading}
              onClick={() => fileRef.current?.click()}
            >
              <ImagePlus className="mr-1.5 h-4 w-4" />
              {uploading ? "Enviando..." : "Enviar foto"}
            </Button>
          </>
        )}
      </div>

      {photos.length === 0 ? (
        <p className="rounded-2xl border border-dashed border-border p-6 text-center text-sm text-muted-foreground">
          Nenhuma foto ainda. Seja o primeiro a mostrar este produto na vida real!
        </p>
      ) : (
        <div className="flex gap-3 overflow-x-auto pb-2 scrollbar-hide snap-x">
          {photos.map((p) => (
            <motion.div
              key={p.id}
              whileTap={{ scale: 0.97 }}
              className="relative h-40 w-32 shrink-0 snap-start overflow-hidden rounded-2xl bg-muted"
            >
              <img
                src={p.image_url}
                alt={p.caption || "Foto do produto enviada por usuário"}
                loading="lazy"
                onClick={() => setZoom(p)}
                className="h-full w-full cursor-zoom-in object-cover"
              />
              <button
                onClick={() => toggleLike(p)}
                className="absolute bottom-1.5 left-1.5 flex items-center gap-1 rounded-full bg-black/60 px-2 py-1 text-[11px] font-bold text-white backdrop-blur"
              >
                <Heart className={`h-3 w-3 ${likedIds.has(p.id) ? "fill-red-500 text-red-500" : ""}`} />
                {p.likes_count}
              </button>
              {(isAdmin || p.user_id === user?.id) && (
                <button
                  onClick={() => remove(p)}
                  className="absolute right-1.5 top-1.5 rounded-full bg-black/60 p-1.5 text-white backdrop-blur"
                  aria-label="Remover foto"
                >
                  <Trash2 className="h-3 w-3" />
                </button>
              )}
            </motion.div>
          ))}
        </div>
      )}

      <Dialog open={!!zoom} onOpenChange={(o) => !o && setZoom(null)}>
        <DialogContent className="max-w-lg p-0 overflow-hidden">
          {zoom && (
            <div>
              <img src={zoom.image_url} alt={zoom.caption || "Foto do produto"} className="w-full object-contain" />
              <div className="flex items-center gap-3 p-4">
                <Avatar className="h-8 w-8">
                  <AvatarImage src={zoom.profile?.avatar_url ?? undefined} />
                  <AvatarFallback>{zoom.profile?.display_name?.slice(0, 2).toUpperCase() || "U"}</AvatarFallback>
                </Avatar>
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold">{zoom.profile?.display_name || "Usuário"}</p>
                  {zoom.caption && <p className="truncate text-xs text-muted-foreground">{zoom.caption}</p>}
                </div>
              </div>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </section>
  );
}
