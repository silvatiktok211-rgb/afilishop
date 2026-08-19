import { useEffect } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSharedResource } from "@/lib/shared-store";

export type Plan = {
  id: string;
  code: string;
  name: string;
  tier: number;
  price_brl: number;
  slots: number;
  benefits: string[];
  duration_days: number | null;
  sort_order: number;
};

export type Subscription = {
  id: string;
  plan_id: string;
  tier: number;
  slots_total: number;
  slots_used: number;
  status: string;
  expires_at: string | null;
};

type SubState = { sub: Subscription | null; plan: Plan | null };
const EMPTY_SUB: SubState = { sub: null, plan: null };

export function useSubscription() {
  const { user } = useAuth();
  const key = user ? `subscription:${user.id}` : null;

  // Shared cache: several components on the same screen reuse one request.
  const { data, loading, refresh } = useSharedResource<SubState>(
    key,
    async () => {
      const { data: s } = await supabase
        .from("user_subscriptions")
        .select("*")
        .eq("user_id", user!.id)
        .maybeSingle();
      if (!s) return EMPTY_SUB;
      const { data: p } = await supabase
        .from("subscription_plans")
        .select("*")
        .eq("id", (s as any).plan_id)
        .maybeSingle();
      return {
        sub: s as any as Subscription,
        plan: p ? ({ ...(p as any), benefits: (p as any).benefits || [] } as Plan) : null,
      };
    },
    { ttl: 120_000, fallback: EMPTY_SUB },
  );

  // A assinatura precisa refletir imediatamente pagamentos, ativações do ADM,
  // upgrades, suspensões e vencimentos. O Realtime elimina a necessidade de
  // sair/entrar novamente ou aguardar o cache expirar.
  useEffect(() => {
    if (!user) return;

    const channel = supabase
      .channel(`subscription:${user.id}`)
      .on(
        "postgres_changes",
        {
          event: "*",
          schema: "public",
          table: "user_subscriptions",
          filter: `user_id=eq.${user.id}`,
        },
        () => {
          void refresh();
          window.dispatchEvent(new CustomEvent("afilishop:subscription-changed"));
        },
      )
      .subscribe();

    const handleLocalChange = () => void refresh();
    window.addEventListener("afilishop:subscription-refresh", handleLocalChange);

    return () => {
      window.removeEventListener("afilishop:subscription-refresh", handleLocalChange);
      void supabase.removeChannel(channel);
    };
  }, [refresh, user]);

  const sub = data.sub;
  const plan = data.plan;
  const slotsLeft = sub ? Math.max(sub.slots_total - sub.slots_used, 0) : 0;
  return { sub, plan, slotsLeft, loading, reload: refresh };
}

export const TIER_LABELS: Record<number, { label: string; color: string; ring: string }> = {
  0: { label: "Free", color: "bg-zinc-200 text-zinc-700", ring: "" },
  1: { label: "Verificado", color: "bg-blue-500 text-white", ring: "ring-1 ring-blue-300" },
  2: { label: "PRO", color: "bg-gradient-to-r from-orange-500 to-pink-500 text-white", ring: "ring-2 ring-orange-300 shadow-orange-200/40 shadow-lg" },
  3: { label: "VIP", color: "bg-gradient-to-r from-yellow-400 via-amber-500 to-yellow-600 text-zinc-900", ring: "ring-2 ring-yellow-400 shadow-yellow-300/50 shadow-xl" },
};
