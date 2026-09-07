import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useState } from "react";
import {
  Bell,
  BellRing,
  Bookmark,
  CheckCheck,
  Heart,
  Megaphone,
  MessageCircle,
  Radio,
  Share2,
  Sparkles,
  Tag,
  Trash2,
  TrendingDown,
  TrendingUp,
  UserPlus,
} from "lucide-react";

import { useNotifications } from "@/hooks/useNotifications";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { ProfileAvatar } from "@/components/profile/ProfileAvatar";
import { requestPushPermissionAndSaveToken } from "@/lib/push-notifications";
import { supabase } from "@/integrations/supabase/client";
import { toast } from "sonner";

export const Route = createFileRoute("/_app/notificacoes")({
  component: NotifPage,
});

type ActorProfile = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  is_admin: boolean | null;
};

type SocialFields = {
  actor_id?: string | null;
  count?: number | null;
  is_system_protected?: boolean;
};

function PushOptIn({ userId }: { userId: string }) {
  const [perm, setPerm] = useState<NotificationPermission | "unsupported">(
    typeof window !== "undefined" && "Notification" in window
      ? Notification.permission
      : "unsupported",
  );
  const [loading, setLoading] = useState(false);
  if (perm === "granted" || perm === "unsupported" || perm === "denied") return null;

  return (
    <div className="mb-3 flex items-center gap-3 rounded-2xl border border-primary/30 bg-primary/5 p-3">
      <div className="flex h-10 w-10 items-center justify-center rounded-full bg-primary text-primary-foreground">
        <BellRing className="h-5 w-5" />
      </div>
      <div className="min-w-0 flex-1">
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
  new_follower: UserPlus,
  video_like: Heart,
  video_comment: MessageCircle,
  video_reply: MessageCircle,
  video_share: Share2,
  video_save: Bookmark,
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

function actionBadge(type: string) {
  if (type === "video_like") return { Icon: Heart, className: "bg-rose-500" };
  if (type === "video_comment" || type === "video_reply")
    return { Icon: MessageCircle, className: "bg-sky-500" };
  if (type === "video_save") return { Icon: Bookmark, className: "bg-amber-500" };
  if (type === "video_share") return { Icon: Share2, className: "bg-indigo-500" };

  if (type === "follow" || type === "new_follower")
    return { Icon: UserPlus, className: "bg-violet-500" };
  if (type === "new_message") return { Icon: MessageCircle, className: "bg-emerald-500" };
  return { Icon: Megaphone, className: "bg-[#FF6B00]" };
}

function NotifPage() {
  const { user, loading } = useAuth();
  const { items, loading: lo, unreadCount, markAsRead, markAllRead, deleteItem } =
    useNotifications();
  const navigate = useNavigate();
  const [actors, setActors] = useState<Record<string, ActorProfile>>({});

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  const actorIds = useMemo(
    () =>
      Array.from(
        new Set(
          items
            .map((notification) => (notification as typeof notification & SocialFields).actor_id)
            .filter((id): id is string => Boolean(id)),
        ),
      ).sort(),
    [items],
  );
  const actorKey = actorIds.join("|");

  useEffect(() => {
    let cancelled = false;
    if (!actorIds.length) {
      setActors({});
      return;
    }

    supabase
      .from("profiles_public")
      .select("id,display_name,avatar_url,is_admin")
      .in("id", actorIds)
      .then(({ data, error }) => {
        if (cancelled) return;
        if (error) {
          console.warn("[notifications] actor profiles unavailable:", error.message);
          return;
        }
        const next: Record<string, ActorProfile> = {};
        for (const row of data ?? []) next[row.id] = row as ActorProfile;
        setActors(next);
      });

    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [actorKey]);

  if (!user) return null;

  return (
    <div className="px-4 py-4">
      <PushOptIn userId={user.id} />
      <div className="mb-4 flex items-center justify-between gap-2">
        <h1 className="text-2xl font-display font-bold">Notificações</h1>
        <div className="flex gap-1">
          {items.length > 0 && (
            <Button
              variant="ghost"
              size="sm"
              className="rounded-full text-destructive hover:bg-destructive/10"
              onClick={() => {
                if (confirm("Apagar todas as notificações?")) {
                  items.forEach((notification) => deleteItem(notification.id));
                }
              }}
            >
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
          {Array.from({ length: 4 }).map((_, index) => (
            <div key={index} className="h-20 animate-pulse rounded-2xl bg-muted" />
          ))}
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-border p-10 text-center text-sm text-muted-foreground">
          Nenhuma notificação por aqui ainda.
        </div>
      ) : (
        <ul className="space-y-2">
          {items.map((notification) => {
            const social = notification as typeof notification & SocialFields;
            const Icon = ICONS[notification.type] ?? Bell;
            const unread = !notification.read_at;
            const actor = social.actor_id ? actors[social.actor_id] : null;
            const isSystem =
              notification.type === "admin" ||
              Boolean(social.is_system_protected) ||
              (notification.user_id === null && !social.actor_id);
            const hasActor = Boolean(social.actor_id);
            const Badge = actionBadge(notification.type);

            const avatar = isSystem ? (
              <div className="relative h-11 w-11 shrink-0">
                <div className="h-11 w-11 overflow-hidden rounded-full border border-orange-100 bg-white shadow-sm ring-1 ring-black/5">
                  <img
                    src="/icon-192.png"
                    alt="AfiliShop"
                    className="block h-full w-full rounded-full object-cover"
                  />
                </div>
                <span className="absolute -bottom-0.5 -right-0.5 flex h-5 w-5 items-center justify-center rounded-full bg-[#FF6B00] text-white ring-2 ring-background">
                  <Megaphone className="h-2.5 w-2.5" />
                </span>
              </div>
            ) : hasActor ? (
              <div className="relative h-11 w-11 shrink-0 overflow-visible">
                <ProfileAvatar
                  avatarUrl={actor?.avatar_url}
                  displayName={actor?.display_name}
                  isAdmin={actor?.is_admin}
                  className="h-11 w-11"
                />
                <span
                  className={`absolute -bottom-0.5 -right-0.5 z-20 flex h-5 w-5 items-center justify-center rounded-full text-white ring-2 ring-background ${Badge.className}`}
                >
                  <Badge.Icon className="h-2.5 w-2.5" />
                </span>
              </div>
            ) : (
              <div
                className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full ${
                  unread ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground"
                }`}
              >
                <Icon className="h-5 w-5" />
              </div>
            );

            const inner = (
              <div
                className={`group relative flex items-start gap-3 rounded-2xl border p-3 transition-colors ${
                  unread ? "border-primary/30 bg-accent/35" : "border-border bg-card"
                }`}
              >
                {avatar}
                <div className="min-w-0 flex-1">
                  <div className="flex items-start justify-between gap-2">
                    <p className="min-w-0 break-words text-sm font-semibold leading-snug">
                      {notification.title}
                    </p>
                    <span className="shrink-0 text-[10px] text-muted-foreground">
                      {timeAgo(notification.created_at)}
                    </span>
                  </div>
                  {notification.body && (
                    <p className="mt-0.5 line-clamp-2 break-words text-xs leading-relaxed text-muted-foreground">
                      {notification.body}
                    </p>
                  )}
                  {(social.count ?? 0) > 1 && (
                    <span className="mt-1.5 inline-flex rounded-full bg-primary/10 px-2 py-0.5 text-[10px] font-bold text-primary">
                      {social.count} atividades agrupadas
                    </span>
                  )}
                </div>
                {!social.is_system_protected && (
                  <button
                    type="button"
                    aria-label="Excluir notificação"
                    onClick={(event) => {
                      event.stopPropagation();
                      event.preventDefault();
                      deleteItem(notification.id);
                    }}
                    className="p-1.5 text-muted-foreground opacity-60 transition-all hover:text-destructive sm:opacity-0 sm:group-hover:opacity-100"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
                {unread && (
                  <span className="absolute right-2.5 top-2.5 h-2 w-2 rounded-full bg-primary" />
                )}
              </div>
            );

            return (
              <li key={notification.id} onClick={() => unread && markAsRead(notification.id)}>
                {notification.type === "new_message" &&
                notification.link?.startsWith("/mensagens/") ? (
                  <Link
                    to="/mensagens/$conversationId"
                    params={{ conversationId: notification.link.replace("/mensagens/", "") }}
                  >
                    {inner}
                  </Link>
                ) : notification.product_id ? (
                  <Link to="/produto/$id" params={{ id: notification.product_id }}>
                    {inner}
                  </Link>
                ) : notification.link?.startsWith("/") ? (
                  <a href={notification.link}>{inner}</a>
                ) : notification.link ? (
                  <a href={notification.link} target="_blank" rel="noopener noreferrer">
                    {inner}
                  </a>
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
