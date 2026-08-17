import { useEffect, useRef, useState } from "react";
import {
  Bookmark,
  Heart,
  MessageCircle,
  Music2,
  Share2,
  ShieldAlert,
  Trash2,
  UserPlus,
  UserRound,
} from "lucide-react";
import {
  AnimatePresence,
  motion,
  useReducedMotion,
  type TargetAndTransition,
} from "framer-motion";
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
import { VideoProductCard } from "./VideoProductCard";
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
  const { user, isAdmin, isEditor } = useAuth();
  const [liked, setLiked] = useState(false);
  const [likes, setLikes] = useState(video.likes_count);
  const [likeBurst, setLikeBurst] = useState(false);
  const [shares, setShares] = useState<number>(Number((video as any).shares_count ?? 0));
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
  const prefersReducedMotion = useReducedMotion();
  const SPEEDS = [1, 1.5, 2, 3];
  const isOwner = !!user && user.id === video.user_id;
  const canDelete = !!user && isOwner;
  const canModerate = !!user && (isAdmin || isEditor) && !isOwner;
  const finalReason = reasonChoice === "Outro" ? reasonOther.trim() : reasonChoice;
  const hashtags = (video.description?.match(/#[\p{L}0-9_]+/gu) ?? []).slice(0, 5);
  const caption = (video.description ?? "").replace(/#[\p{L}0-9_]+/gu, "").replace(/\s+/g, " ").trim();
  const hasProduct = Boolean(video.product_id || video.product_external_url || video.product_title);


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
      setShares((n) => n + 1);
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
    if (deleting) return;
    setDeleting(true);
    try {
      const { error } = await supabase.rpc("admin_delete_video", {
        _video_id: video.id,
        _reason: reasonText ?? undefined,
        _ip: undefined,
      });
      if (error) throw error;

      // O registro precisa ser removido primeiro. A limpeza do arquivo é
      // secundária e não pode bloquear a exclusão por admin/moderação.
      void removeStorageFile();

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
    } catch (error) {
      const message = error instanceof Error ? error.message : "Falha ao excluir vídeo";
      toast.error(message);
    } finally {
      setDeleting(false);
    }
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
        preload="auto"
        disablePictureInPicture
        className="h-full w-full object-contain"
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

      {/* Coluna de ações à direita */}
      <div className="absolute bottom-[190px] right-2.5 z-30 flex flex-col items-center gap-3.5 text-white">
        <Link
          to="/perfil/$userId"
          params={{ userId: video.user_id }}
          aria-label={
            video.profile?.display_name
              ? "Abrir perfil de " + video.profile.display_name
              : "Abrir perfil do criador"
          }
          className="group relative mb-1 rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 focus-visible:ring-offset-black"
        >
          <div className="h-12 w-12 rounded-full bg-gradient-to-br from-orange-300 via-primary to-orange-600 p-[2px] shadow-[0_8px_24px_rgba(249,115,22,0.35)] transition-transform duration-200 group-hover:scale-105">
            <div className="grid h-full w-full place-items-center overflow-hidden rounded-full border border-black/20 bg-zinc-800">
              {video.profile?.avatar_url ? (
                <img
                  src={video.profile.avatar_url}
                  className="h-full w-full object-cover"
                  alt={
                    video.profile?.display_name
                      ? "Foto de " + video.profile.display_name
                      : "Foto do criador"
                  }
                />
              ) : (
                <UserRound className="h-5 w-5 text-white/80" strokeWidth={2} />
              )}
            </div>
          </div>
          {user && user.id !== video.user_id && (
            <motion.span
              whileTap={{ scale: 0.82 }}
              className="absolute -bottom-2 left-1/2 flex h-[22px] w-[22px] -translate-x-1/2 items-center justify-center rounded-full border-2 border-black/60 bg-gradient-to-br from-orange-400 to-orange-600 text-white shadow-[0_4px_12px_rgba(249,115,22,0.45)]"
            >
              <UserPlus className="h-3 w-3" strokeWidth={3} aria-hidden="true" />
            </motion.span>
          )}
        </Link>

        <RailButton
          label={String(likes)}
          onClick={toggleLike}
          ariaLabel={liked ? "Descurtir" : "Curtir"}
          active={liked}
          pressed={liked}
          variant="danger"
          animate={likeBurst ? { scale: [1, 1.28, 0.96, 1] } : undefined}
        >
          <Heart
            className={`h-7 w-7 drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)] transition-colors duration-200 ${
              liked ? "fill-rose-500 text-rose-500" : "text-white"
            }`}
            strokeWidth={2.15}
          />
          {likeBurst && (
            <motion.span
              initial={{ scale: 0.4, opacity: 0.65 }}
              animate={{ scale: 2, opacity: 0 }}
              transition={{ duration: 0.5, ease: "easeOut" }}
              className="pointer-events-none absolute inset-1 rounded-full bg-rose-500/35"
            />
          )}
        </RailButton>

        <RailButton
          label={String(video.comments_count)}
          onClick={() => onOpenComments(video.id)}
          ariaLabel="Comentários"
        >
          <MessageCircle
            className="h-7 w-7 text-white drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)]"
            strokeWidth={2.15}
          />
        </RailButton>

        <RailButton
          label={String(shares)}
          onClick={share}
          ariaLabel="Compartilhar"
          whileTapExtra={{ rotate: -12 }}
        >
          <Share2
            className="h-7 w-7 text-white drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)]"
            strokeWidth={2.15}
          />
        </RailButton>

        <RailButton
          label={saved ? "Salvo" : "Salvar"}
          onClick={toggleSave}
          ariaLabel={saved ? "Remover dos salvos" : "Salvar vídeo"}
          active={saved}
          pressed={saved}
          variant="primary"
          animate={saved ? { y: [0, -4, 0] } : undefined}
        >
          <Bookmark
            className={`h-7 w-7 drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)] transition-colors duration-200 ${
              saved ? "fill-primary text-primary" : "text-white"
            }`}
            strokeWidth={2.15}
          />
        </RailButton>

        {/* Miniatura do áudio */}
        <motion.div
          animate={prefersReducedMotion ? undefined : { rotate: 360 }}
          transition={
            prefersReducedMotion
              ? undefined
              : { repeat: Infinity, duration: 9, ease: "linear" }
          }
          role="img"
          aria-label="Som original"
          className="relative mt-0.5 grid h-10 w-10 place-items-center overflow-hidden rounded-full border border-white/25 bg-black/70 p-[3px] shadow-[0_6px_18px_rgba(0,0,0,0.4)]"
        >
          <div className="grid h-full w-full place-items-center overflow-hidden rounded-full ring-1 ring-white/10">
            {video.profile?.avatar_url ? (
              <img src={video.profile.avatar_url} alt="" className="h-full w-full object-cover" />
            ) : (
              <Music2 className="h-4 w-4 text-white/90" strokeWidth={2.2} />
            )}
          </div>
          <span className="absolute h-2 w-2 rounded-full border border-white/25 bg-black/85 shadow-sm" />
        </motion.div>

        {canDelete && (
          <RailButton
            label="Excluir"
            onClick={() => setConfirmOpen(true)}
            ariaLabel="Excluir vídeo"
            variant="danger"
          >
            <Trash2
              className="h-[26px] w-[26px] text-red-400 drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)]"
              strokeWidth={2.15}
            />
          </RailButton>
        )}

        {canModerate && (
          <RailButton
            label="Moderar"
            onClick={() => setModOpen(true)}
            ariaLabel="Remover por moderação"
            variant="warning"
          >
            <ShieldAlert
              className="h-[26px] w-[26px] text-amber-300 drop-shadow-[0_2px_6px_rgba(0,0,0,0.55)]"
              strokeWidth={2.15}
            />
          </RailButton>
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
            <AlertDialogAction
              onClick={(event) => {
                event.preventDefault();
                void handleDelete();
              }}
              disabled={deleting}
            >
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
              ficará registrada. Esta exclusão é permanente e não poderá ser desfeita.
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


      {/* Informações do vídeo + card do produto */}
      <div className="absolute bottom-[92px] left-0 right-0 z-20 space-y-2 bg-gradient-to-t from-black/85 via-black/40 to-transparent px-3 pb-2 pt-8 text-white">
        <div className="flex items-center gap-2 pr-20">
          <Link
            to="/perfil/$userId"
            params={{ userId: video.user_id }}
            className="truncate text-sm font-black"
          >
            @{video.profile?.display_name || "criador"}
          </Link>
          <FollowButton targetUserId={video.user_id} size="sm" />
        </div>
        {caption && <p className="max-w-[78%] text-sm leading-snug line-clamp-2">{caption}</p>}
        {hashtags.length > 0 && (
          <p className="max-w-[78%] truncate text-xs font-semibold text-primary">{hashtags.join(" ")}</p>
        )}
        <div className="flex items-center gap-1.5 text-xs opacity-80">
          <Music2 className="h-3 w-3" /> Som original
        </div>
        <AnimatePresence>
          {isActive && hasProduct && (
            <motion.div
              key={`video-product-${video.id}`}
              initial={
                prefersReducedMotion
                  ? { opacity: 0 }
                  : { opacity: 0, y: 24, scale: 0.96 }
              }
              animate={{
                opacity: 1,
                y: 0,
                scale: 1,
                transition: prefersReducedMotion
                  ? { duration: 0.15 }
                  : {
                      delay: 0.7,
                      type: "spring",
                      stiffness: 280,
                      damping: 25,
                      mass: 0.7,
                    },
              }}
              exit={{
                opacity: 0,
                y: prefersReducedMotion ? 0 : 12,
                scale: prefersReducedMotion ? 1 : 0.98,
                transition: {
                  duration: prefersReducedMotion ? 0.1 : 0.18,
                  ease: "easeOut",
                },
              }}
              className="pt-1"
            >
              <VideoProductCard
                image={video.product_image}
                title={video.product_title}
                price={video.product_price}
                url={video.product_external_url}
                productId={video.product_id}
                description={video.description}
              />
            </motion.div>
          )}
        </AnimatePresence>
      </div>
    </div>
  );
}


type RailButtonVariant = "default" | "primary" | "danger" | "warning";

function RailButton({
  children,
  label,
  onClick,
  ariaLabel,
  animate,
  whileTapExtra,
  active = false,
  pressed,
  variant = "default",
}: {
  children: React.ReactNode;
  label: string;
  onClick: () => void;
  ariaLabel: string;
  animate?: TargetAndTransition;
  whileTapExtra?: TargetAndTransition;
  active?: boolean;
  pressed?: boolean;
  variant?: RailButtonVariant;
}) {
  const surfaceClass = active
    ? variant === "danger"
      ? "border-rose-400/55 bg-rose-500/20 shadow-[0_7px_22px_rgba(244,63,94,0.2)]"
      : "border-orange-300/55 bg-orange-500/20 shadow-[0_7px_22px_rgba(249,115,22,0.22)]"
    : variant === "danger"
      ? "border-red-300/20 bg-black/40 hover:border-red-300/40 hover:bg-red-500/15"
      : variant === "warning"
        ? "border-amber-300/25 bg-black/40 hover:border-amber-300/45 hover:bg-amber-500/15"
        : "border-white/15 bg-black/40 hover:border-white/30 hover:bg-black/55";

  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={ariaLabel}
      aria-pressed={pressed}
      title={ariaLabel}
      className="group flex min-w-[52px] flex-col items-center gap-1.5 rounded-xl focus-visible:outline-none"
    >
      <motion.span
        animate={animate}
        whileHover={{ scale: 1.06, y: -1 }}
        whileTap={{ scale: 0.86, ...(whileTapExtra ?? {}) }}
        transition={{ type: "spring", stiffness: 460, damping: 22 }}
        className={`relative grid h-11 w-11 place-items-center rounded-full border backdrop-blur-md transition-colors duration-200 before:pointer-events-none before:absolute before:inset-[1px] before:rounded-full before:bg-gradient-to-br before:from-white/15 before:to-transparent group-focus-visible:ring-2 group-focus-visible:ring-primary group-focus-visible:ring-offset-2 group-focus-visible:ring-offset-black ${surfaceClass}`}
      >
        {children}
      </motion.span>
      <span className="min-w-[34px] rounded-full border border-white/10 bg-black/45 px-1.5 py-0.5 text-center text-[10px] font-semibold leading-none tracking-tight text-white/90 shadow-sm backdrop-blur-sm tabular-nums">
        {label}
      </span>
    </button>
  );
}
