import { useCallback, useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { useAuth } from "@/hooks/useAuth";
import { getMyEntitlements } from "@/lib/srv/entitlements.functions";
import type { FeatureKey } from "@/lib/entitlements";

type FeatureRow = {
  key: string;
  name: string;
  description: string | null;
  min_tier: number;
  limit_value: number | null;
  limit_period: string | null;
};
type UsageRow = { feature_key: string; period_start: string; used_count: number };

/**
 * Hook central de benefícios. O tier vem do backend (`effective_tier`),
 * então o frontend nunca decide sozinho o que o usuário pode fazer.
 */
export function useEntitlements() {
  const { user } = useAuth();
  const fetchEnt = useServerFn(getMyEntitlements);
  const [tier, setTier] = useState(0);
  const [features, setFeatures] = useState<FeatureRow[]>([]);
  const [usage, setUsage] = useState<UsageRow[]>([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    if (!user) {
      setTier(0);
      setFeatures([]);
      setUsage([]);
      setLoading(false);
      return;
    }
    try {
      const res: any = await fetchEnt();
      setTier(Number(res?.tier ?? 0));
      setFeatures((res?.features ?? []) as FeatureRow[]);
      setUsage((res?.usage ?? []) as UsageRow[]);
    } catch {
      setTier(0);
    } finally {
      setLoading(false);
    }
  }, [user, fetchEnt]);

  useEffect(() => {
    void reload();
  }, [reload]);

  // Qualquer confirmação de pagamento, upgrade, ativação pelo ADM ou
  // vencimento deve recalcular os benefícios imediatamente no cliente.
  useEffect(() => {
    const handleSubscriptionChange = () => void reload();
    window.addEventListener(
      "afilishop:subscription-changed",
      handleSubscriptionChange,
    );
    return () => {
      window.removeEventListener(
        "afilishop:subscription-changed",
        handleSubscriptionChange,
      );
    };
  }, [reload]);

  // O catálogo devolvido pelo backend espelha `plan_features`, a fonte de
  // verdade persistida. A interface apenas reflete a decisão do servidor.
  const can = useCallback(
    (key: FeatureKey) => {
      const feature = features.find((item) => item.key === key);
      return Boolean(feature && tier >= feature.min_tier);
    },
    [tier, features],
  );

  const usageFor = useCallback(
    (key: FeatureKey) => {
      const f = features.find((x) => x.key === key);
      const rows = usage.filter((u) => u.feature_key === key);
      const used = rows.length
        ? rows.sort((a, b) => (a.period_start < b.period_start ? 1 : -1))[0].used_count
        : 0;
      return { used, limit: f?.limit_value ?? null, period: f?.limit_period ?? null };
    },
    [features, usage],
  );

  return { tier, features, usage, can, usageFor, loading, reload };
}
