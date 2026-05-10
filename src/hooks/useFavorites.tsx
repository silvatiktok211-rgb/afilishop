import { useEffect, useState, useCallback } from "react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "./useAuth";

export function useFavorites() {
  const { user } = useAuth();
  const [ids, setIds] = useState<Set<string>>(new Set());

  const refresh = useCallback(async () => {
    if (!user) {
      setIds(new Set());
      return;
    }
    try {
      const { data, error } = await supabase.from("favorites").select("product_id").eq("user_id", user.id);
      if (error) {
        console.error("useFavorites: Error fetching favorites:", error);
        return;
      }
      setIds(new Set((data ?? []).map((r) => r.product_id)));
    } catch (err) {
      console.error("useFavorites: Exception fetching favorites:", err);
    }
  }, [user]);

  useEffect(() => { refresh(); }, [refresh]);

  const toggle = useCallback(async (productId: string) => {
    if (!user) return false;
    if (ids.has(productId)) {
      const { error } = await supabase.from("favorites").delete().eq("user_id", user.id).eq("product_id", productId);
      if (error) { toast.error("Erro ao remover favorito"); return false; }
      setIds((s) => { const n = new Set(s); n.delete(productId); return n; });
      toast("Removido dos favoritos");
      return false;
    } else {
      const { error } = await supabase.from("favorites").insert({ user_id: user.id, product_id: productId });
      if (error) { toast.error("Erro ao salvar favorito"); return false; }
      setIds((s) => new Set(s).add(productId));
      toast.success("Adicionado aos favoritos");
      return true;
    }
  }, [user, ids]);

  return { ids, toggle, isFavorite: (id: string) => ids.has(id), refresh };
}
