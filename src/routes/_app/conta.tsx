import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useState, useEffect, useRef } from "react";
import { AnimatePresence, motion } from "framer-motion";
import {
  ShieldCheck,
  Edit3,
  Sparkles,
  Camera,
  Loader2,
  Crown,
  Heart,
  Share2,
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
  Settings,
} from "lucide-react";
import { VerificationBadge } from "@/components/VerificationBadge";
import { useSubscription } from "@/hooks/useSubscription";
import { useVip } from "@/hooks/useVip";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";
import { Textarea } from "@/components/ui/textarea";
import { EngagementCard } from "@/components/engagement/EngagementCard";
import { StreakBar } from "@/components/engagement/StreakBar";
import { PosicaoProduto } from "@/components/engagement/PosicaoProduto";
import { BoostButton } from "@/components/BoostButton";
import { VipCreatorInsights } from "@/components/profile/VipCreatorInsights";
import { updateProfile } from "@/lib/srv/profile.functions";
import { appleSpring } from "@/components/motion/AppleMotion";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

type TabKey = "videos" | "produtos" | "insights" | "favoritos" | "sobre";

function AccountPage() {
  const {
    user,
    profile,
    isAdmin,
    isEditor,
    canManageProducts,
    loading,
    refreshProfile,
  } = useAuth();
  const { balance, award } = usePoints();
  const { sub } = useSubscription();
  const { isVip } = useVip();
  const navigate = useNavigate();
  const updateProfileFn = useServerFn(updateProfile);
  const [isEditing, setIsEditing] = useState(false);
  const [newName, setNewName] = useState("");
  const [newBio, setNewBio] = useState("");
  const [avatarUrl, setAvatarUrl] = useState("");
  const [isUpdating, setIsUpdating] = useState(false);
  const [siteSettings, setSiteSettings] = useState<any>(null);
  const [activeTab, setActiveTab] = useState<TabKey>("videos");
  const [myVideos, setMyVideos] = useState<any[]>([]);
  const [myProducts, setMyProducts] = useState<any[]>([]);
  const [followersCount, setFollowersCount] = useState(0);
  const [followingCount, setFollowingCount] = useState(0);
  const fileRef = useRef<HTMLInputElement>(null);
  const [metricsVideo, setMetricsVideo] = useState<any | null>(null);
  const [metricsForm, setMetricsForm] = useState({
    views: 0,
    likes: 0,
    comments: 0,
    shares: 0,
    saves: 0,
  });
  const [savingMetrics, setSavingMetrics] = useState(false);
  const [showAllVideos, setShowAllVideos] = useState(false);
  const [allVideos, setAllVideos] = useState<any[]>([]);
  const [loadingAllVideos, setLoadingAllVideos] = useState(false);

  const loadAllVideos = async () => {
    setLoadingAllVideos(true);
    const { data, error } = await supabase
      .from("social_videos")
      .select(
        "id,user_id,video_url,thumbnail_url,description,likes_count,views_count,comments_count,shares_count,saves_count",
      )
      .order("created_at", { ascending: false })
      .limit(120);
    if (error) toast.error(error.message);
    const rows = (data as any[]) || [];
    const ids = Array.from(new Set(rows.map((r) => r.user_id).filter(Boolean)));
    if (ids.length) {
      const { data: profs } = await supabase
        .from("profiles_public")
        .select("id,display_name")
        .in("id", ids);
      const map = new Map((profs || []).map((p: any) => [p.id, p.display_name]));
      rows.forEach((r) => {
        r.author_name = map.get(r.user_id) || "Usuário";
      });
    }
    setAllVideos(rows);
    setLoadingAllVideos(false);
  };

  const openMetrics = (v: any) => {
    setMetricsVideo(v);
    setMetricsForm({
      views: Number(v.views_count || 0),
      likes: Number(v.likes_count || 0),
      comments: Number(v.comments_count || 0),
      shares: Number(v.shares_count || 0),
      saves: Number(v.saves_count || 0),
    });
  };

  const saveMetrics = async () => {
    if (!metricsVideo) return;
    setSavingMetrics(true);
    const { error } = await (supabase as any).rpc("admin_set_video_metrics_full", {
      _video_id: metricsVideo.id,
      _views: Math.max(0, Math.trunc(metricsForm.views)),
      _likes: Math.max(0, Math.trunc(metricsForm.likes)),
      _comments: Math.max(0, Math.trunc(metricsForm.comments)),
      _shares: Math.max(0, Math.trunc(metricsForm.shares)),
      _saves: Math.max(0, Math.trunc(metricsForm.saves)),
    });
    setSavingMetrics(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    const patch = (item: any) =>
      item.id === metricsVideo.id
        ? {
            ...item,
            views_count: metricsForm.views,
            likes_count: metricsForm.likes,
            comments_count: metricsForm.comments,
            shares_count: metricsForm.shares,
            saves_count: metricsForm.saves,
          }
        : item;
    setMyVideos((prev) => prev.map(patch));
    setAllVideos((prev) => prev.map(patch));
    toast.success("Métricas atualizadas");
    setMetricsVideo(null);

  };

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  useEffect(() => {
    if (!profile) return;
    setNewName(profile.display_name || "");
    setNewBio(profile.bio || "");
    setAvatarUrl(profile.avatar_url || "");
  }, [profile?.display_name, profile?.bio, profile?.avatar_url]);

  useEffect(() => {
    let alive = true;
    (async () => {
      const { data } = await supabase
        .from("site_settings")
        .select("*")
        .limit(1)
        .maybeSingle();

      if (alive) setSiteSettings(data);
    })();
    return () => {
      alive = false;
    };
  }, []);

  const userId = user?.id;

  useEffect(() => {
    if (!userId) return;
    let alive = true;
    (async () => {
      const [{ data: vids }, { data: prods }, { count: fc }, { count: fgc }] =
        await Promise.all([
          supabase
            .from("social_videos")
            .select(
              "id,video_url,thumbnail_url,description,likes_count,views_count,comments_count,shares_count,saves_count,product_title,product_price",
            )
            .eq("user_id", userId)
            .eq("is_active", true)
            .order("created_at", { ascending: false })
            .limit(60),
          supabase
            .from("products")
            .select(
              "id,title,price,old_price,image_url,discount_percentage,affiliate_url",
            )
            .eq("created_by", userId)
            .order("created_at", { ascending: false })
            .limit(20),
          supabase
            .from("user_follows")
            .select("*", { count: "exact", head: true })
            .eq("following_id", userId),
          supabase
            .from("user_follows")
            .select("*", { count: "exact", head: true })
            .eq("follower_id", userId),
        ]);
      if (!alive) return;
      setMyVideos(vids || []);
      setMyProducts(prods || []);
      setFollowersCount(fc || 0);
      setFollowingCount(fgc || 0);
    })();
    return () => {
      alive = false;
    };
  }, [userId]);


  if (!user) return null;

  const handleUpdateProfile = async () => {
    if (!user) return;

    const displayName = newName.trim();
    const bio = newBio.trim();
    if (displayName.length < 2) {
      toast.error("Digite um nome com pelo menos 2 caracteres.");
      return;
    }
    if (bio.length > 160) {
      toast.error("A bio pode ter no máximo 160 caracteres.");
      return;
    }

    setIsUpdating(true);
    try {
      await updateProfileFn({
        data: {
          display_name: displayName,
          avatar_url: avatarUrl.trim(),
          bio,
        },
      });

      await refreshProfile();
      toast.success("Perfil atualizado com sucesso!");
      setIsEditing(false);
    } catch (error: any) {
      toast.error("Erro ao atualizar perfil: " + error.message);
    } finally {
      setIsUpdating(false);
    }
  };

  const cancelEditing = () => {
    setNewName(profile?.display_name || "");
    setNewBio(profile?.bio || "");
    setAvatarUrl(profile?.avatar_url || "");
    setIsEditing(false);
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

  const handleShareProfile = async () => {
    const url =
      typeof window !== "undefined"
        ? new URL(`/perfil/${user.id}`, window.location.origin).toString()
        : "";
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
  const isRegionDisabled = siteSettings?.disabled_regions?.includes(
    (profile as any)?.locale || "",
  );
  const showAds = adsEnabled && !isRegionDisabled;

  const username = (
    profile?.display_name ||
    user.email?.split("@")[0] ||
    "user"
  )
    .toString()
    .toLowerCase()
    .replace(/\s+/g, "");

  const totalLikes = myVideos.reduce(
    (sum, video) => sum + (video.likes_count || 0),
    0,
  );
  const followers = followersCount;
  const following = followingCount;
  const likes = totalLikes;
  const produtos = myProducts.length;

  const tierTier = sub?.tier ?? 0;
  const tierLabel =
    tierTier >= 3
      ? "VIP"
      : tierTier >= 2
        ? "PRO"
        : tierTier >= 1
          ? "VERIFICADO"
          : "FREE";

  const pointsPerLevel = 1000;
  const level = Math.floor(Math.max(balance, 0) / pointsPerLevel) + 1;
  const pointsInLevel = Math.max(balance, 0) % pointsPerLevel;
  const pointsToNextLevel =
    pointsInLevel === 0 ? pointsPerLevel : pointsPerLevel - pointsInLevel;
  const levelProgress = Math.min(
    100,
    Math.round((pointsInLevel / pointsPerLevel) * 100),
  );

  const streakDias = (profile as any)?.streak_atual ?? 0;
  const streakMeta = 14;
  const streakPct = Math.min(100, Math.round((streakDias / streakMeta) * 100));

  const fmt = (n: number) =>
    n >= 1000
      ? `${(n / 1000).toFixed(n >= 10000 ? 0 : 1).replace(".0", "")}k`
      : n.toLocaleString("pt-BR");

  const shortcuts: {
    key: string;
    label: string;
    icon: any;
    to?: string;
    onClick?: () => void;
  }[] = [
    {
      key: "produtos",
      label: "Meus Produtos",
      icon: ShoppingBag,
      onClick: () => setActiveTab("produtos"),
    },
    {
      key: "videos",
      label: "Meus Vídeos",
      icon: VideoIcon,
      onClick: () => setActiveTab("videos"),
    },
    { key: "pontos", label: "Pontos e nível", icon: Trophy, to: "/pontos" },
    {
      key: "stats",
      label: isVip ? "Estatísticas" : "Estatísticas VIP",
      icon: BarChart3,
      onClick: () =>
        isVip ? setActiveTab("insights") : navigate({ to: "/planos" }),
    },
    { key: "favs", label: "Favoritos", icon: Heart, to: "/favoritos" },
  ];

  const cardCls =
    "apple-card rounded-2xl bg-white border border-[#EFEFF3] shadow-[0_2px_12px_-8px_rgba(0,0,0,0.10)]";

  const tabs: { k: TabKey; label: string; icon: any }[] = [
    { k: "videos", label: "Vídeos", icon: Play },
    { k: "produtos", label: "Produtos", icon: ShoppingBag },
    ...(isVip
      ? [{ k: "insights" as TabKey, label: "Painel", icon: BarChart3 }]
      : []),
    { k: "favoritos", label: "Favoritos", icon: Heart },
    { k: "sobre", label: "Sobre", icon: Info },
  ];

  const hasRoyalFrame =
    (profile?.display_name || "").trim().toLowerCase() === "afilishopp";

  return (
    <div className="app-page-enter min-h-screen bg-white pb-28">
      <header className="sticky top-0 z-20 border-b border-[#EFEFF3] bg-white/90 backdrop-blur-xl">
        <div className="relative mx-auto flex h-12 max-w-2xl items-center justify-center px-4">
          <p className="max-w-[62%] truncate text-sm font-black text-[#111827]">@{username}</p>
          <Link
            to="/conta/configuracoes"
            className="apple-press absolute right-3 flex h-9 w-9 items-center justify-center rounded-full text-[#111827] hover:bg-[#F5F5F6]"
            aria-label="Configurações e privacidade"
            title="Configurações e privacidade"
          >
            <Settings className="h-5 w-5" />
          </Link>
        </div>
      </header>
      <div className="max-w-2xl mx-auto px-4">
        <motion.div
          initial={{ opacity: 0, y: 14, scale: 0.985 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          transition={appleSpring}
          className={`${hasRoyalFrame ? "pt-14" : "pt-6"} flex flex-col items-center text-center`}
        >
          <div className="relative overflow-visible">
            <ProfileAvatar
              avatarUrl={avatarUrl || profile?.avatar_url}
              displayName={profile?.display_name}
              isAdmin={isAdmin}
              className="h-[clamp(104px,24vw,128px)] w-[clamp(104px,24vw,128px)] text-3xl"
            />
            {isEditing && (
              <label
                className="absolute -bottom-1 -right-1 z-30 p-2 bg-[#FF6A00] text-white rounded-full cursor-pointer shadow-lg hover:scale-110 transition-transform"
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
          </div>

          <div className={`${hasRoyalFrame ? "mt-12" : "mt-3"} flex items-center justify-center gap-1.5 flex-wrap`}>
            <h1 className="text-lg font-black text-[#111827] tracking-tight">
              {profile?.display_name || "Usuário"}
            </h1>
            <VerificationBadge type={profile?.verification_type || "none"} />
          </div>
          <p className="text-sm text-[#6B7280] mt-0.5">@{username}</p>

          <div className="mt-2 flex items-center justify-center gap-1.5 flex-wrap">
            <span
              className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10px] font-black tracking-wide ${
                tierLabel === "VIP"
                  ? "bg-gradient-to-r from-yellow-400 to-amber-500 text-zinc-900"
                  : tierLabel === "PRO"
                    ? "bg-[#111827] text-[#FF6A00]"
                    : "bg-white text-[#FF6A00] border border-[#FF6A00]/30"
              }`}
            >
              {tierLabel === "VIP" && <Crown className="h-3 w-3" />} {tierLabel}
            </span>
            {isAdmin && (
              <span className="inline-flex items-center gap-1 rounded-full bg-[#FFF1E6] px-2.5 py-0.5 text-[10px] font-bold text-[#FF6A00]">
                <ShieldCheck className="h-3 w-3" /> Administrador
              </span>
            )}
            {!isAdmin && isEditor && (
              <span className="inline-flex items-center gap-1 rounded-full bg-[#F1F1F4] px-2.5 py-0.5 text-[10px] font-bold text-[#111827]">
                <Edit3 className="h-3 w-3" /> Editor
              </span>
            )}
          </div>

          <p
            className={`mt-3 max-w-sm whitespace-pre-line text-sm leading-relaxed ${
              profile?.bio?.trim() ? "text-[#374151]" : "text-[#9CA3AF]"
            }`}
          >
            {profile?.bio?.trim() ||
              "Adicione uma bio para contar quem você é."}
          </p>
        </motion.div>

        <motion.div
          initial="hidden"
          animate="show"
          variants={{
            hidden: {},
            show: { transition: { staggerChildren: 0.06, delayChildren: 0.08 } },
          }}
          className="mt-5 flex items-center justify-center gap-8"
        >
          {[
            { label: "Seguindo", value: fmt(following) },
            { label: "Seguidores", value: fmt(followers) },
            { label: "Curtidas", value: fmt(likes) },
          ].map((s) => (
            <motion.div
              key={s.label}
              variants={{
                hidden: { opacity: 0, y: 8, scale: 0.92 },
                show: { opacity: 1, y: 0, scale: 1, transition: appleSpring },
              }}
              className="text-center"
            >
              <p className="text-base font-black text-[#111827] leading-none">
                {s.value}
              </p>
              <p className="text-[11px] text-[#6B7280] mt-1">{s.label}</p>
            </motion.div>
          ))}
        </motion.div>

        {!isEditing ? (
          <div className="mt-5 flex items-center justify-center gap-2">
            <button
              onClick={() => setIsEditing(true)}
              className="apple-press inline-flex h-10 items-center justify-center gap-2 rounded-lg bg-[#111827] px-6 text-sm font-bold text-white transition hover:bg-black active:scale-[0.98]"
            >
              <Edit3 className="h-4 w-4" /> Editar perfil
            </button>
            <button
              onClick={handleShareProfile}
              className="apple-press inline-flex h-10 items-center justify-center gap-2 rounded-lg border border-[#D9D9DE] bg-white px-5 text-sm font-semibold text-[#111827] transition hover:bg-[#F5F5F6] active:scale-[0.98]"
            >
              <Share2 className="h-4 w-4" /> Compartilhar
            </button>
          </div>
        ) : (
          <div className={`mt-5 ${cardCls} p-4 space-y-3 animate-fade-in`}>
            <div className="space-y-1.5">
              <Label htmlFor="name" className="text-xs text-[#6B7280]">
                Nome de exibição
              </Label>
              <Input
                id="name"
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                placeholder="Como quer ser chamado?"
                className="rounded-xl border-[#EFEFF3] focus-visible:ring-[#FF6A00]"
              />
            </div>
            <div className="space-y-1.5">
              <div className="flex items-center justify-between gap-3">
                <Label htmlFor="bio" className="text-xs text-[#6B7280]">
                  Bio
                </Label>
                <span className="text-[10px] font-medium text-[#9CA3AF]">
                  {newBio.length}/160
                </span>
              </div>
              <Textarea
                id="bio"
                value={newBio}
                onChange={(event) =>
                  setNewBio(event.target.value.slice(0, 160))
                }
                placeholder="Conte sobre você, seu nicho e o que seus seguidores vão encontrar."
                maxLength={160}
                className="min-h-24 resize-none rounded-xl border-[#EFEFF3] focus-visible:ring-[#FF6A00]"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="avatar" className="text-xs text-[#6B7280]">
                URL da foto
              </Label>
              <Input
                id="avatar"
                value={avatarUrl}
                onChange={(e) => setAvatarUrl(e.target.value)}
                placeholder="https://exemplo.com/foto.jpg"
                className="rounded-xl border-[#EFEFF3] focus-visible:ring-[#FF6A00]"
              />
            </div>
            <div className="flex gap-2 pt-1">
              <Button
                variant="outline"
                onClick={cancelEditing}
                className="flex-1 rounded-full border-[#EFEFF3]"
              >
                Cancelar
              </Button>
              <Button
                onClick={handleUpdateProfile}
                disabled={isUpdating}
                className="flex-1 rounded-full bg-[#FF6A00] hover:bg-[#FF7A1F] text-white"
              >
                {isUpdating ? (
                  <Loader2 className="h-4 w-4 animate-spin mr-2" />
                ) : null}
                Salvar
              </Button>
            </div>
          </div>
        )}

        <div className="mt-7 border-b border-[#E7E7EC]">
          <div className="flex">
            {tabs.map((t) => {
              const active = activeTab === t.k;
              return (
                <button
                  key={t.k}
                  onClick={() => setActiveTab(t.k)}
                  className="relative flex flex-1 flex-col items-center justify-center gap-1 py-3"
                  aria-label={t.label}
                >
                  <t.icon
                    className={`h-[18px] w-[18px] transition ${active ? "text-[#111827]" : "text-[#9CA3AF]"}`}
                  />
                  <span
                    className={`text-[11px] font-semibold transition ${
                      active ? "text-[#111827]" : "text-[#9CA3AF]"
                    }`}
                  >
                    {t.label}
                  </span>
                  {active && (
                    <motion.span
                      layoutId="own-profile-tab"
                      className="absolute -bottom-px h-[2px] w-12 rounded-full bg-[#111827]"
                      transition={appleSpring}
                    />
                  )}
                </button>
              );
            })}
          </div>
        </div>

        <div className="mt-3">
          <AnimatePresence mode="wait" initial={false}>
            <motion.div
              key={activeTab}
              initial={{ opacity: 0, x: 14, scale: 0.995 }}
              animate={{ opacity: 1, x: 0, scale: 1 }}
              exit={{ opacity: 0, x: -10, scale: 0.998 }}
              transition={appleSpring}
            >
          {activeTab === "videos" && (
            <div className="animate-fade-in">
              {isAdmin && (
                <div className="mb-3 flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setShowAllVideos(false)}
                    className={`h-8 rounded-full px-3 text-xs font-semibold transition ${!showAllVideos ? "bg-[#FF6A00] text-white" : "bg-muted text-foreground/70"}`}
                  >
                    Meus vídeos
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setShowAllVideos(true);
                      if (!allVideos.length) void loadAllVideos();
                    }}
                    className={`h-8 rounded-full px-3 text-xs font-semibold transition ${showAllVideos ? "bg-[#FF6A00] text-white" : "bg-muted text-foreground/70"}`}
                  >
                    Todos os usuários
                  </button>
                </div>
              )}

              {showAllVideos && isAdmin ? (
                loadingAllVideos ? (
                  <div className="flex justify-center py-10">
                    <Loader2 className="h-6 w-6 animate-spin text-[#FF6A00]" />
                  </div>
                ) : (
                  <div className="space-y-2">
                    {allVideos.map((v) => (
                      <div
                        key={v.id}
                        className="flex items-center gap-3 rounded-xl border bg-card p-2"
                      >
                        <div className="h-16 w-12 shrink-0 overflow-hidden rounded-lg bg-black">
                          {v.thumbnail_url ? (
                            <img
                              src={v.thumbnail_url}
                              loading="lazy"
                              alt={v.description || "Vídeo"}
                              className="h-full w-full object-cover"
                            />
                          ) : (
                            <video
                              src={v.video_url}
                              className="h-full w-full object-cover"
                              muted
                              preload="metadata"
                            />
                          )}
                        </div>
                        <div className="min-w-0 flex-1">
                          <p className="truncate text-xs font-semibold">
                            {v.author_name}
                          </p>
                          <p className="truncate text-[11px] text-muted-foreground">
                            {v.description || "Sem descrição"}
                          </p>
                          <p className="mt-0.5 text-[11px] text-muted-foreground">
                            {fmt(v.views_count || 0)} views · {fmt(v.likes_count || 0)}{" "}
                            curtidas · {fmt(v.comments_count || 0)} coment. ·{" "}
                            {fmt(v.shares_count || 0)} comp. · {fmt(v.saves_count || 0)}{" "}
                            salvos
                          </p>
                        </div>
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => openMetrics(v)}
                        >
                          <BarChart3 className="h-4 w-4" />
                        </Button>
                      </div>
                    ))}
                  </div>
                )
              ) : myVideos.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-[#E0E0E6] bg-white p-10 text-center">
                  <Play className="h-8 w-8 text-[#FF6A00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">
                    Nenhum vídeo ainda
                  </p>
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
                <div className="grid grid-cols-3 gap-[3px]">
                  {myVideos.map((v) => (
                    <div key={v.id} className="relative">
                      <Link
                        to="/videos"
                        className="relative overflow-hidden bg-black aspect-[9/14] block"
                      >
                        {v.thumbnail_url ? (
                          <img
                            src={v.thumbnail_url}
                            loading="lazy"
                            alt={v.description || "Vídeo"}
                            className="h-full w-full object-cover"
                          />
                        ) : (
                          <video
                            src={v.video_url}
                            className="h-full w-full object-cover"
                            muted
                            preload="metadata"
                          />
                        )}
                        <div className="absolute inset-x-0 bottom-0 h-12 bg-gradient-to-t from-black/70 to-transparent" />
                        <div className="absolute bottom-1.5 left-1.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-[11px] font-semibold text-white">
                          <span className="flex items-center gap-1">
                            <Play className="h-3 w-3 fill-white" />
                            {fmt(v.views_count || 0)}
                          </span>
                          <span className="flex items-center gap-1">
                            <Heart className="h-3 w-3 fill-white" />
                            {fmt(v.likes_count || 0)}
                          </span>
                          <span className="flex items-center gap-1">
                            <Share2 className="h-3 w-3" />
                            {fmt(v.shares_count || 0)}
                          </span>
                        </div>
                      </Link>
                      {isAdmin && (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.preventDefault();
                            e.stopPropagation();
                            openMetrics(v);
                          }}
                          aria-label="Editar métricas do vídeo"
                          className="absolute right-1.5 top-1.5 z-10 grid h-7 w-7 place-items-center rounded-full bg-black/60 text-white backdrop-blur transition active:scale-95"
                        >
                          <BarChart3 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}


          {activeTab === "produtos" && (
            <div className="animate-fade-in">
              {myProducts.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-[#E0E0E6] bg-white p-10 text-center">
                  <ShoppingBag className="h-8 w-8 text-[#FF6A00] mx-auto mb-2" />
                  <p className="text-sm font-semibold text-[#111827]">
                    Nenhum produto ainda
                  </p>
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
                      className={`${cardCls} overflow-hidden hover:border-[#FF6A00]/40 transition block`}
                    >
                      <div className="relative aspect-square bg-[#F5F5F5]">
                        {p.image_url && (
                          <img
                            src={p.image_url}
                            loading="lazy"
                            alt={p.title}
                            className="h-full w-full object-cover"
                          />
                        )}
                        {p.discount_percentage ? (
                          <div className="absolute top-2 left-2 bg-[#FF6A00] text-white text-[10px] font-extrabold px-2 py-0.5 rounded-full">
                            -{p.discount_percentage}%
                          </div>
                        ) : null}
                      </div>
                      <div className="p-3">
                        <p className="text-xs font-semibold text-[#111827] line-clamp-2 leading-tight">
                          {p.title}
                        </p>
                        <div className="mt-1.5">
                          {p.old_price && (
                            <p className="text-[10px] text-[#6B7280] line-through">
                              R$ {Number(p.old_price).toFixed(2)}
                            </p>
                          )}
                          <p className="text-sm font-extrabold text-[#FF6A00]">
                            R$ {Number(p.price || 0).toFixed(2)}
                          </p>
                        </div>
                        <div className="mt-2 space-y-1.5">
                          <PosicaoProduto productId={p.id} />
                          <BoostButton productId={p.id} />
                        </div>
                      </div>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          )}

          {activeTab === "insights" && isVip && (
            <VipCreatorInsights balance={balance} />
          )}

          {activeTab === "favoritos" && (
            <div className="animate-fade-in space-y-3">
              <Link
                to="/favoritos"
                className={`${cardCls} flex items-center gap-3 p-4 hover:border-[#FF6A00]/40 transition`}
              >
                <div className="h-11 w-11 rounded-2xl bg-[#FF6A00]/10 flex items-center justify-center shrink-0">
                  <Heart className="h-5 w-5 text-[#FF6A00] fill-[#FF6A00]" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-semibold text-[#111827] text-sm">
                    Meus favoritos
                  </p>
                  <p className="text-xs text-[#6B7280]">
                    Produtos que você salvou
                  </p>
                </div>
                <span className="text-[#FF6A00] font-bold">→</span>
              </Link>
              <Link
                to="/notificacoes"
                className={`${cardCls} flex items-center gap-3 p-4 hover:border-[#FF6A00]/40 transition`}
              >
                <div className="h-11 w-11 rounded-2xl bg-[#FF6A00]/10 flex items-center justify-center shrink-0">
                  <Bell className="h-5 w-5 text-[#FF6A00]" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-semibold text-[#111827] text-sm">
                    Notificações
                  </p>
                  <p className="text-xs text-[#6B7280]">Alertas e novidades</p>
                </div>
                <span className="text-[#FF6A00] font-bold">→</span>
              </Link>
            </div>
          )}

          {activeTab === "sobre" && (
            <div className="animate-fade-in space-y-4">
              <div className={`${cardCls} p-5 space-y-3`}>
                <div>
                  <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">
                    Email
                  </p>
                  <p className="text-sm text-[#111827] font-medium break-all">
                    {user.email}
                  </p>
                </div>
                <div>
                  <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">
                    Plano
                  </p>
                  <p className="text-sm text-[#111827] font-medium">
                    {tierLabel}
                  </p>
                </div>
                <div>
                  <p className="text-[10px] uppercase tracking-wider text-[#6B7280] font-bold">
                    Bio
                  </p>
                  <p className="whitespace-pre-line text-sm text-[#111827]">
                    {profile?.bio?.trim() ||
                      "Você ainda não adicionou uma bio."}
                  </p>
                </div>
              </div>

              <div className={`${cardCls} p-4 flex items-center gap-4`}>
                <div className="h-12 w-12 shrink-0 rounded-2xl bg-gradient-to-br from-[#FF6A00] to-[#FF8A3D] flex items-center justify-center">
                  <Trophy className="h-6 w-6 text-white" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="text-xs font-bold text-[#FF6A00]">
                    Nível {level}
                  </p>
                  <p className="text-base font-black text-[#111827] leading-tight">
                    {balance.toLocaleString("pt-BR")}{" "}
                    <span className="text-xs font-semibold text-[#6B7280]">
                      Pontos
                    </span>
                  </p>
                  <div className="mt-1.5 flex items-center gap-2">
                    <div className="flex-1 h-1.5 rounded-full bg-[#F0F0F3] overflow-hidden">
                      <div
                        className="h-full rounded-full bg-gradient-to-r from-[#FF6A00] to-[#FF8A3D] transition-all duration-500"
                        style={{ width: `${levelProgress}%` }}
                      />
                    </div>
                    <span className="text-[11px] font-bold text-[#6B7280]">
                      {pointsToNextLevel.toLocaleString("pt-BR")} para o próximo
                    </span>
                  </div>
                </div>
              </div>

              {streakDias > 0 && (
                <div className={`${cardCls} p-4 flex items-center gap-4`}>
                  <div className="h-12 w-12 shrink-0 rounded-2xl bg-gradient-to-br from-[#FF6A00] to-[#FF3D7F] flex items-center justify-center">
                    <Flame className="h-6 w-6 text-white" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-black text-[#111827] leading-tight">
                      {streakDias} dias de sequência
                    </p>
                    <p className="text-xs text-[#6B7280] mt-0.5">
                      Continue e ganhe recompensas
                    </p>
                    <div className="mt-2 flex items-center gap-2 flex-wrap">
                      <span className="inline-flex items-center gap-1 rounded-full bg-[#F7F7F8] px-2.5 py-1 text-[11px] font-bold text-[#111827]">
                        <Star className="h-3.5 w-3.5 text-amber-500 fill-amber-500" />{" "}
                        Destaque 48h
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-full bg-[#F7F7F8] px-2.5 py-1 text-[11px] font-bold text-[#111827]">
                        <Gift className="h-3.5 w-3.5 text-[#FF3D7F]" /> +50
                        Pontos
                      </span>
                    </div>
                  </div>
                  <div className="flex flex-col items-end gap-1 shrink-0">
                    <span className="text-[11px] font-bold text-[#6B7280]">
                      {streakDias}/{streakMeta}
                    </span>
                    <div className="h-1.5 w-14 rounded-full bg-[#F0F0F3] overflow-hidden">
                      <div
                        className="h-full rounded-full bg-gradient-to-r from-[#FF6A00] to-[#FF3D7F]"
                        style={{ width: `${streakPct}%` }}
                      />
                    </div>
                  </div>
                </div>
              )}

              <div className={`${cardCls} p-4`}>
                <h2 className="text-sm font-black text-[#111827] mb-3">
                  Atalhos rápidos
                </h2>
                <div className="grid grid-cols-3 gap-2">
                  {shortcuts.map((s) => {
                    const Inner = (
                      <>
                        <div className="h-11 w-11 rounded-2xl bg-[#FFF1E6] flex items-center justify-center">
                          <s.icon className="h-5 w-5 text-[#FF6A00]" />
                        </div>
                        <span className="text-[11px] font-semibold text-[#111827] text-center leading-tight mt-1.5">
                          {s.label}
                        </span>
                      </>
                    );
                    const cls =
                      "flex flex-col items-center justify-start p-2 rounded-2xl hover:bg-[#FFF7F0] active:scale-95 transition";
                    return s.to ? (
                      <Link key={s.key} to={s.to} className={cls}>
                        {Inner}
                      </Link>
                    ) : (
                      <button key={s.key} onClick={s.onClick} className={cls}>
                        {Inner}
                      </button>
                    );
                  })}
                </div>
              </div>

              {(canManageProducts || isVip || produtos > 0) && (
                <div className="space-y-3">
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
                  className="w-full rounded-2xl border border-dashed border-[#FF6A00]/40 bg-[#FF6A00]/5 hover:bg-[#FF6A00]/10 py-4 flex flex-col items-center gap-1 transition"
                >
                  <div className="flex items-center gap-2 text-[#FF6A00] font-bold text-sm">
                    <Sparkles className="h-4 w-4" /> Assistir anúncio e ganhar
                    pontos
                  </div>
                  <span className="text-[10px] text-[#6B7280] font-medium">
                    +10 pontos por vídeo assistido
                  </span>
                </button>
              )}

              {canManageProducts && (
                <Link
                  to="/admin"
                  className={`${cardCls} flex items-center gap-3 p-4 hover:border-[#FF6A00]/40 transition`}
                >
                  <div className="h-10 w-10 rounded-xl bg-[#FF6A00]/10 flex items-center justify-center shrink-0">
                    <ShieldCheck className="h-5 w-5 text-[#FF6A00]" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold text-[#111827] text-sm">
                      Painel Administrativo
                    </p>
                    <p className="text-xs text-[#6B7280]">
                      Gerenciar o aplicativo
                    </p>
                  </div>
                  <span className="text-[#FF6A00] font-bold">→</span>
                </Link>
              )}
            </div>
          )}
            </motion.div>
          </AnimatePresence>
        </div>

      </div>

      <Dialog open={!!metricsVideo} onOpenChange={(o) => !o && setMetricsVideo(null)}>
        <DialogContent className="max-w-sm">
          <DialogHeader>
            <DialogTitle>Métricas do vídeo</DialogTitle>
          </DialogHeader>
          <div className="space-y-3">
            <div className="space-y-1">
              <Label className="text-xs">Visualizações</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.views}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, views: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Curtidas</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.likes}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, likes: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Compartilhamentos</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.shares}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, shares: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Comentários</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.comments}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, comments: Number(e.target.value) }))
                }
              />
            </div>
            <div className="space-y-1">
              <Label className="text-xs">Salvamentos</Label>
              <Input
                type="number"
                min={0}
                value={metricsForm.saves}
                onChange={(e) =>
                  setMetricsForm((f) => ({ ...f, saves: Number(e.target.value) }))
                }
              />
            </div>
            <Button
              className="w-full"
              onClick={() => void saveMetrics()}
              disabled={savingMetrics}
            >
              {savingMetrics ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                "Salvar métricas"
              )}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>

  );
}
