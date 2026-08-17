import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useServerFn } from "@tanstack/react-start";
import {
  BarChart3,
  Crown,
  Eye,
  Loader2,
  MousePointerClick,
  Percent,
  Play,
  RefreshCw,
  Sparkles,
  Trophy,
} from "lucide-react";
import { getCreatorVipAnalytics } from "@/lib/srv/creator-analytics.functions";

type PeriodDays = 7 | 30;

function formatCompact(value: number) {
  return new Intl.NumberFormat("pt-BR", {
    notation: value >= 1000 ? "compact" : "standard",
    maximumFractionDigits: 1,
  }).format(value);
}

export function VipCreatorInsights({ balance }: { balance: number }) {
  const [days, setDays] = useState<PeriodDays>(30);
  const fetchAnalytics = useServerFn(getCreatorVipAnalytics);
  const level = Math.floor(Math.max(balance, 0) / 1000) + 1;
  const pointsInLevel = Math.max(balance, 0) % 1000;
  const pointsToNextLevel = pointsInLevel === 0 ? 1000 : 1000 - pointsInLevel;
  const levelProgress = Math.min(100, Math.round(pointsInLevel / 10));

  const { data, isLoading, isFetching, isError, refetch } = useQuery({
    queryKey: ["creator-vip-analytics", days],
    queryFn: () => fetchAnalytics({ data: { days } }),
    staleTime: 5 * 60 * 1000,
    refetchOnWindowFocus: false,
  });

  return (
    <div className="animate-fade-in space-y-4">
      <section className="overflow-hidden rounded-3xl bg-[#151515] p-5 text-white shadow-xl shadow-black/10">
        <div className="flex items-start justify-between gap-3">
          <div>
            <div className="flex items-center gap-2 text-xs font-bold text-white/65">
              <Crown className="h-4 w-4 text-amber-400" /> Central do criador
            </div>
            <p className="mt-2 text-3xl font-black tracking-tight">
              Nível {level}
            </p>
            <p className="mt-1 text-xs text-white/60">
              {balance.toLocaleString("pt-BR")} pontos · faltam{" "}
              {pointsToNextLevel.toLocaleString("pt-BR")}
            </p>
          </div>
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white/10">
            <Trophy className="h-6 w-6 text-amber-400" />
          </div>
        </div>
        <div className="mt-4 h-2 overflow-hidden rounded-full bg-white/10">
          <div
            className="h-full rounded-full bg-gradient-to-r from-[#FF6A00] via-[#FF8A3D] to-amber-300 transition-all duration-500"
            style={{ width: `${levelProgress}%` }}
          />
        </div>
      </section>

      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-base font-black text-[#111827]">
            <BarChart3 className="h-5 w-5 text-[#FF6A00]" /> Desempenho
          </h2>
          <p className="text-xs text-[#6B7280]">
            Interações reais nos seus conteúdos
          </p>
        </div>
        <div className="flex rounded-full bg-[#EFEFF2] p-1">
          {([7, 30] as PeriodDays[]).map((period) => (
            <button
              key={period}
              type="button"
              onClick={() => setDays(period)}
              className={`rounded-full px-3 py-1.5 text-[11px] font-bold transition ${
                days === period
                  ? "bg-white text-[#111827] shadow-sm"
                  : "text-[#6B7280]"
              }`}
              aria-pressed={days === period}
            >
              {period} dias
            </button>
          ))}
        </div>
      </div>

      {isLoading ? (
        <div className="flex min-h-48 items-center justify-center rounded-3xl border border-[#EFEFF3] bg-white">
          <Loader2 className="h-6 w-6 animate-spin text-[#FF6A00]" />
        </div>
      ) : isError || !data ? (
        <div className="rounded-3xl border border-[#EFEFF3] bg-white p-8 text-center">
          <p className="text-sm font-bold text-[#111827]">
            Não foi possível carregar o relatório
          </p>
          <p className="mt-1 text-xs text-[#6B7280]">
            Tente novamente em alguns instantes.
          </p>
          <button
            type="button"
            onClick={() => refetch()}
            className="mt-4 inline-flex items-center gap-2 rounded-full bg-[#111827] px-4 py-2 text-xs font-bold text-white"
          >
            <RefreshCw className="h-3.5 w-3.5" /> Tentar novamente
          </button>
        </div>
      ) : (
        <>
          <div className="grid grid-cols-2 gap-3">
            {[
              {
                label: "Views dos produtos",
                value: formatCompact(data.product_views),
                icon: Eye,
              },
              {
                label: "Cliques nos produtos",
                value: formatCompact(data.product_clicks),
                icon: MousePointerClick,
              },
              {
                label: "Taxa de clique",
                value: `${data.product_ctr_pct.toLocaleString("pt-BR")}%`,
                icon: Percent,
              },
              {
                label: "Views dos vídeos",
                value: formatCompact(data.video_views),
                icon: Play,
              },
            ].map((metric) => (
              <div
                key={metric.label}
                className="rounded-2xl border border-[#EFEFF3] bg-white p-4"
              >
                <metric.icon className="h-4 w-4 text-[#FF6A00]" />
                <p className="mt-3 text-2xl font-black tracking-tight text-[#111827]">
                  {metric.value}
                </p>
                <p className="mt-1 text-[11px] font-medium leading-tight text-[#6B7280]">
                  {metric.label}
                </p>
              </div>
            ))}
          </div>

          <section className="rounded-3xl border border-[#EFEFF3] bg-white p-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <h3 className="text-sm font-black text-[#111827]">
                  Produtos em destaque
                </h3>
                <p className="text-[11px] text-[#6B7280]">
                  Ordenados por cliques e visualizações
                </p>
              </div>
              {isFetching && (
                <Loader2 className="h-4 w-4 animate-spin text-[#FF6A00]" />
              )}
            </div>

            {data.top_products.length ? (
              <div className="mt-4 space-y-3">
                {data.top_products.map((product, index) => {
                  const maxClicks = Math.max(
                    ...data.top_products.map((item) => item.clicks),
                    1,
                  );
                  const width = Math.max(
                    4,
                    Math.round((product.clicks / maxClicks) * 100),
                  );
                  return (
                    <div key={product.id} className="flex items-center gap-3">
                      <span className="w-4 text-xs font-black text-[#9CA3AF]">
                        {index + 1}
                      </span>
                      <div className="h-11 w-11 shrink-0 overflow-hidden rounded-xl bg-[#F5F5F5]">
                        {product.image_url ? (
                          <img
                            src={product.image_url}
                            alt=""
                            className="h-full w-full object-contain p-1"
                            loading="lazy"
                          />
                        ) : (
                          <Sparkles className="m-3 h-5 w-5 text-[#D1D5DB]" />
                        )}
                      </div>
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-xs font-bold text-[#111827]">
                          {product.title}
                        </p>
                        <div className="mt-1.5 h-1 overflow-hidden rounded-full bg-[#F1F1F4]">
                          <div
                            className="h-full rounded-full bg-[#FF6A00]"
                            style={{ width: `${width}%` }}
                          />
                        </div>
                        <p className="mt-1 text-[10px] text-[#6B7280]">
                          {product.views} views · {product.clicks} cliques · CTR{" "}
                          {product.ctr_pct.toLocaleString("pt-BR")}%
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            ) : (
              <div className="py-10 text-center">
                <MousePointerClick className="mx-auto h-7 w-7 text-[#D1D5DB]" />
                <p className="mt-2 text-sm font-bold text-[#111827]">
                  Ainda não há dados
                </p>
                <p className="mt-1 text-xs text-[#6B7280]">
                  Publique produtos e compartilhe seu perfil para começar.
                </p>
              </div>
            )}
          </section>

          <p className="px-2 text-center text-[10px] leading-relaxed text-[#9CA3AF]">
            Período: últimos {days} dias. Os números mostram interações
            registradas pela AfiliShop.
          </p>
        </>
      )}
    </div>
  );
}
