import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useState, useEffect, useRef } from "react";
import {
  LogOut,
  ShieldCheck,
  Edit3,
  Sparkles,
  Camera,
  Trash2,
  ArrowLeft,
  Loader2,
  Crown,
  Heart,
  Share2,
  Settings as SettingsIcon,
  Bell,
  CheckCircle2,
  Flame,
  Users,
  ShoppingBag,
  Play,
  Info,
  TrendingUp,
} from "lucide-react";
import { VerificationBadge } from "@/components/VerificationBadge";
import { VipAffiliateLinks } from "@/components/VipAffiliateLinks";
import { useSubscription } from "@/hooks/useSubscription";
import { useVip } from "@/hooks/useVip";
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
import { EngagementCard } from "@/components/engagement/EngagementCard";
import { StreakBar } from "@/components/engagement/StreakBar";
import { PosicaoProduto } from "@/components/engagement/PosicaoProduto";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

type TabKey = "videos" | "produtos" | "favoritos" | "sobre";

function AccountPage() {
  const { user, profile, isAdmin, isEditor, canManageProducts, signOut, loading, refreshProfile } = useAuth();
  const { balance, award } = usePoints();
  const { sub } = useSubscription();
  const { isVip } = useVip();
  const isVip = (sub?.tier ?? 0) >= 3;
  const navigate = useNavigate();
  const [isEditing, setIsEditing] = useState(false);
  const [newName, setNewName] = useState("");
  const [avatarUrl, setAvatarUrl] = useState("");
  const [isUpdating, setIsUpdating] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteFeedback, setDeleteFeedback] = useState("");
  const [siteSettings, setSiteSettings] = useState<any>(null);
  const [activeTab, setActiveTab] = useState<TabKey>("videos");
  const [myVideos, setMyVideos] = useState<any[]>([]);
  const [myProducts, setMyProducts] = useState<any[]>([]);
  const [followersCount, setFollowersCount] = useState(0);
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

    if (user) {
      (async () => {
        const [{ data: vids }, { data: prods }, { count: fc }] = await Promise.all([
          supabase
            .from("social_videos")
            .select("id,video_url,thumbnail_url,description,likes_count,views_count,product_title,product_price")
            .eq("user_id", user.id)
            .eq("is_active", true)
            .order("created_at", { ascending: false }),
          supabase
            .from("products")
            .select("id,title,price,old_price,image_url,discount_percentage,affiliate_url")
            .eq("created_by", user.id)
            .order("created_at", { ascending: false })
            .limit(20),
          supabase
            .from("user_follows")
            .select("*", { count: "exact", head: true })
            .eq("following_id", user.id),
        ]);
        setMyVideos(vids || []);
        setMyProducts(prods || []);
        setFollowersCount(fc || 0);
      })();
    }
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

      const { error: uploadError } = await supabase.storage.from("avatars").upload(filePath, file);
      if (uploadError) throw uploadError;

      const {
        data: { publicUrl },
      } = supabase.storage.from("avatars").getPublicUrl(filePath);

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
      const { error: rpcError } = await supabase.rpc("delete_user_account");
      if (rpcError) throw rpcError;

      window.localStorage.clear();
      window.sessionStorage.clear();

      supabase.auth.signOut().finally(() => {
        window.location.replace("/");
      });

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

  const handleShareProfile = async () => {
    const url = typeof window !== "undefined" ? window.location.href : "";
    const shareData = {
      title: profile?.display_name || "AfiliShop",
      text: `Confira o perfil de ${profile?.display_name || "este criador"} no AfiliShop`,
      url,
    };
    try {
      if (typeof navigator !== "undefined" && (navigator as any).share) {
        await (navigator as any).share(shareData);
      } else {
        await navigator.clipboard.writeText(url);
        toast.success("Link do perfil copiado!");
      }
    } catch {
      /* user cancelled */
    }
  };

  const adsEnabled = siteSettings?.ads_enabled !== false;
  // @ts-ignore - locale exists in DB
  const isRegionDisabled = siteSettings?.disabled_regions?.includes(profile?.locale || "");
  const showAds = adsEnabled && !isRegionDisabled;

  const username = (profile?.display_name || user.email?.split("@")[0] || "user")
    .toString()
    .toLowerCase()
    .replace(/\s+/g, "");

  // Real numbers from DB
  const totalLikes = myVideos.reduce((s, v) => s + (v.likes_count || 0), 0);
  const followers = followersCount;
  const likes = totalLikes;
  const vendas = Math.max(0, Math.round(balance / 25));
  const produtos = myProducts.length;

  const tierTier = sub?.tier ?? 0;
  const tierLabel = tierTier >= 3 ? "VIP" : tierTier >= 1 ? "PRO" : "FREE";

  // VIP progress (visual only)
  const vipProgress = Math.min(100, Math.round((balance % 1000) / 10));

  const fmt = (n: number) =>
    n >= 1000 ? `${(n / 1000).toFixed(n >= 10000 ? 0 : 1).replace(".0", "")}k` : n.toLocaleString("pt-BR");

  return (
    <div className="min-h-screen bg-[#F5F5F5] pb-28">
      {/* Top bar */}
      <div className="sticky top-0 z-30 bg-white/90 backdrop-blur-md border-b border-[#E5E7EB]">
        <div className="max-w-2xl mx-auto px-4 h-14 flex items-center justify-between">
          <button
            onClick={() => navigate({ to: "/" })}
            className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-[#FF6B00]/10 text-[#111827] transition"
            aria-label="Voltar"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <p className="font-semibold text-[#111827] text-sm tracking-tight">@{username}</p>
          <div className="flex items-center gap-1">
            <button
              onClick={handleShareProfile}
              className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-[#FF6B00]/10 text-[#111827] transition"
              aria-label="Compartilhar"
            >
              <Share2 className="h-5 w-5" />
            </button>
            <Link
              to="/conta/configuracoes"
              className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-[#FF6B00]/10 text-[#111827] transition"
              aria-label="Configurações"
            >
              <SettingsIcon className="h-5 w-5" />
            </Link>
          </div>
        </div>
      </div>

      <div className="max-w-2xl mx-auto px-4">
        {/* Hero card */}
        <div className="relative mt-4 rounded-3xl bg-white shadow-[0_8px_30px_-12px_rgba(255,107,0,0.18)] border border-[#E5E7EB] overflow-hidden">
          {/* Decorative glow */}
          <div className="absolute -top-20 -right-20 h-56 w-56 rounded-full bg-[#FF6B00]/15 blur-3xl pointer-events-none" />
          <div className="absolute -bottom-24 -left-16 h-56 w-56 rounded-full bg-[#FF7F24]/10 blur-3xl pointer-events-none" />

          <div className="relative px-5 pt-8 pb-6 flex flex-col items-center">
            {/* Avatar */}
            <div className="relative">
              <div className="p-[3px] rounded-full bg-gradient-to-br from-[#FF6B00] via-[#FF7F24] to-[#FF6B00] shadow-[0_0_30px_-4px_rgba(255,107,0,0.55)]">
                <Avatar className="h-28 w-28 border-4 border-white">
                  <AvatarImage src={avatarUrl || undefined} />
                  <AvatarFallback className="bg-[#FFF1E6] text-[#FF6B00] text-3xl font-bold">
                    {profile?.display_name?.charAt(0) || user.email?.charAt(0).toUpperCase()}
                  </AvatarFallback>
                </Avatar>
              </div>
              {isEditing && (
                <label
                  className="absolute bottom-1 right-1 p-2 bg-[#FF6B00] text-white rounded-full cursor-pointer shadow-lg hover:scale-110 transition-transform"
                  onClick={() => fileRef.current?.click()}
                >
                  <Camera className="h-4 w-4" />
                  <input
                    ref={fileRef}
                    type="file"
                    className="hidden"
                    accept="image/*"
                    onChange={handleFileUpload}
                    disabled={isUpdating}
                  />
                </label>
              )}
              {/* Tier badge floating */}
              <span
                className={`absolute -bottom-1 left-1/2 -translate-x-1/2 inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10px] font-extrabold tracking-wide shadow-md ${
                  tierLabel === "VIP"
                    ? "bg-gradient-to-r from-[#FF6B00] to-[#FF7F24] text-white"
                    : tierLabel === "PRO"
                      ? "bg-[#111827] text-white"
                      : "bg-white text-[#FF6B00] border border-[#FF6B00]/30"
                }`}
              >
                {tierLabel === "VIP" && <Crown className="h-3 w-3" />} {tierLabel}
              </span>
            </div>

            {/* Name + badges */}
            <div className="mt-5 flex items-center gap-2 flex-wrap justify-center">
              <h1 className="text-xl font-bold text-[#111827] tracking-tight">
                {profile?.display_name || "Usuário"}
              </h1>
              <VerificationBadge type={profile?.verification_type || "none"} />
              {profile?.verification_type && profile.verification_type !== "none" && (
                <CheckCircle2 className="h-4 w-4 text-[#FF6B00]" />
              )}
            </div>
            <p className="text-xs text-[#6B7280] mt-0.5">@{username}</p>

            {/* Bio */}
            <p className="mt-3 text-sm text-[#111827] text-center max-w-sm leading-relaxed">
              <Flame className="inline h-4 w-4 text-[#FF6B00] -mt-0.5 mr-1" />
              Especialista em promoções e ofertas virais
            </p>

            {/* Stats */}
            <div className="mt-5 grid grid-cols-4 gap-2 w-full">
              {[
                { label: "Seguidores", value: fmt(followers), icon: Users },
                { label: "Curtidas", value: fmt(likes), icon: Heart },
                { label: "Vendas", value: fmt(vendas), icon: ShoppingBag },
                { label: "Produtos", value: fmt(produtos), icon: TrendingUp },
              ].map((s) => (
                <div
                  key={s.label}
                  className="rounded-2xl bg-[#F5F5F5] border border-[#E5E7EB] py-2.5 px-1 flex flex-col items-center justify-center hover:border-[#FF6B00]/40 hover:bg-white transition-all"
                >
                  <s.icon className="h-3.5 w-3.5 text-[#FF6B00] mb-0.5" />
                  <p className="text-sm font-bold text-[#111827] leading-tight">{s.value}</p>
                  <p className="text-[10px] text-[#6B7280] leading-tight">{s.label}</p>
                </div>
              ))}
            </div>

            {/* Action buttons */}
            {!isEditing ? (
              <div className="mt-5 w-full flex items-center gap-2">
                <Button
                  onClick={() => setIsEditing(true)}
                  className="flex-1 h-11 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white font-semibold shadow-[0_8px_20px_-6px_rgba(255,107,0,0.6)] transition-all hover:scale-[1.02]"
                >
                  <Edit3 className="h-4 w-4 mr-2" /> Editar perfil
                </Button>
                <button
                  onClick={handleShareProfile}
                  className="h-11 w-11 rounded-full bg-white border border-[#E5E7EB] flex items-center justify-center text-[#111827] hover:border-[#FF6B00] hover:text-[#FF6B00] transition"
                  aria-label="Compartilhar"
                >
                  <Share2 className="h-4 w-4" />
                </button>
                <Link
                  to="/favoritos"
                  className="h-11 w-11 rounded-full bg-white border border-[#E5E7EB] flex items-center justify-center text-[#111827] hover:border-[#FF6B00] hover:text-[#FF6B00] transition"
                  aria-label="Favoritos"
                >
                  <Heart className="h-4 w-4" />
                </Link>
              </div>
            ) : (
              <div className="mt-5 w-full space-y-3 animate-fade-in">
                <div className="space-y-1.5">
                  <Label htmlFor="name" className="text-xs text-[#6B7280]">
                    Nome de exibição
                  </Label>
                  <Input
                    id="name"
                    value={newName}
                    onChange={(e) => setNewName(e.target.value)}
                    placeholder="Como quer ser chamado?"
                    className="rounded-xl border-[#E5E7EB] focus-visible:ring-[#FF6B00]"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="avatar" className="text-xs text-[#6B7280]">
                    URL da foto (ou faça upload no avatar)
                  </Label>
                  <Input
                    id="avatar"
                    value={avatarUrl}
                    onChange={(e) => setAvatarUrl(e.target.value)}
                    placeholder="https://exemplo.com/foto.jpg"
                    className="rounded-xl border-[#E5E7EB] focus-visible:ring-[#FF6B00]"
                  />
                </div>
                <div className="flex gap-2 pt-1">
                  <Button
                    variant="outline"
                    onClick={() => setIsEditing(false)}
                    className="flex-1 rounded-full border-[#E5E7EB]"
                  >
                    Cancelar
                  </Button>
                  <Button
                    onClick={handleUpdateProfile}
                    disabled={isUpdating}
                    className="flex-1 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white"
                  >
                    {isUpdating ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : null}
                    Salvar
                  </Button>
                </div>
              </div>
            )}

            {/* Roles */}
            {!isEditing && (isAdmin || isEditor) && (
              <div className="mt-4 flex flex-wrap justify-center gap-2">
                {isAdmin && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-[#FF6B00]/10 px-3 py-1 text-xs font-semibold text-[#FF6B00]">
                    <ShieldCheck className="h-3 w-3" /> Administrador
                  </span>
                )}
                {!isAdmin && isEditor && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-[#111827]/5 px-3 py-1 text-xs font-semibold text-[#111827]">
                    <Edit3 className="h-3 w-3" /> Editor
                  </span>
                )}
              </div>
            )}
          </div>
        </div>

        {/* Points + VIP progress */}
        <div className="mt-4 rounded-3xl bg-white border border-[#E5E7EB] p-4 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="h-12 w-12 rounded-2xl bg-gradient-to-br from-[#FF6B00] to-[#FF7F24] flex items-center justify-center shadow-[0_8px_20px_-6px_rgba(255,107,0,0.55)]">
              <Sparkles className="h-6 w-6 text-white" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-semibold">Seus pontos</p>
              <p className="text-2xl font-extrabold text-[#111827] leading-tight">
                {balance.toLocaleString("pt-BR")}
              </p>
            </div>
            <span className="text-[10px] font-bold text-[#FF6B00] bg-[#FF6B00]/10 rounded-full px-2 py-1">
              {tierLabel}
            </span>
          </div>
          <div className="mt-3">
            <div className="flex items-center justify-between text-[10px] text-[#6B7280] mb-1">
              <span>Progresso para próximo nível</span>
              <span className="font-bold text-[#FF6B00]">{vipProgress}%</span>
            </div>
            <div className="h-2 rounded-full bg-[#F5F5F5] overflow-hidden">
              <div
                className="h-full rounded-full bg-gradient-to-r from-[#FF6B00] to-[#FF7F24] transition-all"
                style={{ width: `${vipProgress}%` }}
              />
          </div>
        </div>

        {/* Engajamento: streak + oportunidades perdidas */}
        {canManageProducts || isVip || produtos > 0 ? (
          <div className="mt-4 space-y-3">
            {(profile as any)?.streak_atual > 0 && (
              <StreakBar
                streak={(profile as any).streak_atual}
                beneficio={(profile as any).beneficio_streak ?? null}
              />
            )}
            <EngagementCard />
          </div>
        ) : null}
        </div>

        {showAds && (
          <button
            onClick={() => {
              toast.info("Simulando anúncio...");
              setTimeout(() => {
                award("ad_watched", "demo_ad");
                toast.success("Você ganhou 10 pontos!");
              }, 2000);
            }}
            className="mt-3 w-full rounded-2xl border border-dashed border-[#FF6B00]/40 bg-[#FF6B00]/5 hover:bg-[#FF6B00]/10 py-4 flex flex-col items-center gap-1 transition"
          >
            <div className="flex items-center gap-2 text-[#FF6B00] font-bold text-sm">
              <Sparkles className="h-4 w-4" /> Assistir anúncio e ganhar pontos
            </div>
            <span className="text-[10px] text-[#6B7280] font-medium">+10 pontos por vídeo assistido</span>
          </button>
        )}

        {/* Tabs */}
        <div className="mt-5 sticky top-14 z-20 bg-[#F5F5F5]/95 backdrop-blur-md -mx-4 px-4 py-2 border-b border-[#E5E7EB]">
          <div className="flex items-center justify-around">
            {([
              { k: "videos", label: "Vídeos", icon: Play },
              { k: "produtos", label: "Produtos", icon: ShoppingBag },
              { k: "favoritos", label: "Favoritos", icon: Heart },
              { k: "sobre", label: "Sobre", icon: Info },
            ] as { k: TabKey; label: string; icon: any }[]).map((t) => {
              const active = activeTab === t.k;
              return (
                <button
                  key={t.k}
                  onClick={() => setActiveTab(t.k)}
                  className="relative flex flex-col items-center gap-1 px-3 py-2 transition"
                >
                  <t.icon
                    className={`h-5 w-5 transition ${active ? "text-[#FF6B00]" : "text-[#6B7280]"}`}
                  />
                  <span
                    className={`text-[11px] font-semibold transition ${
                      active ? "text-[#111827]" : "text-[#6B7280]"
                    }`}
                  >
                    {t.label}
                  </span>
                  <span
                    className={`absolute -bottom-2 h-[3px] rounded-full bg-[#FF6B00] transition-all duration-300 ${
                      active ? "w-8 opacity-100" : "w-0 opacity-0"
                    }`}
                  />
                </button>
              );
            })}
          </div>
        </div>

        {/* Tab content */}
        <div className="mt-4">
          {activeTab === "videos" && (
            <div className="animate-fade-in">
              {myVideos.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-[#FF6B00]/40 bg-white p-8 text-center">
                  <Play className="h-8 w-8 text-[#FF6B00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">Nenhum vídeo ainda</p>
                  <p className="text-xs text-[#6B7280] mt-1 mb-4">
                    {(sub?.tier ?? 0) >= 2 || isAdmin || isEditor
                      ? "Compartilhe seu primeiro vídeo de promoção"
                      : "Faça upgrade para VIP e poste seus vídeos"}
                  </p>
                  {((sub?.tier ?? 0) >= 2 || isAdmin || isEditor) && (
                    <Link
                      to="/postar"
                      className="inline-flex items-center gap-1 h-9 px-4 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white text-xs font-semibold transition"
                    >
                      <Play className="h-3 w-3" /> Postar vídeo
                    </Link>
                  )}
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-3">
                  {myVideos.map((v) => (
                    <Link
                      key={v.id}
                      to="/videos"
                      className="relative rounded-2xl overflow-hidden bg-black border border-[#E5E7EB] aspect-[9/14] block shadow-sm hover:shadow-md hover:-translate-y-0.5 transition"
                    >
                      {v.thumbnail_url ? (
                        <img src={v.thumbnail_url} className="h-full w-full object-cover" />
                      ) : (
                        <video src={v.video_url} className="h-full w-full object-cover" muted preload="metadata" />
                      )}
                      <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-transparent" />
                      <div className="absolute top-2 left-2 bg-white/90 backdrop-blur px-2 py-0.5 rounded-full text-[10px] font-bold text-[#FF6B00] flex items-center gap-1">
                        <Play className="h-3 w-3 fill-[#FF6B00]" /> {fmt(v.views_count || 0)}
                      </div>
                      {v.product_price && (
                        <div className="absolute top-2 right-2 bg-[#FF6B00] text-white px-2 py-0.5 rounded-full text-[10px] font-bold">
                          R$ {Number(v.product_price).toFixed(2)}
                        </div>
                      )}
                      <div className="absolute bottom-0 left-0 right-0 p-2.5">
                        {v.description && (
                          <p className="text-xs font-semibold text-white line-clamp-2">{v.description}</p>
                        )}
                        <div className="flex items-center gap-2 mt-1 text-[10px] text-white/90">
                          <Heart className="h-3 w-3 fill-[#FF6B00] text-[#FF6B00]" /> {fmt(v.likes_count || 0)}
                        </div>
                      </div>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          )}

          {activeTab === "produtos" && (
            <div className="animate-fade-in">
              {myProducts.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-[#FF6B00]/40 bg-white p-8 text-center">
                  <ShoppingBag className="h-8 w-8 text-[#FF6B00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">Nenhum produto ainda</p>
                  <p className="text-xs text-[#6B7280] mt-1 mb-4">
                    {canManageProducts
                      ? "Adicione seu primeiro produto afiliado"
                      : "Vire VIP para publicar produtos"}
                  </p>
                  {canManageProducts && (
                    <Link
                      to="/admin/novo"
                      className="inline-flex items-center gap-1 h-9 px-4 rounded-full bg-[#FF6B00] hover:bg-[#FF7F24] text-white text-xs font-semibold transition"
                    >
                      + Novo produto
                    </Link>
                  )}
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-3">
                  {myProducts.map((p) => (
                    <Link
                      key={p.id}
                      to="/produto/$id"
                      params={{ id: p.id }}
                      className="rounded-2xl bg-white border border-[#E5E7EB] overflow-hidden shadow-sm hover:shadow-md hover:border-[#FF6B00]/40 transition block"
                    >
                      <div className="relative aspect-square bg-[#F5F5F5]">
                        {p.image_url && (
                          <img src={p.image_url} className="h-full w-full object-cover" />
                        )}
                        {p.discount_percentage ? (
                          <div className="absolute top-2 left-2 bg-[#FF6B00] text-white text-[10px] font-extrabold px-2 py-0.5 rounded-full">
                            -{p.discount_percentage}%
                          </div>
                        ) : null}
                      </div>
                      <div className="p-2.5">
                        <p className="text-xs font-semibold text-[#111827] line-clamp-2 leading-tight">
                          {p.title}
                        </p>
                        <div className="mt-1.5 flex items-end justify-between">
                          <div>
                            {p.old_price && (
                              <p className="text-[10px] text-[#6B7280] line-through">
                                R$ {Number(p.old_price).toFixed(2)}
                              </p>
                            )}
                            <p className="text-sm font-extrabold text-[#FF6B00]">
                              R$ {Number(p.price || 0).toFixed(2)}
                            </p>
                          </div>
                        </div>
                      </div>
                      <div className="px-2.5 pb-2.5"><PosicaoProduto productId={p.id} /></div>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          )}


          {activeTab === "favoritos" && (
            <div className="animate-fade-in space-y-3">
              <Link
                to="/favoritos"
                className="flex items-center gap-3 rounded-2xl border border-[#E5E7EB] bg-white p-4 hover:border-[#FF6B00]/40 hover:shadow-md transition"
              >
                <div className="h-12 w-12 rounded-2xl bg-[#FF6B00]/10 flex items-center justify-center">
                  <Heart className="h-5 w-5 text-[#FF6B00] fill-[#FF6B00]" />
                </div>
                <div className="flex-1">
                  <p className="font-semibold text-[#111827]">Meus favoritos</p>
                  <p className="text-xs text-[#6B7280]">Produtos que você salvou</p>
                </div>
                <span className="text-[#FF6B00] font-bold">→</span>
              </Link>
              <Link
                to="/notificacoes"
                className="flex items-center gap-3 rounded-2xl border border-[#E5E7EB] bg-white p-4 hover:border-[#FF6B00]/40 hover:shadow-md transition"
              >
                <div className="h-12 w-12 rounded-2xl bg-[#FF6B00]/10 flex items-center justify-center">
                  <Bell className="h-5 w-5 text-[#FF6B00]" />
                </div>
                <div className="flex-1">
                  <p className="font-semibold text-[#111827]">Notificações</p>
                  <p className="text-xs text-[#6B7280]">Alertas e novidades</p>
                </div>
                <span className="text-[#FF6B00] font-bold">→</span>
              </Link>
            </div>
          )}

          {activeTab === "sobre" && (
            <div className="animate-fade-in rounded-2xl bg-white border border-[#E5E7EB] p-5 space-y-3">
              <div>
                <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">Email</p>
                <p className="text-sm text-[#111827] font-medium">{user.email}</p>
              </div>
              <div>
                <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">Plano</p>
                <p className="text-sm text-[#111827] font-medium">{tierLabel}</p>
              </div>
              <div>
                <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">Bio</p>
                <p className="text-sm text-[#111827]">
                  🔥 Especialista em promoções e ofertas virais. Conteúdo curado de produtos que valem a pena.
                </p>
              </div>
            </div>
          )}
        </div>

        {/* Navigation shortcuts */}
        <div className="mt-6 space-y-3">
          <h3 className="text-[11px] font-bold text-[#6B7280] px-1 uppercase tracking-wider">
            Navegação rápida
          </h3>

          {canManageProducts && (
            <Link
              to="/admin"
              className="flex items-center gap-3 rounded-2xl border border-[#E5E7EB] bg-white p-4 hover:border-[#FF6B00]/40 hover:shadow-md transition"
            >
              <div className="h-10 w-10 rounded-xl bg-[#FF6B00]/10 flex items-center justify-center">
                <ShieldCheck className="h-5 w-5 text-[#FF6B00]" />
              </div>
              <div className="flex-1">
                <p className="font-semibold text-[#111827]">Painel Administrativo</p>
                <p className="text-xs text-[#6B7280]">Gerenciar o aplicativo</p>
              </div>
              <span className="text-[#FF6B00] font-bold">→</span>
            </Link>
          )}

          <Link
            to="/conta/configuracoes"
            className="flex items-center gap-3 rounded-2xl border border-[#E5E7EB] bg-white p-4 hover:border-[#FF6B00]/40 hover:shadow-md transition"
          >
            <div className="h-10 w-10 rounded-xl bg-[#FF6B00]/10 flex items-center justify-center">
              <SettingsIcon className="h-5 w-5 text-[#FF6B00]" />
            </div>
            <div className="flex-1">
              <p className="font-semibold text-[#111827]">Configurações</p>
              <p className="text-xs text-[#6B7280]">Privacidade e preferências</p>
            </div>
            <span className="text-[#FF6B00] font-bold">→</span>
          </Link>
        </div>

        <VipAffiliateLinks />

        {/* Danger zone */}
        <div className="mt-8 space-y-3">
          <Button
            variant="outline"
            className="w-full rounded-full h-12 border-[#E5E7EB] text-[#111827] hover:bg-[#F5F5F5]"
            onClick={() => {
              toast.success("Saindo...");
              signOut();
            }}
          >
            <LogOut className="mr-2 h-4 w-4" /> Sair da conta
          </Button>

          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="ghost" className="w-full text-[#6B7280] text-xs hover:text-red-500">
                <Trash2 className="mr-2 h-3 w-3" /> Excluir minha conta permanentemente
              </Button>
            </AlertDialogTrigger>
            <AlertDialogContent className="rounded-3xl border-none shadow-2xl">
              <AlertDialogHeader>
                <AlertDialogTitle className="text-2xl font-bold text-center text-[#111827]">
                  Ah que pena, vai nos deixar? 😢
                </AlertDialogTitle>
                <AlertDialogDescription className="text-center pt-2">
                  Trabalhamos muito para trazer a melhor experiência para você.
                  <div className="mt-4 p-4 bg-[#F5F5F5] rounded-2xl text-left">
                    <p className="font-semibold text-[#111827] mb-2 text-sm">
                      O que podemos mudar para você ficar com a gente?
                    </p>
                    <Textarea
                      placeholder="Sua opinião é muito importante..."
                      className="bg-white border-none resize-none h-24 text-sm"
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
                <AlertDialogCancel className="w-full rounded-full h-12 border-none bg-[#F5F5F5] hover:bg-[#E5E7EB]">
                  Ficar no Afilishop
                </AlertDialogCancel>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      </div>
    </div>
  );
}
