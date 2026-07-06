import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { ArrowLeft, Type, AlertCircle, Info, Zap, Megaphone, Upload, Loader2, X } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Switch } from "@/components/ui/switch";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { useAuth } from "@/hooks/useAuth";

export const Route = createFileRoute("/_app/admin/conteudo")({
  component: AdminContentSettings,
});

function AdminContentSettings() {
  const { user } = useAuth();
  const adFileRef = useRef<HTMLInputElement>(null);
  const [uploadingAd, setUploadingAd] = useState(false);
  const [settings, setSettings] = useState<Record<string, any>>({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    async function load() {
      const { data } = await supabase.from("content_settings").select("*");
      if (data) {
        const s: Record<string, any> = {};
        data.forEach(item => { s[item.key] = item.value; });
        setSettings(s);
      }
      setLoading(false);
    }
    load();
  }, []);

  const onSave = async (key: string) => {
    setSaving(true);
    try {
      const { error } = await supabase.from("content_settings").upsert({
        key,
        value: settings[key],
        updated_at: new Date().toISOString()
      }, { onConflict: 'key' });
      
      if (error) throw error;
      toast.success("Alteração salva!");
    } catch (error: any) {
      toast.error("Erro ao salvar: " + error.message);
    } finally {
      setSaving(false);
    }
  };

  const updateNested = (key: string, field: string, value: any) => {
    setSettings(prev => ({
      ...prev,
      [key]: { ...prev[key], [field]: value }
    }));
  };

  if (loading) return <div className="p-8 text-center text-muted-foreground">Carregando...</div>;

  return (
    <div className="mx-auto max-w-2xl px-4 py-6">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon"><Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link></Button>
        <h1 className="text-2xl font-display font-bold">Gerenciar Conteúdo</h1>
      </div>

      <div className="space-y-8">
        {/* Welcome Message */}
        <section className="rounded-2xl border bg-card p-6 shadow-sm">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Type className="h-5 w-5 text-primary" /> Mensagem de Boas-vindas (Card)
          </h2>
          <div className="space-y-4">
            <div>
              <Label>Título</Label>
              <Input 
                value={settings.welcome_message?.title || ""} 
                onChange={e => updateNested('welcome_message', 'title', e.target.value)}
              />
            </div>
            <div>
              <Label>Subtítulo / Descrição</Label>
              <Textarea 
                value={settings.welcome_message?.subtitle || ""} 
                onChange={e => updateNested('welcome_message', 'subtitle', e.target.value)}
              />
            </div>
            <Button onClick={() => onSave('welcome_message')} disabled={saving} size="sm" className="rounded-full">
              Salvar Alterações
            </Button>
          </div>
        </section>

        {/* Branding */}
        <section className="rounded-2xl border bg-card p-6 shadow-sm">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Info className="h-5 w-5 text-primary" /> Branding e Slogan
          </h2>
          <div className="space-y-4">
            <div>
              <Label>Nome Principal (Ex: AFILESHOP)</Label>
              <Input 
                value={settings.home_branding?.title || ""} 
                onChange={e => updateNested('home_branding', 'title', e.target.value)}
              />
            </div>
            <div>
              <Label>Slogan / Tagline</Label>
              <Input 
                value={settings.home_branding?.subtitle || ""} 
                onChange={e => updateNested('home_branding', 'subtitle', e.target.value)}
              />
            </div>
            <Button onClick={() => onSave('home_branding')} disabled={saving} size="sm" className="rounded-full">
              Salvar Alterações
            </Button>
          </div>
        </section>

        {/* System Alert */}
        <section className="rounded-2xl border bg-card p-6 shadow-sm">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <AlertCircle className="h-5 w-5 text-destructive" /> Alerta do Sistema
          </h2>
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <Label>Ativar Alerta Global</Label>
              <Switch 
                checked={settings.system_alert?.enabled || false}
                onCheckedChange={v => updateNested('system_alert', 'enabled', v)}
              />
            </div>
            <div>
              <Label>Mensagem do Alerta</Label>
              <Textarea 
                value={settings.system_alert?.message || ""} 
                onChange={e => updateNested('system_alert', 'message', e.target.value)}
                placeholder="Ex: Estamos em manutenção..."
              />
            </div>
            <div>
              <Label>Tipo de Alerta</Label>
              <Select 
                value={settings.system_alert?.type || "info"} 
                onValueChange={v => updateNested('system_alert', 'type', v)}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="info">Informativo (Azul)</SelectItem>
                  <SelectItem value="warning">Aviso (Amarelo)</SelectItem>
                  <SelectItem value="destructive">Crítico (Vermelho)</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <Button onClick={() => onSave('system_alert')} disabled={saving} size="sm" className="rounded-full">
              Salvar Alterações
            </Button>
          </div>
        </section>

        {/* Flash Deal Countdown */}
        <section className="rounded-2xl border bg-card p-6 shadow-sm">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Zap className="h-5 w-5 text-primary" /> Cronômetro da Oferta Relâmpago
          </h2>
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <Label>Exibir seção de ofertas relâmpago</Label>
              <Switch
                checked={settings.flash_deal_config?.enabled !== false}
                onCheckedChange={(v) => updateNested("flash_deal_config", "enabled", v)}
              />
            </div>
            <div>
              <Label>Modo</Label>
              <Select
                value={settings.flash_deal_config?.mode || "daily"}
                onValueChange={(v) => updateNested("flash_deal_config", "mode", v)}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="daily">Reinicia todo dia à meia-noite</SelectItem>
                  <SelectItem value="until">Até uma data/hora específica</SelectItem>
                </SelectContent>
              </Select>
            </div>
            {settings.flash_deal_config?.mode === "until" && (
              <div>
                <Label>Data/hora final</Label>
                <Input
                  type="datetime-local"
                  value={settings.flash_deal_config?.until_iso?.slice(0, 16) || ""}
                  onChange={(e) =>
                    updateNested("flash_deal_config", "until_iso", new Date(e.target.value).toISOString())
                  }
                />
              </div>
            )}
            <div>
              <Label>Rótulo do cronômetro</Label>
              <Input
                placeholder="Ex: Termina em"
                value={settings.flash_deal_config?.label || ""}
                onChange={(e) => updateNested("flash_deal_config", "label", e.target.value)}
              />
            </div>
            <Button onClick={() => onSave("flash_deal_config")} disabled={saving} size="sm" className="rounded-full">
              Salvar Alterações
            </Button>
          </div>
        </section>

        {/* Redirect Ad */}
        <section className="rounded-2xl border bg-card p-6 shadow-sm">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Megaphone className="h-5 w-5 text-primary" /> Anúncio na Tela de Redirecionamento
          </h2>
          <p className="text-xs text-muted-foreground mb-4">
            Exibido enquanto o cliente é redirecionado à loja oficial. Se desativado ou sem imagem, o espaço fica invisível.
          </p>
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <Label>Ativar anúncio</Label>
              <Switch
                checked={settings.redirect_ad?.enabled || false}
                onCheckedChange={(v) => updateNested("redirect_ad", "enabled", v)}
              />
            </div>
            <input
              ref={adFileRef}
              type="file"
              accept="image/*"
              className="hidden"
              onChange={async (e) => {
                const file = e.target.files?.[0];
                if (!file) return;
                if (file.size > 5 * 1024 * 1024) return toast.error("Máx. 5MB");
                setUploadingAd(true);
                try {
                  const ext = file.name.split(".").pop() || "jpg";
                  const path = `redirect-ads/${user?.id ?? "staff"}/${Date.now()}.${ext}`;
                  const { error } = await supabase.storage
                    .from("banners")
                    .upload(path, file, { contentType: file.type, cacheControl: "31536000" });
                  if (error) throw error;
                  const { data } = supabase.storage.from("banners").getPublicUrl(path);
                  updateNested("redirect_ad", "media_url", data.publicUrl);
                  toast.success("Imagem enviada");
                } catch (err: any) {
                  toast.error(err?.message || "Falha no upload");
                } finally {
                  setUploadingAd(false);
                }
              }}
            />
            <div className="flex items-center gap-3">
              {settings.redirect_ad?.media_url ? (
                <img
                  src={settings.redirect_ad.media_url}
                  alt=""
                  className="h-20 w-32 object-cover rounded-xl border"
                />
              ) : (
                <div className="h-20 w-32 rounded-xl border border-dashed flex items-center justify-center text-xs text-muted-foreground">
                  Sem imagem
                </div>
              )}
              <div className="flex flex-col gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="rounded-full"
                  onClick={() => adFileRef.current?.click()}
                  disabled={uploadingAd}
                >
                  {uploadingAd ? <Loader2 className="mr-2 h-4 w-4 animate-spin" /> : <Upload className="mr-2 h-4 w-4" />}
                  {settings.redirect_ad?.media_url ? "Trocar imagem" : "Enviar imagem"}
                </Button>
                {settings.redirect_ad?.media_url && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="rounded-full text-destructive"
                    onClick={() => updateNested("redirect_ad", "media_url", "")}
                  >
                    <X className="mr-1 h-3 w-3" /> Remover
                  </Button>
                )}
              </div>
            </div>
            <div>
              <Label>Link ao clicar (opcional)</Label>
              <Input
                placeholder="https://..."
                value={settings.redirect_ad?.link_url || ""}
                onChange={(e) => updateNested("redirect_ad", "link_url", e.target.value)}
              />
            </div>
            <Button onClick={() => onSave("redirect_ad")} disabled={saving} size="sm" className="rounded-full">
              Salvar Alterações
            </Button>
          </div>
        </section>
      </div>
    </div>
  );
}
