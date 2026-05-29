import { useSubscription } from "@/hooks/useSubscription";
import { useAuth } from "@/hooks/useAuth";

export function useVip() {
  const { sub, loading } = useSubscription();
  const { isAdmin, isEditor } = useAuth();
  const isVip =
    isAdmin ||
    isEditor ||
    (!!sub && sub.status === "active" && sub.tier >= 2);
  return { isVip, loading };
}
