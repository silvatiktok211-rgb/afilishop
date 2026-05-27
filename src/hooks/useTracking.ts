import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";

export function useTracking() {
  const { user } = useAuth();

  const trackClick = async (productId: string, storeName?: string) => {
    if (!user?.id) return;
    try {
      const { error } = await supabase.from("product_clicks").insert({
        product_id: productId,
        user_id: user.id,
        store_name: storeName || "Direct"
      });
      if (error) console.error("Tracking error:", error);
    } catch (e) {
      console.error("Tracking exception:", e);
    }
  };

  return { trackClick };
}
