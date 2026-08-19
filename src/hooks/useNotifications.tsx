import { useEffect, useState, useCallback } from "react";
import { toast } from "sonner";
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
          toast(notification.title, {
            description: notification.body ?? undefined,
          });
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
