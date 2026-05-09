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

export function useNotifications() {
  const { user } = useAuth();
  const [items, setItems] = useState<Notification[]>([]);
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(async () => {
    if (!user) {
      setItems([]);
      setLoading(false);
      return;
    }
    const { data } = await supabase
      .from("notifications")
      .select("*")
      .or(`user_id.eq.${user.id},user_id.is.null`)
      .order("created_at", { ascending: false })
      .limit(50);
    setItems((data ?? []) as Notification[]);
    setLoading(false);
  }, [user]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  useEffect(() => {
    if (!user) return;
    const channel = supabase.channel(`notifications:${user.id}:${Math.random().toString(36).slice(2)}`);
    channel.on(
      "postgres_changes",
      { event: "INSERT", schema: "public", table: "notifications" },
      (payload) => {
        const n = payload.new as Notification;
        if (n.user_id === user.id || n.user_id === null) {
          setItems((prev) => [n, ...prev]);
          toast(n.title, { description: n.body ?? undefined });
        }
      },
    );
    channel.subscribe();
    return () => {
      supabase.removeChannel(channel);
    };
  }, [user]);

  const unreadCount = items.filter((n) => !n.read_at).length;

  const markAsRead = useCallback(
    async (id: string) => {
      if (!user) return;
      await supabase.from("notifications").update({ read_at: new Date().toISOString() }).eq("id", id);
      setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read_at: new Date().toISOString() } : n)));
    },
    [user],
  );

  const markAllRead = useCallback(async () => {
    if (!user) return;
    await supabase
      .from("notifications")
      .update({ read_at: new Date().toISOString() })
      .eq("user_id", user.id)
      .is("read_at", null);
    refresh();
  }, [user, refresh]);

  const clearRead = useCallback(async () => {
    if (!user) return;
    const { error } = await supabase
      .from("notifications")
      .delete()
      .eq("user_id", user.id)
      .not("read_at", "is", null)
      .eq("is_system_protected", false);
    
    if (error) {
      toast.error("Erro ao limpar notificações");
    } else {
      setItems((prev) => prev.filter((n) => !n.read_at || n.is_system_protected));
      toast.success("Notificações lidas removidas");
    }
  }, [user]);

  const deleteItem = useCallback(async (id: string) => {
    if (!user) return;
    const { error } = await supabase.from("notifications").delete().eq("id", id);
    if (error) {
      toast.error("Erro ao excluir notificação");
    } else {
      setItems((prev) => prev.filter((n) => n.id !== id));
      toast.success("Notificação excluída");
    }
  }, [user]);

  return { items, loading, unreadCount, refresh, markAsRead, markAllRead, clearRead, deleteItem };
}
