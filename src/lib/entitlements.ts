/**
 * Camada central de benefícios (entitlements).
 *
 * Regra do projeto: nenhuma regra de plano deve ser espalhada pelo frontend.
 * Todo recurso pago é declarado aqui e validado no backend pelas funções
 * `public.has_feature` / `public.consume_feature` / `public.effective_tier`.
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

/** Espelho do catálogo em `public.plan_features` (fonte de verdade no banco). */
export const FEATURE_MIN_TIER: Record<FeatureKey, number> = {
  products_basic: 0,
  ai_basic: 0,
  analytics_basic: 0,
  verified_badge: 1,
  ai_sales: 1,
  analytics_full: 1,
  pro_showcase: 1,
  smart_thumbnail: 1,
  auto_insights: 1,
  priority_basic: 1,
  ai_pro: 2,
  how_to_sell: 2,
  video_script: 2,
  boost_auto: 2,
  analytics_advanced: 2,
  auto_recommendations: 2,
  priority_high: 2,
  priority_max: 3,
  vip_showcase: 3,
  ai_dominante: 3,
  ai_consultant: 3,
  boost_premium: 3,
  weekly_promotion: 3,
};

export function tierHasFeature(tier: number, key: FeatureKey): boolean {
  return tier >= (FEATURE_MIN_TIER[key] ?? 99);
}

/** Limite diário de uso da IA por plano. */
export const AI_DAILY_LIMIT_BY_TIER: Record<number, number> = {
  0: 5,
  1: 30,
  2: 100,
  3: 300,
};

export const PLAN_META: Record<
  number,
  { code: string; label: string; tagline: string; price: number; slots: number; gradient: string }
> = {
  0: {
    code: "free",
    label: "Iniciante",
    tagline: "Comece gratuitamente e evolua conforme suas vendas.",
    price: 0,
    slots: 3,
    gradient: "from-zinc-500 to-zinc-700",
  },
  1: {
    code: "empreendedor",
    label: "Empreendedor",
    tagline: "Comece a vender profissionalmente.",
    price: 19.9,
    slots: 15,
    gradient: "from-emerald-500 to-teal-600",
  },
  2: {
    code: "professional",
    label: "Professional",
    tagline: "Venda com inteligência.",
    price: 34.9,
    slots: 40,
    gradient: "from-blue-500 to-indigo-600",
  },
  3: {
    code: "dominante",
    label: "Dominante",
    tagline: "Maximize sua exposição.",
    price: 59.9,
    slots: 100,
    gradient: "from-yellow-400 via-amber-500 to-orange-600",
  },
};

/** Tabela comparativa exibida na página de planos (somente recursos reais). */
export const COMPARISON_ROWS: { label: string; values: [string, string, string, string] }[] = [
  { label: "Produtos ativos", values: ["3", "15", "40", "100"] },
  { label: "IA", values: ["Básica", "De vendas", "PRO", "Dominante"] },
  { label: "Analytics", values: ["Básico", "Completo", "Avançado", "Avançado"] },
  { label: "Selo verificado", values: ["—", "✓", "✓", "👑"] },
  { label: "Thumbnail inteligente", values: ["—", "✓", "✓", "✓"] },
  { label: "Prioridade", values: ["—", "Básica", "Alta", "Máxima"] },
  { label: "Boost", values: ["—", "—", "✓", "Premium"] },
  { label: "Vitrine premium", values: ["—", "✓", "✓", "VIP"] },
  { label: "Insights automáticos", values: ["—", "✓", "✓", "✓"] },
  { label: "Roteiro de vídeo IA", values: ["—", "—", "✓", "✓"] },
  { label: "Estratégia de venda IA", values: ["—", "—", "✓", "✓"] },
  { label: "Consultor IA", values: ["—", "—", "—", "✓"] },
  { label: "Promoção semanal", values: ["—", "—", "—", "1/semana"] },
];
