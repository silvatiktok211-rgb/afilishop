import { ModerationNotice, COMMENT_BLOCKED_MESSAGE, waitForCommentReview } from "@/components/moderation/ModerationNotice";
import { useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Heart, ImagePlus, MessageCircle, Pin, Send, Trash2 } from "lucide-react";
import { Link } from "@tanstack/react-router";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Stars } from "@/components/product/Stars";
import { uploadProductMedia } from "@/lib/product-media";
import { toast } from "sonner";
import { formatDistanceToNow } from "date-fns";
import { ptBR } from "date-fns/locale";

export type SocialComment = {
  id: string;
  user_id: string;
  content: string;
  rating: number | null;
  image_url: string | null;
  likes_count: number;
  is_promoted: boolean;
  created_at: string;
  parent_id: string | null;
  profile?: { display_name: string | null; avatar_url: string | null } | null;
  replies?: SocialComment[];
};

export type CommentSort = "relevant" | "recent" | "liked" | "photos";

const SORTS: { key: CommentSort; label: string }[] = [
  { key: "relevant", label: "Mais relevantes" },
  { key: "recent", label: "Mais recentes" },
  { key: "liked", label: "Mais curtidos" },
  { key: "photos", label: "Com fotos" },
];

function timeAgo(iso: string) {
  try {
    return formatDistanceToNow(new Date(iso), { addSuffix: true, locale: ptBR });
  } catch {
    return "";
  }
}

function CommentComposer({
  productId,
  parentId,
  placeholder,
  onDone,
  compact,
}: {
  productId: string;
  parentId?: string | null;
  placeholder: string;
  onDone: () => void;
  compact?: boolean;
}) {
  const { user } = useAuth();
  const [text, setText] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);
  const [blockedNotice, setBlockedNotice] = useState<string | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  const submit = async () => {
    if (!user || (!text.trim() && !file)) return;
    setBusy(true);
    try {
      let imageUrl: string | null = null;
      if (file) imageUrl = await uploadProductMedia(file, user.id);
      const { data: inserted, error } = await supabase.from("product_comments").insert({
        product_id: productId,
        user_id: user.id,
        parent_id: parentId ?? null,
        content: text.trim(),
        image_url: imageUrl,
      }).select("id").single();
      if (error) throw new Error(error.message);
      setText("");
      setFile(null);
      onDone();
      if (inserted?.id) {
        waitForCommentReview(supabase, "product_comments", inserted.id).then((hidden) => {
          if (hidden) { setBlockedNotice(COMMENT_BLOCKED_MESSAGE); onDone(); }
        });
      }
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha ao comentar");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className={compact ? "mt-2" : "rounded-2xl border border-border bg-card p-3"}>
      {blockedNotice && (
        <div className="mb-2">
          <ModerationNotice message={blockedNotice} onClose={() => setBlockedNotice(null)} />
        </div>
      )}
      <Textarea
        value={text}
        onChange={(e) => setText(e.target.value)}
        placeholder={placeholder}
        maxLength={1000}
        className={`resize-none rounded-xl border-border bg-background ${compact ? "min-h-[56px] text-sm" : "min-h-[76px]"}`}
      />
      {file && (
        <div className="mt-2 flex items-center gap-2 text-xs text-muted-foreground">
          <img src={URL.createObjectURL(file)} alt="Prévia" className="h-12 w-12 rounded-lg object-cover" />
          <button className="underline" onClick={() => setFile(null)} type="button">
            remover foto
          </button>
        </div>
      )}
      <div className="mt-2 flex items-center justify-between">
        <input
          ref={fileRef}
          type="file"
          accept="image/*"
          hidden
          onChange={(e) => setFile(e.target.files?.[0] ?? null)}
        />
        <Button variant="ghost" size="sm" className="rounded-full" onClick={() => fileRef.current?.click()}>
          <ImagePlus className="mr-1.5 h-4 w-4" /> Foto
        </Button>
        <Button size="sm" className="rounded-full px-5" disabled={busy} onClick={submit}>
          <Send className="mr-1.5 h-4 w-4" /> {busy ? "Enviando" : "Publicar"}
        </Button>
      </div>
    </div>
  );
}

function CommentRow({
  comment,
  productId,
  likedIds,
  onChanged,
  isReply,
}: {
  comment: SocialComment;
  productId: string;
  likedIds: Set<string>;
  onChanged: () => void;
  isReply?: boolean;
}) {
  const { user, isAdmin } = useAuth();
  const [replying, setReplying] = useState(false);
  const liked = likedIds.has(comment.id);

  const toggleLike = async () => {
    if (!user) return toast.error("Entre para curtir");
    if (liked) {
      await supabase.from("product_comment_likes").delete().eq("comment_id", comment.id).eq("user_id", user.id);
    } else {
      await supabase.from("product_comment_likes").insert({ comment_id: comment.id, user_id: user.id });
    }
    onChanged();
  };

  const remove = async () => {
    if (!confirm("Apagar este comentário?")) return;
    const { error } = await supabase.from("product_comments").delete().eq("id", comment.id);
    if (error) toast.error(error.message);
    else {
      toast.success("Comentário apagado");
      onChanged();
    }
  };

  const promote = async () => {
    const { error } = await supabase
      .from("product_comments")
      .update({ is_promoted: !comment.is_promoted })
      .eq("id", comment.id);
    if (error) toast.error(error.message);
    else onChanged();
  };

  return (
    <motion.div
      layout
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0 }}
      className={`flex gap-3 ${isReply ? "pl-10" : ""}`}
    >
      <Avatar className="h-9 w-9 shrink-0 border border-border">
        <AvatarImage src={comment.profile?.avatar_url ?? undefined} loading="lazy" />
        <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
          {comment.profile?.display_name?.slice(0, 2).toUpperCase() || "U"}
        </AvatarFallback>
      </Avatar>

      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-2">
          <p className="truncate text-sm font-bold">{comment.profile?.display_name || "Usuário"}</p>
          {comment.is_promoted && (
            <span className="inline-flex items-center gap-0.5 rounded-full bg-primary/15 px-2 py-0.5 text-[10px] font-bold uppercase text-primary">
              <Pin className="h-2.5 w-2.5" /> Destaque
            </span>
          )}
          <span className="text-[11px] text-muted-foreground">{timeAgo(comment.created_at)}</span>
        </div>

        {comment.rating ? <Stars value={comment.rating} size={12} className="mt-0.5" /> : null}

        {comment.content && (
          <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-foreground/90">{comment.content}</p>
        )}

        {comment.image_url && (
          <img
            src={comment.image_url}
            alt="Foto enviada no comentário"
            loading="lazy"
            className="mt-2 max-h-56 rounded-2xl border border-border object-cover"
          />
        )}

        <div className="mt-2 flex items-center gap-4">
          <button
            onClick={toggleLike}
            className="flex items-center gap-1 text-xs font-medium text-muted-foreground transition-colors hover:text-primary"
          >
            <Heart className={`h-4 w-4 ${liked ? "fill-red-500 text-red-500" : ""}`} />
            {comment.likes_count || 0}
          </button>
          {!isReply && (
            <button
              onClick={() => setReplying((v) => !v)}
              className="flex items-center gap-1 text-xs font-medium text-muted-foreground hover:text-primary"
            >
              <MessageCircle className="h-4 w-4" /> Responder
            </button>
          )}
          {isAdmin && !isReply && (
            <button onClick={promote} className="text-xs font-medium text-muted-foreground hover:text-primary">
              <Pin className="h-4 w-4" />
            </button>
          )}
          {(isAdmin || comment.user_id === user?.id) && (
            <button onClick={remove} className="text-xs text-muted-foreground hover:text-destructive">
              <Trash2 className="h-4 w-4" />
            </button>
          )}
        </div>

        <AnimatePresence>
          {replying && user && (
            <motion.div initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: "auto" }} exit={{ opacity: 0, height: 0 }}>
              <CommentComposer
                compact
                productId={productId}
                parentId={comment.id}
                placeholder="Escreva uma resposta…"
                onDone={() => {
                  setReplying(false);
                  onChanged();
                }}
              />
            </motion.div>
          )}
        </AnimatePresence>

        {comment.replies?.length ? (
          <div className="mt-3 space-y-3 border-l border-border/60 pl-3">
            {comment.replies.map((r) => (
              <CommentRow key={r.id} comment={r} productId={productId} likedIds={likedIds} onChanged={onChanged} isReply />
            ))}
          </div>
        ) : null}
      </div>
    </motion.div>
  );
}

export function ProductCommentsList({
  productId,
  comments,
  total,
  sort,
  onSort,
  likedIds,
  onChanged,
  onLoadMore,
  hasMore,
  loadingMore,
}: {
  productId: string;
  comments: SocialComment[];
  total: number;
  sort: CommentSort;
  onSort: (s: CommentSort) => void;
  likedIds: Set<string>;
  onChanged: () => void;
  onLoadMore: () => void;
  hasMore: boolean;
  loadingMore: boolean;
}) {
  const { user } = useAuth();

  return (
    <section className="mt-8">
      <h2 className="mb-3 flex items-center gap-2 text-lg font-display font-bold">
        Comentários
        <span className="rounded-full bg-muted px-2 py-0.5 text-xs font-semibold text-muted-foreground">{total}</span>
      </h2>

      <div className="mb-4 flex gap-2 overflow-x-auto pb-1 scrollbar-hide">
        {SORTS.map((s) => (
          <button
            key={s.key}
            onClick={() => onSort(s.key)}
            className={`shrink-0 rounded-full px-3 py-1.5 text-xs font-semibold transition-colors ${
              sort === s.key ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground"
            }`}
          >
            {s.label}
          </button>
        ))}
      </div>

      {user ? (
        <CommentComposer productId={productId} placeholder="Compartilhe sua opinião sobre o produto…" onDone={onChanged} />
      ) : (
        <div className="rounded-2xl border border-dashed border-border p-5 text-center">
          <p className="mb-3 text-sm text-muted-foreground">Entre na sua conta para comentar e avaliar.</p>
          <Button asChild variant="outline" size="sm" className="rounded-full">
            <Link to="/login">Entrar</Link>
          </Button>
        </div>
      )}

      <div className="mt-6 space-y-6">
        <AnimatePresence initial={false}>
          {comments.map((c) => (
            <CommentRow key={c.id} comment={c} productId={productId} likedIds={likedIds} onChanged={onChanged} />
          ))}
        </AnimatePresence>
        {comments.length === 0 && (
          <p className="py-8 text-center text-sm italic text-muted-foreground">Nenhum comentário ainda.</p>
        )}
      </div>

      {hasMore && (
        <div className="mt-6 text-center">
          <Button variant="outline" className="rounded-full" onClick={onLoadMore} disabled={loadingMore}>
            {loadingMore ? "Carregando…" : "Ver mais comentários"}
          </Button>
        </div>
      )}
    </section>
  );
}
