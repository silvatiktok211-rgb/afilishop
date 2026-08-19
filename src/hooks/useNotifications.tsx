import { useEffect, useState, useCallback } from "react";
import { toast } from "sonner";
import { BellRing, X } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "./useAuth";

export type Notification = {
  id: string;
  user_id: string | null;
  title: string;
  body: string | null;
  type: string;
  product_id: string | null;
  link: string | null;
  read_at: string | null;
  created_at: string;
  is_system_protected?: boolean;
};

type NotificationPreferences = {
  allow_promo: boolean;
  allow_price_alerts: boolean;
};

type NotificationUserState = {
  notification_id: string;
  read_at: string | null;
  dismissed_at: string | null;
};

const DEFAULT_PREFERENCES: NotificationPreferences = {
  allow_promo: true,
  allow_price_alerts: true,
};

const PROMO_TYPES = new Set([
  "promo",
  "new_product",
  "abandoned_cart",
  "opportunity",
  "upgrade_suggestion",
]);
const PRICE_TYPES = new Set([
  "price_drop",
  "price_up",
  "product_back",
  "price_reduction",
  "favorite_discount",
]);

function isAllowedByPreferences(
  notification: Notification,
  preferences: NotificationPreferences,
) {
  if (notification.is_system_protected || notification.type === "admin") {
    return true;
  }
  if (PROMO_TYPES.has(notification.type)) return preferences.allow_promo;
  if (PRICE_TYPES.has(notification.type)) {
    return preferences.allow_price_alerts;
  }
  return true;
}

function notificationLabel(type: string) {
  if (PROMO_TYPES.has(type)) return "Oferta";
  if (PRICE_TYPES.has(type)) return "Preço";
  if (type === "message" || type === "new_message") return "Mensagem";
  if (type === "follow" || type === "new_follower") return "Social";
  return "AfiliShop";
}

function showNotificationToast(notification: Notification) {
  toast.custom(
    (toastId) => (
      <div className="relative w-[calc(100vw-24px)] max-w-[430px] overflow-hidden rounded-2xl border border-orange-200/70 bg-background/95 shadow-[0_20px_65px_-24px_rgba(0,0,0,0.55)] backdrop-blur-xl dark:border-orange-500/20">
        <div className="absolute inset-y-0 left-0 w-1.5 bg-gradient-to-b from-orange-400 via-orange-500 to-orange-600" />
        <div className="flex items-start gap-3 p-4 pl-5">
          <div className="mt-0.5 flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-orange-500 to-orange-600 text-white shadow-md shadow-orange-500/25">
            <BellRing className="h-5 w-5" />
          </div>

          <div className="min-w-0 flex-1">
            <div className="mb-1.5 flex flex-wrap items-center gap-2">
              <span className="rounded-full bg-orange-500/10 px-2 py-0.5 text-[10px] font-extrabold uppercase tracking-[0.08em] text-orange-600 dark:text-orange-400">
                {notificationLabel(notification.type)}
              </span>
              <span className="text-[10px] font-medium text-muted-foreground">Agora</span>
            </div>

            <p className="pr-6 text-sm font-extrabold leading-snug tracking-[-0.01em] text-foreground">
              {notification.title}
            </p>

            {notification.body && (
              <p className="mt-1.5 line-clamp-3 text-xs leading-relaxed text-muted-foreground">
                {notification.body}
              </p>
            )}

            {notification.link && (
              <button
                type="button"
                className="mt-3 inline-flex h-8 items-center justify-center rounded-full bg-primary px-4 text-xs font-bold text-primary-foreground shadow-sm transition-transform active:scale-95"
                onClick={() => {
                  toast.dismiss(toastId);
                  window.location.assign(notification.link!);
                }}
              >
                Ver agora
              </button>
            )}
          </div>

          <button
            type="button"
            aria-label="Fechar notificação"
            className="absolute right-3 top-3 flex h-7 w-7 items-center justify-center rounded-full bg-muted/80 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
            onClick={() => toast.dismiss(toastId)}
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>
    ),
    { duration: 6500 },
  );
}

export function useNotifications() {
  const { user } = useAuth();
  const [items, setItems] = useState<Notification[]>([]);
  const [loading, setLoading] = useState(true);
  const [preferences, setPreferences] =
    useState<NotificationPreferences>(DEFAULT_PREFERENCES);

  // notification_user_states is accessed through an untyped client until the
  // generated Supabase types are refreshed after the migration deploy.
  const notificationStates = supabase as any;

  const refresh = useCallback(async () => {
    if (!user) {
      setItems([]);
      setLoading(false);
      return;
    }

    const [{ data, error }, { data: preferenceRow }] = await Promise.all([
      supabase
        .from("notifications")
        .select("*")
        .or(`user_id.eq.${user.id},user_id.is.null`)
        .order("created_at", { ascending: false })
        .limit(50),
      supabase
        .from("notification_preferences")
        .select("allow_promo,allow_price_alerts")
        .eq("user_id", user.id)
        .maybeSingle(),
    ]);

    if (error) {
      console.error("[notifications] refresh failed:", error);
      setLoading(false);
      return;
    }

    const nextPreferences: NotificationPreferences = {
      allow_promo: preferenceRow?.allow_promo ?? true,
      allow_price_alerts: preferenceRow?.allow_price_alerts ?? true,
    };
    setPreferences(nextPreferences);

    const notifications = (data ?? []) as Notification[];
    const globalIds = notifications
      .filter((notification) => notification.user_id === null)
      .map((notification) => notification.id);

    const statesById = new Map<string, NotificationUserState>();
    if (globalIds.length > 0) {
      const { data: stateRows, error: statesError } = await notificationStates
        .from("notification_user_states")
        .select("notification_id,read_at,dismissed_at")
        .eq("user_id", user.id)
        .in("notification_id", globalIds);

      if (statesError) {
        console.warn(
          "[notifications] broadcast state unavailable:",
          statesError.message,
        );
      } else {
        for (const row of (stateRows ?? []) as NotificationUserState[]) {
          statesById.set(row.notification_id, row);
        }
      }
    }

    setItems(
      notifications
        .filter((notification) =>
          isAllowedByPreferences(notification, nextPreferences),
        )
        .filter((notification) => {
          if (notification.user_id !== null) return true;
          return !statesById.get(notification.id)?.dismissed_at;
        })
        .map((notification) => {
          if (notification.user_id !== null) return notification;
          const state = statesById.get(notification.id);
          return { ...notification, read_at: state?.read_at ?? null };
        }),
    );
    setLoading(false);
  }, [notificationStates, user]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  useEffect(() => {
    const handlePreferenceChange = () => refresh();
    window.addEventListener(
      "afilishop:notification-preferences",
      handlePreferenceChange,
    );
    return () => {
      window.removeEventListener(
        "afilishop:notification-preferences",
        handlePreferenceChange,
      );
    };
  }, [refresh]);

  useEffect(() => {
    if (!user) return;
    const channel = supabase.channel(
      `notifications:${user.id}:${Math.random().toString(36).slice(2)}`,
    );

    channel.on(
      "postgres_changes",
      { event: "INSERT", schema: "public", table: "notifications" },
      (payload: { new: unknown }) => {
        const notification = payload.new as Notification;
        if (
          (notification.user_id === user.id || notification.user_id === null) &&
          isAllowedByPreferences(notification, preferences)
        ) {
          setItems((prev) => [
            notification,
            ...prev.filter((item) => item.id !== notification.id),
          ]);
          showNotificationToast(notification);
        }
      },
    );

    // Grouped likes/comments/messages update the existing notification row.
    // Update the existing item in place instead of appending a duplicate card.
    channel.on(
      "postgres_changes",
      { event: "UPDATE", schema: "public", table: "notifications" },
      (payload: { new: unknown }) => {
        const notification = payload.new as Notification;
        if (
          (notification.user_id === user.id || notification.user_id === null) &&
          isAllowedByPreferences(notification, preferences)
        ) {
          setItems((prev) => {
            const existing = prev.find((item) => item.id === notification.id);
            if (!existing) return prev;
            const updated = {
              ...notification,
              read_at:
                notification.user_id === null
                  ? existing.read_at
                  : notification.read_at,
            };
            return [
              updated,
              ...prev.filter((item) => item.id !== notification.id),
            ];
          });
        }
      },
    );

    channel.subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
  }, [preferences, user]);

  const unreadCount = items.filter((notification) => !notification.read_at).length;

  const markAsRead = useCallback(
    async (id: string) => {
      if (!user) return;
      const notification = items.find((item) => item.id === id);
      if (!notification) return;

      const now = new Date().toISOString();
      if (notification.user_id === null) {
        const { error } = await notificationStates
          .from("notification_user_states")
          .upsert(
            {
              notification_id: id,
              user_id: user.id,
              read_at: now,
              dismissed_at: null,
            },
            { onConflict: "notification_id,user_id" },
          );
        if (error) {
          console.warn(
            "[notifications] mark broadcast read failed:",
            error.message,
          );
          return;
        }
      } else {
        const { error } = await supabase
          .from("notifications")
          .update({ read_at: now })
          .eq("id", id)
          .eq("user_id", user.id);
        if (error) return;
      }

      setItems((prev) =>
        prev.map((item) =>
          item.id === id ? { ...item, read_at: now } : item,
        ),
      );
    },
    [items, notificationStates, user],
  );

  const markAllRead = useCallback(async () => {
    if (!user) return;
    const now = new Date().toISOString();

    const personalUnread = items.filter(
      (notification) =>
        notification.user_id === user.id && !notification.read_at,
    );
    const globalUnread = items.filter(
      (notification) =>
        notification.user_id === null && !notification.read_at,
    );

    if (personalUnread.length > 0) {
      await supabase
        .from("notifications")
        .update({ read_at: now })
        .in(
          "id",
          personalUnread.map((notification) => notification.id),
        )
        .eq("user_id", user.id);
    }

    if (globalUnread.length > 0) {
      const { error } = await notificationStates
        .from("notification_user_states")
        .upsert(
          globalUnread.map((notification) => ({
            notification_id: notification.id,
            user_id: user.id,
            read_at: now,
            dismissed_at: null,
          })),
          { onConflict: "notification_id,user_id" },
        );
      if (error) {
        console.warn(
          "[notifications] mark all broadcasts read failed:",
          error.message,
        );
      }
    }

    setItems((prev) =>
      prev.map((notification) => ({ ...notification, read_at: now })),
    );
  }, [items, notificationStates, user]);

  const clearRead = useCallback(async () => {
    if (!user) return;

    const removablePersonal = items.filter(
      (notification) =>
        notification.user_id === user.id &&
        !!notification.read_at &&
        !notification.is_system_protected,
    );
    const removableGlobal = items.filter(
      (notification) =>
        notification.user_id === null &&
        !!notification.read_at &&
        !notification.is_system_protected,
    );

    if (removablePersonal.length > 0) {
      const { error } = await supabase
        .from("notifications")
        .delete()
        .in(
          "id",
          removablePersonal.map((notification) => notification.id),
        )
        .eq("user_id", user.id)
        .eq("is_system_protected", false);
      if (error) {
        toast.error("Erro ao limpar notificações");
        return;
      }
    }

    if (removableGlobal.length > 0) {
      const now = new Date().toISOString();
      const { error } = await notificationStates
        .from("notification_user_states")
        .upsert(
          removableGlobal.map((notification) => ({
            notification_id: notification.id,
            user_id: user.id,
            read_at: notification.read_at ?? now,
            dismissed_at: now,
          })),
          { onConflict: "notification_id,user_id" },
        );
      if (error) {
        toast.error("Erro ao limpar notificações");
        return;
      }
    }

    const removedIds = new Set([
      ...removablePersonal.map((notification) => notification.id),
      ...removableGlobal.map((notification) => notification.id),
    ]);
    setItems((prev) =>
      prev.filter((notification) => !removedIds.has(notification.id)),
    );
    toast.success("Notificações lidas removidas");
  }, [items, notificationStates, user]);

  const deleteItem = useCallback(
    async (id: string) => {
      if (!user) return;
      const notification = items.find((item) => item.id === id);
      if (!notification) return;

      if (notification.is_system_protected) {
        toast.error("Avisos do sistema não podem ser excluídos");
        return;
      }

      if (notification.user_id === null) {
        const now = new Date().toISOString();
        const { error } = await notificationStates
          .from("notification_user_states")
          .upsert(
            {
              notification_id: notification.id,
              user_id: user.id,
              read_at: notification.read_at ?? now,
              dismissed_at: now,
            },
            { onConflict: "notification_id,user_id" },
          );
        if (error) {
          toast.error("Erro ao excluir notificação");
          return;
        }
      } else {
        const { error } = await supabase
          .from("notifications")
          .delete()
          .eq("id", id)
          .eq("user_id", user.id);
        if (error) {
          toast.error("Erro ao excluir notificação");
          return;
        }
      }

      setItems((prev) =>
        prev.filter((notification) => notification.id !== id),
      );
      toast.success("Notificação excluída");
    },
    [items, notificationStates, user],
  );

  return {
    items,
    loading,
    unreadCount,
    refresh,
    markAsRead,
    markAllRead,
    clearRead,
    deleteItem,
  };
}
