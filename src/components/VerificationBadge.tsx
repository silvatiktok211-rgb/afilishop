import { motion } from "framer-motion";
import { BadgeCheck } from "lucide-react";
import { cn } from "@/lib/utils";

export type VerificationType = "none" | "verified" | "partner" | "vip";

interface VerificationBadgeProps {
  type: VerificationType;
  className?: string;
  showText?: boolean;
}

export function VerificationBadge({ type, className, showText = false }: VerificationBadgeProps) {
  if (type === "none" || !type) return null;

  const config = {
    verified: {
      color: "text-[#1D9BF0]",
      bg: "bg-[#1D9BF0]/10",
      border: "border-[#1D9BF0]/20",
      label: "Conta verificada",
      animate: { scale: [1, 1.08, 1] },
    },
    partner: {
      color: "text-[#FFB000]",
      bg: "bg-[#FFB000]/10",
      border: "border-[#FFB000]/25",
      label: "Empresa verificada",
      animate: { scale: [1, 1.06, 1] },
    },
    vip: {
      color: "text-[#8B5CF6]",
      bg: "bg-gradient-to-r from-[#8B5CF6]/15 to-[#A855F7]/15",
      border: "border-[#8B5CF6]/25",
      label: "Criador destaque",
      animate: { y: [0, -1, 0] },
    },
  }[type as Exclude<VerificationType, "none">];

  if (!config) return null;

  return (
    <motion.span
      initial={{ opacity: 0, scale: 0.88 }}
      animate={{ opacity: 1, scale: 1 }}
      title={config.label}
      aria-label={config.label}
      className={cn(
        "relative inline-flex items-center gap-1 rounded-full border px-1.5 py-0.5 text-[10px] font-bold leading-none whitespace-nowrap",
        config.bg,
        config.color,
        config.border,
        className,
      )}
    >
      <motion.span
        className="inline-flex"
        animate={config.animate}
        transition={{ duration: 2, repeat: Infinity, ease: "easeInOut" }}
      >
        <BadgeCheck className="h-3.5 w-3.5" strokeWidth={2.4} />
      </motion.span>
      {showText && <span>{config.label}</span>}
      {type === "vip" && (
        <motion.span
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 overflow-hidden rounded-full"
        >
          <motion.span
            className="absolute inset-y-0 w-5 -skew-x-12 bg-white/20"
            initial={{ x: "-150%" }}
            animate={{ x: "650%" }}
            transition={{ duration: 2.2, repeat: Infinity, repeatDelay: 1.2, ease: "easeInOut" }}
          />
        </motion.span>
      )}
    </motion.span>
  );
}
