import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { supabase } from "@/integrations/supabase/client";
import {
  ArrowLeft,
  Crown,
  Coins,
  Flame,
  Play,
  Heart,
  Share2,
  ChevronRight,
  Trophy,
  Target,
} from "lucide-react";

export const Route = createFileRoute("/_app/pontos")({
  head: () => ({ meta: [{ title: "Pontos — AfiliShop" }] }),
  component: PontosPage,
});

type Mission = {
  id: string;
  icon: any;
  title: string;
  reward: number;
  done: number;
  total: number;
};

function PontosPage() {
  const { user } = useAuth();
  const { balance } = usePoints();
  const navigate = useNavigate();
  const [streak, setStreak] = useState(0);
  const [dayEarnings, setDayEarnings] = useState(0);

  useEffect(() => {
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    (async () => {
      const { data } = await supabase
        .from("profiles")
        .select("streak_atual")
        .eq("id", user.id)
        .maybeSingle();
      // @ts-ignore
      setStreak(data?.streak_atual ?? 15);

      const since = new Date();
      since.setHours(0, 0, 0, 0);
      const { data: today } = await supabase
        .from("point_transactions")
        .select("points")
        .eq("user_id", user.id)
        .gte("created_at", since.toISOString());
      const total = (today || []).reduce((s: number, r: any) => s + (r.points || 0), 0);
      setDayEarnings(total);
    })();
  }, [user, navigate]);

  if (!user) return null;

  // Visual progress to next level (each 1000 pts = 1 level)
  const levelProgress = Math.min(100, Math.round((balance % 1000) / 10));

  const missions: Mission[] = [
    { id: "watch", icon: Play, title: "Assistir 3 vídeos", reward: 30, done: 2, total: 3 },
    { id: "like", icon: Heart, title: "Curtir 5 vídeos", reward: 20, done: 3, total: 5 },
    { id: "share", icon: Share2, title: "Compartilhar 1 vídeo", reward: 25, done: 0, total: 1 },
  ];

  return (
    <div className="min-h-screen bg-white pb-24">
      {/* Top bar */}
      <div className="sticky top-0 z-30 bg-white/95 backdrop-blur-md border-b border-zinc-100">
        <div className="max-w-xl mx-auto px-4 h-14 flex items-center gap-3">
          <button
            onClick={() => navigate({ to: "/" })}
            className="h-9 w-9 rounded-full flex items-center justify-center hover:bg-zinc-100"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <h1 className="text-lg font-bold flex-1">
            Seus pontos{" "}
            <span className="ml-1 align-middle text-[10px] font-bold text-primary bg-orange-50 rounded-full px-2 py-0.5">
              PRO
            </span>
          </h1>
          <Crown className="h-5 w-5 text-yellow-500" />
        </div>
      </div>

      <div className="max-w-xl mx-auto px-4 py-4 space-y-4">
        {/* Balance card */}
        <div className="rounded-3xl bg-white border border-zinc-200 shadow-sm p-4">
          <div className="flex items-center gap-3">
            <div className="h-14 w-14 rounded-full bg-gradient-to-br from-yellow-300 to-orange-500 flex items-center justify-center shadow-lg shadow-orange-500/30">
              <Coins className="h-7 w-7 text-white" />
            </div>
            <div className="flex-1">
              <p className="text-xs text-zinc-500 font-medium">Seus pontos</p>
              <p className="text-3xl font-black leading-none">{balance.toLocaleString("pt-BR")}</p>
            </div>
          </div>
          <div className="mt-4">
            <div className="flex items-center justify-between text-xs mb-1.5">
              <span className="text-zinc-500">Progresso para próximo nível</span>
              <span className="font-bold text-primary">{levelProgress}%</span>
            </div>
            <div className="h-2 rounded-full bg-zinc-100 overflow-hidden">
              <div
                className="h-full rounded-full bg-gradient-to-r from-primary to-orange-400 transition-all"
                style={{ width: `${levelProgress}%` }}
              />
            </div>
          </div>
        </div>

        {/* Streak banner */}
        <div className="relative overflow-hidden rounded-3xl bg-gradient-to-r from-pink-500 via-orange-500 to-yellow-400 p-4 text-white shadow-lg shadow-orange-500/30">
          <Flame className="absolute -bottom-4 -right-4 h-32 w-32 text-white/15" />
          <div className="relative">
            <p className="text-lg font-black tracking-tight">{streak} dias seguidos!</p>
            <p className="text-xs text-white/90 mt-0.5">Destaque leve no feed por 48h</p>
            <p className="text-[11px] text-white/80 mt-1.5">
              Continue assim — em 15 dias: 1 slot bônus por 7 dias
            </p>
            <div className="mt-3 h-1.5 rounded-full bg-white/25 overflow-hidden">
              <div
                className="h-full rounded-full bg-white"
                style={{ width: `${Math.min(100, (streak / 30) * 100)}%` }}
              />
            </div>
            <p className="mt-1 text-[10px] font-semibold text-right">{streak}/30 dias</p>
          </div>
        </div>

        {/* Missions */}
        <div>
          <h3 className="text-base font-bold mb-3">Missões diárias</h3>
          <div className="rounded-2xl bg-white border border-zinc-200 divide-y divide-zinc-100">
            {missions.map((m) => {
              const pct = Math.round((m.done / m.total) * 100);
              return (
                <div key={m.id} className="flex items-center gap-3 p-3">
                  <div className="h-10 w-10 rounded-xl bg-orange-50 flex items-center justify-center shrink-0">
                    <m.icon className="h-5 w-5 text-primary" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-semibold">{m.title}</p>
                    <p className="text-[11px] text-emerald-600 font-bold">+{m.reward} pontos</p>
                    <div className="mt-1.5 h-1.5 rounded-full bg-zinc-100 overflow-hidden">
                      <div
                        className="h-full bg-primary rounded-full transition-all"
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>
                  <span className="text-xs font-bold text-zinc-600 shrink-0">
                    {m.done}/{m.total}
                  </span>
                </div>
              );
            })}
          </div>
          <button className="mt-3 w-full flex items-center justify-center gap-1 text-sm font-bold text-primary py-2">
            Ver mais missões <ChevronRight className="h-4 w-4" />
          </button>
        </div>

        {/* Summary cards */}
        <div className="grid grid-cols-3 gap-2">
          <div className="rounded-2xl bg-white border border-zinc-200 p-3">
            <p className="text-[10px] uppercase font-bold text-zinc-500">Ganhos do dia</p>
            <p className="mt-1 text-base font-extrabold text-emerald-600">
              R$ {dayEarnings.toFixed(2).replace(".", ",")}
            </p>
          </div>
          <Link
            to="/ranking"
            className="rounded-2xl bg-white border border-zinc-200 p-3 hover:border-primary/40 transition"
          >
            <div className="flex items-center gap-1 text-zinc-500">
              <Trophy className="h-3 w-3" />
              <p className="text-[10px] uppercase font-bold">Ranking semanal</p>
            </div>
            <p className="mt-1 text-base font-extrabold">Top 45</p>
          </Link>
          <div className="rounded-2xl bg-white border border-zinc-200 p-3">
            <div className="flex items-center gap-1 text-zinc-500">
              <Target className="h-3 w-3" />
              <p className="text-[10px] uppercase font-bold">Desafio do mês</p>
            </div>
            <p className="mt-1 text-base font-extrabold text-primary">7/10 dias</p>
          </div>
        </div>
      </div>
    </div>
  );
}
