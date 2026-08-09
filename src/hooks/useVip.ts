import { useSubscription } from "@/hooks/useSubscription";
import { useAuth } from "@/hooks/useAuth";

/**
 * VIP = plano Professional (tier 2) ou superior, ativo e não expirado.
 * A verificação definitiva é feita no backend (`effective_tier`).
 */
export function useVip() {
  const { sub, loading } = useSubscription();
  const { isAdmin, isEditor } = useAuth();
  const notExpired =
    !!sub && (!sub.expires_at || new Date(sub.expires_at).getTime() > Date.now());
  const isVip =
    isAdmin || isEditor || (!!sub && sub.status === "active" && notExpired && sub.tier >= 2);
  return { isVip, loading };
}
