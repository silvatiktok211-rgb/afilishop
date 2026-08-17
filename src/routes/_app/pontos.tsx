import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useEffect, useMemo, useState } from "react";
import {
  ArrowLeft,
  Coins,
  ExternalLink,
  Flame,
  History,
  Trophy,
} from "lucide-react";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { supabase } from "@/integrations/supabase/client";

export const Route = createFileRoute("/_app/pontos")({
  head: () => ({ meta: [{ title: "Pontos — AfiliShop" }] }),
  component: PontosPage,
});

type PointTransaction = {
  id: string;
  delta: number;
  reason: string;
  created_at: string;
};

type ActivityProfile = {
  streak_atual: number | null;
  streak_maximo: number | null;
  beneficio_streak: string | null;
};

const REASON_LABELS: Record<string, string> = {
  store_visit: "Visita à loja do produto",
  purchase: "Visita à loja do produto",
  ad_watched: "Anúncio assistido",
};

function PontosPage() {
  const { user } = useAuth();
  const { balance } = usePoints();
  const navigate = useNavigate();
  const [profile, setProfile] = useState<ActivityProfile>({
    streak_atual: 0,
    streak_maximo: 0,
    beneficio_streak: null,
  });
  const [transactions, setTransactions] = useState<PointTransaction[]>([]);
  const [loadingActivity, setLoadingActivity] = useState(true);

  useEffect(() => {
    if (!user) {
      navigate({ to: "/login" });
      return;
    }

    let cancelled = false;
    void Promise.all([
      supabase
        .from("profiles")
        .select("streak_atual,streak_maximo,beneficio_streak")
        .eq("id", user.id)
        .maybeSingle(),
      supabase
        .from("point_transactions")
        .select("id,delta,reason,created_at")
        .eq("user_id", user.id)
        .order("created_at", { ascending: false })
        .limit(20),
    ]).then(([profileResult, transactionResult]) => {
      if (cancelled) return;
      setProfile(
        (profileResult.data as ActivityProfile | null) ?? {
          streak_atual: 0,
          streak_maximo: 0,
          beneficio_streak: null,
        },
      );
      setTransactions((transactionResult.data as PointTransaction[] | null) ?? []);
      setLoadingActivity(false);
    });

    return () => {
      cancelled = true;
    };
  }, [user, navigate]);

  const todayPoints = useMemo(() => {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    return transactions
      .filter((transaction) => new Date(transaction.created_at) >= start)
      .reduce((total, transaction) => total + Number(transaction.delta || 0), 0);
  }, [transactions]);

  if (!user) return null;

  const level = Math.floor(balance / 1000) + 1;
  const pointsInLevel = balance % 1000;
  const levelProgress = Math.min(100, Math.round(pointsInLevel / 10));
  const streak = Number(profile.streak_atual ?? 0);
  const bestStreak = Number(profile.streak_maximo ?? 0);

  return (
    <div className="min-h-screen bg-background pb-24">
      <div className="sticky top-0 z-30 border-b border-border bg-background/95 backdrop-blur-md">
        <div className="mx-auto flex h-14 max-w-xl items-center gap-3 px-4">
          <button
            type="button"
            onClick={() => navigate({ to: "/" })}
            className="flex h-9 w-9 items-center justify-center rounded-full hover:bg-muted"
            aria-label="Voltar"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <h1 className="flex-1 text-lg font-bold">Pontos e nível</h1>
          <Coins className="h-5 w-5 text-primary" />
        </div>
      </div>

      <div className="mx-auto max-w-xl space-y-4 px-4 py-4">
        <section className="rounded-3xl border border-border bg-card p-4 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-14 w-14 items-center justify-center rounded-full bg-gradient-to-br from-yellow-300 to-orange-500 shadow-lg shadow-orange-500/30">
              <Coins className="h-7 w-7 text-white" />
            </div>
            <div className="flex-1">
              <p className="text-xs font-medium text-muted-foreground">Saldo registrado</p>
              <p className="text-3xl font-black leading-none">
                {balance.toLocaleString("pt-BR")} <span className="text-sm">pts</span>
              </p>
            </div>
            <div className="rounded-2xl bg-primary/10 px-3 py-2 text-center text-primary">
              <p className="text-[10px] font-bold uppercase">Nível</p>
              <p className="text-xl font-black">{level}</p>
            </div>
          </div>

          <div className="mt-4">
            <div className="mb-1.5 flex items-center justify-between text-xs">
              <span className="text-muted-foreground">Próximo nível</span>
              <span className="font-bold text-primary">{pointsInLevel}/1000</span>
            </div>
            <div className="h-2 overflow-hidden rounded-full bg-muted">
              <div
                className="h-full rounded-full bg-gradient-to-r from-primary to-orange-400 transition-all"
                style={{ width: `${levelProgress}%` }}
              />
            </div>
          </div>
        </section>

        <section className="relative overflow-hidden rounded-3xl bg-gradient-to-r from-pink-500 via-orange-500 to-yellow-400 p-4 text-white shadow-lg shadow-orange-500/30">
          <Flame className="absolute -bottom-4 -right-4 h-32 w-32 text-white/15" />
          <div className="relative">
            <p className="text-lg font-black tracking-tight">
              {streak} {streak === 1 ? "dia seguido" : "dias seguidos"}
            </p>
            <p className="mt-1 text-xs text-white/90">Melhor sequência: {bestStreak} dias</p>
            {profile.beneficio_streak ? (
              <p className="mt-2 text-[11px] font-semibold text-white/90">
                Benefício ativo: {profile.beneficio_streak}
              </p>
            ) : null}
          </div>
        </section>

        <div className="grid grid-cols-2 gap-2">
          <div className="rounded-2xl border border-border bg-card p-3">
            <p className="text-[10px] font-bold uppercase text-muted-foreground">Pontos hoje</p>
            <p className="mt-1 text-xl font-extrabold text-emerald-600">
              +{todayPoints.toLocaleString("pt-BR")}
            </p>
          </div>
          <Link
            to="/ranking"
            className="rounded-2xl border border-border bg-card p-3 transition hover:border-primary/40"
          >
            <div className="flex items-center gap-1 text-muted-foreground">
              <Trophy className="h-3.5 w-3.5" />
              <p className="text-[10px] font-bold uppercase">Ranking real</p>
            </div>
            <p className="mt-1 flex items-center gap-1 text-sm font-extrabold text-primary">
              Ver ranking <ExternalLink className="h-3.5 w-3.5" />
            </p>
          </Link>
        </div>

        <section>
          <div className="mb-3 flex items-center gap-2">
            <History className="h-4 w-4 text-primary" />
            <h2 className="text-base font-bold">Histórico real</h2>
          </div>
          <div className="overflow-hidden rounded-2xl border border-border bg-card">
            {loadingActivity ? (
              <p className="p-5 text-center text-sm text-muted-foreground">Carregando atividade...</p>
            ) : transactions.length === 0 ? (
              <p className="p-5 text-center text-sm text-muted-foreground">
                Nenhum ponto registrado ainda.
              </p>
            ) : (
              transactions.map((transaction) => (
                <div
                  key={transaction.id}
                  className="flex items-center gap-3 border-b border-border px-4 py-3 last:border-b-0"
                >
                  <div className="flex h-9 w-9 items-center justify-center rounded-full bg-primary/10 text-sm font-black text-primary">
                    +{transaction.delta}
                  </div>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold">
                      {REASON_LABELS[transaction.reason] ?? transaction.reason}
                    </p>
                    <p className="text-[11px] text-muted-foreground">
                      {new Date(transaction.created_at).toLocaleString("pt-BR")}
                    </p>
                  </div>
                  <span className="text-xs font-bold text-emerald-600">
                    +{Number(transaction.delta).toLocaleString("pt-BR")} pts
                  </span>
                </div>
              ))
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
