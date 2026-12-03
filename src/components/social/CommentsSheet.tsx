import { ModerationNotice, COMMENT_BLOCKED_MESSAGE, waitForCommentReview } from "@/components/moderation/ModerationNotice";
import { useEffect, useMemo, useState } from "react";
import { Link } from "@tanstack/react-router";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";
import { Send, Trash2, CornerDownRight, X } from "lucide-react";
import { toast } from "sonner";

type Comment = {
  id: string;
  user_id: string;
  content: string;
  created_at: string;
  parent_id: string | null;
  profile?: {
    display_name: string | null;
    avatar_url: string | null;
    is_admin: boolean | null;
  } | null;
};

export function CommentsSheet({
  videoId,
  open,
  onOpenChange,
}: {
  videoId: string | null;
  open: boolean;
  onOpenChange: (o: boolean) => void;
}) {
  const { user, isAdmin } = useAuth();
  const [items, setItems] = useState<Comment[]>([]);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [blockedNotice, setBlockedNotice] = useState<string | null>(null);
  const [replyTo, setReplyTo] = useState<Comment | null>(null);

  const load = async () => {
    if (!videoId) return;
    const { data } = await supabase
      .from("video_comments")
      .select("*")
      .eq("video_id", videoId)
      .order("created_at", { ascending: true })
      .limit(300);
    const list = (data || []) as Comment[];
    const ids = Array.from(new Set(list.map((c) => c.user_id)));
    if (ids.length) {
      const { data: profs } = await supabase
        .from("profiles_public")
        .select("id,display_name,avatar_url,is_admin")
        .in("id", ids);
      const map = new Map((profs || []).map((p: any) => [p.id, p]));
      list.forEach((c) => (c.profile = map.get(c.user_id) || null));
    }
    setItems(list);
  };

  useEffect(() => {
    if (open) {
      setReplyTo(null);
      setText("");
      load();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, videoId]);

  const { roots, repliesByParent } = useMemo(() => {
    const roots: Comment[] = [];
    const repliesByParent = new Map<string, Comment[]>();
    items.forEach((c) => {
      if (c.parent_id) {
        const arr = repliesByParent.get(c.parent_id) || [];
        arr.push(c);
        repliesByParent.set(c.parent_id, arr);
      } else {
        roots.push(c);
      }
    });
    roots.sort((a, b) => b.created_at.localeCompare(a.created_at));
    return { roots, repliesByParent };
  }, [items]);

  const send = async () => {
    if (!user) return toast.error("Faça login");
    if (!text.trim() || !videoId) return;
    setBusy(true);
    const { data: inserted, error } = await supabase.from("video_comments").insert({
      video_id: videoId,
      user_id: user.id,
      content: text.trim(),
      parent_id: replyTo?.id ?? null,
    }).select("id").single();
    setBusy(false);
    if (error) return toast.error(error.message);
    setText("");
    setReplyTo(null);
    load();
    if (inserted?.id) {
      waitForCommentReview(supabase, "video_comments", inserted.id).then((hidden) => {
        if (hidden) { setBlockedNotice(COMMENT_BLOCKED_MESSAGE); load(); }
      });
    }
  };

  const del = async (id: string) => {
    await supabase.from("video_comments").delete().eq("id", id);
    load();
  };

  const renderComment = (c: Comment, isReply = false) => (
    <div key={c.id} className={`flex gap-3 items-start ${isReply ? "ml-10 mt-2" : ""}`}>
      <Link
        to="/perfil/$userId"
        params={{ userId: c.user_id }}
        onClick={() => onOpenChange(false)}
        className="relative h-9 w-9 shrink-0 overflow-visible rounded-full transition hover:scale-[1.03]"
      >
        <ProfileAvatar
          avatarUrl={c.profile?.avatar_url}
          displayName={c.profile?.display_name}
          isAdmin={c.profile?.is_admin}
          className="h-9 w-9"
        />
      </Link>
      <div className="flex-1 min-w-0">
        <Link
          to="/perfil/$userId"
          params={{ userId: c.user_id }}
          onClick={() => onOpenChange(false)}
          className="text-xs font-semibold hover:text-orange-600 hover:underline"
        >
          {c.profile?.display_name || "Usuário"}
        </Link>
        <p className="text-sm break-words">{c.content}</p>
        {!isReply && user && (
          <button
            onClick={() => {
              setReplyTo(c);
              setText("");
            }}
            className="mt-1 text-[11px] font-semibold text-orange-600 flex items-center gap-1"
          >
            <CornerDownRight className="h-3 w-3" /> Responder
          </button>
        )}
      </div>
      {(user?.id === c.user_id || isAdmin) && (
        <button onClick={() => del(c.id)} className="text-red-500 p-1">
          <Trash2 className="h-4 w-4" />
        </button>
      )}
    </div>
  );

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="bottom" className="h-[80vh] rounded-t-3xl flex flex-col">
        <SheetHeader>
          <SheetTitle>Comentários</SheetTitle>
        </SheetHeader>
        <div className="flex-1 overflow-y-auto -mx-6 px-6 py-2 space-y-4">
          {roots.length === 0 && (
            <p className="text-center text-sm text-muted-foreground py-12">
              Seja o primeiro a comentar
            </p>
          )}
          {roots.map((c) => (
            <div key={c.id}>
              {renderComment(c)}
              {(repliesByParent.get(c.id) || []).map((r) => renderComment(r, true))}
            </div>
          ))}
        </div>
        {blockedNotice && (
          <div className="mb-2">
            <ModerationNotice message={blockedNotice} onClose={() => setBlockedNotice(null)} />
          </div>
        )}
        {replyTo && (
          <div className="flex items-center justify-between gap-2 px-3 py-1.5 mb-1 rounded-lg bg-orange-50 border border-orange-200 text-xs">
            <span className="truncate text-orange-700">
              Respondendo a <strong>@{replyTo.profile?.display_name || "usuário"}</strong>
            </span>
            <button onClick={() => setReplyTo(null)} className="text-orange-700">
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}
        <div className="flex gap-2 pt-2 border-t">
          <Input
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={
              user
                ? replyTo
                  ? "Escreva sua resposta..."
                  : "Escreva um comentário..."
                : "Faça login para comentar"
            }
            disabled={!user || busy}
            onKeyDown={(e) => e.key === "Enter" && send()}
            maxLength={500}
          />
          <Button
            onClick={send}
            disabled={!user || busy || !text.trim()}
            className="bg-orange-600 hover:bg-orange-700"
          >
            <Send className="h-4 w-4" />
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}
