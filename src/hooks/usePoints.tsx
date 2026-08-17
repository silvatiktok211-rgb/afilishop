import { useCallback } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useServerFn } from "@tanstack/react-start";
import { awardPoints } from "@/lib/points.functions";
import { getShared, setShared, useSharedResource } from "@/lib/shared-store";

export const POINT_RULES = {
  store_visit: 50,
  purchase: 50, // Legacy alias; new clicks use store_visit.
  ad_watched: 10,
} as const;

export type PointReason = keyof typeof POINT_RULES;

export function usePoints() {
  const { user } = useAuth();
  const awardFn = useServerFn(awardPoints);
  const key = user ? `user_points:${user.id}` : null;

  const { data: balance, loading, refresh } = useSharedResource<number>(
    key,
    async () => {
      const { data, error } = await supabase
        .from("user_points")
        .select("balance")
        .eq("user_id", user!.id)
        .maybeSingle();
      if (error) throw error;
      return data?.balance ?? 0;
    },
    { ttl: 120_000, fallback: 0 },
  );

  // Award points via server function (server validates reason, delta and throttle).
  const award = useCallback(
    async (reason: PointReason, refId?: string) => {
      if (!user || !key) return;
      try {
        const res = await awardFn({ data: { reason, refId: refId ?? null } });
        if (res.ok) setShared(key, (getShared<number>(key) ?? 0) + res.delta);
      } catch (err) {
        console.error("usePoints: award failed:", err);
      }
    },
    [user, key, awardFn],
  );

  return { balance, loading, award, refresh };
}
