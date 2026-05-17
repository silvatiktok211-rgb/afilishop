import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useState, useEffect, useRef } from "react";
import { LogOut, ShieldCheck, Edit3, Sparkles, Settings as SettingsIcon, Camera, Trash2, ArrowLeft, Loader2, User, Crown, Heart } from "lucide-react";
import { VerificationBadge } from "@/components/VerificationBadge";
import { VipAffiliateLinks } from "@/components/VipAffiliateLinks";
import { useSubscription } from "@/hooks/useSubscription";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import { Textarea } from "@/components/ui/textarea";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

function AccountPage() {
  const { user, profile, isAdmin, isEditor, canManageProducts, signOut, loading, refreshProfile } = useAuth();
  const { balance, award } = usePoints();
  const { sub } = useSubscription();
  const isVip = (sub?.tier ?? 0) >= 3;
  const navigate = useNavigate();
  const [isEditing, setIsEditing] = useState(false);
  const [newName, setNewName] = useState("");
  const [avatarUrl, setAvatarUrl] = useState("");
  const [isUpdating, setIsUpdating] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteFeedback, setDeleteFeedback] = useState("");
  const [siteSettings, setSiteSettings] = useState<any>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
    if (profile) {
      setNewName(profile.display_name || "");
      setAvatarUrl(profile.avatar_url || "");
    }
    
    const fetchSettings = async () => {
      const { data } = await supabase.from("site_settings").select("*").single();
      setSiteSettings(data);
    };
    fetchSettings();
  }, [loading, user, navigate, profile]);

  if (!user) return null;

  const handleUpdateProfile = async () => {
    if (!user) return;
    setIsUpdating(true);
    try {
      const { error } = await supabase
        .from("profiles")
        .update({
          display_name: newName,
          avatar_url: avatarUrl,
          updated_at: new Date().toISOString(),
        })
        .eq("id", user.id);

      if (error) throw error;
      
      await refreshProfile();
      toast.success("Perfil atualizado com sucesso!");
      setIsEditing(false);
    } catch (error: any) {
      toast.error("Erro ao atualizar perfil: " + error.message);
    } finally {
      setIsUpdating(false);
    }
  };

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !user) return;

    setIsUpdating(true);
    try {
      const fileExt = file.name.split(".").pop();
      const filePath = `${user.id}/${Math.random()}.${fileExt}`;

      const { error: uploadError } = await supabase.storage
        .from("avatars")
        .upload(filePath, file);

      if (uploadError) throw uploadError;

      const { data: { publicUrl } } = supabase.storage
        .from("avatars")
        .getPublicUrl(filePath);

      setAvatarUrl(publicUrl);
      toast.success("Foto carregada! Salve para aplicar.");
    } catch (error: any) {
      toast.error("Erro no upload: " + error.message);
    } finally {
      setIsUpdating(false);
    }
  };

  const handleDeleteAccount = async () => {
    setIsDeleting(true);
    try {
      // Direct deletion call
      const { error: rpcError } = await supabase.rpc("delete_user_account");
      if (rpcError) throw rpcError;

      // Absolute and instant cleanup
      window.localStorage.clear();
      window.sessionStorage.clear();
      
      // Fire sign out but don't wait if it hangs
      supabase.auth.signOut().finally(() => {
        window.location.replace("/");
      });
      
      // Safety redirect if signOut hangs
      setTimeout(() => {
        window.location.replace("/");
      }, 500);
      
      toast.success("Conta excluída definitivamente.");
    } catch (error: any) {
      console.error("Delete account error:", error);
      toast.error("Erro ao excluir conta: " + error.message);
      setIsDeleting(false);
    }
  };

  const adsEnabled = siteSettings?.ads_enabled !== false;
  // @ts-ignore - locale exists in DB
  const isRegionDisabled = siteSettings?.disabled_regions?.includes(profile?.locale || "");
  const showAds = adsEnabled && !isRegionDisabled;

  return (
    <div className="px-4 py-6 max-w-2xl mx-auto pb-24">
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-display font-bold">Minha conta</h1>
        {isEditing ? (
          <Button variant="ghost" size="sm" onClick={() => setIsEditing(false)}>
            <ArrowLeft className="h-4 w-4 mr-2" /> Voltar
          </Button>
        ) : (
          <Button variant="outline" size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4 mr-2" /> Editar
          </Button>
        )}
      </div>

      <div className="rounded-2xl border border-border bg-card p-6 shadow-sm">
        <div className="flex flex-col items-center gap-4 mb-6">
          <div className="relative group">
            <Avatar className="h-24 w-24 border-2 border-primary/20">
              <AvatarImage src={avatarUrl || undefined} />
              <AvatarFallback className="bg-primary/10 text-primary text-2xl font-bold">
                {profile?.display_name?.charAt(0) || user.email?.charAt(0).toUpperCase()}
              </AvatarFallback>
            </Avatar>
            {isEditing && (
              <label 
                className="absolute bottom-0 right-0 p-1.5 bg-primary text-white rounded-full cursor-pointer shadow-lg hover:scale-110 transition-transform"
                onClick={() => fileRef.current?.click()}
              >
                <Camera className="h-4 w-4" />
                <input ref={fileRef} type="file" className="hidden" accept="image/*" onChange={handleFileUpload} disabled={isUpdating} />
              </label>
            )}
          </div>
          
          {!isEditing && (
            <div className="text-center">
              <div className="flex items-center justify-center gap-2">
                <p className="font-bold text-xl">{profile?.display_name || "Usuário"}</p>
                <VerificationBadge type={profile?.verification_type || "none"} />
                {isVip && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-gradient-to-r from-yellow-400 to-orange-500 px-2 py-0.5 text-[10px] font-bold text-white shadow-md">
                    <Crown className="h-3 w-3" /> VIP
                  </span>
                )}
              </div>
              <p className="text-sm text-muted-foreground">{user.email}</p>
            </div>
          )}
        </div>

        {isEditing ? (
          <div className="space-y-4">
            <div className="space-y-2">
              <Label htmlFor="name">Nome de exibição</Label>
              <Input 
                id="name" 
                value={newName} 
                onChange={(e) => setNewName(e.target.value)} 
                placeholder="Como quer ser chamado?"
              />
            </div>
            
            <div className="space-y-2">
              <Label htmlFor="avatar">URL da foto (ou faça upload acima)</Label>
              <Input 
                id="avatar" 
                value={avatarUrl} 
                onChange={(e) => setAvatarUrl(e.target.value)} 
                placeholder="https://exemplo.com/foto.jpg"
              />
            </div>

            <Button 
              className="w-full mt-4" 
              onClick={handleUpdateProfile} 
              disabled={isUpdating}
            >
              {isUpdating ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : null}
              Salvar Alterações
            </Button>
          </div>
        ) : (
          <div className="flex flex-wrap justify-center gap-2 mt-2">
            {isAdmin && (
              <span className="inline-flex items-center gap-1 rounded-full bg-primary/10 px-3 py-1 text-xs font-semibold text-primary">
                <ShieldCheck className="h-3 w-3" /> Administrador
              </span>
            )}
            {!isAdmin && isEditor && (
              <span className="inline-flex items-center gap-1 rounded-full bg-accent px-3 py-1 text-xs font-semibold text-accent-foreground">
                <Edit3 className="h-3 w-3" /> Editor
              </span>
            )}
          </div>
        )}
      </div>

      <div className="mt-4 rounded-2xl border border-border bg-gradient-to-br from-primary/15 to-primary/5 p-4 flex items-center gap-3">
        <div className="h-11 w-11 rounded-full bg-primary/20 flex items-center justify-center">
          <Sparkles className="h-5 w-5 text-primary" />
        </div>
        <div className="flex-1">
          <p className="text-xs uppercase tracking-wider text-muted-foreground">Seus pontos</p>
          <p className="text-xl font-display font-bold text-primary">{balance.toLocaleString("pt-BR")}</p>
        </div>
      </div>

      {showAds && (
        <Button 
          variant="outline" 
          className="mt-3 w-full rounded-2xl border-dashed border-primary/40 bg-primary/5 hover:bg-primary/10 h-auto py-4 flex flex-col items-center gap-1"
          onClick={() => {
            toast.info("Simulando anúncio...");
            setTimeout(() => {
              award("ad_watched", "demo_ad");
              toast.success("Você ganhou 10 pontos!");
            }, 2000);
          }}
        >
          <div className="flex items-center gap-2 text-primary font-bold">
            <Sparkles className="h-4 w-4" /> Assistir anúncio e ganhar pontos
          </div>
          <span className="text-[10px] text-muted-foreground font-medium">+10 pontos por vídeo assistido</span>
        </Button>
      )}

      <div className="mt-6 space-y-3">
        <h3 className="text-sm font-semibold text-muted-foreground px-1 uppercase tracking-wider">Navegação</h3>
        
        {canManageProducts && (
          <Link to="/admin" className="flex items-center gap-3 rounded-2xl border border-border bg-card p-4 hover:bg-secondary transition-colors">
            <div className="h-10 w-10 rounded-xl bg-accent/10 flex items-center justify-center">
              <ShieldCheck className="h-5 w-5 text-accent-foreground" />
            </div>
            <div className="flex-1">
              <p className="font-semibold">Painel Administrativo</p>
              <p className="text-sm text-muted-foreground">Gerenciar o aplicativo</p>
            </div>
          </Link>
        )}

        <Link to="/notificacoes" className="flex items-center gap-3 rounded-2xl border border-border bg-card p-4 hover:bg-secondary transition-colors">
          <div className="h-10 w-10 rounded-xl bg-primary/10 flex items-center justify-center">
            <Sparkles className="h-5 w-5 text-primary" />
          </div>
          <div className="flex-1">
            <p className="font-semibold">Notificações</p>
            <p className="text-sm text-muted-foreground">Alertas e novidades</p>
          </div>
        </Link>
        <Link to="/favoritos" className="flex items-center gap-3 rounded-2xl border border-border bg-card p-4 hover:bg-secondary transition-colors">
          <div className="h-10 w-10 rounded-xl bg-red-500/10 flex items-center justify-center">
            <Heart className="h-5 w-5 text-red-500" />
          </div>
          <div className="flex-1">
            <p className="font-semibold">Meus favoritos</p>
            <p className="text-sm text-muted-foreground">Produtos que você salvou</p>
          </div>
        </Link>
      </div>

      <VipAffiliateLinks />

      <div className="mt-10 space-y-4">
        <Button 
          variant="outline" 
          className="w-full rounded-2xl h-12 border-red-100 text-red-600 hover:bg-red-50 hover:text-red-700 hover:border-red-200" 
          onClick={() => { 
            toast.success("Saindo...");
            signOut();
          }}
        >
          <LogOut className="mr-2 h-4 w-4" /> Sair da conta
        </Button>

        <AlertDialog>
          <AlertDialogTrigger asChild>
            <Button variant="ghost" className="w-full text-muted-foreground text-xs hover:text-red-500">
              <Trash2 className="mr-2 h-3 w-3" /> Excluir minha conta permanentemente
            </Button>
          </AlertDialogTrigger>
          <AlertDialogContent className="rounded-3xl border-none shadow-2xl">
            <AlertDialogHeader>
              <AlertDialogTitle className="text-2xl font-display font-bold text-center">Ah que pena, vai nos deixar? 😢</AlertDialogTitle>
              <AlertDialogDescription className="text-center pt-2">
                Trabalhamos muito para trazer a melhor experiência para você. 
                <div className="mt-4 p-4 bg-secondary rounded-2xl text-left">
                  <p className="font-semibold text-foreground mb-2 text-sm">O que podemos mudar para você ficar com a gente?</p>
                  <Textarea 
                    placeholder="Sua opinião é muito importante..." 
                    className="bg-background border-none resize-none h-24 text-sm"
                    value={deleteFeedback}
                    onChange={(e) => setDeleteFeedback(e.target.value)}
                  />
                </div>
                <p className="mt-4 text-xs font-medium text-red-500">
                  Atenção: Esta ação é irreversível. Todos os seus dados e pontos serão perdidos.
                </p>
              </AlertDialogDescription>
            </AlertDialogHeader>
            <AlertDialogFooter className="flex-col sm:flex-col gap-2 pt-4">
              <AlertDialogAction 
                onClick={handleDeleteAccount}
                className="w-full bg-red-500 hover:bg-red-600 rounded-full h-12"
                disabled={isDeleting}
              >
                {isDeleting ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : null}
                Confirmar exclusão definitiva
              </AlertDialogAction>
              <AlertDialogCancel className="w-full rounded-full h-12 border-none bg-secondary hover:bg-secondary/80">
                Ficar no Afilishop
              </AlertDialogCancel>
            </AlertDialogFooter>
          </AlertDialogContent>
        </AlertDialog>
      </div>
    </div>
  );
}