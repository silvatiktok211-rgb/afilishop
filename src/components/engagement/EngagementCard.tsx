import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { TrendingUp, Lock, ArrowRight } from "lucide-react";
import { getEngagementSummary } from "@/lib/srv/engagement.functions";
import { Skeleton } from "@/components/ui/skeleton";

const TIER_NAMES = ["Iniciante", "Empreendedor", "Professional", "Dominante"] as const;

function brl(n: number) {
  return n.toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

export function EngagementCard() {
  const fetchSummary = useServerFn(getEngagementSummary);
  const [data, setData] = useState<Awaited<ReturnType<typeof fetchSummary>> | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    fetchSummary()
      .then((d) => mounted && setData(d))
      .catch((e) => console.error("[EngagementCard]", e))
      .finally(() => mounted && setLoading(false));
    return () => { mounted = false; };
  }, [fetchSummary]);

  if (loading) return <Skeleton className="h-44 w-full rounded-2xl" />;
  if (!data || data.cliques_recebidos === 0 && data.cliques_perdidos === 0) return null;

  const planoSugerido = TIER_NAMES[data.plano_sugerido_tier] ?? "Professional";

  return (
    <div className="rounded-2xl bg-gradient-to-br from-primary/10 via-orange-50 to-amber-50 dark:from-primary/20 dark:via-orange-900/20 dark:to-amber-900/20 border border-primary/20 p-4 shadow-sm">
      <div className="flex items-center gap-2 mb-3">
        <TrendingUp className="h-5 w-5 text-primary" />
        <h3 className="font-semibold text-foreground">Seu progresso este mês</h3>
      </div>

      <div className="grid grid-cols-2 gap-3 text-sm">
        <Stat label="Cliques recebidos" value={String(data.cliques_recebidos)} />
        <Stat label="Posição média" value={data.posicao_media ? `${data.posicao_media}º` : "—"} />
        <Stat label="Comissão estimada" value={brl(data.comissao_estimada)} accent="text-emerald-600" />
        <Stat label="Comissão perdida" value={brl(data.comissao_perdida)} accent="text-rose-600" locked />
      </div>

      {data.comissao_perdida > 0 && (
        <div className="mt-4 rounded-xl bg-background/80 backdrop-blur p-3 text-xs text-muted-foreground">
          Com o plano <span className="font-semibold text-foreground">{planoSugerido}</span> você
          teria ganho aproximadamente{" "}
          <span className="font-bold text-emerald-600">{brl(data.comissao_projetada_upgrade)}</span> 💰
        </div>
      )}

      <Link
        to="/planos"
        className="mt-4 group flex items-center justify-center gap-2 w-full rounded-xl bg-gradient-to-r from-primary to-orange-500 px-4 py-2.5 text-sm font-semibold text-white shadow-md hover:shadow-lg transition active:scale-[0.98]"
      >
        Quero o {planoSugerido}
        <ArrowRight className="h-4 w-4 group-hover:translate-x-1 transition" />
      </Link>
    </div>
  );
}

function Stat({
  label, value, accent, locked,
}: { label: string; value: string; accent?: string; locked?: boolean }) {
  return (
    <div className="rounded-xl bg-background/70 backdrop-blur px-3 py-2">
      <div className="text-[11px] uppercase tracking-wide text-muted-foreground flex items-center gap-1">
        {label}
        {locked && <Lock className="h-3 w-3" />}
      </div>
      <div className={`font-bold text-base ${accent ?? "text-foreground"}`}>{value}</div>
    </div>
  );
}
