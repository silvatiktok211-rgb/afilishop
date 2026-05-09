import { useEffect, useState, useCallback } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";

export const POINT_RULES = {
  purchase: 50,
  ad_watched: 10,
} as const;

export type PointReason = keyof typeof POINT_RULES;

export function usePoints() {
  const { user } = useAuth();
  const [balance, setBalance] = useState<number>(0);
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(async () => {
    if (!user) { setBalance(0); setLoading(false); return; }
    try {
      const { data, error } = await supabase.from("user_points").select("balance").eq("user_id", user.id).maybeSingle();
      if (error) {
        console.error("usePoints: Error fetching balance:", error);
        setLoading(false);
        return;
      }
      setBalance(data?.balance ?? 0);
    } catch (err) {
      console.error("usePoints: Exception fetching balance:", err);
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => { refresh(); }, [refresh]);

  // Award points (client-side; protected by RLS WITH CHECK auth.uid() = user_id)
  // Throttled per (reason, refId) per session to prevent farming.
  const award = useCallback(async (reason: PointReason, refId?: string) => {
    if (!user) return;
    const key = `pts:${user.id}:${reason}:${refId ?? "_"}`;
    if (typeof sessionStorage !== "undefined" && sessionStorage.getItem(key)) return;
    const delta = POINT_RULES[reason];
    const { error } = await supabase.from("point_transactions").insert({
      user_id: user.id, delta, reason, ref_id: refId ?? null,
    });
    if (!error) {
      sessionStorage.setItem(key, "1");
      setBalance((b) => b + delta);
    }
  }, [user]);

  return { balance, loading, award, refresh };
}
