import { Flame } from "lucide-react";

const BENEFITS: Record<string, { label: string; next?: { dias: number; label: string } }> = {
  consistente: {
    label: "Badge Consistente desbloqueada",
    next: { dias: 7, label: "produto gratuito não expira esse mês" },
  },
  no_expiry: {
    label: "Seu produto gratuito não vai expirar esse mês",
    next: { dias: 14, label: "destaque leve no feed por 48h" },
  },
  destaque_leve: {
    label: "Destaque leve no feed por 48h",
    next: { dias: 30, label: "1 slot bônus por 7 dias" },
  },
  slot_bonus: { label: "1 slot bônus ativo por 7 dias" },
};

export function StreakBar({
  streak, beneficio,
}: { streak: number; beneficio: string | null }) {
  if (streak <= 0) return null;

  const info = beneficio ? BENEFITS[beneficio] : null;
  const next = info?.next;
  // Próximo marco para barra de progresso
  const marcos = [3, 7, 14, 30];
  const proximo = marcos.find((m) => streak < m) ?? 30;
  const anterior = [...marcos].reverse().find((m) => streak >= m) ?? 0;
  const pct = Math.min(
    100,
    Math.round(((streak - anterior) / Math.max(1, proximo - anterior)) * 100),
  );

  return (
    <div className="rounded-2xl bg-gradient-to-r from-orange-500 to-rose-500 p-4 text-white shadow-md">
      <div className="flex items-center gap-2">
        <Flame className="h-5 w-5" />
        <div className="font-bold">{streak} dias seguidos!</div>
      </div>
      {info && <p className="text-sm/relaxed mt-1 opacity-95">{info.label}</p>}
      {next && (
        <p className="text-xs mt-1 opacity-85">
          Continue assim — em {next.dias - streak} dias: {next.label}
        </p>
      )}
      <div className="mt-3 h-2 rounded-full bg-white/25 overflow-hidden">
        <div
          className="h-full bg-white transition-all"
          style={{ width: `${pct}%` }}
        />
      </div>
      <div className="mt-1 text-[11px] opacity-80 text-right">{streak}/{proximo} dias</div>
    </div>
  );
}
