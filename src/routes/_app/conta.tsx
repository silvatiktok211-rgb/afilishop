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
  Loader2,
  Crown,
  Heart,
  Share2,
  Settings as SettingsIcon,
  Bell,
  Flame,
  ShoppingBag,
  Play,
  Info,
  BarChart3,
  Gift,
  Star,
  Trophy,
  Video as VideoIcon,
  DollarSign,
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
import { BoostButton } from "@/components/BoostButton";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

type TabKey = "videos" | "produtos" | "favoritos" | "sobre";

function AccountPage() {
  const { user, profile, isAdmin, isEditor, canManageProducts, signOut, loading, refreshProfile } = useAuth();
  const { balance, award } = usePoints();
  const { sub } = useSubscription();
  const { isVip } = useVip();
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

  const totalLikes = myVideos.reduce((s, v) => s + (v.likes_count || 0), 0);
  const followers = followersCount;
  const likes = totalLikes;
  const vendas = Math.max(0, Math.round(balance / 25));
  const produtos = myProducts.length;

  const tierTier = sub?.tier ?? 0;
  const tierLabel = tierTier >= 3 ? "VIP" : tierTier >= 1 ? "PRO" : "FREE";

  const nextLevelPoints = 1000;
  const levelProgress = Math.min(100, Math.round((balance % nextLevelPoints) / (nextLevelPoints / 100)));

  const streakDias = (profile as any)?.streak_atual ?? 0;
  const streakMeta = 14;
  const streakPct = Math.min(100, Math.round((streakDias / streakMeta) * 100));

  const fmt = (n: number) =>
    n >= 1000 ? `${(n / 1000).toFixed(n >= 10000 ? 0 : 1).replace(".0", "")}k` : n.toLocaleString("pt-BR");

  const shortcuts: {
    key: string;
    label: string;
    icon: any;
    to?: string;
    onClick?: () => void;
  }[] = [
    { key: "produtos", label: "Meus Produtos", icon: ShoppingBag, onClick: () => setActiveTab("produtos") },
    { key: "videos", label: "Meus Vídeos", icon: VideoIcon, onClick: () => setActiveTab("videos") },
    { key: "vendas", label: "Minhas Vendas", icon: DollarSign, to: "/pontos" },
    { key: "stats", label: "Estatísticas", icon: BarChart3, to: "/ranking" },
    { key: "favs", label: "Favoritos", icon: Heart, to: "/favoritos" },
    { key: "cfg", label: "Configurações", icon: SettingsIcon, to: "/conta/configuracoes" },
  ];

  return (
    <div className="min-h-screen bg-[#F7F7F8] pb-28">
      {/* Banner */}
      <div className="relative h-[180px] w-full overflow-hidden">
        <div className="absolute inset-0 bg-gradient-to-br from-[#FF6A00] via-[#FF8A3D] to-[#FFB37A]" />
        {/* abstract shapes */}
        <svg
          className="absolute inset-0 w-full h-full"
          viewBox="0 0 400 180"
          preserveAspectRatio="none"
          aria-hidden
        >
          <path
            d="M0,120 C80,60 160,180 260,110 C340,60 400,110 400,110 L400,180 L0,180 Z"
            fill="rgba(255,255,255,0.18)"
          />
          <path
            d="M0,150 C100,90 200,170 320,120 C360,105 400,130 400,130 L400,180 L0,180 Z"
            fill="rgba(255,255,255,0.12)"
          />
          <circle cx="70" cy="60" r="42" fill="rgba(255,255,255,0.10)" />
          <circle cx="330" cy="40" r="20" fill="rgba(255,255,255,0.15)" />
        </svg>
        {/* dot pattern */}
        <div
          className="absolute right-4 top-4 h-16 w-24 opacity-40"
          style={{
            backgroundImage:
              "radial-gradient(rgba(255,255,255,.7) 1px, transparent 1px)",
            backgroundSize: "8px 8px",
          }}
        />
        {/* Slogan */}
        <p className="absolute right-4 top-1/2 -translate-y-1/2 max-w-[55%] text-right text-white/95 italic font-semibold text-sm leading-snug drop-shadow">
          &ldquo;Transformando cliques em conquistas.&rdquo;
        </p>

        {/* Edit button */}
        <button
          onClick={() => setIsEditing((v) => !v)}
          className="absolute top-4 right-4 h-10 w-10 rounded-full bg-white shadow-lg flex items-center justify-center text-[#FF6A00] hover:scale-105 active:scale-95 transition"
          aria-label="Editar perfil"
        >
          <Edit3 className="h-4 w-4" />
        </button>
      </div>

      <div className="max-w-2xl mx-auto px-4 -mt-16 relative">
        {/* Avatar + identity */}
        <div className="flex items-start gap-4">
          <div className="relative shrink-0">
            <div className="p-[3px] rounded-full bg-white shadow-xl">
              <div className="p-[3px] rounded-full bg-gradient-to-br from-[#FF6A00] to-[#FF8A3D]">
                <Avatar className="h-28 w-28 border-4 border-white">
                  <AvatarImage src={avatarUrl || undefined} />
                  <AvatarFallback className="bg-[#FFF1E6] text-[#FF6A00] text-3xl font-black">
                    {profile?.display_name?.charAt(0)?.toUpperCase() || user.email?.charAt(0).toUpperCase()}
                  </AvatarFallback>
                </Avatar>
              </div>
            </div>
            {isEditing && (
              <label
                className="absolute bottom-1 right-1 p-2 bg-[#FF6A00] text-white rounded-full cursor-pointer shadow-lg hover:scale-110 transition-transform"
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
            {/* PRO badge under avatar */}
            <span
              className={`absolute -bottom-2 left-1/2 -translate-x-1/2 inline-flex items-center gap-1 rounded-full px-3 py-0.5 text-[11px] font-black tracking-wide shadow-lg ${
                tierLabel === "VIP"
                  ? "bg-gradient-to-r from-yellow-400 to-amber-500 text-zinc-900"
                  : tierLabel === "PRO"
                    ? "bg-[#111827] text-[#FF6A00]"
                    : "bg-white text-[#FF6A00] border border-[#FF6A00]/30"
              }`}
            >
              {tierLabel === "VIP" && <Crown className="h-3 w-3" />} {tierLabel}
            </span>
          </div>

          <div className="flex-1 min-w-0 pt-12">
            <div className="flex items-center gap-1.5 flex-wrap">
              <h1 className="text-xl font-black text-[#111827] tracking-tight truncate uppercase">
                {profile?.display_name || "Usuário"}
              </h1>
              <VerificationBadge type={profile?.verification_type || "none"} />
              {isAdmin && (
                <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#FF6A00]">
                  <ShieldCheck className="h-3.5 w-3.5" /> Administrador
                </span>
              )}
              {!isAdmin && isEditor && (
                <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#111827]">
                  <Edit3 className="h-3 w-3" /> Editor
                </span>
              )}
            </div>
            <p className="text-xs text-[#6B7280] mt-0.5">@{username}</p>
            <p className="mt-1 text-xs text-[#374151] leading-relaxed line-clamp-2">
              Especialista em promoções e ofertas virais <Flame className="inline h-3 w-3 text-[#FF6A00]" />
            </p>
          </div>
        </div>

        {/* Stats — single card */}
        <div className="mt-5 rounded-3xl bg-white shadow-[0_4px_20px_-8px_rgba(0,0,0,0.08)] border border-[#EFEFF3] py-4">
          <div className="grid grid-cols-4 divide-x divide-[#EFEFF3]">
            {[
              { label: "Seguidores", value: fmt(followers) },
              { label: "Curtidas", value: fmt(likes) },
              { label: "Produtos", value: fmt(produtos) },
              { label: "Vendas", value: fmt(vendas) },
            ].map((s) => (
              <div key={s.label} className="flex flex-col items-center justify-center px-1">
                <p className="text-xl font-black text-[#111827] leading-none">{s.value}</p>
                <p className="text-[11px] text-[#6B7280] mt-1.5">{s.label}</p>
              </div>
            ))}
          </div>
        </div>

        {/* Action buttons */}
        {!isEditing ? (
          <div className="mt-4 grid grid-cols-[40%_1fr_1fr_1fr] gap-2">
            <button
              onClick={() => setIsEditing(true)}
              className="h-14 rounded-2xl bg-[#FF6A00] text-white font-bold text-sm shadow-[0_10px_24px_-10px_rgba(255,106,0,0.7)] flex items-center justify-center gap-2 hover:bg-[#FF7A1F] active:scale-[0.98] transition"
            >
              <Edit3 className="h-4 w-4" /> Editar perfil
            </button>
            <button
              onClick={handleShareProfile}
              className="h-14 rounded-2xl bg-white border border-[#EFEFF3] flex flex-col items-center justify-center gap-0.5 text-[#111827] hover:border-[#FF6A00]/40 active:scale-[0.97] transition"
            >
              <Share2 className="h-4 w-4 text-[#111827]" />
              <span className="text-[10px] font-semibold">Compartilhar</span>
            </button>
            <Link
              to="/favoritos"
              className="h-14 rounded-2xl bg-white border border-[#EFEFF3] flex flex-col items-center justify-center gap-0.5 text-[#111827] hover:border-[#FF6A00]/40 active:scale-[0.97] transition"
            >
              <Heart className="h-4 w-4" />
              <span className="text-[10px] font-semibold">Favoritos</span>
            </Link>
            <Link
              to="/conta/configuracoes"
              className="h-14 rounded-2xl bg-white border border-[#EFEFF3] flex flex-col items-center justify-center gap-0.5 text-[#111827] hover:border-[#FF6A00]/40 active:scale-[0.97] transition"
            >
              <SettingsIcon className="h-4 w-4" />
              <span className="text-[10px] font-semibold">Config.</span>
            </Link>
          </div>
        ) : (
          <div className="mt-4 rounded-3xl bg-white border border-[#EFEFF3] p-4 space-y-3 animate-fade-in">
            <div className="space-y-1.5">
              <Label htmlFor="name" className="text-xs text-[#6B7280]">Nome de exibição</Label>
              <Input
                id="name"
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                placeholder="Como quer ser chamado?"
                className="rounded-xl border-[#EFEFF3] focus-visible:ring-[#FF6A00]"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="avatar" className="text-xs text-[#6B7280]">URL da foto</Label>
              <Input
                id="avatar"
                value={avatarUrl}
                onChange={(e) => setAvatarUrl(e.target.value)}
                placeholder="https://exemplo.com/foto.jpg"
                className="rounded-xl border-[#EFEFF3] focus-visible:ring-[#FF6A00]"
              />
            </div>
            <div className="flex gap-2 pt-1">
              <Button variant="outline" onClick={() => setIsEditing(false)} className="flex-1 rounded-full border-[#EFEFF3]">
                Cancelar
              </Button>
              <Button
                onClick={handleUpdateProfile}
                disabled={isUpdating}
                className="flex-1 rounded-full bg-[#FF6A00] hover:bg-[#FF7A1F] text-white"
              >
                {isUpdating ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : null}
                Salvar
              </Button>
            </div>
          </div>
        )}

        {/* Nível card */}
        <div className="mt-4 rounded-3xl bg-white border border-[#EFEFF3] shadow-[0_4px_20px_-8px_rgba(0,0,0,0.08)] p-4 flex items-center gap-4">
          <div className="h-14 w-14 shrink-0 rounded-2xl bg-gradient-to-br from-[#FF6A00] to-[#FF8A3D] flex items-center justify-center shadow-[0_8px_20px_-6px_rgba(255,106,0,0.55)]">
            <Trophy className="h-7 w-7 text-white" />
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-xs font-bold text-[#FF6A00]">Nível {tierLabel}</p>
            <p className="text-lg font-black text-[#111827] leading-tight">
              {balance.toLocaleString("pt-BR")} <span className="text-sm font-semibold text-[#6B7280]">Pontos</span>
            </p>
            <div className="mt-1.5 flex items-center gap-2">
              <div className="flex-1 h-2 rounded-full bg-[#F0F0F3] overflow-hidden">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-[#FF6A00] to-[#FF8A3D] transition-all duration-500"
                  style={{ width: `${levelProgress}%` }}
                />
              </div>
              <span className="text-[11px] font-bold text-[#6B7280]">{levelProgress}%</span>
            </div>
            <p className="text-[11px] text-[#6B7280] mt-1">Próximo prêmio: Destaque de produto</p>
          </div>
          <div className="h-10 w-10 shrink-0 rounded-full bg-amber-100 flex items-center justify-center">
            <Crown className="h-5 w-5 text-amber-500" />
          </div>
        </div>

        {/* Streak card */}
        {streakDias > 0 && (
          <div className="mt-4 rounded-3xl bg-gradient-to-br from-[#FFE9DE] via-[#FFD9CC] to-[#FFCCC0] border border-[#FFD1BF] p-4 flex items-center gap-4">
            <div className="h-14 w-14 shrink-0 rounded-2xl bg-gradient-to-br from-[#FF6A00] to-[#FF3D7F] flex items-center justify-center shadow-lg">
              <Flame className="h-7 w-7 text-white" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-base font-black text-[#111827] leading-tight">
                {streakDias} dias de sequência
              </p>
              <p className="text-xs text-[#6B4A3A] mt-0.5">Continue por mais 1 dia e ganhe:</p>
              <div className="mt-2 flex items-center gap-2 flex-wrap">
                <span className="inline-flex items-center gap-1 rounded-full bg-white px-2.5 py-1 text-[11px] font-bold text-[#111827] shadow-sm">
                  <Star className="h-3.5 w-3.5 text-amber-500 fill-amber-500" /> Destaque por 48h
                </span>
                <span className="inline-flex items-center gap-1 rounded-full bg-white px-2.5 py-1 text-[11px] font-bold text-[#111827] shadow-sm">
                  <Gift className="h-3.5 w-3.5 text-[#FF3D7F]" /> +50 Pontos
                </span>
              </div>
            </div>
            <div className="flex flex-col items-end gap-1 shrink-0">
              <span className="text-[11px] font-bold text-[#6B4A3A]">{streakDias}/{streakMeta}</span>
              <div className="h-1.5 w-14 rounded-full bg-white/60 overflow-hidden">
                <div
                  className="h-full rounded-full bg-gradient-to-r from-[#FF6A00] to-[#FF3D7F]"
                  style={{ width: `${streakPct}%` }}
                />
              </div>
            </div>
          </div>
        )}

        {/* Atalhos rápidos */}
        <div className="mt-4 rounded-3xl bg-white border border-[#EFEFF3] p-4 shadow-[0_4px_20px_-8px_rgba(0,0,0,0.06)]">
          <div className="flex items-center justify-between mb-3">
            <h2 className="text-sm font-black text-[#111827]">Atalhos rápidos</h2>
            <Link to="/conta/configuracoes" className="text-xs font-semibold text-[#FF6A00]">
              Ver todos
            </Link>
          </div>
          <div className="grid grid-cols-6 gap-2">
            {shortcuts.map((s) => {
              const Inner = (
                <>
                  <div className="h-11 w-11 rounded-2xl bg-[#FFF1E6] flex items-center justify-center">
                    <s.icon className="h-5 w-5 text-[#FF6A00]" />
                  </div>
                  <span className="text-[10px] font-semibold text-[#111827] text-center leading-tight mt-1.5">
                    {s.label}
                  </span>
                </>
              );
              const cls =
                "flex flex-col items-center justify-start p-1.5 rounded-2xl hover:bg-[#FFF7F0] active:scale-95 transition";
              return s.to ? (
                <Link key={s.key} to={s.to} className={cls}>{Inner}</Link>
              ) : (
                <button key={s.key} onClick={s.onClick} className={cls}>{Inner}</button>
              );
            })}
          </div>
        </div>

        {/* Engagement extra (kept) */}
        {(canManageProducts || isVip || produtos > 0) && (
          <div className="mt-4 space-y-3">
            {(profile as any)?.streak_atual > 0 && (
              <StreakBar
                streak={(profile as any).streak_atual}
                beneficio={(profile as any).beneficio_streak ?? null}
              />
            )}
            <EngagementCard />
          </div>
        )}

        {showAds && (
          <button
            onClick={() => {
              toast.info("Simulando anúncio...");
              setTimeout(() => {
                award("ad_watched", "demo_ad");
                toast.success("Você ganhou 10 pontos!");
              }, 2000);
            }}
            className="mt-4 w-full rounded-2xl border border-dashed border-[#FF6A00]/40 bg-[#FF6A00]/5 hover:bg-[#FF6A00]/10 py-4 flex flex-col items-center gap-1 transition"
          >
            <div className="flex items-center gap-2 text-[#FF6A00] font-bold text-sm">
              <Sparkles className="h-4 w-4" /> Assistir anúncio e ganhar pontos
            </div>
            <span className="text-[10px] text-[#6B7280] font-medium">+10 pontos por vídeo assistido</span>
          </button>
        )}

        {/* Tabs */}
        <div className="mt-6 border-b border-[#EFEFF3]">
          <div className="grid grid-cols-4">
            {([
              { k: "videos", label: "Vídeos" },
              { k: "produtos", label: "Produtos" },
              { k: "favoritos", label: "Favoritos" },
              { k: "sobre", label: "Sobre" },
            ] as { k: TabKey; label: string }[]).map((t) => {
              const active = activeTab === t.k;
              return (
                <button
                  key={t.k}
                  onClick={() => setActiveTab(t.k)}
                  className="relative py-3 flex items-center justify-center"
                >
                  <span
                    className={`text-sm font-bold transition ${
                      active ? "text-[#111827]" : "text-[#6B7280]"
                    }`}
                  >
                    {t.label}
                  </span>
                  <span
                    className={`absolute bottom-0 h-[3px] rounded-full bg-[#FF6A00] transition-all duration-300 ${
                      active ? "w-10 opacity-100" : "w-0 opacity-0"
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
                <div className="rounded-2xl border border-dashed border-[#FF6A00]/40 bg-white p-8 text-center">
                  <Play className="h-8 w-8 text-[#FF6A00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">Nenhum vídeo ainda</p>
                  <p className="text-xs text-[#6B7280] mt-1 mb-4">
                    {(sub?.tier ?? 0) >= 2 || isAdmin || isEditor
                      ? "Compartilhe seu primeiro vídeo de promoção"
                      : "Faça upgrade para VIP e poste seus vídeos"}
                  </p>
                  {((sub?.tier ?? 0) >= 2 || isAdmin || isEditor) && (
                    <Link
                      to="/postar"
                      className="inline-flex items-center gap-1 h-9 px-4 rounded-full bg-[#FF6A00] hover:bg-[#FF7A1F] text-white text-xs font-semibold transition"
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
                      className="relative rounded-2xl overflow-hidden bg-black border border-[#EFEFF3] aspect-[9/14] block shadow-sm hover:shadow-md hover:-translate-y-0.5 transition"
                    >
                      {v.thumbnail_url ? (
                        <img src={v.thumbnail_url} loading="lazy" alt={v.description || "Vídeo"} className="h-full w-full object-cover" />
                      ) : (
                        <video src={v.video_url} className="h-full w-full object-cover" muted preload="metadata" />
                      )}
                      <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-transparent" />
                      <div className="absolute top-2 left-2 bg-white/90 backdrop-blur px-2 py-0.5 rounded-full text-[10px] font-bold text-[#FF6A00] flex items-center gap-1">
                        <Play className="h-3 w-3 fill-[#FF6A00]" /> {fmt(v.views_count || 0)}
                      </div>
                      {v.product_price && (
                        <div className="absolute bottom-2 right-2 bg-[#FF6A00] text-white px-2 py-0.5 rounded-full text-[10px] font-black shadow">
                          R$ {Number(v.product_price).toFixed(2)}
                        </div>
                      )}
                      <div className="absolute bottom-0 left-0 right-0 p-2.5">
                        {v.description && (
                          <p className="text-xs font-semibold text-white line-clamp-2">{v.description}</p>
                        )}
                        <div className="flex items-center gap-2 mt-1 text-[10px] text-white/90">
                          <Heart className="h-3 w-3 fill-[#FF6A00] text-[#FF6A00]" /> {fmt(v.likes_count || 0)}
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
                <div className="rounded-2xl border border-dashed border-[#FF6A00]/40 bg-white p-8 text-center">
                  <ShoppingBag className="h-8 w-8 text-[#FF6A00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">Nenhum produto ainda</p>
                  <p className="text-xs text-[#6B7280] mt-1 mb-4">
                    {canManageProducts
                      ? "Adicione seu primeiro produto afiliado"
                      : "Vire VIP para publicar produtos"}
                  </p>
                  {canManageProducts && (
                    <Link
                      to="/admin/novo"
                      className="inline-flex items-center gap-1 h-9 px-4 rounded-full bg-[#FF6A00] hover:bg-[#FF7A1F] text-white text-xs font-semibold transition"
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
                      className="rounded-2xl bg-white border border-[#EFEFF3] overflow-hidden shadow-sm hover:shadow-md hover:border-[#FF6A00]/40 transition block"
                    >
                      <div className="relative aspect-square bg-[#F5F5F5]">
                        {p.image_url && (
                          <img src={p.image_url} loading="lazy" alt={p.title} className="h-full w-full object-cover" />
                        )}
                        {p.discount_percentage ? (
                          <div className="absolute top-2 left-2 bg-[#FF6A00] text-white text-[10px] font-extrabold px-2 py-0.5 rounded-full">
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
                            <p className="text-sm font-extrabold text-[#FF6A00]">
                              R$ {Number(p.price || 0).toFixed(2)}
                            </p>
                          </div>
                        </div>
                      </div>
                      <div className="px-2.5 pb-2.5 space-y-1.5">
                        <PosicaoProduto productId={p.id} />
                        <BoostButton productId={p.id} />
                      </div>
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
                className="flex items-center gap-3 rounded-2xl border border-[#EFEFF3] bg-white p-4 hover:border-[#FF6A00]/40 hover:shadow-md transition"
              >
                <div className="h-12 w-12 rounded-2xl bg-[#FF6A00]/10 flex items-center justify-center">
                  <Heart className="h-5 w-5 text-[#FF6A00] fill-[#FF6A00]" />
                </div>
                <div className="flex-1">
                  <p className="font-semibold text-[#111827]">Meus favoritos</p>
                  <p className="text-xs text-[#6B7280]">Produtos que você salvou</p>
                </div>
                <span className="text-[#FF6A00] font-bold">→</span>
              </Link>
              <Link
                to="/notificacoes"
                className="flex items-center gap-3 rounded-2xl border border-[#EFEFF3] bg-white p-4 hover:border-[#FF6A00]/40 hover:shadow-md transition"
              >
                <div className="h-12 w-12 rounded-2xl bg-[#FF6A00]/10 flex items-center justify-center">
                  <Bell className="h-5 w-5 text-[#FF6A00]" />
                </div>
                <div className="flex-1">
                  <p className="font-semibold text-[#111827]">Notificações</p>
                  <p className="text-xs text-[#6B7280]">Alertas e novidades</p>
                </div>
                <span className="text-[#FF6A00] font-bold">→</span>
              </Link>
            </div>
          )}

          {activeTab === "sobre" && (
            <div className="animate-fade-in rounded-2xl bg-white border border-[#EFEFF3] p-5 space-y-3">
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
                  <Info className="inline h-3.5 w-3.5 text-[#FF6A00] mr-1 -mt-0.5" />
                  Especialista em promoções e ofertas virais. Conteúdo curado de produtos que valem a pena.
                </p>
              </div>
            </div>
          )}
        </div>

        {/* Admin shortcut */}
        {canManageProducts && (
          <Link
            to="/admin"
            className="mt-6 flex items-center gap-3 rounded-2xl border border-[#EFEFF3] bg-white p-4 hover:border-[#FF6A00]/40 hover:shadow-md transition"
          >
            <div className="h-10 w-10 rounded-xl bg-[#FF6A00]/10 flex items-center justify-center">
              <ShieldCheck className="h-5 w-5 text-[#FF6A00]" />
            </div>
            <div className="flex-1">
              <p className="font-semibold text-[#111827]">Painel Administrativo</p>
              <p className="text-xs text-[#6B7280]">Gerenciar o aplicativo</p>
            </div>
            <span className="text-[#FF6A00] font-bold">→</span>
          </Link>
        )}

        {!isVip && <VipAffiliateLinks />}

        {/* Danger zone */}
        <div className="mt-8 space-y-3">
          <Button
            variant="outline"
            className="w-full rounded-full h-12 border-[#EFEFF3] text-[#111827] hover:bg-[#F5F5F5]"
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
