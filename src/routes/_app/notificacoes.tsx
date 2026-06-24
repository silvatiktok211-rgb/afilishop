import { createFileRoute, Link } from "@tanstack/react-router";
import { useNotifications } from "@/hooks/useNotifications";
import { useAuth } from "@/hooks/useAuth";
import { Bell, BellRing, Tag, TrendingDown, TrendingUp, Sparkles, Megaphone, CheckCheck, Trash2, UserPlus, Heart, MessageCircle, Radio } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useEffect, useState } from "react";
import { useNavigate } from "@tanstack/react-router";
import { requestPushPermissionAndSaveToken } from "@/lib/push-notifications";
import { toast } from "sonner";

export const Route = createFileRoute("/_app/notificacoes")({
  component: NotifPage,
});

function PushOptIn({ userId }: { userId: string }) {
  const [perm, setPerm] = useState<NotificationPermission | "unsupported">(
    typeof window !== "undefined" && "Notification" in window ? Notification.permission : "unsupported",
  );
  const [loading, setLoading] = useState(false);
  if (perm === "granted" || perm === "unsupported" || perm === "denied") return null;

  return (
    <div className="mb-3 flex items-center gap-3 rounded-2xl border border-primary/30 bg-primary/5 p-3">
      <div className="flex h-10 w-10 items-center justify-center rounded-full bg-primary text-primary-foreground">
        <BellRing className="h-5 w-5" />
      </div>
      <div className="flex-1 min-w-0">
        <p className="text-sm font-semibold">Ativar notificações push</p>
        <p className="text-xs text-muted-foreground">Receba alertas mesmo com o app fechado.</p>
      </div>
      <Button
        size="sm"
        className="rounded-full"
        disabled={loading}
        onClick={async () => {
          setLoading(true);
          const token = await requestPushPermissionAndSaveToken(userId);
          setLoading(false);
          setPerm(Notification.permission);
          if (token) toast.success("Notificações ativadas!");
          else if (Notification.permission === "denied")
            toast.error("Permissão negada nas configurações do navegador.");
        }}
      >
        Ativar
      </Button>
    </div>
  );
}

const ICONS: Record<string, typeof Bell> = {
  admin: Megaphone,
  promo: Tag,
  new_product: Sparkles,
  price_reduction: TrendingDown,
  abandoned_cart: Bell,
  favorite_discount: Sparkles,
  price_drop: TrendingDown,
  price_up: TrendingUp,
  product_back: Bell,
  follow: UserPlus,
  video_like: Heart,
  video_comment: MessageCircle,
  video_reply: MessageCircle,
  live_started: Radio,
  new_message: MessageCircle,
};


function timeAgo(iso: string) {
  const d = new Date(iso).getTime();
  const diff = Math.floor((Date.now() - d) / 1000);
  if (diff < 60) return "agora";
  if (diff < 3600) return `${Math.floor(diff / 60)} min`;
  if (diff < 86400) return `${Math.floor(diff / 3600)} h`;
  return `${Math.floor(diff / 86400)} d`;
}

function NotifPage() {
  const { user, loading } = useAuth();
  const { items, loading: lo, unreadCount, markAsRead, markAllRead, clearRead, deleteItem } = useNotifications();
  const navigate = useNavigate();

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  if (!user) return null;

  return (
    <div className="px-4 py-4">
      <PushOptIn userId={user.id} />
      <div className="mb-4 flex items-center justify-between">
        <h1 className="text-2xl font-display font-bold">Notificações</h1>
        <div className="flex gap-1">
          {items.length > 0 && (
            <Button variant="ghost" size="sm" className="rounded-full text-destructive hover:bg-destructive/10" onClick={() => {
              if (confirm("Apagar todas as notificações?")) {
                items.forEach(n => deleteItem(n.id));
              }
            }}>
              <Trash2 className="mr-1.5 h-4 w-4" /> Apagar todas
            </Button>
          )}
          {unreadCount > 0 && (
            <Button variant="ghost" size="sm" className="rounded-full" onClick={markAllRead}>
              <CheckCheck className="mr-1.5 h-4 w-4" /> Marcar todas
            </Button>
          )}
        </div>
      </div>

      {lo ? (
        <div className="space-y-2">
          {Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="h-20 animate-pulse rounded-2xl bg-muted" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-10 text-center text-sm text-muted-foreground">
          Nenhuma notificação por aqui ainda.
        </div>
      ) : (
        <ul className="space-y-2">
          {items.map((n) => {
            const Icon = ICONS[n.type] ?? Bell;
            const unread = !n.read_at;
            const inner = (
              <div className={`group relative flex items-start gap-3 rounded-2xl border p-3 transition-colors ${unread ? "border-primary/40 bg-accent/40" : "border-border bg-card"}`}>
                <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-full ${unread ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground"}`}>
                  <Icon className="h-5 w-5" />
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-sm font-semibold">{n.title}</p>
                    <span className="text-[10px] text-muted-foreground">{timeAgo(n.created_at)}</span>
                  </div>
                  {n.body && <p className="mt-0.5 text-xs text-muted-foreground">{n.body}</p>}
                </div>
                <button 
                  onClick={(e) => {
                    e.stopPropagation();
                    e.preventDefault();
                    deleteItem(n.id);
                  }}
                  className="opacity-0 group-hover:opacity-100 p-1.5 text-muted-foreground hover:text-destructive transition-all"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            );
            return (
              <li key={n.id} onClick={() => unread && markAsRead(n.id)}>
                {n.type === "new_message" && n.link?.startsWith("/mensagens/") ? (
                  <Link to="/mensagens/$conversationId" params={{ conversationId: n.link.replace("/mensagens/", "") }}>{inner}</Link>
                ) : n.product_id ? (
                  <Link to="/produto/$id" params={{ id: n.product_id }}>{inner}</Link>
                ) : n.link?.startsWith("/") ? (
                  <a href={n.link}>{inner}</a>
                ) : n.link ? (
                  <a href={n.link} target="_blank" rel="noopener noreferrer">{inner}</a>
                ) : (
                  inner
                )}
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
