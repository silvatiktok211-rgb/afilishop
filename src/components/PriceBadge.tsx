import { TrendingDown, TrendingUp, Flame } from "lucide-react";
import { motion } from "framer-motion";

export type PriceTrend = "best" | "down" | "high" | "neutral";

export function PriceBadge({ trend, label }: { trend: PriceTrend; label?: string }) {
  if (trend === "neutral") return null;
  const cfg = {
    best: { bg: "bg-success/15", text: "text-success", Icon: Flame, default: "Melhor oferta" },
    down: { bg: "bg-warning/15", text: "text-warning", Icon: TrendingDown, default: "Preço caindo" },
    high: { bg: "bg-destructive/15", text: "text-destructive", Icon: TrendingUp, default: "Preço alto" },
  }[trend];
  const { Icon } = cfg;
  return (
    <motion.span
      initial={{ scale: 0.8, opacity: 0 }}
      animate={{ scale: 1, opacity: 1 }}
      className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide ${cfg.bg} ${cfg.text}`}
    >
      <Icon className="h-3 w-3" />
      {label ?? cfg.default}
    </motion.span>
  );
}

// Compute trend from current price + history (recent points first or last; we use min/max)
export function computeTrend(current: number | null, history: number[]): PriceTrend {
  if (current == null || history.length === 0) return "neutral";
  const min = Math.min(...history, current);
  const max = Math.max(...history, current);
  if (max === min) return "neutral";
  if (current <= min * 1.02) return "best";
  if (current < history[0]) return "down";
  if (current >= max * 0.98) return "high";
  return "neutral";
}
