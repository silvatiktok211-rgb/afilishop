/**
 * Identificadores e apresentação de planos.
 *
 * A autorização e os limites pertencem ao banco (`plan_features`,
 * `effective_tier` e `consume_feature`). Nenhum número comercial é decidido
 * nesta camada de cliente.
 */
export const TIER = {
  FREE: 0,
  EMPREENDEDOR: 1,
  PROFESSIONAL: 2,
  DOMINANTE: 3,
} as const;

export type FeatureKey =
  | "products_basic"
  | "ai_basic"
  | "analytics_basic"
  | "verified_badge"
  | "ai_sales"
  | "analytics_full"
  | "pro_showcase"
  | "smart_thumbnail"
  | "auto_insights"
  | "priority_basic"
  | "ai_pro"
  | "how_to_sell"
  | "video_script"
  | "boost_auto"
  | "analytics_advanced"
  | "auto_recommendations"
  | "priority_high"
  | "priority_max"
  | "vip_showcase"
  | "ai_dominante"
  | "ai_consultant"
  | "boost_premium"
  | "weekly_promotion";

export const PLAN_META: Record<
  number,
  { code: string; label: string; tagline: string; gradient: string }
> = {
  0: { code: "free", label: "Iniciante", tagline: "Comece gratuitamente.", gradient: "from-zinc-500 to-zinc-700" },
  1: { code: "empreendedor", label: "Empreendedor", tagline: "Venda com mais recursos.", gradient: "from-emerald-500 to-teal-600" },
  2: { code: "professional", label: "Professional", tagline: "Venda com inteligência.", gradient: "from-blue-500 to-indigo-600" },
  3: { code: "dominante", label: "Dominante", tagline: "Maximize sua exposição.", gradient: "from-yellow-400 via-amber-500 to-orange-600" },
};

export type PlanCatalogRow = { tier: number; slots: number };
export type PlanFeatureCatalogRow = {
  key: string;
  name: string;
  min_tier: number;
  limit_value: number | null;
  limit_period: string | null;
};

/** Cria a comparação a partir de `subscription_plans` e `plan_features`. */
export function buildPlanComparisonRows(
  plans: PlanCatalogRow[],
  features: PlanFeatureCatalogRow[],
): { label: string; values: string[] }[] {
  const orderedPlans = [...plans].sort((a, b) => a.tier - b.tier);
  const formatLimit = (feature: PlanFeatureCatalogRow) => {
    if (feature.limit_value == null) return "✓";
    const period = feature.limit_period === "day" ? "/dia" : feature.limit_period === "week" ? "/sem." : feature.limit_period === "month" ? "/mês" : "";
    return `${feature.limit_value}${period}`;
  };
  return [
    { label: "Produtos ativos", values: orderedPlans.map((plan) => String(plan.slots)) },
    ...features
      .slice()
      .sort((a, b) => a.min_tier - b.min_tier || a.key.localeCompare(b.key))
      .map((feature) => ({
        label: feature.name,
        values: orderedPlans.map((plan) => (plan.tier >= feature.min_tier ? formatLimit(feature) : "—")),
      })),
  ];
}

/** Recursos realmente incluídos em um tier, ordenados como o catálogo administrativo. */
export function getFeaturesForTier(
  tier: number,
  features: PlanFeatureCatalogRow[],
): PlanFeatureCatalogRow[] {
  return features
    .filter((feature) => feature.min_tier <= tier)
    .slice()
    .sort((a, b) => a.min_tier - b.min_tier || a.key.localeCompare(b.key));
}
