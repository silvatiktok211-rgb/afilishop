import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

// Comissão média estimada (heurística simples) — 5% do preço por clique
const COMMISSION_RATE = 0.05;

function admin() {
  return createClient<Database>(
    process.env.SUPABASE_URL!,
    process.env.SUPABASE_SERVICE_ROLE_KEY!,
    { auth: { persistSession: false } },
  );
}

function currentMonth(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
}

/**
 * Atualiza o streak do usuário (chamado no login).
 */
export const touchStreak = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase } = context as any;
    const { data, error } = await supabase.rpc("touch_user_streak");
    if (error) {
      console.error("[touchStreak] error", error);
      return { streak_atual: 0, streak_maximo: 0, beneficio_streak: null as string | null };
    }
    const row = Array.isArray(data) ? data[0] : data;
    return row ?? { streak_atual: 0, streak_maximo: 0, beneficio_streak: null };
  });

/**
 * Resumo de engajamento do mês corrente para o usuário logado.
 * Calcula on-the-fly cliques recebidos, cliques perdidos (para produtos onde
 * existe vendedor com tier superior do mesmo título) e comissões estimadas.
 */
export const getEngagementSummary = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { userId } = context as any;
    const supabase = admin();
    const mes = currentMonth();
    const monthStart = new Date();
    monthStart.setDate(1); monthStart.setHours(0, 0, 0, 0);

    // Produtos do usuário
    const { data: myProducts } = await supabase
      .from("products")
      .select("id, title, price, priority_tier")
      .eq("created_by", userId);

    const myProductIds = (myProducts ?? []).map((p) => p.id);
    if (myProductIds.length === 0) {
      return {
        mes,
        cliques_recebidos: 0,
        cliques_perdidos: 0,
        comissao_estimada: 0,
        comissao_perdida: 0,
        posicao_media: 0,
        plano_sugerido_tier: 1,
        comissao_projetada_upgrade: 0,
      };
    }

    // Cliques recebidos no mês
    const { count: cliquesRecebidos } = await supabase
      .from("product_clicks")
      .select("*", { count: "exact", head: true })
      .in("product_id", myProductIds)
      .gte("clicked_at", monthStart.toISOString());

    // Comissão estimada
    const precoMedio =
      (myProducts ?? []).reduce((s, p) => s + Number(p.price ?? 0), 0) /
      Math.max(1, (myProducts ?? []).length);
    const comissaoEstimada = (cliquesRecebidos ?? 0) * precoMedio * COMMISSION_RATE;

    // Cliques perdidos: para cada produto do user, contar cliques em produtos
    // de MESMO TÍTULO mas tier superior, no mês
    const titles = (myProducts ?? []).map((p) => p.title);
    const { data: concorrentes } = await supabase
      .from("products")
      .select("id, title, priority_tier, created_by")
      .in("title", titles);

    const myTierByTitle = new Map<string, number>();
    for (const p of myProducts ?? []) {
      myTierByTitle.set(p.title, p.priority_tier ?? 0);
    }

    const competitorIds = (concorrentes ?? [])
      .filter(
        (c) =>
          c.created_by !== userId &&
          (c.priority_tier ?? 0) > (myTierByTitle.get(c.title) ?? 0),
      )
      .map((c) => c.id);

    let cliquesPerdidos = 0;
    if (competitorIds.length > 0) {
      const { count } = await supabase
        .from("product_clicks")
        .select("*", { count: "exact", head: true })
        .in("product_id", competitorIds)
        .gte("clicked_at", monthStart.toISOString());
      cliquesPerdidos = count ?? 0;
    }
    const comissaoPerdida = cliquesPerdidos * precoMedio * COMMISSION_RATE;

    // Plano do usuário e próximo nível
    const { data: sub } = await supabase
      .from("user_subscriptions")
      .select("tier")
      .eq("user_id", userId)
      .maybeSingle();
    const tierAtual = sub?.tier ?? 0;
    const planoSugeridoTier = Math.min(tierAtual + 1, 3);
    const comissaoProjetadaUpgrade = comissaoEstimada + comissaoPerdida * 0.6;

    // Posição média
    let posSum = 0, posN = 0;
    for (const p of myProducts ?? []) {
      const { data: r } = await supabase.rpc("get_product_ranking_for_user", {
        _product_id: p.id,
        _user_id: userId,
      });
      const row = Array.isArray(r) ? r[0] : r;
      if (row?.posicao) { posSum += Number(row.posicao); posN++; }
    }
    const posicaoMedia = posN > 0 ? posSum / posN : 0;

    // Salva cache
    await supabase.from("monthly_performance").upsert(
      {
        user_id: userId,
        mes_referencia: mes,
        cliques_recebidos: cliquesRecebidos ?? 0,
        cliques_perdidos: cliquesPerdidos,
        comissao_estimada: comissaoEstimada,
        comissao_perdida: comissaoPerdida,
        posicao_media: posicaoMedia,
        updated_at: new Date().toISOString(),
      },
      { onConflict: "user_id,mes_referencia" },
    );

    return {
      mes,
      cliques_recebidos: cliquesRecebidos ?? 0,
      cliques_perdidos: cliquesPerdidos,
      comissao_estimada: Number(comissaoEstimada.toFixed(2)),
      comissao_perdida: Number(comissaoPerdida.toFixed(2)),
      posicao_media: Number(posicaoMedia.toFixed(1)),
      plano_sugerido_tier: planoSugeridoTier,
      comissao_projetada_upgrade: Number(comissaoProjetadaUpgrade.toFixed(2)),
    };
  });

/** Ranking de um produto do usuário */
export const getProductRanking = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: { productId: string }) =>
    z.object({ productId: z.string().uuid() }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { userId } = context as any;
    const supabase = admin();
    const { data: r } = await supabase.rpc("get_product_ranking_for_user", {
      _product_id: data.productId,
      _user_id: userId,
    });
    const row = Array.isArray(r) ? r[0] : r;
    return row ?? {
      posicao: null,
      total_vendedores: 0,
      plano_atual: 0,
      planos_acima_count: 0,
      melhor_plano_acima: null,
    };
  });

/** Ranking mensal público */
export const getMonthlyRanking = createServerFn({ method: "GET" })
  .inputValidator((d: { mes?: string; limit?: number }) =>
    z
      .object({
        mes: z.string().regex(/^\d{4}-\d{2}$/).optional(),
        limit: z.number().int().min(1).max(100).default(20),
      })
      .parse(d ?? {}),
  )
  .handler(async ({ data }) => {
    const supabase = admin();
    const mes = data.mes ?? currentMonth();
    const { data: rows, error } = await supabase.rpc("get_monthly_ranking", {
      _mes: mes,
      _limit: data.limit,
    });
    if (error) {
      console.error("[getMonthlyRanking]", error);
      return { mes, ranking: [] as any[] };
    }
    return { mes, ranking: rows ?? [] };
  });
