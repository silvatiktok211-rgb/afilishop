import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { Video as VideoIcon, Upload, Save, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/_app/admin/video")({
  component: AdminVideoPage,
});

const SETTING_KEY = "nike_air_mag_video";

function AdminVideoPage() {
  const [currentUrl, setCurrentUrl] = useState<string | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [pendingFile, setPendingFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [loading, setLoading] = useState(true);
  const fileRef = useRef<HTMLInputElement>(null);

  const loadCurrent = async () => {
    setLoading(true);
    const { data } = await supabase
      .from("site_settings")
      .select("value")
      .eq("key", SETTING_KEY)
      .maybeSingle();
    setCurrentUrl(((data?.value as any)?.url as string) ?? null);
    setLoading(false);
  };

  useEffect(() => {
    loadCurrent();
  }, []);

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  const onPickFile = (file: File | null) => {
    if (!file) return;
    if (!file.type.startsWith("video/")) {
      toast.error("Selecione um arquivo de vídeo válido.");
      return;
    }
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPendingFile(file);
    setPreviewUrl(URL.createObjectURL(file));
  };

  const onSave = async () => {
    if (!pendingFile) return;
    setUploading(true);
    try {
      const ext = pendingFile.name.split(".").pop() || "mp4";
      const path = `nike-air-mag/${Date.now()}.${ext}`;
      const { error: upErr } = await supabase.storage
        .from("videos")
        .upload(path, pendingFile, { contentType: pendingFile.type, upsert: false });
      if (upErr) throw upErr;
      const { data: pub } = supabase.storage.from("videos").getPublicUrl(path);
      const url = pub.publicUrl;

      const { error: settingsErr } = await supabase
        .from("site_settings")
        .upsert({ key: SETTING_KEY, value: { url } }, { onConflict: "key" });
      if (settingsErr) throw settingsErr;

      toast.success("Vídeo atualizado com sucesso!");
      setCurrentUrl(url);
      setPendingFile(null);
      if (previewUrl) URL.revokeObjectURL(previewUrl);
      setPreviewUrl(null);
      if (fileRef.current) fileRef.current.value = "";
    } catch (e: any) {
      toast.error(e.message || "Falha ao salvar o vídeo.");
    } finally {
      setUploading(false);
    }
  };

  const onClearPending = () => {
    setPendingFile(null);
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPreviewUrl(null);
    if (fileRef.current) fileRef.current.value = "";
  };

  return (
    <div className="container mx-auto max-w-3xl p-4 md:p-6 space-y-6">
      <div className="flex items-center gap-3">
        <div className="h-10 w-10 rounded-lg bg-primary/10 flex items-center justify-center">
          <VideoIcon className="h-5 w-5 text-primary" />
        </div>
        <div>
          <h1 className="text-2xl font-bold">Vídeo do Produto</h1>
          <p className="text-sm text-muted-foreground">
            Gerencie o vídeo exibido no destaque da página inicial.
          </p>
        </div>
      </div>

      <section className="rounded-xl border bg-card p-4 space-y-3">
        <Label className="text-sm font-semibold">Vídeo atual</Label>
        {loading ? (
          <div className="aspect-video w-full rounded-lg bg-muted animate-pulse" />
        ) : currentUrl ? (
          <video
            key={currentUrl}
            src={currentUrl}
            controls
            playsInline
            className="w-full rounded-lg bg-black aspect-video"
          />
        ) : (
          <div className="aspect-video w-full rounded-lg border border-dashed flex items-center justify-center text-sm text-muted-foreground">
            Nenhum vídeo personalizado salvo. Usando o vídeo padrão.
          </div>
        )}
      </section>

      <section className="rounded-xl border bg-card p-4 space-y-4">
        <Label className="text-sm font-semibold">Enviar novo vídeo</Label>

        <input
          ref={fileRef}
          type="file"
          accept="video/*"
          className="hidden"
          onChange={(e) => onPickFile(e.target.files?.[0] ?? null)}
        />

        <div className="flex flex-wrap gap-2">
          <Button
            type="button"
            variant="outline"
            onClick={() => fileRef.current?.click()}
            disabled={uploading}
          >
            <Upload className="h-4 w-4 mr-2" />
            Escolher vídeo
          </Button>
          {pendingFile && (
            <Button type="button" variant="ghost" onClick={onClearPending} disabled={uploading}>
              <Trash2 className="h-4 w-4 mr-2" />
              Descartar
            </Button>
          )}
        </div>

        {pendingFile && (
          <div className="text-xs text-muted-foreground truncate">
            {pendingFile.name} — {(pendingFile.size / (1024 * 1024)).toFixed(2)} MB
          </div>
        )}

        {previewUrl && (
          <div className="space-y-2">
            <Label className="text-xs uppercase text-muted-foreground">Pré-visualização</Label>
            <video
              src={previewUrl}
              controls
              playsInline
              className="w-full rounded-lg bg-black aspect-video"
            />
          </div>
        )}

        <Button
          type="button"
          onClick={onSave}
          disabled={!pendingFile || uploading}
          className="w-full sm:w-auto"
        >
          <Save className="h-4 w-4 mr-2" />
          {uploading ? "Salvando..." : "Salvar"}
        </Button>

        <p className="text-xs text-muted-foreground">
          Dica: use vídeos curtos (até ~20MB) em formato MP4 para melhor desempenho. O vídeo é
          atualizado automaticamente na página inicial após salvar.
        </p>
      </section>
    </div>
  );
}
