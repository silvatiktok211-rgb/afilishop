import { useCallback } from "react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "./useAuth";
import { setShared, useSharedResource } from "@/lib/shared-store";

const EMPTY: string[] = [];

export function useFavorites() {
  const { user } = useAuth();
  const key = user ? `favorites:${user.id}` : null;

  const { data: list, refresh } = useSharedResource<string[]>(
    key,
    async () => {
      const { data, error } = await supabase
        .from("favorites")
        .select("product_id")
        .eq("user_id", user!.id);
      if (error) throw error;
      return (data ?? []).map((r) => r.product_id);
    },
    { ttl: 120_000, fallback: EMPTY },
  );

  const ids = new Set(list);

  const toggle = useCallback(
    async (productId: string) => {
      if (!user || !key) return false;
      const current = new Set(list);
      if (current.has(productId)) {
        const { error } = await supabase
          .from("favorites")
          .delete()
          .eq("user_id", user.id)
          .eq("product_id", productId);
        if (error) {
          toast.error("Erro ao remover favorito");
          return false;
        }
        current.delete(productId);
        setShared(key, Array.from(current));
        toast("Removido dos favoritos");
        return false;
      }
      const { error } = await supabase
        .from("favorites")
        .insert({ user_id: user.id, product_id: productId });
      if (error) {
        toast.error("Erro ao salvar favorito");
        return false;
      }
      current.add(productId);
      setShared(key, Array.from(current));
      toast.success("Adicionado aos favoritos");
      return true;
    },
    [user, key, list],
  );

  return { ids, toggle, isFavorite: (id: string) => ids.has(id), refresh };
}
