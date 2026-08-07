import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { FollowButton } from "@/components/social/FollowButton";
import { Heart, Loader2, Play, MessageCircle } from "lucide-react";
import { useAuth } from "@/hooks/useAuth";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";

export const Route = createFileRoute("/_app/perfil/$userId")({
  head: ({ params }) => {
    const url = `https://afilishop.lovable.app/perfil/${params.userId}`;
    const title = "Perfil do criador — AfiliShop";
    const desc = "Veja os vídeos, produtos recomendados e seguidores deste criador na AfiliShop.";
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
};

type Video = {
  id: string;
  thumbnail_url: string | null;
  video_url: string;
  likes_count: number;
  comments_count: number;
};

function PublicProfile() {
  const { userId } = Route.useParams();
  const [profile, setProfile] = useState<Profile | null>(null);
  const [videos, setVideos] = useState<Video[]>([]);
  const [followers, setFollowers] = useState(0);
  const [following, setFollowing] = useState(0);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    const [{ data: prof }, { data: vids }, { count: fc }, { count: fgc }] = await Promise.all([
      supabase.from("profiles").select("id,display_name,avatar_url").eq("id", userId).maybeSingle(),
      supabase
        .from("social_videos")
        .select("id,thumbnail_url,video_url,likes_count,comments_count")
        .eq("user_id", userId)
        .eq("is_active", true)
        .order("created_at", { ascending: false }),
      supabase
        .from("user_follows")
        .select("*", { count: "exact", head: true })
        .eq("following_id", userId),
      supabase
        .from("user_follows")
        .select("*", { count: "exact", head: true })
        .eq("follower_id", userId),
    ]);
    setProfile(prof as any);
    setVideos((vids || []) as any);
    setFollowers(fc || 0);
    setFollowing(fgc || 0);
    setLoading(false);
  };

  useEffect(() => {
    setLoading(true);
    load();
  }, [userId]);

  if (loading) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center">
        <Loader2 className="h-8 w-8 animate-spin text-orange-500" />
      </div>
    );
  }
  if (!profile) {
    return <div className="p-8 text-center text-muted-foreground">Usuário não encontrado</div>;
  }

  return (
    <div className="max-w-2xl mx-auto p-4 pb-24">
      <div className="flex flex-col items-center text-center gap-3 py-6">
        <div className="h-24 w-24 rounded-full ring-4 ring-orange-500 ring-offset-2 overflow-hidden bg-orange-100">
          {profile.avatar_url && (
            <img src={profile.avatar_url} className="h-full w-full object-cover" />
          )}
        </div>
        <h1 className="text-xl font-black">@{profile.display_name || "usuário"}</h1>
        <div className="flex gap-6 text-sm">
          <div className="text-center">
            <p className="font-black text-lg">{videos.length}</p>
            <p className="text-xs text-muted-foreground">Vídeos</p>
          </div>
          <Link
            to="/perfil/$userId/seguidores"
            params={{ userId }}
            className="text-center hover:opacity-70"
          >
            <p className="font-black text-lg">{followers}</p>
            <p className="text-xs text-muted-foreground">Seguidores</p>
          </Link>
          <Link
            to="/perfil/$userId/seguindo"
            params={{ userId }}
            className="text-center hover:opacity-70"
          >
            <p className="font-black text-lg">{following}</p>
            <p className="text-xs text-muted-foreground">Seguindo</p>
          </Link>
        </div>

        <div className="flex flex-col sm:flex-row gap-2 items-stretch sm:items-center w-full max-w-sm">
          <FollowButton targetUserId={userId} size="lg" onChange={(f) => setFollowers((n) => n + (f ? 1 : -1))} />
          <MessageActionButton targetUserId={userId} />
        </div>
      </div>


      <div className="grid grid-cols-3 gap-1">
        {videos.map((v) => (
          <Link
            key={v.id}
            to="/videos"
            className="relative aspect-[9/14] bg-black overflow-hidden rounded-md group"
          >
            {v.thumbnail_url ? (
              <img
                src={v.thumbnail_url}
                alt=""
                loading="lazy"
                decoding="async"
                className="h-full w-full object-cover"
              />
            ) : (
              <video
                src={v.video_url}
                className="h-full w-full object-cover"
                muted
                playsInline
                preload="none"
              />
            )}
            <div className="absolute inset-0 bg-gradient-to-t from-black/60 to-transparent" />
            <div className="absolute bottom-1 left-1 right-1 flex items-center gap-2 text-white text-xs">
              <Play className="h-3 w-3 fill-white" />
              <Heart className="h-3 w-3" /> {v.likes_count}
            </div>
          </Link>
        ))}
        {videos.length === 0 && (
          <p className="col-span-3 text-center py-12 text-sm text-muted-foreground">
            Nenhum vídeo ainda
          </p>
        )}
      </div>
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
    const { data, error } = await supabase.rpc("start_conversation", { target_user_id: targetUserId });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    navigate({ to: "/mensagens/$conversationId", params: { conversationId: data as string } });
  };
  return (
    <Button
      onClick={start}
      disabled={loading}
      size="lg"
      className="rounded-full bg-orange-500 hover:bg-orange-600 text-white font-semibold shadow-md flex-1"
    >
      {loading ? (
        <Loader2 className="h-4 w-4 mr-2 animate-spin" />
      ) : (
        <MessageCircle className="h-4 w-4 mr-2" />
      )}
      Enviar mensagem
    </Button>
  );
}

