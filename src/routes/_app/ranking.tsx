import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { Trophy, Crown } from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Skeleton } from "@/components/ui/skeleton";
import { getMonthlyRanking } from "@/lib/srv/engagement.functions";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";

export const Route = createFileRoute("/_app/ranking")({
  component: RankingPage,
  head: () => ({
    meta: [
      { title: "Ranking de Vendedores — AfiliShop" },
      { name: "description", content: "Top vendedores do mês por cliques recebidos." },
    ],
  }),
});

const TIER_NAMES = ["Iniciante", "Empreendedor", "Professional", "Dominante"] as const;
const TIER_COLORS = ["bg-muted text-muted-foreground", "bg-blue-100 text-blue-700", "bg-violet-100 text-violet-700", "bg-amber-100 text-amber-700"];

const MEDAL = ["🥇", "🥈", "🥉"];

function RankingPage() {
  const { user } = useAuth();
  const fetchRanking = useServerFn(getMonthlyRanking);
  const [data, setData] = useState<{ mes: string; ranking: any[] } | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    fetchRanking({ data: {} })
      .then((d) => mounted && setData(d))
      .finally(() => mounted && setLoading(false));
    return () => { mounted = false; };
  }, [fetchRanking]);

  // Realtime: refetch quando novos cliques chegam
  useEffect(() => {
    const ch = supabase
      .channel("ranking-clicks")
      .on("postgres_changes", { event: "INSERT", schema: "public", table: "product_clicks" }, () => {
        fetchRanking({ data: {} }).then((d) => setData(d)).catch(() => {});
      })
      .subscribe();
    return () => { supabase.removeChannel(ch); };
  }, [fetchRanking]);

  const minhaPos = data?.ranking.findIndex((r) => r.user_id === user?.id) ?? -1;
  const naoEstouNoTop = user && minhaPos === -1;

  return (
    <div className="min-h-screen bg-background pb-28">
      <div className="max-w-2xl mx-auto px-4 py-6">
        <div className="flex items-center gap-2 mb-1">
          <Trophy className="h-6 w-6 text-amber-500" />
          <h1 className="text-2xl font-display font-bold">Top Vendedores</h1>
        </div>
        <p className="text-sm text-muted-foreground mb-5">
          Mês {data?.mes ?? "—"} · atualiza em tempo real
        </p>

        {loading && (
          <div className="space-y-2">
            {[...Array(6)].map((_, i) => <Skeleton key={i} className="h-16 w-full rounded-xl" />)}
          </div>
        )}

        {!loading && data?.ranking.length === 0 && (
          <p className="text-center text-muted-foreground py-10">Sem cliques registrados este mês ainda.</p>
        )}

        <div className="space-y-2">
          {data?.ranking.map((r, i) => (
            <Row key={r.user_id} row={r} pos={i + 1} highlight={r.user_id === user?.id} />
          ))}
        </div>

        {naoEstouNoTop && (
          <div className="mt-6 rounded-xl border-2 border-dashed border-primary/30 p-4 text-center">
            <p className="text-sm text-muted-foreground">
              Você ainda não está no top {data?.ranking.length}. Continue postando e divulgando seus produtos!
            </p>
          </div>
        )}
      </div>
    </div>
  );
}

function Row({ row, pos, highlight }: { row: any; pos: number; highlight: boolean }) {
  const tierName = TIER_NAMES[row.tier ?? 0];
  const tierColor = TIER_COLORS[row.tier ?? 0];
  return (
    <div
      className={`flex items-center gap-3 rounded-xl p-3 border transition ${
        highlight ? "border-primary bg-primary/5 shadow-sm" : "border-border bg-card"
      }`}
    >
      <div className="w-8 text-center text-lg font-bold">
        {MEDAL[pos - 1] ?? <span className="text-muted-foreground">{pos}º</span>}
      </div>
      <Avatar className="h-10 w-10">
        <AvatarImage src={row.avatar_url ?? undefined} />
        <AvatarFallback>{(row.display_name ?? "U").slice(0, 1).toUpperCase()}</AvatarFallback>
      </Avatar>
      <div className="flex-1 min-w-0">
        <div className="font-medium truncate flex items-center gap-1">
          {row.display_name ?? "Usuário"}
          {(row.tier ?? 0) >= 3 && <Crown className="h-3.5 w-3.5 text-amber-500" />}
        </div>
        <span className={`inline-block mt-0.5 px-2 py-0.5 rounded-full text-[10px] font-semibold ${tierColor}`}>
          {tierName}
        </span>
      </div>
      <div className="text-right">
        <div className="font-bold tabular-nums">{Number(row.total_cliques).toLocaleString("pt-BR")}</div>
        <div className="text-[10px] text-muted-foreground uppercase">cliques</div>
      </div>
    </div>
  );
}
