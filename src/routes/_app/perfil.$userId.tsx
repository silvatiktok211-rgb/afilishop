import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useState } from "react";
import { motion } from "framer-motion";
import {
  Grid3X3,
  Loader2,
  MessageCircle,
  Play,
  Share2,
  ShoppingBag,
  UserRound,
  Settings,
} from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { FollowButton } from "@/components/social/FollowButton";
import { VerificationBadge } from "@/components/VerificationBadge";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";
import { useAuth } from "@/hooks/useAuth";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { appleSpring } from "@/components/motion/AppleMotion";

export const Route = createFileRoute("/_app/perfil/$userId")({
  head: ({ params }) => {
    const url = `https://afilishop.lovable.app/perfil/${params.userId}`;
    const title = "Perfil do criador — AfiliShop";
    const desc =
      "Veja os vídeos, produtos recomendados e seguidores deste criador na AfiliShop.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "profile" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
    };
  },
  component: PublicProfile,
});

type Profile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  bio: string | null;
  verification_type: string | null;
  is_admin: boolean | null;
};

type Video = {
  id: string;
  thumbnail_url: string | null;
  video_url: string;
  description: string | null;
  likes_count: number;
  comments_count: number;
  views_count: number;
};

type Product = {
  id: string;
  title: string;
  price: number | null;
  image_url: string | null;
  discount_percentage: number | null;
};

type ProfileTab = "videos" | "products";

function compact(value: number) {
  return new Intl.NumberFormat("pt-BR", {
    notation: value >= 1000 ? "compact" : "standard",
    maximumFractionDigits: 1,
  }).format(value);
}

function PublicProfile() {
  const { userId } = Route.useParams();
  const { user } = useAuth();
  const [profile, setProfile] = useState<Profile | null>(null);
  const [videos, setVideos] = useState<Video[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [followers, setFollowers] = useState(0);
  const [following, setFollowing] = useState(0);
  const [activeTab, setActiveTab] = useState<ProfileTab>("videos");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;

    const load = async () => {
      setLoading(true);
      const [
        { data: prof },
        { data: vids },
        { data: prods },
        { count: fc },
        { count: fgc },
      ] = await Promise.all([
        supabase
          .from("profiles_public")
          .select("id,display_name,avatar_url,bio,verification_type,is_admin")
          .eq("id", userId)
          .maybeSingle(),
        supabase
          .from("social_videos")
          .select(
            "id,thumbnail_url,video_url,description,likes_count,comments_count,views_count",
          )
          .eq("user_id", userId)
          .eq("is_active", true)
          .order("created_at", { ascending: false }),
        supabase
          .from("products")
          .select("id,title,price,image_url,discount_percentage")
          .eq("created_by", userId)
          .order("created_at", { ascending: false })
          .limit(30),
        supabase
          .from("user_follows")
          .select("*", { count: "exact", head: true })
          .eq("following_id", userId),
        supabase
          .from("user_follows")
          .select("*", { count: "exact", head: true })
          .eq("follower_id", userId),
      ]);

      if (cancelled) return;
      setProfile(prof as Profile | null);
      setVideos((vids || []) as Video[]);
      setProducts((prods || []) as Product[]);
      setFollowers(fc || 0);
      setFollowing(fgc || 0);
      setLoading(false);
    };

    void load();
    return () => {
      cancelled = true;
    };
  }, [userId]);

  const username = useMemo(
    () =>
      (profile?.display_name || "usuario")
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .toLowerCase()
        .replace(/[^a-z0-9_.]/g, "")
        .slice(0, 24) || "usuario",
    [profile?.display_name],
  );

  const likes = videos.reduce(
    (total, video) => total + (video.likes_count || 0),
    0,
  );
  const isOwnProfile = user?.id === userId;

  const shareProfile = async () => {
    const url = typeof window !== "undefined" ? window.location.href : "";
    try {
      if (typeof navigator !== "undefined" && navigator.share) {
        await navigator.share({
          title: profile?.display_name || "Perfil AfiliShop",
          text: `Confira @${username} na AfiliShop`,
          url,
        });
      } else {
        await navigator.clipboard.writeText(url);
        toast.success("Link do perfil copiado!");
      }
    } catch {
      // The native share sheet was closed.
    }
  };

  if (loading) {
    return (
      <div className="min-h-[65vh] bg-white">
        <div className="mx-auto flex max-w-xl flex-col items-center px-4 pt-16">
          <div className="h-24 w-24 animate-pulse rounded-full bg-[#EFEFF2]" />
          <div className="mt-4 h-5 w-40 animate-pulse rounded bg-[#EFEFF2]" />
          <div className="mt-7 h-12 w-full max-w-sm animate-pulse rounded-xl bg-[#EFEFF2]" />
        </div>
      </div>
    );
  }

  if (!profile) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center bg-white p-8 text-center">
        <UserRound className="h-10 w-10 text-[#D1D5DB]" />
        <p className="mt-3 font-bold text-[#111827]">Usuário não encontrado</p>
      </div>
    );
  }

  return (
    <div className="app-page-enter min-h-screen bg-white pb-24">
      <header className="sticky top-0 z-20 border-b border-[#EFEFF3] bg-white/95 backdrop-blur">
        <div className="relative mx-auto flex h-12 max-w-2xl items-center justify-center px-4">
          <p className="max-w-[70%] truncate text-sm font-black text-[#111827]">
            @{username}
          </p>
          <div className="absolute right-3 flex items-center gap-1">
            {isOwnProfile && (
              <Link
                to="/conta/configuracoes"
                className="apple-press flex h-9 w-9 items-center justify-center rounded-full hover:bg-[#F5F5F6]"
                aria-label="Configurações e privacidade"
              >
                <Settings className="h-5 w-5 text-[#111827]" />
              </Link>
            )}
            <button
              type="button"
              onClick={shareProfile}
              className="apple-press flex h-9 w-9 items-center justify-center rounded-full hover:bg-[#F5F5F6]"
              aria-label="Compartilhar perfil"
            >
              <Share2 className="h-5 w-5 text-[#111827]" />
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-2xl">
        <section className={`px-5 pb-5 text-center ${profile.is_admin ? "pt-10" : "pt-6"}`}>
          <ProfileAvatar
            avatarUrl={profile.avatar_url}
            displayName={profile.display_name}
            isAdmin={profile.is_admin}
            className="mx-auto h-24 w-24 text-2xl"
          />

          <div className="mt-3 flex items-center justify-center gap-1.5">
            <h1 className="text-lg font-black tracking-tight text-[#111827]">
              {profile.display_name || "Usuário"}
            </h1>
            <VerificationBadge
              type={(profile.verification_type as any) || "none"}
            />
          </div>
          <p className="mt-0.5 text-xs text-[#6B7280]">@{username}</p>

          <div className="mx-auto mt-5 flex max-w-sm items-center justify-center">
            <Link
              to="/perfil/$userId/seguindo"
              params={{ userId }}
              className="min-w-24 px-3 text-center active:opacity-60"
            >
              <p className="text-base font-black text-[#111827]">
                {compact(following)}
              </p>
              <p className="mt-0.5 text-[11px] text-[#6B7280]">Seguindo</p>
            </Link>
            <div className="h-6 w-px bg-[#E5E7EB]" />
            <Link
              to="/perfil/$userId/seguidores"
              params={{ userId }}
              className="min-w-24 px-3 text-center active:opacity-60"
            >
              <p className="text-base font-black text-[#111827]">
                {compact(followers)}
              </p>
              <p className="mt-0.5 text-[11px] text-[#6B7280]">Seguidores</p>
            </Link>
            <div className="h-6 w-px bg-[#E5E7EB]" />
            <div className="min-w-24 px-3 text-center">
              <p className="text-base font-black text-[#111827]">
                {compact(likes)}
              </p>
              <p className="mt-0.5 text-[11px] text-[#6B7280]">Curtidas</p>
            </div>
          </div>

          {profile.bio?.trim() ? (
            <p className="mx-auto mt-4 max-w-md whitespace-pre-line text-sm leading-relaxed text-[#232323]">
              {profile.bio}
            </p>
          ) : null}

          <div className="mx-auto mt-5 flex max-w-sm items-stretch gap-2">
            {isOwnProfile ? (
              <Link
                to="/conta"
                className="apple-press flex h-10 flex-1 items-center justify-center rounded-lg border border-[#D9D9DE] bg-white text-sm font-bold text-[#111827] active:bg-[#F5F5F6]"
              >
                Editar perfil
              </Link>
            ) : (
              <>
                <div className="flex-1 [&>button]:h-10 [&>button]:w-full [&>button]:rounded-lg">
                  <FollowButton
                    targetUserId={userId}
                    size="lg"
                    onChange={(isFollowing) =>
                      setFollowers((count) =>
                        Math.max(0, count + (isFollowing ? 1 : -1)),
                      )
                    }
                  />
                </div>
                <MessageActionButton targetUserId={userId} />
              </>
            )}
          </div>
        </section>

        <div className="grid grid-cols-2 border-b border-[#E5E7EB]">
          {[
            {
              key: "videos" as const,
              label: "Vídeos",
              icon: Grid3X3,
              count: videos.length,
            },
            {
              key: "products" as const,
              label: "Produtos",
              icon: ShoppingBag,
              count: products.length,
            },
          ].map((tab) => {
            const active = activeTab === tab.key;
            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => setActiveTab(tab.key)}
                className="relative flex h-12 items-center justify-center gap-2"
                aria-pressed={active}
              >
                <tab.icon
                  className={`h-[18px] w-[18px] ${active ? "text-[#111827]" : "text-[#9CA3AF]"}`}
                />
                <span
                  className={`text-xs font-bold ${active ? "text-[#111827]" : "text-[#9CA3AF]"}`}
                >
                  {tab.label} <span className="font-medium">{tab.count}</span>
                </span>
                {active && (
                  <motion.span
                    layoutId="public-profile-tab"
                    className="absolute bottom-0 h-[2px] w-14 bg-[#111827]"
                    transition={appleSpring}
                  />
                )}
              </button>
            );
          })}
        </div>

        {activeTab === "videos" ? (
          videos.length ? (
            <div className="grid grid-cols-3 gap-[2px] bg-white">
              {videos.map((video) => (
                <Link
                  key={video.id}
                  to="/videos"
                  className="group relative block aspect-[9/14] overflow-hidden bg-black"
                >
                  {video.thumbnail_url ? (
                    <img
                      src={video.thumbnail_url}
                      alt={video.description || "Vídeo"}
                      loading="lazy"
                      decoding="async"
                      className="h-full w-full object-cover transition duration-300 group-hover:scale-[1.02]"
                    />
                  ) : (
                    <video
                      src={video.video_url}
                      className="h-full w-full object-cover"
                      muted
                      playsInline
                      preload="metadata"
                    />
                  )}
                  <div className="absolute inset-x-0 bottom-0 h-12 bg-gradient-to-t from-black/70 to-transparent" />
                  <span className="absolute bottom-1.5 left-1.5 flex items-center gap-1 text-[11px] font-bold text-white">
                    <Play className="h-3 w-3 fill-white" />{" "}
                    {compact(video.views_count || 0)}
                  </span>
                </Link>
              ))}
            </div>
          ) : (
            <EmptyState icon={Grid3X3} title="Nenhum vídeo ainda" />
          )
        ) : products.length ? (
          <div className="grid grid-cols-2 gap-3 p-4">
            {products.map((product) => (
              <Link
                key={product.id}
                to="/produto/$id"
                params={{ id: product.id }}
                className="overflow-hidden rounded-2xl border border-[#EFEFF3] bg-white active:scale-[0.99]"
              >
                <div className="relative aspect-square bg-[#F5F5F6]">
                  {product.image_url ? (
                    <img
                      src={product.image_url}
                      alt={product.title}
                      loading="lazy"
                      className="h-full w-full object-contain p-2"
                    />
                  ) : (
                    <ShoppingBag className="absolute inset-0 m-auto h-7 w-7 text-[#D1D5DB]" />
                  )}
                  {product.discount_percentage ? (
                    <span className="absolute left-2 top-2 rounded-full bg-[#FF6A00] px-2 py-0.5 text-[10px] font-black text-white">
                      -{product.discount_percentage}%
                    </span>
                  ) : null}
                </div>
                <div className="p-3">
                  <p className="line-clamp-2 text-xs font-bold leading-tight text-[#111827]">
                    {product.title}
                  </p>
                  {product.price !== null && (
                    <p className="mt-2 text-sm font-black text-[#FF6A00]">
                      {Number(product.price).toLocaleString("pt-BR", {
                        style: "currency",
                        currency: "BRL",
                      })}
                    </p>
                  )}
                </div>
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState icon={ShoppingBag} title="Nenhum produto publicado" />
        )}
      </main>
    </div>
  );
}

function EmptyState({
  icon: Icon,
  title,
}: {
  icon: typeof Grid3X3;
  title: string;
}) {
  return (
    <div className="px-6 py-16 text-center">
      <Icon className="mx-auto h-8 w-8 text-[#D1D5DB]" />
      <p className="mt-3 text-sm font-bold text-[#111827]">{title}</p>
    </div>
  );
}

function MessageActionButton({ targetUserId }: { targetUserId: string }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(false);

  if (!user || user.id === targetUserId) return null;

  const start = async () => {
    setLoading(true);
    const { data, error } = await supabase.rpc("start_conversation", {
      target_user_id: targetUserId,
    });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    navigate({
      to: "/mensagens/$conversationId",
      params: { conversationId: data as string },
    });
  };

  return (
    <Button
      type="button"
      onClick={start}
      disabled={loading}
      variant="outline"
      className="h-10 flex-1 rounded-lg border-[#D9D9DE] bg-white font-bold text-[#111827]"
    >
      {loading ? (
        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
      ) : (
        <MessageCircle className="mr-2 h-4 w-4" />
      )}
      Mensagem
    </Button>
  );
}
