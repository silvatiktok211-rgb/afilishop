import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState, useCallback } from "react";
import { ArrowLeft, Save, Upload, Loader2, Image as ImageIcon, Video, Trash2, Sparkles, Globe, X, ShoppingCart, Link as LinkIcon, MessageCircle, Palette, LogIn, Smartphone, Bot, Eye, EyeOff, KeyRound, CheckCircle2, AlertCircle } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useServerFn } from "@tanstack/react-start";
import { saveAiKeys, getAiKeys } from "@/lib/server-functions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useAuth } from "@/hooks/useAuth";

export const Route = createFileRoute("/_app/admin/configuracoes")({
  component: AdminSettings,
});

type LogoConfig = {
  type: "text" | "image" | "video";
  content?: string;
  full_name?: string;
};

type AdsConfig = {
  ads_enabled: boolean;
  disabled_regions: string[];
};

type LoginVisual = { mode: "logo" | "full"; background_url: string };
type SplashVisual = { image_url: string; enabled: boolean };

function AdminSettings() {
  // O acesso já é controlado pelo guard de /admin (AdminGate). Sem verificação redundante aqui.
  const [logo, setLogo] = useState<LogoConfig | null>(null);
  const [ads, setAds] = useState<AdsConfig>({ ads_enabled: true, disabled_regions: [] });
  const [affiliateLink, setAffiliateLink] = useState("");
  const [whatsapp, setWhatsapp] = useState<{ number: string; enabled: boolean }>({ number: "", enabled: true });
  const [loginVisual, setLoginVisual] = useState<LoginVisual>({ mode: "logo", background_url: "" });
  const [splashVisual, setSplashVisual] = useState<SplashVisual>({ image_url: "", enabled: true });
  const [appIconUrl, setAppIconUrl] = useState<string>("");
  const [aiAvatarUrl, setAiAvatarUrl] = useState<string>("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [uploadingBg, setUploadingBg] = useState(false);
  const [uploadingSplash, setUploadingSplash] = useState(false);
  const [uploadingAppIcon, setUploadingAppIcon] = useState(false);
  const [uploadingAiAvatar, setUploadingAiAvatar] = useState(false);
  const [savingAiAvatar, setSavingAiAvatar] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const bgRef = useRef<HTMLInputElement>(null);
  const splashRef = useRef<HTMLInputElement>(null);
  const appIconRef = useRef<HTMLInputElement>(null);
  const aiAvatarRef = useRef<HTMLInputElement>(null);


  // AI Keys state
  const [geminiKey, setGeminiKey] = useState("");
  const [groqKey, setGroqKey] = useState("");
  const [geminiKeySet, setGeminiKeySet] = useState(false);
  const [groqKeySet, setGroqKeySet] = useState(false);
  const [showGeminiKey, setShowGeminiKey] = useState(false);
  const [showGroqKey, setShowGroqKey] = useState(false);
  const [savingAiKeys, setSavingAiKeys] = useState(false);
  const saveAiKeysFn = useServerFn(saveAiKeys);
  const getAiKeysFn = useServerFn(getAiKeys);

  useEffect(() => {
    async function load() {
      const settingKeys = [
        "site_logo",
        "ads_config",
        "global_affiliate_link",
        "whatsapp_config",
        "login_config",
        "splash_config",
        "app_icon_url",
        "ai_assistant_avatar_url",
      ];
      const { data: settings } = await supabase
        .from("site_settings")
        .select("key,value")
        .in("key", settingKeys);
      const byKey = new Map((settings || []).map((setting) => [setting.key, setting.value]));

      setLogo((byKey.get("site_logo") as LogoConfig) || { type: "text", content: "AS", full_name: "AFILESHOP" });
      if (byKey.has("ads_config")) setAds(byKey.get("ads_config") as AdsConfig);
      if (byKey.has("global_affiliate_link")) setAffiliateLink(byKey.get("global_affiliate_link") as string);
      if (byKey.has("whatsapp_config")) setWhatsapp(byKey.get("whatsapp_config") as any);
      if (byKey.has("login_config")) setLoginVisual(byKey.get("login_config") as LoginVisual);
      if (byKey.has("splash_config")) {
        const splash = byKey.get("splash_config") as Partial<SplashVisual>;
        setSplashVisual({ image_url: splash.image_url || "", enabled: splash.enabled !== false });
      }
      if (byKey.has("app_icon_url")) setAppIconUrl(byKey.get("app_icon_url") as string);
      if (byKey.has("ai_assistant_avatar_url")) setAiAvatarUrl(byKey.get("ai_assistant_avatar_url") as string);


      // Load AI keys status (masked)
      try {
        const aiStatus = await getAiKeysFn({});
        if (aiStatus.ok) {
          setGeminiKeySet(aiStatus.gemini_key_set);
          setGroqKeySet(aiStatus.groq_key_set);
        }
      } catch {
        // AI keys not critical for page load
      }

      setLoading(false);
    }
    load();
  }, []);

  const onSave = async () => {
    if (!logo) return;
    // Validate global affiliate link if set
    const affTrim = (affiliateLink || "").trim();
    if (affTrim) {
      const validMali = /^https:\/\/meli\.la\/[A-Za-z0-9_-]{3,}/i.test(affTrim);
      const validMLAffiliate = /mercadoliv|mercadolibre/i.test(affTrim) && /(matt_tool|matt_word|aff|cust|src_ref)/i.test(affTrim);
      if (!validMali && !validMLAffiliate) {
        toast.error("Link de afiliado inválido. Use https://meli.la/<código> ou um link com parâmetros de afiliado.");
        return;
      }
    }
    setSaving(true);
    try {
      await Promise.all([
        supabase.from("site_settings").upsert({
          key: "site_logo",
          value: logo,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "ads_config",
          value: ads,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "global_affiliate_link",
          value: affiliateLink,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "whatsapp_config",
          value: whatsapp,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "login_config",
          value: loginVisual,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "splash_config",
          value: splashVisual,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        supabase.from("site_settings").upsert({
          key: "app_icon_url",
          value: appIconUrl,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' }),
        // Mantém o valor do avatar também no "Salvar tudo"; a troca dedicada acima já persiste imediatamente.
        supabase.from("site_settings").upsert({
          key: "ai_assistant_avatar_url",
          value: aiAvatarUrl,
          updated_at: new Date().toISOString()
        }, { onConflict: 'key' })

      ]);
      toast.success("Configurações salvas com sucesso!");
    } catch (error: any) {
      toast.error("Erro ao salvar: " + error.message);
    } finally {
      setSaving(false);
    }
  };

  const onSaveAiKeys = async () => {
    if (!geminiKey && !groqKey) {
      toast.error("Insira pelo menos uma chave de API para salvar.");
      return;
    }
    setSavingAiKeys(true);
    try {
      const result = await saveAiKeysFn({
        data: {
          gemini_api_key: geminiKey,
          groq_api_key: groqKey,
        },
      });
      if (result.ok) {
        toast.success(result.message || "Chaves AI salvas com sucesso!");
        if (geminiKey) setGeminiKeySet(true);
        if (groqKey) setGroqKeySet(true);
        setGeminiKey("");
        setGroqKey("");
      }
    } catch (e: any) {
      toast.error(e?.message || "Erro ao salvar chaves AI.");
    } finally {
      setSavingAiKeys(false);
    }
  };

  const handleUpload = async (file: File) => {
    const isVideo = file.type.startsWith("video/");
    const maxSize = isVideo ? 50 : 5; // 50MB video, 5MB image
    if (file.size > maxSize * 1024 * 1024) {
      toast.error(`Arquivo muito grande (máx ${maxSize}MB)`);
      return;
    }

    setUploading(true);
    try {
      const ext = file.name.split(".").pop();
      const path = `logo/${Date.now()}.${ext}`;
      const { error } = await supabase.storage.from("banners").upload(path, file);
      if (error) throw error;

      const { data: pub } = supabase.storage.from("banners").getPublicUrl(path);
      setLogo(prev => prev ? { ...prev, type: isVideo ? "video" : "image", content: pub.publicUrl } : null);
      toast.success("Mídia da logo enviada");
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setUploading(false);
    }
  };

  const uploadToFolder = async (file: File, folder: string): Promise<string> => {
    if (file.size > 8 * 1024 * 1024) throw new Error("Arquivo muito grande (máx 8MB)");
    const ext = file.name.split(".").pop();
    const path = `${folder}/${Date.now()}.${ext}`;
    const { error } = await supabase.storage.from("banners").upload(path, file);
    if (error) throw error;
    return supabase.storage.from("banners").getPublicUrl(path).data.publicUrl;
  };

  const handleLoginBgUpload = async (file: File) => {
    setUploadingBg(true);
    try {
      const url = await uploadToFolder(file, "login-bg");
      setLoginVisual(v => ({ ...v, background_url: url }));
      toast.success("Fundo da tela de login enviado");
    } catch (e: any) { toast.error(e.message); }
    finally { setUploadingBg(false); }
  };

  const handleSplashUpload = async (file: File) => {
    setUploadingSplash(true);
    try {
      const url = await uploadToFolder(file, "splash");
      setSplashVisual(v => ({ ...v, image_url: url }));
      toast.success("Splash screen enviada");
    } catch (e: any) { toast.error(e.message); }
    finally { setUploadingSplash(false); }
  };

  const handleAppIconUpload = async (file: File) => {
    if (!file.type.startsWith("image/")) {
      toast.error("Selecione uma imagem (PNG recomendado, 512x512).");
      return;
    }
    setUploadingAppIcon(true);
    try {
      const url = await uploadToFolder(file, "app-icon");
      setAppIconUrl(url);
      toast.success("Ícone do app enviado. Salve para aplicar.");
    } catch (e: any) { toast.error(e.message); }
    finally { setUploadingAppIcon(false); }
  };

  const persistAiAvatar = async (url: string) => {
    setSavingAiAvatar(true);
    try {
      const { error } = await supabase.from("site_settings").upsert({
        key: "ai_assistant_avatar_url",
        value: url,
        updated_at: new Date().toISOString(),
      }, { onConflict: "key" });
      if (error) throw error;
      setAiAvatarUrl(url);
      toast.success(url ? "Foto da IA VIP aplicada no chat." : "Foto personalizada removida. O avatar padrão voltou.");
    } finally {
      setSavingAiAvatar(false);
    }
  };

  const handleAiAvatarUpload = async (file: File) => {
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type)) {
      toast.error("Use uma imagem PNG, JPG ou WEBP.");
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error("A foto da IA deve ter no máximo 5MB.");
      return;
    }

    setUploadingAiAvatar(true);
    try {
      const url = await uploadToFolder(file, "ai-avatar");
      await persistAiAvatar(url);
      if (aiAvatarRef.current) aiAvatarRef.current.value = "";
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível trocar a foto da IA.");
    } finally {
      setUploadingAiAvatar(false);
    }
  };

  const restoreDefaultAiAvatar = async () => {
    try {
      await persistAiAvatar("");
    } catch (e: any) {
      toast.error(e?.message || "Não foi possível restaurar a foto padrão da IA.");
    }
  };

  if (loading) return <div className="p-8 text-center text-muted-foreground">Carregando...</div>;


  return (
    <div className="mx-auto max-w-2xl px-4 py-6">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon"><Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link></Button>
        <h1 className="text-2xl font-display font-bold">Configurações Gerais</h1>
      </div>

      <div className="space-y-6 rounded-2xl border bg-card p-6">
        <div>
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <ImageIcon className="h-5 w-5 text-primary" /> Logotipo do Site
          </h2>
          
          <div className="space-y-4">
            <div>
              <Label>Modo da Logo</Label>
              <div className="mt-2 flex gap-2">
                {["text", "image", "video"].map((type) => (
                  <Button
                    key={type}
                    variant={logo?.type === type ? "default" : "outline"}
                    size="sm"
                    className="rounded-full capitalize"
                    onClick={() => setLogo(prev => prev ? { ...prev, type: type as any, content: prev.content || "" } : null)}
                  >
                    {type === "text" ? "Texto" : type === "image" ? "Imagem" : "Vídeo"}
                  </Button>
                ))}
              </div>
            </div>

            {logo?.type === "text" ? (
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <Label>Iniciais (Ex: AS)</Label>
                  <Input 
                    value={logo.content || ""} 
                    onChange={e => setLogo({ ...logo, content: e.target.value })}
                    maxLength={3}
                  />
                </div>
                <div>
                  <Label>Nome Completo (Ex: AFILESHOP)</Label>
                  <Input 
                    value={logo.full_name || ""} 
                    onChange={e => setLogo({ ...logo, full_name: e.target.value })}
                  />
                </div>
              </div>
            ) : (
              <div className="space-y-3">
                <Label>{logo?.type === "image" ? "Imagem da Logo" : "Vídeo da Logo"}</Label>
                <div className="flex flex-col gap-3">
                  <div className="flex gap-2">
                    <Input 
                      placeholder="URL da mídia..."
                      value={logo?.content || ""}
                      onChange={e => setLogo(prev => prev ? { ...prev, content: e.target.value } : null)}
                      className="flex-1"
                    />
                    {logo?.content && (
                      <Button 
                        variant="destructive" 
                        size="icon"
                        className="shrink-0"
                        onClick={() => setLogo(prev => prev ? { ...prev, content: "" } : null)}
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    )}
                  </div>
                  <div className="relative">
                    <input 
                      type="file" 
                      ref={fileRef} 
                      className="hidden" 
                      accept={logo?.type === "image" ? "image/*" : "video/*"}
                      onChange={e => e.target.files?.[0] && handleUpload(e.target.files[0])}
                    />
                    {logo?.content ? (
                      <Button 
                        variant="outline" 
                        className="w-full rounded-xl border-dashed"
                        onClick={() => fileRef.current?.click()}
                        disabled={uploading}
                      >
                        {uploading ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : <Upload className="h-4 w-4 mr-2" />}
                        {uploading ? "Substituindo..." : "Substituir Mídia"}
                      </Button>
                    ) : (
                      <Button 
                        variant="secondary" 
                        className="w-full rounded-xl border-2 border-dashed h-24"
                        onClick={() => fileRef.current?.click()}
                        disabled={uploading}
                      >
                        {uploading ? <Loader2 className="h-6 w-6 animate-spin" /> : <Upload className="h-6 w-6 mr-2" />}
                        {uploading ? "Enviando..." : `Upload de ${logo?.type === "image" ? "Imagem" : "Vídeo"}`}
                      </Button>
                    )}
                  </div>
                </div>
              </div>
            )}

            {logo?.content && (
              <div className="mt-4 p-4 rounded-xl bg-secondary/30 border border-dashed flex flex-col items-center">
                <span className="text-xs text-muted-foreground mb-2 self-start">Prévia:</span>
                {logo.type === "image" ? (
                  <img src={logo.content} alt="Logo Preview" className="h-12 object-contain" />
                ) : logo.type === "video" ? (
                  <video src={logo.content} autoPlay muted loop className="h-12 rounded-lg" />
                ) : (
                  <div className="flex items-center gap-2">
                    <div className="h-9 w-9 bg-primary text-primary-foreground flex items-center justify-center rounded-xl font-bold">{logo.content}</div>
                    <span className="font-black text-xl tracking-tighter">{logo.full_name}</span>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>

        <div className="pt-6 border-t">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-primary" /> Sistema "Assista e Ganhe"
          </h2>
          
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <Label className="text-base">Anúncios Ativados</Label>
                <p className="text-xs text-muted-foreground">Ativa ou desativa para todos os usuários</p>
              </div>
              <input 
                type="checkbox" 
                checked={ads.ads_enabled}
                onChange={e => setAds({ ...ads, ads_enabled: e.target.checked })}
                className="h-5 w-5 rounded border-gray-300 text-primary focus:ring-primary"
              />
            </div>

            <div>
              <Label className="flex items-center gap-1.5">
                <Globe className="h-3.5 w-3.5" /> Bloquear por Região (Cultura/Localidade)
              </Label>
              <p className="text-xs text-muted-foreground mb-2">Ex: pt-BR, en-US. Adicione e pressione Enter.</p>
              <div className="flex flex-wrap gap-2 mb-2">
                {ads.disabled_regions?.map(reg => (
                  <span key={reg} className="inline-flex items-center gap-1.5 bg-secondary px-2.5 py-1 rounded-full text-xs font-medium">
                    {reg}
                    <button onClick={() => setAds({ ...ads, disabled_regions: ads.disabled_regions.filter(r => r !== reg) })}>
                      <X className="h-3 w-3" />
                    </button>
                  </span>
                ))}
              </div>
              <Input 
                placeholder="Ex: pt-BR" 
                onKeyDown={e => {
                  if (e.key === 'Enter') {
                    const val = (e.target as HTMLInputElement).value.trim();
                    if (val && !ads.disabled_regions?.includes(val)) {
                      setAds({ ...ads, disabled_regions: [...ads.disabled_regions, val] });
                      (e.target as HTMLInputElement).value = '';
                    }
                  }
                }}
              />
            </div>
          </div>
        </div>

        <div className="pt-6 border-t">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <ShoppingCart className="h-5 w-5 text-primary" /> Links de Afiliado (Mercado Livre)
          </h2>
          <div className="space-y-4">
            <div>
              <Label>Link Global de Afiliado</Label>
              <p className="text-xs text-muted-foreground mb-2">Este link será refletido imediatamente no app dos usuários.</p>
              <div className="relative">
                <LinkIcon className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                <Input 
                  className="pl-10"
                  placeholder="https://mercadolivre.com.br/..." 
                  value={affiliateLink}
                  onChange={e => setAffiliateLink(e.target.value)}
                />
              </div>
            </div>
          </div>
        </div>

        <div className="pt-6 border-t">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <MessageCircle className="h-5 w-5 text-green-500" /> WhatsApp para Compra de Planos
          </h2>
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <Label className="text-base">Compra via WhatsApp Ativada</Label>
                <p className="text-xs text-muted-foreground">Permite que usuários comprem planos premium pelo WhatsApp</p>
              </div>
              <input
                type="checkbox"
                checked={whatsapp.enabled}
                onChange={e => setWhatsapp({ ...whatsapp, enabled: e.target.checked })}
                className="h-5 w-5 rounded border-gray-300 text-primary focus:ring-primary"
              />
            </div>
            <div>
              <Label>Número do Administrador (com DDI/DDD)</Label>
              <p className="text-xs text-muted-foreground mb-2">Ex: 5511999999999. Apenas números.</p>
              <div className="relative">
                <MessageCircle className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                <Input
                  className="pl-10"
                  placeholder="5511999999999"
                  value={whatsapp.number}
                  onChange={e => setWhatsapp({ ...whatsapp, number: e.target.value.replace(/\D/g, "") })}
                />
              </div>
            </div>
          </div>
        </div>

        <div className="pt-6 border-t">
          <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
            <Palette className="h-5 w-5 text-primary" /> Personalização Visual
          </h2>

          <div className="space-y-3 mb-6 pb-6 border-b">
            <Label className="flex items-center gap-2 text-base">
              <ImageIcon className="h-4 w-4" /> Ícone do App
            </Label>
            <p className="text-xs text-muted-foreground">
              PNG quadrado, recomendado 512x512. Aplica imediatamente no favicon e no ícone "Adicionar à tela inicial".
              Para apps já instalados (TWA/PWA), o usuário precisa reinstalar para ver o novo ícone do sistema.
            </p>

            <input
              ref={appIconRef}
              type="file"
              accept="image/png,image/jpeg,image/webp,image/svg+xml"
              className="hidden"
              onChange={e => e.target.files?.[0] && handleAppIconUpload(e.target.files[0])}
            />

            {appIconUrl ? (
              <div className="space-y-2">
                <div className="rounded-xl border border-dashed p-4 bg-secondary/30 flex justify-center">
                  <img src={appIconUrl} alt="App icon" className="h-24 w-24 object-contain rounded-2xl shadow" />
                </div>
                <div className="flex gap-2">
                  <Button variant="outline" className="flex-1" onClick={() => appIconRef.current?.click()} disabled={uploadingAppIcon}>
                    {uploadingAppIcon ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : <Upload className="h-4 w-4 mr-2" />}
                    Trocar ícone
                  </Button>
                  <Button variant="destructive" onClick={() => setAppIconUrl("")}>
                    <Trash2 className="h-4 w-4 mr-2" /> Remover
                  </Button>
                </div>
              </div>
            ) : (
              <Button variant="secondary" className="w-full rounded-xl border-2 border-dashed h-24" onClick={() => appIconRef.current?.click()} disabled={uploadingAppIcon}>
                {uploadingAppIcon ? <Loader2 className="h-6 w-6 animate-spin" /> : <Upload className="h-6 w-6 mr-2" />}
                {uploadingAppIcon ? "Enviando..." : "Upload do ícone do app"}
              </Button>
            )}
          </div>

          <div className="space-y-4 mb-6 pb-6 border-b">
            <div>
              <Label className="flex items-center gap-2 text-base font-bold">
                <Bot className="h-4 w-4" /> Foto de perfil da IA VIP
              </Label>
              <p className="text-xs text-muted-foreground mt-1">
                Troque a foto que aparece no cabeçalho e ao lado de todas as mensagens da IA no aplicativo.
                A alteração é salva na hora e não precisa recompilar o APK.
              </p>
            </div>

            <div className="rounded-2xl border bg-secondary/20 p-4">
              <div className="flex items-center gap-4">
                <div className="h-24 w-24 shrink-0 overflow-hidden rounded-full border-2 border-primary/40 bg-background shadow-sm flex items-center justify-center">
                  {aiAvatarUrl ? (
                    <img src={aiAvatarUrl} alt="Foto atual da IA VIP" className="h-full w-full object-cover" />
                  ) : (
                    <Bot className="h-10 w-10 text-primary" />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <p className="font-semibold">IA AfiliShop</p>
                  <p className="text-xs text-muted-foreground mt-1">
                    {aiAvatarUrl ? "Foto personalizada ativa" : "Usando o avatar padrão do aplicativo"}
                  </p>
                  <div className="mt-2 inline-flex items-center gap-1 rounded-full bg-emerald-500/10 px-2.5 py-1 text-xs font-medium text-emerald-600">
                    <CheckCircle2 className="h-3.5 w-3.5" />
                    Aplicada no chat VIP
                  </div>
                </div>
              </div>
            </div>

            <input
              ref={aiAvatarRef}
              type="file"
              accept="image/png,image/jpeg,image/webp"
              className="hidden"
              onChange={e => e.target.files?.[0] && handleAiAvatarUpload(e.target.files[0])}
            />

            <div className="flex flex-col gap-2 sm:flex-row">
              <Button
                type="button"
                className="flex-1"
                onClick={() => aiAvatarRef.current?.click()}
                disabled={uploadingAiAvatar || savingAiAvatar}
              >
                {uploadingAiAvatar || savingAiAvatar ? (
                  <Loader2 className="h-4 w-4 animate-spin mr-2" />
                ) : (
                  <Upload className="h-4 w-4 mr-2" />
                )}
                {uploadingAiAvatar ? "Enviando foto..." : savingAiAvatar ? "Aplicando..." : aiAvatarUrl ? "Trocar foto da IA" : "Escolher foto da IA"}
              </Button>

              {aiAvatarUrl && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={restoreDefaultAiAvatar}
                  disabled={uploadingAiAvatar || savingAiAvatar}
                >
                  <Trash2 className="h-4 w-4 mr-2" />
                  Restaurar padrão
                </Button>
              )}
            </div>

            <p className="text-[11px] text-muted-foreground">
              Formatos aceitos: PNG, JPG e WEBP • até 5MB • recomendado 1:1 (quadrado).
            </p>
          </div>




          <div className="space-y-3 mb-6">
            <Label className="flex items-center gap-2 text-base">
              <Smartphone className="h-4 w-4" /> Splash Screen (Inicialização)
            </Label>
            <p className="text-xs text-muted-foreground">Imagem em tela cheia exibida ao abrir o app (2-3s ou até tocar).</p>

            <div className="flex items-center justify-between rounded-xl border bg-secondary/30 p-3">
              <div>
                <Label className="text-sm">Splash ativada</Label>
                <p className="text-[11px] text-muted-foreground">Se desativada, o app pula direto para a Home.</p>
              </div>
              <input
                type="checkbox"
                checked={splashVisual.enabled}
                onChange={e => setSplashVisual(v => ({ ...v, enabled: e.target.checked }))}
                className="h-5 w-5 rounded border-gray-300 text-primary focus:ring-primary"
              />
            </div>

            <input
              ref={splashRef}
              type="file"
              accept="image/*,image/gif,image/webp"
              className="hidden"
              onChange={e => e.target.files?.[0] && handleSplashUpload(e.target.files[0])}
            />
            {splashVisual.image_url ? (
              <div className="space-y-2">
                <div className="rounded-xl border border-dashed p-3 bg-secondary/30 flex justify-center">
                  <img src={splashVisual.image_url} alt="Splash" className="h-32 object-contain rounded-lg" />
                </div>
                <div className="flex gap-2">
                  <Button variant="outline" className="flex-1" onClick={() => splashRef.current?.click()} disabled={uploadingSplash}>
                    {uploadingSplash ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : <Upload className="h-4 w-4 mr-2" />}
                    Trocar
                  </Button>
                  <Button variant="destructive" onClick={() => setSplashVisual(v => ({ ...v, image_url: "" }))}>
                    <Trash2 className="h-4 w-4 mr-2" /> Remover splash
                  </Button>
                </div>
              </div>
            ) : (
              <Button variant="secondary" className="w-full rounded-xl border-2 border-dashed h-24" onClick={() => splashRef.current?.click()} disabled={uploadingSplash}>
                {uploadingSplash ? <Loader2 className="h-6 w-6 animate-spin" /> : <Upload className="h-6 w-6 mr-2" />}
                {uploadingSplash ? "Enviando..." : "Upload da Splash"}
              </Button>
            )}
          </div>

          <div className="space-y-3 pt-6 border-t">
            <Label className="flex items-center gap-2 text-base">
              <LogIn className="h-4 w-4" /> Fundo da Tela de Login
            </Label>

            <div>
              <p className="text-xs text-muted-foreground mb-2">Modo de exibição</p>
              <div className="flex gap-2 flex-wrap">
                <Button
                  variant={loginVisual.mode === "logo" ? "default" : "outline"}
                  size="sm"
                  className="rounded-full"
                  onClick={() => setLoginVisual(v => ({ ...v, mode: "logo" }))}
                >
                  Exibir logo centralizada
                </Button>
                <Button
                  variant={loginVisual.mode === "full" ? "default" : "outline"}
                  size="sm"
                  className="rounded-full"
                  onClick={() => setLoginVisual(v => ({ ...v, mode: "full" }))}
                >
                  Preencher tela toda
                </Button>
              </div>
            </div>

            <input
              ref={bgRef}
              type="file"
              accept="image/*"
              className="hidden"
              onChange={e => e.target.files?.[0] && handleLoginBgUpload(e.target.files[0])}
            />

            {loginVisual.background_url ? (
              <div className="space-y-2">
                <div className="rounded-xl border border-dashed overflow-hidden bg-secondary/30">
                  <img src={loginVisual.background_url} alt="Login bg" className="w-full h-40 object-cover" />
                </div>
                <div className="flex gap-2">
                  <Button variant="outline" className="flex-1" onClick={() => bgRef.current?.click()} disabled={uploadingBg}>
                    {uploadingBg ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : <Upload className="h-4 w-4 mr-2" />}
                    Trocar imagem
                  </Button>
                  <Button variant="destructive" onClick={() => setLoginVisual(v => ({ ...v, background_url: "" }))}>
                    <Trash2 className="h-4 w-4 mr-2" /> Resetar
                  </Button>
                </div>
              </div>
            ) : (
              <Button variant="secondary" className="w-full rounded-xl border-2 border-dashed h-24" onClick={() => bgRef.current?.click()} disabled={uploadingBg}>
                {uploadingBg ? <Loader2 className="h-6 w-6 animate-spin" /> : <Upload className="h-6 w-6 mr-2" />}
                {uploadingBg ? "Enviando..." : "Upload de imagem em alta resolução"}
              </Button>
            )}
            {loginVisual.mode === "full" && !loginVisual.background_url && (
              <p className="text-xs text-amber-600">⚠ Modo "Preencher tela toda" requer uma imagem de fundo.</p>
            )}
          </div>
        </div>

        {/* AI API Keys Section */}
        <div className="pt-6 border-t">
          <h2 className="text-lg font-bold mb-1 flex items-center gap-2">
            <Bot className="h-5 w-5 text-primary" /> Chaves de API — Inteligência Artificial
          </h2>
          <p className="text-xs text-muted-foreground mb-4">
            Configure as chaves para ativar o processamento dual-AI (Groq + Gemini) na extração de links e o AI Strategy Chamber.
            As chaves são armazenadas de forma segura e nunca expostas ao frontend.
          </p>

          <div className="space-y-4">
            {/* Gemini Key */}
            <div className="space-y-2">
              <Label className="flex items-center gap-2">
                <KeyRound className="h-3.5 w-3.5" />
                Gemini API Key
                {geminiKeySet && (
                  <span className="inline-flex items-center gap-1 text-xs text-emerald-600 font-medium">
                    <CheckCircle2 className="h-3 w-3" /> Configurada
                  </span>
                )}
                {!geminiKeySet && (
                  <span className="inline-flex items-center gap-1 text-xs text-amber-600 font-medium">
                    <AlertCircle className="h-3 w-3" /> Não configurada
                  </span>
                )}
              </Label>
              <div className="flex gap-2">
                <div className="relative flex-1">
                  <Input
                    type={showGeminiKey ? "text" : "password"}
                    placeholder={geminiKeySet ? "••••••••••••••••••••••• (clique para substituir)" : "Cole sua Gemini API Key aqui..."}
                    value={geminiKey}
                    onChange={e => setGeminiKey(e.target.value)}
                    className="pr-10 font-mono text-sm"
                    autoComplete="off"
                  />
                  <button
                    type="button"
                    onClick={() => setShowGeminiKey(v => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground transition-colors"
                  >
                    {showGeminiKey ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>
              <p className="text-xs text-muted-foreground">
                Obtenha em{" "}
                <a href="https://aistudio.google.com/app/apikey" target="_blank" rel="noopener noreferrer" className="text-primary underline">
                  aistudio.google.com
                </a>
              </p>
            </div>

            {/* Groq Key */}
            <div className="space-y-2">
              <Label className="flex items-center gap-2">
                <KeyRound className="h-3.5 w-3.5" />
                Groq API Key
                {groqKeySet && (
                  <span className="inline-flex items-center gap-1 text-xs text-emerald-600 font-medium">
                    <CheckCircle2 className="h-3 w-3" /> Configurada
                  </span>
                )}
                {!groqKeySet && (
                  <span className="inline-flex items-center gap-1 text-xs text-amber-600 font-medium">
                    <AlertCircle className="h-3 w-3" /> Não configurada
                  </span>
                )}
              </Label>
              <div className="flex gap-2">
                <div className="relative flex-1">
                  <Input
                    type={showGroqKey ? "text" : "password"}
                    placeholder={groqKeySet ? "••••••••••••••••••••••• (clique para substituir)" : "Cole sua Groq API Key aqui..."}
                    value={groqKey}
                    onChange={e => setGroqKey(e.target.value)}
                    className="pr-10 font-mono text-sm"
                    autoComplete="off"
                  />
                  <button
                    type="button"
                    onClick={() => setShowGroqKey(v => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground transition-colors"
                  >
                    {showGroqKey ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>
              <p className="text-xs text-muted-foreground">
                Obtenha em{" "}
                <a href="https://console.groq.com/keys" target="_blank" rel="noopener noreferrer" className="text-primary underline">
                  console.groq.com
                </a>
              </p>
            </div>

            <Button
              onClick={onSaveAiKeys}
              disabled={savingAiKeys || (!geminiKey && !groqKey)}
              className="w-full rounded-xl font-bold"
              variant="secondary"
            >
              {savingAiKeys ? (
                <><Loader2 className="h-4 w-4 animate-spin mr-2" /> Salvando chaves...</>
              ) : (
                <><KeyRound className="h-4 w-4 mr-2" /> Salvar Chaves AI</>
              )}
            </Button>

            {(geminiKeySet || groqKeySet) && (
              <div className="rounded-xl bg-emerald-50 dark:bg-emerald-950/20 border border-emerald-200 dark:border-emerald-800 p-3">
                <p className="text-xs text-emerald-700 dark:text-emerald-400 font-medium flex items-center gap-1.5">
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  Sistema dual-AI ativo: {[geminiKeySet && "Gemini", groqKeySet && "Groq"].filter(Boolean).join(" + ")}
                </p>
                <p className="text-xs text-emerald-600 dark:text-emerald-500 mt-1">
                  A extração de links do Mercado Livre agora usa IA para resolver URLs encurtadas e extrair IDs de produto com precisão.
                </p>
              </div>
            )}
          </div>
        </div>

        <PushNotificationsCard />

        <Button onClick={onSave} disabled={saving} className="w-full rounded-full font-bold h-12 shadow-lg shadow-primary/20">
          {saving ? "Salvando..." : "Salvar Configurações"}
          <Save className="ml-2 h-4 w-4" />
        </Button>
      </div>
    </div>
  );
}

function PushNotificationsCard() {
  const { user } = useAuth();
  const [perm, setPerm] = useState<NotificationPermission | "unsupported">(
    typeof window !== "undefined" && "Notification" in window ? Notification.permission : "unsupported",
  );
  const [busy, setBusy] = useState(false);
  const [token, setToken] = useState<string | null>(null);

  const activate = async () => {
    if (!user) return;
    setBusy(true);
    try {
      const mod = await import("@/lib/push-notifications");
      const t = await mod.requestPushPermissionAndSaveToken(user.id);
      setPerm(typeof Notification !== "undefined" ? Notification.permission : "unsupported");
      if (t) {
        setToken(t);
        toast.success("Notificações push ativadas e token salvo!");
      } else if (typeof Notification !== "undefined" && Notification.permission === "denied") {
        toast.error("Permissão negada — libere nas configurações do navegador.");
      } else {
        toast.error("Não foi possível gerar o token. Verifique o appId do Firebase.");
      }
    } catch (e) {
      console.error(e);
      toast.error("Erro ao ativar notificações");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="rounded-2xl border bg-card p-6">
      <h2 className="text-lg font-bold mb-4 flex items-center gap-2">
        <Smartphone className="h-5 w-5 text-primary" /> Notificações Push (FCM)
      </h2>
      <p className="text-sm text-muted-foreground mb-3">
        Ative as notificações push neste dispositivo. O token gerado é salvo em
        <code className="ml-1 text-xs">profiles.fcm_token</code>.
      </p>
      <div className="mb-3 text-xs text-muted-foreground">
        Status atual: <strong className="text-foreground">{perm}</strong>
      </div>
      <Button
        onClick={activate}
        disabled={busy || perm === "unsupported" || perm === "granted" || !user}
        className="w-full rounded-full"
      >
        {busy ? "Ativando..." : perm === "granted" ? "Já ativado" : "Ativar notificações push"}
      </Button>
      {perm === "granted" && (
        <Button
          variant="outline"
          className="mt-2 w-full rounded-full"
          onClick={async () => {
            if (!user?.email) return toast.error("Sem email do usuário");
            try {
              const { sendAdminNotification } = await import("@/lib/srv/notifications.functions");
              const res: any = await (sendAdminNotification as any)({
                data: {
                  title: "🔔 Teste Afilishop",
                  body: "Push real via FCM HTTP v1 — chegou? Está funcionando!",
                  type: "admin",
                  target: "user",
                  userEmail: user.email,
                  link: "/",
                },
              });
              const push = res?.push;
              if (push?.skipped) toast.error("FIREBASE_SERVICE_ACCOUNT não configurado.");
              else if (push?.sent > 0) toast.success(`Push enviado (${push.sent} dispositivo${push.sent>1?'s':''}). Tag: ${push.tag?.slice(-8)}`);
              else if (push?.failed > 0) toast.error(`Falhou em ${push.failed} dispositivo(s) — veja os logs.`);
              else toast.warning("Nenhum token FCM encontrado para este usuário. Reative o push.");
            } catch (e: any) {
              console.error(e);
              toast.error("Falha ao enviar teste: " + (e?.message || "erro"));
            }
          }}
        >
          Enviar push de teste (FCM real)
        </Button>
      )}
      {token && (
        <p className="mt-3 break-all text-[10px] text-muted-foreground">
          Token: {token.slice(0, 40)}…
        </p>
      )}
    </div>
  );
}