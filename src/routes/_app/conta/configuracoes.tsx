import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent, Suspense } from "react";
import { toast } from "sonner";
import { ArrowLeft, Save, Sparkles, Camera, Loader2, User } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { VerificationBadge } from "@/components/VerificationBadge";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";

export const Route = createFileRoute("/_app/conta/configuracoes")({
  component: () => (
    <Suspense fallback={<div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>}>
      <SettingsPage />
    </Suspense>
  ),
});

function SettingsPage() {
  const { user, profile, loading, refreshProfile } = useAuth();
  const { balance } = usePoints();
  const navigate = useNavigate();
  const [form, setForm] = useState({ display_name: "", phone: "" });
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [welcomeType, setWelcomeType] = useState<"off" | "animation" | "video">("animation");
  const [welcomeVideoUrl, setWelcomeVideoUrl] = useState<string | null>(null);
  const [welcomeSaving, setWelcomeSaving] = useState(false);
  const [welcomeUploading, setWelcomeUploading] = useState(false);

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  useEffect(() => {
    if (!user) return;
    (async () => {
      const { data } = await supabase
        .from("profiles")
        .select("display_name, avatar_url, status, welcome_type, welcome_video_url")
        .eq("id", user.id)
        .maybeSingle();
      if (data) {
        setForm((prev) => ({ ...prev, display_name: data.display_name ?? "" }));
        setAvatarUrl(data.avatar_url);
        setWelcomeType(((data as any).welcome_type as any) || "animation");
        setWelcomeVideoUrl(((data as any).welcome_video_url as string | null) ?? null);
      }
      const { data: priv } = await supabase.rpc("get_my_private_profile");
      const row = Array.isArray(priv) ? priv[0] : priv;
      if (row) setForm((prev) => ({ ...prev, phone: row.phone ?? "" }));
    })();
  }, [user]);


  const handleAvatarUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;
    
    setUploading(true);
    try {
      const fileExt = file.name.split('.').pop();
      const filePath = `${user.id}/${Math.random()}.${fileExt}`;
      
      const { error: uploadError } = await supabase.storage
        .from('avatars')
        .upload(filePath, file);

      if (uploadError) throw uploadError;

      const { data: { publicUrl } } = supabase.storage
        .from('avatars')
        .getPublicUrl(filePath);

      const { error: updateError } = await supabase.from('profiles')
        .update({ avatar_url: publicUrl })
        .eq('id', user.id);

      if (updateError) throw updateError;
      
      setAvatarUrl(publicUrl);
      await refreshProfile();
      toast.success("Foto de perfil atualizada");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Erro ao enviar foto");
    } finally {
      setUploading(false);
    }
  };

  const onSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!user) return;
    setSaving(true);
    const { error } = await supabase.from("profiles").update({
      display_name: form.display_name.trim() || null,
      phone: form.phone.trim() || null,
    }).eq("id", user.id);
    
    if (!error) await refreshProfile();
    
    setSaving(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Perfil atualizado");
  };

  const handleWelcomeVideoUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;
    if (file.size > 15 * 1024 * 1024) {
      toast.error("Vídeo muito grande (máx 15 MB)");
      return;
    }
    setWelcomeUploading(true);
    try {
      const ext = file.name.split(".").pop() || "mp4";
      const filePath = `${user.id}/welcome-${Date.now()}.${ext}`;
      const { error: upErr } = await supabase.storage
        .from("avatars")
        .upload(filePath, file, { contentType: file.type || "video/mp4", upsert: true });
      if (upErr) throw upErr;
      const { data: { publicUrl } } = supabase.storage.from("avatars").getPublicUrl(filePath);
      const { error: updErr } = await supabase
        .from("profiles")
        .update({ welcome_video_url: publicUrl, welcome_type: "video" } as any)
        .eq("id", user.id);
      if (updErr) throw updErr;
      setWelcomeVideoUrl(publicUrl);
      setWelcomeType("video");
      toast.success("Vídeo de entrada salvo");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Erro ao enviar vídeo");
    } finally {
      setWelcomeUploading(false);
    }
  };

  const saveWelcomeType = async (next: "off" | "animation" | "video") => {
    if (!user) return;
    if (next === "video" && !welcomeVideoUrl) {
      toast.error("Envie um vídeo antes de ativar essa opção");
      return;
    }
    setWelcomeSaving(true);
    setWelcomeType(next);
    const { error } = await supabase
      .from("profiles")
      .update({ welcome_type: next } as any)
      .eq("id", user.id);
    setWelcomeSaving(false);
    if (error) toast.error(error.message);
    else toast.success("Preferência de entrada atualizada");
  };


  if (!user) return null;

  return (
    <div className="px-4 py-6 max-w-xl mx-auto">
      <div className="flex items-center gap-2 mb-4">
        <Button variant="ghost" size="icon" onClick={() => navigate({ to: "/conta" })}><ArrowLeft className="h-4 w-4" /></Button>
        <h1 className="text-2xl font-display font-bold">Minhas configurações</h1>
      </div>

      <div className="rounded-2xl border border-border bg-gradient-to-br from-primary/15 to-primary/5 p-4 mb-5 flex items-center gap-3">
        <div className="h-12 w-12 rounded-full bg-primary/20 flex items-center justify-center">
          <Sparkles className="h-6 w-6 text-primary" />
        </div>
        <div>
          <p className="text-xs uppercase tracking-wider text-muted-foreground">Seus pontos</p>
          <p className="text-2xl font-display font-bold text-primary">{balance.toLocaleString("pt-BR")}</p>
        </div>
      </div>

      <div className="flex flex-col items-center mb-8">
        <div className="relative group">
          <Avatar className="h-24 w-24 border-4 border-white shadow-xl">
            <AvatarImage src={avatarUrl ?? undefined} />
            <AvatarFallback className="bg-primary/10 text-primary text-2xl font-bold">
              {form.display_name?.slice(0, 2).toUpperCase() || <User />}
            </AvatarFallback>
          </Avatar>
          <label className="absolute bottom-0 right-0 h-9 w-9 bg-primary text-white rounded-full flex items-center justify-center cursor-pointer shadow-lg hover:bg-orange-600 transition-colors border-2 border-white">
            {uploading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Camera className="h-4 w-4" />}
            <input type="file" className="hidden" accept="image/*" onChange={handleAvatarUpload} disabled={uploading} />
          </label>
        </div>
        <h2 className="mt-3 font-display font-bold text-lg">{form.display_name || "Seu Perfil"}</h2>
      </div>

      <form onSubmit={onSave} className="rounded-2xl border border-border bg-card p-4 space-y-4">
        <div>
          <Label>Email</Label>
          <Input value={user.email ?? ""} disabled className="mt-1" />
        </div>
        <div>
          <Label className="flex items-center gap-2">
            Nome de exibição
            <VerificationBadge type={profile?.verification_type || "none"} />
          </Label>
          <Input value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} placeholder="Seu nome" className="mt-1" />
        </div>
        <div>
          <Label>Telefone</Label>
          <Input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} placeholder="(00) 00000-0000" className="mt-1" />
        </div>
        <Button type="submit" disabled={saving} className="w-full rounded-full">
          <Save className="mr-2 h-4 w-4" /> Salvar alterações
        </Button>
      </form>

      <div className="mt-6 rounded-2xl border border-border bg-card p-4 space-y-3">
        <div>
          <h3 className="font-display font-bold text-base flex items-center gap-2">
            <Sparkles className="h-4 w-4 text-primary" /> Entrada na Live
          </h3>
          <p className="text-xs text-muted-foreground mt-1">
            Personalize como sua chegada é anunciada quando você entra em uma live.
          </p>
        </div>

        <div className="grid grid-cols-3 gap-2">
          {([
            { key: "off", label: "Desligado" },
            { key: "animation", label: "Animação" },
            { key: "video", label: "Meu vídeo" },
          ] as const).map((opt) => (
            <button
              key={opt.key}
              type="button"
              disabled={welcomeSaving}
              onClick={() => saveWelcomeType(opt.key)}
              className={`rounded-full py-2 text-xs font-bold border transition ${
                welcomeType === opt.key
                  ? "bg-primary text-primary-foreground border-primary"
                  : "bg-background text-foreground border-border hover:bg-muted"
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>

        <div className="rounded-xl border border-dashed border-border p-3">
          <div className="flex items-center gap-3">
            <div className="h-16 w-12 rounded-lg overflow-hidden bg-black flex items-center justify-center shrink-0">
              {welcomeVideoUrl ? (
                <video src={welcomeVideoUrl} className="h-full w-full object-cover" muted loop autoPlay playsInline />
              ) : (
                <span className="text-[10px] text-white/60">sem vídeo</span>
              )}
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-xs font-semibold">Vídeo de entrada (com som)</p>
              <p className="text-[11px] text-muted-foreground">MP4/WebM até 15 MB. Toque para escolher.</p>
            </div>
            <label className="rounded-full bg-primary text-primary-foreground text-xs font-bold px-3 py-2 cursor-pointer inline-flex items-center gap-1">
              {welcomeUploading ? <Loader2 className="h-3 w-3 animate-spin" /> : <Camera className="h-3 w-3" />}
              {welcomeVideoUrl ? "Trocar" : "Enviar"}
              <input
                type="file"
                className="hidden"
                accept="video/mp4,video/webm,video/quicktime"
                onChange={handleWelcomeVideoUpload}
                disabled={welcomeUploading}
              />
            </label>
          </div>
        </div>
      </div>

    </div>
  );
}
