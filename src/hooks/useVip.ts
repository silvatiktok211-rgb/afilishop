import { useAuth } from "@/hooks/useAuth";
import { useEntitlements } from "@/hooks/useEntitlements";

/**
 * VIP para o Assistente = Empreendedor (tier 1) ou superior. O tier vem de
 * `effective_tier` no backend, portanto status e expiração não são decididos
 * por dados locais da assinatura.
 */
export function useVip() {
  const { isAdmin, isEditor } = useAuth();
  const { tier, loading } = useEntitlements();
  const isVip = isAdmin || isEditor || tier >= 1;
  return { isVip, loading };
}
