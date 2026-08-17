import { useEffect, useRef, useState } from "react";
import { Heart, MessageCircle, Share2, Music2, Trash2, Bookmark, ShieldAlert, UserPlus } from "lucide-react";
import { AnimatePresence, motion, useReducedMotion, type TargetAndTransition } from "framer-motion";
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
  const [showProductCard, setShowProductCard] = useState(false);
  const prefersReducedMotion = useReducedMotion();
  const SPEEDS = [1, 1.5, 2, 3];
  const isOwner = !!user && user.id === video.user_id;
  const canDelete = !!user && isOwner;
  const canModerate = !!user && (isAdmin || isEditor) && !isOwner;
  const finalReason = reasonChoice === "Outro" ? reasonOther.trim() : reasonChoice;
  const hashtags = (video.description?.match(/#[\p{L}0-9_]+/gu) ?? []).slice(0, 5);
  const caption = (video.description ?? "").replace(/#[\p{L}0-9_]+/gu, "").replace(/\s+/g, " ").trim();
  const hasProduct = Boolean(video.product_id || video.product_external_url || video.product_title);

  useEffect(() => {
    if (!isActive || !hasProduct) {
      setShowProductCard(false);
      return;
    }

    const timeoutId = window.setTimeout(
      () => setShowProductCard(true),
      prefersReducedMotion ? 0 : 700,
    );

    return () => window.clearTimeout(timeoutId);
  }, [hasProduct, isActive, prefersReducedMotion, video.id]);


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
      <div className="absolute right-2.5 bottom-[190px] z-30 flex flex-col items-center gap-4 text-white">
        <Link to="/perfil/$userId" params={{ userId: video.user_id }} className="relative mb-1">
          <div className="h-12 w-12 overflow-hidden rounded-full bg-primary shadow-lg ring-2 ring-white">
            {video.profile?.avatar_url && (
              <img src={video.profile.avatar_url} className="h-full w-full object-cover" alt="" />
            )}
          </div>
          {user && user.id !== video.user_id && (
            <motion.span
              whileTap={{ scale: 0.8 }}
              className="absolute -bottom-2 left-1/2 flex h-5 w-5 -translate-x-1/2 items-center justify-center rounded-full bg-primary text-primary-foreground ring-2 ring-black/30"
            >
              <UserPlus className="h-3 w-3" strokeWidth={3} />
            </motion.span>
          )}
        </Link>

        <RailButton
          label={String(likes)}
          onClick={toggleLike}
          ariaLabel={liked ? "Descurtir" : "Curtir"}
          animate={likeBurst ? { scale: [1, 1.35, 0.95, 1] } : undefined}
        >
          <Heart
            className={`h-8 w-8 drop-shadow-lg transition-all duration-200 ${
              liked ? "fill-red-500 text-red-500" : "text-white"
            }`}
            strokeWidth={2}
          />
          {likeBurst && (
            <motion.span
              initial={{ scale: 0.4, opacity: 0.7 }}
              animate={{ scale: 2.2, opacity: 0 }}
              transition={{ duration: 0.55, ease: "easeOut" }}
              className="pointer-events-none absolute inset-0 rounded-full bg-red-500/40"
            />
          )}
        </RailButton>

        <RailButton
          label={String(video.comments_count)}
          onClick={() => onOpenComments(video.id)}
          ariaLabel="Comentários"
        >
          <MessageCircle className="h-8 w-8 text-white drop-shadow-lg" strokeWidth={2} />
        </RailButton>

        <RailButton
          label={String(shares)}
          onClick={share}
          ariaLabel="Compartilhar"
          whileTapExtra={{ rotate: -14 }}
        >
          <Share2 className="h-8 w-8 text-white drop-shadow-lg" strokeWidth={2} />
        </RailButton>

        <RailButton
          label={saved ? "Salvo" : "Salvar"}
          onClick={toggleSave}
          ariaLabel={saved ? "Remover dos salvos" : "Salvar vídeo"}
          animate={saved ? { y: [0, -6, 0] } : undefined}
        >
          <Bookmark
            className={`h-8 w-8 drop-shadow-lg transition-all duration-200 ${
              saved ? "fill-primary text-primary" : "text-white"
            }`}
            strokeWidth={2}
          />
        </RailButton>

        {/* Miniatura do áudio */}
        <motion.div
          animate={{ rotate: 360 }}
          transition={{ repeat: Infinity, duration: 8, ease: "linear" }}
          className="mt-1 grid h-11 w-11 place-items-center overflow-hidden rounded-full border-4 border-white/15 bg-black/60"
        >
          {video.profile?.avatar_url ? (
            <img src={video.profile.avatar_url} alt="" className="h-full w-full object-cover" />
          ) : (
            <Music2 className="h-4 w-4 text-white" />
          )}
        </motion.div>

        {canDelete && (
          <RailButton label="Excluir" onClick={() => setConfirmOpen(true)} ariaLabel="Excluir vídeo">
            <Trash2 className="h-7 w-7 text-red-400 drop-shadow-lg" strokeWidth={2.2} />
          </RailButton>
        )}

        {canModerate && (
          <RailButton label="Moderar" onClick={() => setModOpen(true)} ariaLabel="Remover por moderação">
            <ShieldAlert className="h-7 w-7 text-amber-400 drop-shadow-lg" strokeWidth={2.2} />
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
          {showProductCard && (
            <motion.div
              key={`video-product-${video.id}`}
              initial={
                prefersReducedMotion
                  ? { opacity: 0 }
                  : { opacity: 0, y: 24, scale: 0.96 }
              }
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={
                prefersReducedMotion
                  ? { opacity: 0 }
                  : { opacity: 0, y: 12, scale: 0.98 }
              }
              transition={
                prefersReducedMotion
                  ? { duration: 0.15 }
                  : { type: "spring", stiffness: 280, damping: 25, mass: 0.7 }
              }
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


function RailButton({
  children,
  label,
  onClick,
  ariaLabel,
  animate,
  whileTapExtra,
}: {
  children: React.ReactNode;
  label: string;
  onClick: () => void;
  ariaLabel: string;
  animate?: TargetAndTransition;
  whileTapExtra?: TargetAndTransition;
}) {
  return (
    <button onClick={onClick} aria-label={ariaLabel} className="flex flex-col items-center gap-1">
      <motion.span
        animate={animate}
        whileTap={{ scale: 0.85, ...(whileTapExtra ?? {}) }}
        transition={{ type: "spring", stiffness: 500, damping: 18 }}
        className="relative grid h-12 w-12 place-items-center rounded-full bg-black/25 backdrop-blur-sm"
      >
        {children}
      </motion.span>
      <span className="text-[11px] font-bold tabular-nums drop-shadow-md">{label}</span>
    </button>
  );
}
