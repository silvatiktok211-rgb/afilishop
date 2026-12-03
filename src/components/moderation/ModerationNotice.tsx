import { useEffect, useRef, useState } from "react";
import { AlertTriangle, X } from "lucide-react";

export const MODERATION_NOTICE_MS = 7000;

/** Inline community-guidelines notice that disappears by itself after 7 seconds. */
export function ModerationNotice({
  title = "Aviso de Convivência AfiliShop",
  message,
  onClose,
}: {
  title?: string;
  message: string;
  onClose: () => void;
}) {
  const [leaving, setLeaving] = useState(false);
  const closeRef = useRef(onClose);
  closeRef.current = onClose;
  useEffect(() => {
    setLeaving(false);
    const fade = setTimeout(() => setLeaving(true), MODERATION_NOTICE_MS - 400);
    const done = setTimeout(() => closeRef.current(), MODERATION_NOTICE_MS);
    return () => { clearTimeout(fade); clearTimeout(done); };
  }, [message]);

  return (
    <div
      role="alert"
      className={`relative overflow-hidden rounded-xl border border-amber-400/60 bg-amber-50 p-3 pr-9 text-amber-950 shadow-sm transition-opacity duration-300 dark:bg-amber-950/60 dark:text-amber-50 ${leaving ? "opacity-0" : "opacity-100"}`}
    >
      <div className="flex gap-2">
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
        <div className="min-w-0 text-sm">
          <p className="font-semibold">{title}</p>
          <p className="mt-0.5 leading-snug">{message}</p>
        </div>
      </div>
      <button
        type="button"
        aria-label="Fechar aviso"
        onClick={onClose}
        className="absolute right-2 top-2 rounded-full p-1 text-amber-800 hover:bg-amber-200/60 dark:text-amber-100"
      >
        <X className="h-3.5 w-3.5" />
      </button>
      <div
        className="absolute bottom-0 left-0 h-0.5 bg-amber-500"
        style={{ animation: `moderation-countdown ${MODERATION_NOTICE_MS}ms linear forwards` }}
      />
      <style>{`@keyframes moderation-countdown { from { width: 100%; } to { width: 0%; } }`}</style>
    </div>
  );
}

export const COMMENT_BLOCKED_MESSAGE =
  "Este comentário viola as diretrizes da comunidade e não pôde ser publicado.";

/** After a comment insert, waits briefly for the automatic review and reports whether it was hidden. */
export async function waitForCommentReview(
  client: any,
  table: "video_comments" | "product_comments",
  id: string,
): Promise<boolean> {
  for (let i = 0; i < 6; i++) {
    await new Promise((r) => setTimeout(r, 1500));
    const { data } = await client.from(table).select("ai_hidden").eq("id", id).maybeSingle();
    if (data?.ai_hidden) return true;
  }
  return false;
}
