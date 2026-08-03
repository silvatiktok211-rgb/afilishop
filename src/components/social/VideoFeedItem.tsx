import { useEffect, useRef, useState } from "react";
import { Heart, MessageCircle, Share2, Music, Trash2, Bookmark, ShieldAlert } from "lucide-react";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Textarea } from "@/components/ui/textarea";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { FollowButton } from "./FollowButton";
import { ProductMiniCard } from "./ProductMiniCard";
import { toast } from "sonner";
import { recordVideoProgress, recordVideoShare } from "@/lib/srv/dashboard.functions";

const MODERATION_REASONS = [
  "Violação das diretrizes da comunidade",
  "Conteúdo impróprio",
  "Spam",
  "Direitos autorais",
  "Informação falsa",
  "Assédio ou discurso de ódio",
  "Outro",
] as const;


export type SocialVideo = {
  id: string;
  user_id: string;
  video_url: string;
  description: string | null;
  product_id: string | null;
  product_external_url: string | null;
  product_title: string | null;
  product_image: string | null;
  product_price: number | null;
  likes_count: number;
  comments_count: number;
  profile?: { display_name: string | null; avatar_url: string | null } | null;
};

export function VideoFeedItem({
  video,
  isActive,
  autoScroll = false,
  onEnded,
  onOpenComments,
  onDeleted,
}: {
  video: SocialVideo;
  isActive: boolean;
  autoScroll?: boolean;
  onEnded?: () => void;
  onOpenComments: (id: string) => void;
  onDeleted?: (id: string) => void;
}) {
  const ref = useRef<HTMLVideoElement>(null);
  const { user, isAdmin } = useAuth();
  const [liked, setLiked] = useState(false);
  const [likes, setLikes] = useState(video.likes_count);
  const [likeBurst, setLikeBurst] = useState(false);
  const [saved, setSaved] = useState<boolean>(() => {
    if (typeof window === "undefined") return false;
    try {
      const raw = localStorage.getItem("videos.saved");
      return raw ? (JSON.parse(raw) as string[]).includes(video.id) : false;
    } catch {
      return false;
    }
  });
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [modOpen, setModOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [reasonChoice, setReasonChoice] = useState<string>(MODERATION_REASONS[0]);
  const [reasonOther, setReasonOther] = useState("");
  const [speed, setSpeed] = useState(1);
  const SPEEDS = [1, 1.5, 2, 3];
  const isOwner = !!user && user.id === video.user_id;
  const canDelete = !!user && isOwner;
  const canModerate = !!user && !!isAdmin && !isOwner;
  const finalReason = reasonChoice === "Outro" ? reasonOther.trim() : reasonChoice;


  const maxProgressRef = useRef(0);
  const reportedRef = useRef(false);

  const reportProgress = () => {
    if (reportedRef.current || maxProgressRef.current < 5) return;
    reportedRef.current = true;
    const v = ref.current;
    recordVideoProgress({
      data: {
        videoId: video.id,
        progressPct: Math.round(maxProgressRef.current),
        durationSeconds: v?.duration ? Math.round(v.duration) : undefined,
      },
    }).catch(() => {});
  };

  useEffect(() => {
    const v = ref.current;
    if (!v) return;
    if (isActive) {
      v.currentTime = 0;
      v.playbackRate = speed;
      maxProgressRef.current = 0;
      reportedRef.current = false;
      v.play().catch(() => {});
    } else {
      v.pause();
      reportProgress();
    }
    return () => {
      reportProgress();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isActive]);

  useEffect(() => {
    const v = ref.current;
    if (v) v.playbackRate = speed;
  }, [speed]);

  const lastTapRef = useRef(0);
  const handleTap = () => {
    const now = Date.now();
    if (now - lastTapRef.current < 280) {
      // double tap → cycle speed
      const idx = SPEEDS.indexOf(speed);
      const next = SPEEDS[(idx + 1) % SPEEDS.length];
      setSpeed(next);
      toast(`Velocidade ${next}x`, { duration: 1200 });
      lastTapRef.current = 0;
    } else {
      lastTapRef.current = now;
      setTimeout(() => {
        if (lastTapRef.current && Date.now() - lastTapRef.current >= 280) {
          const v = ref.current;
          if (v) (v.paused ? v.play() : v.pause());
          lastTapRef.current = 0;
        }
      }, 300);
    }
  };

  useEffect(() => {
    if (!user) return;
    supabase
      .from("video_likes")
      .select("user_id")
      .eq("video_id", video.id)
      .eq("user_id", user.id)
      .maybeSingle()
      .then(({ data }) => setLiked(!!data));
  }, [user, video.id]);

  const toggleLike = async () => {
    if (!user) return toast.error("Faça login para curtir");
    if (liked) {
      await supabase.from("video_likes").delete().eq("video_id", video.id).eq("user_id", user.id);
      setLiked(false);
      setLikes((n) => Math.max(n - 1, 0));
    } else {
      const { error } = await supabase.from("video_likes").insert({ video_id: video.id, user_id: user.id });
      if (!error) {
        setLiked(true);
        setLikes((n) => n + 1);
        setLikeBurst(true);
        setTimeout(() => setLikeBurst(false), 550);
      }
    }
  };

  const toggleSave = () => {
    if (typeof window === "undefined") return;
    try {
      const raw = localStorage.getItem("videos.saved");
      const list: string[] = raw ? JSON.parse(raw) : [];
      const next = saved ? list.filter((id) => id !== video.id) : [...list, video.id];
      localStorage.setItem("videos.saved", JSON.stringify(next));
      setSaved(!saved);
      toast.success(saved ? "Removido dos salvos" : "Vídeo salvo");
    } catch {}
  };

  const share = async () => {
    const url = `${window.location.origin}/videos?v=${video.id}`;
    let channel = "copy";
    try {
      if (navigator.share) {
        await navigator.share({ url });
        channel = "native";
      } else {
        await navigator.clipboard.writeText(url);
        toast.success("Link copiado!");
      }
      recordVideoShare({ data: { videoId: video.id, channel } }).catch(() => {});
    } catch {}
  };

  const removeStorageFile = async () => {
    try {
      const marker = "/storage/v1/object/public/videos/";
      const idx = video.video_url.indexOf(marker);
      if (idx === -1) return;
      const path = decodeURIComponent(video.video_url.slice(idx + marker.length).split("?")[0]);
      if (path) await supabase.storage.from("videos").remove([path]);
    } catch {
      /* best effort */
    }
  };

  const runDelete = async (reasonText?: string) => {
    setDeleting(true);
    let ip: string | undefined;
    if (reasonText) {
      try {
        const r = await fetch("https://api.ipify.org?format=json");
        ip = (await r.json())?.ip;
      } catch {
        /* ip is optional */
      }
    }
    await removeStorageFile();
    const { error } = await supabase.rpc("admin_delete_video", {
      _video_id: video.id,
      _reason: reasonText ?? undefined,
      _ip: ip ?? undefined,
    });
    setDeleting(false);
    if (error) {
      toast.error(error.message || "Falha ao excluir vídeo");
      return;
    }
    if (reasonText) {
      toast.success("Vídeo removido com sucesso e o usuário foi notificado");
      setModOpen(false);
      setReasonChoice(MODERATION_REASONS[0]);
      setReasonOther("");
    } else {
      toast.success("Vídeo excluído");
      setConfirmOpen(false);
    }
    onDeleted?.(video.id);
  };

  const handleDelete = () => runDelete();

  const handleModerate = () => {
    if (!finalReason) {
      toast.error("Informe o motivo da remoção");
      return;
    }
    void runDelete(finalReason);
  };


  return (
    <div className="relative h-full w-full snap-start snap-always bg-black flex items-center justify-center overflow-hidden">
      <video
        ref={ref}
        src={video.video_url}
        loop={!autoScroll}
        playsInline
        muted={false}
        className="h-full w-full object-cover"
        onTimeUpdate={(e) => {
          const v = e.currentTarget;
          if (!v.duration || !isFinite(v.duration)) return;
          const pct = (v.currentTime / v.duration) * 100;
          if (pct > maxProgressRef.current) maxProgressRef.current = pct;
        }}
        onEnded={() => {
          maxProgressRef.current = 100;
          reportProgress();
          if (autoScroll) onEnded?.();
        }}
        onClick={handleTap}
      />

      {speed !== 1 && (
        <div className="absolute top-3 left-3 z-10 rounded-full bg-black/55 backdrop-blur px-2.5 py-1 text-[11px] font-bold text-white border border-white/15">
          {speed}x
        </div>
      )}

      {/* Right side action rail — TikTok style */}
      <div className="absolute right-3 bottom-40 flex flex-col items-center gap-5 text-white">
        <Link to="/perfil/$userId" params={{ userId: video.user_id }} className="relative">
          <div className="h-12 w-12 rounded-full ring-2 ring-white overflow-hidden bg-orange-500 shadow-lg">
            {video.profile?.avatar_url && (
              <img src={video.profile.avatar_url} className="h-full w-full object-cover" alt="" />
            )}
          </div>
          {user && user.id !== video.user_id && (
            <div className="absolute -bottom-2 left-1/2 -translate-x-1/2 h-5 w-5 rounded-full bg-orange-500 flex items-center justify-center text-xs font-bold ring-2 ring-black/20">
              +
            </div>
          )}
        </Link>

        <button
          onClick={toggleLike}
          className="flex flex-col items-center gap-1 group"
          aria-label={liked ? "Descurtir" : "Curtir"}
        >
          <span
            className={`h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105 ${
              likeBurst ? "animate-[heartPulse_550ms_ease-out]" : ""
            }`}
          >
            <Heart
              className={`h-7 w-7 drop-shadow-lg transition-all duration-200 ${
                liked ? "fill-red-500 text-red-500 scale-110" : "text-white"
              }`}
              strokeWidth={2.2}
            />
          </span>
          <span className="text-xs font-semibold drop-shadow-md tabular-nums">{likes}</span>
        </button>

        <button
          onClick={() => onOpenComments(video.id)}
          className="flex flex-col items-center gap-1 group"
          aria-label="Comentários"
        >
          <span className="h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105">
            <MessageCircle className="h-7 w-7 drop-shadow-lg text-white" strokeWidth={2.2} />
          </span>
          <span className="text-xs font-semibold drop-shadow-md tabular-nums">{video.comments_count}</span>
        </button>

        <button
          onClick={toggleSave}
          className="flex flex-col items-center gap-1 group"
          aria-label={saved ? "Remover dos salvos" : "Salvar vídeo"}
        >
          <span className="h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105">
            <Bookmark
              className={`h-7 w-7 drop-shadow-lg transition-all duration-200 ${
                saved ? "fill-orange-400 text-orange-400 scale-110" : "text-white"
              }`}
              strokeWidth={2.2}
            />
          </span>
          <span className="text-xs font-semibold drop-shadow-md">{saved ? "Salvo" : "Salvar"}</span>
        </button>

        <button
          onClick={share}
          className="flex flex-col items-center gap-1 group"
          aria-label="Compartilhar"
        >
          <span className="h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105">
            <Share2 className="h-7 w-7 drop-shadow-lg text-white" strokeWidth={2.2} />
          </span>
          <span className="text-xs font-semibold drop-shadow-md">Enviar</span>
        </button>

        {canDelete && (
          <button
            onClick={() => setConfirmOpen(true)}
            className="flex flex-col items-center gap-1 group"
            aria-label="Excluir vídeo"
          >
            <span className="h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105">
              <Trash2 className="h-7 w-7 drop-shadow-lg text-red-400" strokeWidth={2.2} />
            </span>
            <span className="text-xs font-semibold drop-shadow-md">Excluir</span>
          </button>
        )}

        {canModerate && (
          <button
            onClick={() => setModOpen(true)}
            className="flex flex-col items-center gap-1 group"
            aria-label="Remover por moderação"
          >
            <span className="h-12 w-12 rounded-full bg-black/25 backdrop-blur-sm flex items-center justify-center transition-transform duration-200 active:scale-90 group-hover:scale-105">
              <ShieldAlert className="h-7 w-7 drop-shadow-lg text-amber-400" strokeWidth={2.2} />
            </span>
            <span className="text-[10px] font-semibold drop-shadow-md text-center leading-tight">
              Remover por
              <br />
              moderação
            </span>
          </button>
        )}
      </div>

      <AlertDialog open={confirmOpen} onOpenChange={setConfirmOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Excluir vídeo?</AlertDialogTitle>
            <AlertDialogDescription>
              Esta ação não pode ser desfeita. O vídeo será removido do feed permanentemente.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={deleting}>Cancelar</AlertDialogCancel>
            <AlertDialogAction onClick={handleDelete} disabled={deleting}>
              {deleting ? "Excluindo..." : "Excluir"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <AlertDialog open={modOpen} onOpenChange={(o) => !deleting && setModOpen(o)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Remover por moderação</AlertDialogTitle>
            <AlertDialogDescription>
              Selecione o motivo da remoção. O dono do vídeo será notificado automaticamente e a ação
              ficará registrada.
            </AlertDialogDescription>
          </AlertDialogHeader>

          <div className="space-y-2 max-h-[46vh] overflow-y-auto">
            {MODERATION_REASONS.map((r) => (
              <label
                key={r}
                className={`flex items-center gap-2 rounded-lg border px-3 py-2 text-sm cursor-pointer transition-colors ${
                  reasonChoice === r ? "border-primary bg-primary/5 font-semibold" : "border-border"
                }`}
              >
                <input
                  type="radio"
                  name={`mod-reason-${video.id}`}
                  className="accent-current"
                  checked={reasonChoice === r}
                  onChange={() => setReasonChoice(r)}
                />
                {r}
              </label>
            ))}
            {reasonChoice === "Outro" && (
              <Textarea
                value={reasonOther}
                onChange={(e) => setReasonOther(e.target.value)}
                placeholder="Descreva o motivo da remoção"
                rows={3}
                maxLength={500}
              />
            )}
          </div>

          <AlertDialogFooter>
            <AlertDialogCancel disabled={deleting}>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={(e) => {
                e.preventDefault();
                handleModerate();
              }}
              disabled={deleting || !finalReason}
            >
              {deleting ? "Removendo..." : "Remover vídeo"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>


      {/* Bottom overlay */}
      <div className="absolute bottom-[88px] left-0 right-0 px-4 pb-2 pt-6 bg-gradient-to-t from-black/85 via-black/40 to-transparent text-white space-y-2.5">
        <div className="flex items-center gap-2">
          <Link
            to="/perfil/$userId"
            params={{ userId: video.user_id }}
            className="text-sm font-bold"
          >
            @{video.profile?.display_name || "criador"}
          </Link>
          <FollowButton targetUserId={video.user_id} size="sm" />
        </div>
        {video.description && (
          <p className="text-sm leading-snug line-clamp-2 max-w-[80%]">{video.description}</p>
        )}
        <div className="flex items-center gap-1.5 text-xs opacity-80">
          <Music className="h-3 w-3" /> Som original
        </div>
        <div className="pr-16">
          <ProductMiniCard
            image={video.product_image}
            title={video.product_title}
            price={video.product_price}
            url={video.product_external_url}
            productId={video.product_id}
          />
        </div>
      </div>
    </div>
  );
}
