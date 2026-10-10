import { useEffect, useRef, useState } from "react";
import {
  Bookmark,
  Forward,
  Heart,
  MessageCircle,
  MoreHorizontal,
  Music2,
  ShieldAlert,
  Trash2,
  UserRound,
  VolumeX,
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
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Textarea } from "@/components/ui/textarea";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { FollowButton } from "./FollowButton";
import { VideoProductCard } from "./VideoProductCard";
import { toast } from "sonner";
import { recordVideoProgress, recordVideoShare, recordVideoStart } from "@/lib/srv/dashboard.functions";
import { usePrefetchVideo } from "@/hooks/usePrefetchVideo";

const MODERATION_REASONS = [
  "Violação das diretrizes da comunidade",
  "Conteúdo impróprio",
  "Spam",
  "Direitos autorais",
  "Informação falsa",
  "Assédio ou discurso de ódio",
  "Outro",
] as const;

const compactNumber = new Intl.NumberFormat("pt-BR", {
  notation: "compact",
  maximumFractionDigits: 1,
});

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
  shares_count?: number | null;
  profile?: { display_name: string | null; avatar_url: string | null } | null;
  thumbnail_url?: string | null;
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
  const progressBarRef = useRef<HTMLDivElement>(null);
  const maxProgressRef = useRef(0);
  const reportedRef = useRef(false);
  const impressionIdRef = useRef<string | null>(null);
  const viewRecordedRef = useRef(false);
  const lastTapRef = useRef(0);
  const { user, isAdmin, isEditor } = useAuth();
  const [liked, setLiked] = useState(false);
  const [likes, setLikes] = useState(video.likes_count);
  const [likeBurst, setLikeBurst] = useState(false);
  const [shares, setShares] = useState(Number(video.shares_count ?? 0));
  const [saved, setSaved] = useState<boolean>(false);

  const [confirmOpen, setConfirmOpen] = useState(false);
  const [modOpen, setModOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [reasonChoice, setReasonChoice] = useState<string>(MODERATION_REASONS[0]);
  const [reasonOther, setReasonOther] = useState("");
  const [speed, setSpeed] = useState(1);
  const [muted, setMuted] = useState(false);
  const [productStage, setProductStage] = useState<"hidden" | "expanded" | "compact">("hidden");
  const prefersReducedMotion = useReducedMotion();
  const SPEEDS = [1, 1.5, 2, 3];
  const isOwner = !!user && user.id === video.user_id;
  const canDelete = !!user && isOwner;
  const canModerate = !!user && (isAdmin || isEditor) && !isOwner;
  const finalReason = reasonChoice === "Outro" ? reasonOther.trim() : reasonChoice;
  const hashtags = (video.description?.match(/#[\p{L}0-9_]+/gu) ?? []).slice(0, 5);
  const caption = (video.description ?? "")
    .replace(/#[\p{L}0-9_]+/gu, "")
    .replace(/\s+/g, " ")
    .trim();
  const hasProduct = Boolean(video.product_id || video.product_external_url);

  // 🎬 Pré-carregar próximo vídeo quando este estiver ativo
  usePrefetchVideo(video.video_url, isActive);

  const reportProgress = () => {
    const impressionId = impressionIdRef.current;
    if (reportedRef.current || !viewRecordedRef.current || !impressionId) return;
    reportedRef.current = true;
    const currentVideo = ref.current;
    recordVideoProgress({
      data: {
        videoId: video.id,
        impressionId,
        progressPct: Math.round(maxProgressRef.current),
        durationSeconds: currentVideo?.duration ? Math.round(currentVideo.duration) : undefined,
      },
    }).catch(() => {});
  };

  useEffect(() => {
    const currentVideo = ref.current;
    if (!currentVideo) return;
    let cancelled = false;

    if (isActive) {
      currentVideo.currentTime = 0;
      currentVideo.playbackRate = speed;
      maxProgressRef.current = 0;
      reportedRef.current = false;
      impressionIdRef.current = crypto.randomUUID();
      viewRecordedRef.current = false;
      if (progressBarRef.current) progressBarRef.current.style.transform = "scaleX(0)";

      currentVideo.play().catch(() => {
        if (cancelled) return;
        // Navegadores móveis podem bloquear autoplay com áudio. Nesse caso o
        // vídeo inicia mudo, e o disco de áudio continua oferecendo o controle.
        currentVideo.muted = true;
        setMuted(true);
        void currentVideo.play().catch(() => {});
      });
    } else {
      currentVideo.pause();
      reportProgress();
    }

    return () => {
      cancelled = true;
      reportProgress();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isActive]);

  useEffect(() => {
    const currentVideo = ref.current;
    if (currentVideo) currentVideo.playbackRate = speed;
  }, [speed]);

  useEffect(() => {
    setProductStage("hidden");
    if (!isActive || !hasProduct) return;

    const revealTimer = window.setTimeout(
      () => setProductStage("expanded"),
      prefersReducedMotion ? 120 : 700,
    );
    const compactTimer = window.setTimeout(
      () => setProductStage("compact"),
      prefersReducedMotion ? 2600 : 5200,
    );

    return () => {
      window.clearTimeout(revealTimer);
      window.clearTimeout(compactTimer);
    };
  }, [hasProduct, isActive, prefersReducedMotion, video.id]);

  const handleTap = () => {
    const now = Date.now();
    if (now - lastTapRef.current < 280) {
      const idx = SPEEDS.indexOf(speed);
      const next = SPEEDS[(idx + 1) % SPEEDS.length];
      setSpeed(next);
      toast(`Velocidade ${next}x`, { duration: 1200 });
      lastTapRef.current = 0;
    } else {
      lastTapRef.current = now;
      window.setTimeout(() => {
        if (lastTapRef.current && Date.now() - lastTapRef.current >= 280) {
          const currentVideo = ref.current;
          if (currentVideo) {
            if (currentVideo.paused) void currentVideo.play().catch(() => {});
            else currentVideo.pause();
          }
          lastTapRef.current = 0;
        }
      }, 300);
    }
  };

  useEffect(() => {
    if (!user) {
      setLiked(false);
      setSaved(false);
      return;
    }
    supabase
      .from("video_likes")
      .select("user_id")
      .eq("video_id", video.id)
      .eq("user_id", user.id)
      .maybeSingle()
      .then(({ data }) => setLiked(!!data));
    supabase
      .from("video_saves")
      .select("user_id")
      .eq("video_id", video.id)
      .eq("user_id", user.id)
      .maybeSingle()
      .then(({ data }) => setSaved(!!data));
  }, [user, video.id]);


  const toggleLike = async () => {
    if (!user) return toast.error("Faça login para curtir");
    if (liked) {
      const { error } = await supabase
        .from("video_likes")
        .delete()
        .eq("video_id", video.id)
        .eq("user_id", user.id);
      if (error) return toast.error("Não foi possível remover a curtida");
      setLiked(false);
      setLikes((count) => Math.max(count - 1, 0));
    } else {
      const { error } = await supabase
        .from("video_likes")
        .insert({ video_id: video.id, user_id: user.id });
      if (!error) {
        setLiked(true);
        setLikes((count) => count + 1);
        setLikeBurst(true);
        window.setTimeout(() => setLikeBurst(false), 550);
      } else {
        toast.error("Não foi possível curtir o vídeo");
      }
    }
  };

  const toggleSave = async () => {
    if (!user) return toast.error("Faça login para salvar");
    if (saved) {
      const { error } = await supabase
        .from("video_saves")
        .delete()
        .eq("video_id", video.id)
        .eq("user_id", user.id);
      if (error) return toast.error("Não foi possível remover dos salvos");
      setSaved(false);
      toast.success("Removido dos salvos");
    } else {
      const { error } = await supabase
        .from("video_saves")
        .insert({ video_id: video.id, user_id: user.id });
      if (error) return toast.error("Não foi possível salvar o vídeo");
      setSaved(true);
      toast.success("Vídeo salvo");
    }
  };


  const toggleMute = () => {
    const currentVideo = ref.current;
    if (!currentVideo) return;
    const nextMuted = !currentVideo.muted;
    currentVideo.muted = nextMuted;
    setMuted(nextMuted);
    if (!nextMuted && currentVideo.paused) void currentVideo.play().catch(() => {});
    toast(nextMuted ? "Som desativado" : "Som ativado", { duration: 1000 });
  };

  const share = async () => {
    const url = `${window.location.origin}/videos?v=${video.id}`;
    let channel = "copy";
    let shared = false;
    try {
      if (navigator.share) {
        await navigator.share({ url });
        channel = "native";
        shared = true;
      }
    } catch {
      /* O usuário pode cancelar o compartilhamento nativo. */
      return;
    }

    if (!shared) {
      try {
        await navigator.clipboard.writeText(url);
      } catch {
        // Alguns navegadores no app bloqueiam a área de transferência.
        const field = document.createElement("textarea");
        field.value = url;
        field.style.position = "fixed";
        field.style.opacity = "0";
        document.body.appendChild(field);
        field.select();
        try {
          document.execCommand("copy");
        } catch {
          document.body.removeChild(field);
          toast.error("Não foi possível copiar o link");
          return;
        }
        document.body.removeChild(field);
      }
      toast.success("Link copiado!");
    }

    setShares((count) => count + 1);
    recordVideoShare({ data: { videoId: video.id, channel } }).catch(() => {});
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

  const handleModerate = () => {
    if (!finalReason) {
      toast.error("Informe o motivo da remoção");
      return;
    }
    void runDelete(finalReason);
  };

  const reportUnderage = async () => {
    if (!user || user.id === video.user_id) return;
    if (!window.confirm("Denunciar suspeita de conta de menor de 13 anos? A denúncia será analisada pela moderação.")) return;
    const {error} = await (supabase as any).rpc("report_underage_account", {
      _target:video.user_id,_explanation:`Conta de menor de 13 anos. Vídeo indicado: ${video.id}`,
    });
    if(error) toast.error("Não foi possível enviar a denúncia. Tente novamente mais tarde.");
    else toast.success("Denúncia enviada para análise.");
  };

  return (
    <div className="relative flex h-full w-full snap-start snap-always items-center justify-center overflow-hidden bg-black">
      <video
        ref={ref}
        src={video.video_url}
        loop={!autoScroll}
        playsInline
        muted={muted}
        poster={video.thumbnail_url || undefined}
        preload={isActive ? "auto" : "metadata"}
        disablePictureInPicture
        className="h-full w-full object-contain"
        onPlaying={() => {
          const impressionId = impressionIdRef.current;
          if (!impressionId || viewRecordedRef.current) return;
          viewRecordedRef.current = true;
          recordVideoStart({
            data: { videoId: video.id, impressionId },
          }).catch(() => {
            // Allow a later playing event in the same impression to retry.
            viewRecordedRef.current = false;
          });
        }}
        onTimeUpdate={(event) => {
          const currentVideo = event.currentTarget;
          if (!currentVideo.duration || !Number.isFinite(currentVideo.duration)) return;
          const pct = (currentVideo.currentTime / currentVideo.duration) * 100;
          if (pct > maxProgressRef.current) maxProgressRef.current = pct;
          if (progressBarRef.current) {
            progressBarRef.current.style.transform = `scaleX(${Math.min(Math.max(pct / 100, 0), 1)})`;
          }
        }}
        onEnded={() => {
          maxProgressRef.current = 100;
          if (progressBarRef.current) progressBarRef.current.style.transform = "scaleX(1)";
          reportProgress();
          if (autoScroll) onEnded?.();
        }}
        onClick={handleTap}
      />

      {speed !== 1 && (
        <div className="absolute left-3 top-[calc(env(safe-area-inset-top)+58px)] z-30 rounded bg-black/75 px-2 py-1 text-[11px] font-bold text-white">
          {speed}x
        </div>
      )}

      {/* Ações livres, sem cartões ou fundos que disputem atenção com o vídeo. */}
      <div className="absolute bottom-[calc(142px+env(safe-area-inset-bottom))] right-2 z-30 flex flex-col items-center gap-3 text-white">
        <div className="relative mb-1">
          <Link
            to="/perfil/$userId"
            params={{ userId: video.user_id }}
            aria-label={
              video.profile?.display_name
                ? `Abrir perfil de ${video.profile.display_name}`
                : "Abrir perfil do criador"
            }
            className="group block rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            <div className="grid h-12 w-12 place-items-center overflow-hidden rounded-full border-2 border-white bg-zinc-900 shadow-[0_2px_8px_rgba(0,0,0,0.55)] transition-transform group-active:scale-95">
              {video.profile?.avatar_url ? (
                <img
                  src={video.profile.avatar_url}
                  className="h-full w-full object-cover"
                  alt={
                    video.profile?.display_name
                      ? `Foto de ${video.profile.display_name}`
                      : "Foto do criador"
                  }
                  loading="lazy"
                  decoding="async"
                />
              ) : (
                <UserRound className="h-5 w-5 text-white/85" strokeWidth={2} />
              )}
            </div>
          </Link>
          <FollowButton
            targetUserId={video.user_id}
            iconOnly
            hideWhenFollowing
            className="absolute -bottom-2 left-1/2 -translate-x-1/2"
          />
        </div>

        <RailButton
          label={compactNumber.format(likes)}
          onClick={toggleLike}
          ariaLabel={liked ? "Descurtir" : "Curtir"}
          pressed={liked}
          animate={likeBurst ? { scale: [1, 1.28, 0.96, 1] } : undefined}
        >
          <Heart
            className={`h-8 w-8 drop-shadow-[0_2px_3px_rgba(0,0,0,0.9)] ${
              liked ? "fill-rose-500 text-rose-500" : "fill-white text-white"
            }`}
            strokeWidth={2}
          />
          {likeBurst && (
            <motion.span
              initial={{ scale: 0.4, opacity: 0.7 }}
              animate={{ scale: 2, opacity: 0 }}
              transition={{ duration: 0.5, ease: "easeOut" }}
              className="pointer-events-none absolute inset-1 rounded-full bg-rose-500/30"
            />
          )}
        </RailButton>

        <RailButton
          label={compactNumber.format(video.comments_count)}
          onClick={() => onOpenComments(video.id)}
          ariaLabel="Comentários"
        >
          <MessageCircle
            className="h-8 w-8 fill-white text-white drop-shadow-[0_2px_3px_rgba(0,0,0,0.9)]"
            strokeWidth={2}
          />
        </RailButton>

        <RailButton
          label={saved ? "Salvo" : "Salvar"}
          onClick={toggleSave}
          ariaLabel={saved ? "Remover dos salvos" : "Salvar vídeo"}
          pressed={saved}
          animate={saved ? { y: [0, -3, 0] } : undefined}
        >
          <Bookmark
            className={`h-8 w-8 drop-shadow-[0_2px_3px_rgba(0,0,0,0.9)] ${
              saved ? "fill-primary text-primary" : "fill-white text-white"
            }`}
            strokeWidth={2}
          />
        </RailButton>

        <RailButton
          label={compactNumber.format(shares)}
          onClick={share}
          ariaLabel="Compartilhar"
          whileTapExtra={{ rotate: -10 }}
        >
          <Forward
            className="h-8 w-8 fill-white text-white drop-shadow-[0_2px_3px_rgba(0,0,0,0.9)]"
            strokeWidth={1.8}
          />
        </RailButton>

        <motion.button
          type="button"
          onClick={toggleMute}
          animate={prefersReducedMotion ? undefined : { rotate: 360 }}
          transition={
            prefersReducedMotion ? undefined : { repeat: Infinity, duration: 9, ease: "linear" }
          }
          aria-label={muted ? "Ativar som" : "Desativar som"}
          className="relative mt-0.5 grid h-10 w-10 place-items-center overflow-hidden rounded-full border border-white/60 bg-zinc-950 p-[3px] shadow-[0_2px_8px_rgba(0,0,0,0.55)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          style={{ backfaceVisibility: "hidden" }}
        >
          <div className="grid h-full w-full place-items-center overflow-hidden rounded-full">
            {video.profile?.avatar_url ? (
              <img
                src={video.profile.avatar_url}
                alt=""
                className="h-full w-full object-cover"
                loading="lazy"
                decoding="async"
              />
            ) : (
              <Music2 className="h-4 w-4 text-white" strokeWidth={2.2} />
            )}
          </div>
          <span className="absolute h-2 w-2 rounded-full border border-white/40 bg-black" />
          {muted && (
            <span className="absolute bottom-0 right-0 grid h-4 w-4 place-items-center rounded-full bg-black text-white">
              <VolumeX className="h-2.5 w-2.5" strokeWidth={2.5} />
            </span>
          )}
        </motion.button>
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
                void runDelete();
              }}
              disabled={deleting}
            >
              {deleting ? "Excluindo..." : "Excluir"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <AlertDialog open={modOpen} onOpenChange={(open) => !deleting && setModOpen(open)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Remover por moderação</AlertDialogTitle>
            <AlertDialogDescription>
              Selecione o motivo da remoção. O dono do vídeo será notificado automaticamente e a ação
              ficará registrada. Esta exclusão é permanente e não poderá ser desfeita.
            </AlertDialogDescription>
          </AlertDialogHeader>

          <div className="max-h-[46vh] space-y-2 overflow-y-auto">
            {MODERATION_REASONS.map((reason) => (
              <label
                key={reason}
                className={`flex cursor-pointer items-center gap-2 rounded-lg border px-3 py-2 text-sm transition-colors ${
                  reasonChoice === reason
                    ? "border-primary bg-primary/5 font-semibold"
                    : "border-border"
                }`}
              >
                <input
                  type="radio"
                  name={`mod-reason-${video.id}`}
                  className="accent-current"
                  checked={reasonChoice === reason}
                  onChange={() => setReasonChoice(reason)}
                />
                {reason}
              </label>
            ))}
            {reasonChoice === "Outro" && (
              <Textarea
                value={reasonOther}
                onChange={(event) => setReasonOther(event.target.value)}
                placeholder="Descreva o motivo da remoção"
                rows={3}
                maxLength={500}
              />
            )}
          </div>

          <AlertDialogFooter>
            <AlertDialogCancel disabled={deleting}>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={(event) => {
                event.preventDefault();
                handleModerate();
              }}
              disabled={deleting || !finalReason}
            >
              {deleting ? "Removendo..." : "Remover vídeo"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      {/* Texto e produto ficam baixos e leves, como no feed de referência. */}
      <div className="pointer-events-none absolute inset-x-0 bottom-[calc(65px+env(safe-area-inset-bottom))] z-20 bg-gradient-to-t from-black via-black/80 to-transparent px-4 pb-3 pt-16 text-white">
        <div className="max-w-[calc(100%-68px)] space-y-1.5">
          <div className="pointer-events-auto flex items-center gap-1.5">
            <Link
              to="/perfil/$userId"
              params={{ userId: video.user_id }}
              className="truncate text-sm font-black [text-shadow:0_1px_3px_rgba(0,0,0,0.9)]"
            >
              @{video.profile?.display_name || "criador"}
            </Link>

            {(canDelete || canModerate || (!!user && !isOwner)) && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <button
                    type="button"
                    aria-label="Mais opções do vídeo"
                    className="grid h-7 w-7 place-items-center text-white/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
                  >
                    <MoreHorizontal className="h-5 w-5" />
                  </button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="start" sideOffset={6} className="w-52">
                  {!!user && !isOwner && <DropdownMenuItem onSelect={()=>void reportUnderage()}>Conta de menor de 13 anos</DropdownMenuItem>}
                  {canDelete && (
                    <DropdownMenuItem
                      onSelect={() => setConfirmOpen(true)}
                      className="gap-2 text-destructive focus:text-destructive"
                    >
                      <Trash2 className="h-4 w-4" /> Excluir vídeo
                    </DropdownMenuItem>
                  )}
                  {canModerate && (
                    <DropdownMenuItem
                      onSelect={() => setModOpen(true)}
                      className="gap-2 text-amber-600 focus:text-amber-600"
                    >
                      <ShieldAlert className="h-4 w-4" /> Remover por moderação
                    </DropdownMenuItem>
                  )}
                </DropdownMenuContent>
              </DropdownMenu>
            )}
          </div>

          {caption && (
            <p className="line-clamp-2 text-sm leading-snug [text-shadow:0_1px_3px_rgba(0,0,0,0.9)]">
              {caption}
            </p>
          )}
          {hashtags.length > 0 && (
            <p className="truncate text-sm font-semibold text-primary [text-shadow:0_1px_3px_rgba(0,0,0,0.9)]">
              {hashtags.join(" ")}
            </p>
          )}
          <div className="flex items-center gap-1.5 text-xs font-medium text-white/85 [text-shadow:0_1px_3px_rgba(0,0,0,0.9)]">
            <Music2 className="h-3 w-3" /> Som original
          </div>

          <AnimatePresence>
            {productStage !== "hidden" && (
              <motion.div
                key={`video-product-${video.id}`}
                layout
                initial={
                  prefersReducedMotion ? { opacity: 0 } : { opacity: 0, x: -18, y: 10 }
                }
                animate={{
                  opacity: 1,
                  x: 0,
                  y: 0,
                  transition: prefersReducedMotion
                    ? { duration: 0.15 }
                    : { type: "spring", stiffness: 320, damping: 27, mass: 0.65 },
                }}
                exit={{
                  opacity: 0,
                  x: prefersReducedMotion ? 0 : -10,
                  transition: { duration: prefersReducedMotion ? 0.1 : 0.18 },
                }}
                className="pointer-events-auto pt-0.5"
                style={{ backfaceVisibility: "hidden" }}
              >
                <VideoProductCard
                  mode={productStage === "expanded" ? "expanded" : "compact"}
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

      <div
        aria-hidden="true"
        className="absolute inset-x-0 bottom-[calc(64px+env(safe-area-inset-bottom))] z-40 h-px bg-white/25"
      >
        <div
          ref={progressBarRef}
          style={{ transform: "scaleX(0)" }}
          className="h-full origin-left bg-white will-change-transform"
        />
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
  pressed,
}: {
  children: React.ReactNode;
  label: string;
  onClick: () => void;
  ariaLabel: string;
  animate?: TargetAndTransition;
  whileTapExtra?: TargetAndTransition;
  pressed?: boolean;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={ariaLabel}
      aria-pressed={pressed}
      title={ariaLabel}
      className="group flex w-12 flex-col items-center gap-0.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
    >
      <motion.span
        animate={animate}
        whileTap={{ scale: 0.82, ...(whileTapExtra ?? {}) }}
        transition={{ type: "spring", stiffness: 480, damping: 23 }}
        className="relative grid h-9 w-11 place-items-center"
        style={{ backfaceVisibility: "hidden" }}
      >
        {children}
      </motion.span>
      <span className="max-w-12 truncate text-center text-[11px] font-bold leading-tight text-white [text-shadow:0_1px_3px_rgba(0,0,0,0.95)] tabular-nums">
        {label}
      </span>
    </button>
  );
}

