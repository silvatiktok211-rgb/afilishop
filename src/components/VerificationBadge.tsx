import { motion } from "framer-motion";
import { CheckCircle2, Sparkles, Crown } from "lucide-react";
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
      icon: CheckCircle2,
      color: "text-blue-500",
      bg: "bg-blue-500/10",
      border: "border-blue-500/20",
      label: "Verificado",
      animate: {
        scale: [1, 1.1, 1],
        transition: { duration: 2, repeat: Infinity, ease: "easeInOut" }
      }
    },
    partner: {
      icon: Sparkles,
      color: "text-orange-500",
      bg: "bg-orange-500/10",
      border: "border-orange-500/20",
      label: "Parceiro",
      animate: {
        opacity: [0.7, 1, 0.7],
        transition: { duration: 1.5, repeat: Infinity, ease: "linear" }
      }
    },
    vip: {
      icon: Crown,
      color: "text-yellow-500",
      bg: "bg-gradient-to-r from-yellow-500/20 to-amber-500/20",
      border: "border-yellow-500/30",
      label: "VIP",
      animate: {
        y: [0, -2, 0],
        transition: { duration: 2, repeat: Infinity, ease: "easeInOut" }
      }
    }
  }[type as Exclude<VerificationType, "none">];

  if (!config) return null;

  const Icon = config.icon;

  return (
    <motion.span
      initial={{ opacity: 0, scale: 0.8 }}
      animate={{ opacity: 1, scale: 1 }}
      className={cn(
        "inline-flex items-center gap-1 px-1.5 py-0.5 rounded-full text-[10px] font-bold border leading-none whitespace-nowrap",
        config.bg,
        config.color,
        config.border,
        className
      )}
    >
      <motion.div animate={config.animate}>
        <Icon className="h-3 w-3" />
      </motion.div>
      {showText && <span>{config.label}</span>}
      
      {type === "vip" && (
        <motion.div
          className="absolute inset-0 w-full h-full bg-gradient-to-r from-transparent via-white/30 to-transparent -translate-x-full"
          animate={{
            translateX: ["100%", "-100%"],
          }}
          transition={{
            duration: 2,
            repeat: Infinity,
            ease: "easeInOut",
            repeatDelay: 1
          }}
          style={{ skewX: -20 }}
        />
      )}
    </motion.span>
  );
}
