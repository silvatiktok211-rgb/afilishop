import { useEffect, useState, useCallback } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useServerFn } from "@tanstack/react-start";
import { awardPoints } from "@/server/points.functions";

export const POINT_RULES = {
  purchase: 50,
  ad_watched: 10,
} as const;

export type PointReason = keyof typeof POINT_RULES;

export function usePoints() {
  const { user } = useAuth();
  const [balance, setBalance] = useState<number>(0);
  const [loading, setLoading] = useState(true);
  const awardFn = useServerFn(awardPoints);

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

  // Award points via server function (server validates reason, delta and throttle).
  const award = useCallback(async (reason: PointReason, refId?: string) => {
    if (!user) return;
    try {
      const res = await awardFn({ data: { reason, refId: refId ?? null } });
      if (res.ok) {
        setBalance((b) => b + res.delta);
      }
    } catch (err) {
      console.error("usePoints: award failed:", err);
    }
  }, [user, awardFn]);

  return { balance, loading, award, refresh };
}
