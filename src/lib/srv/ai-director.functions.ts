/**
 * ai-director.functions.ts
 *
 * "IA Diretora de Inteligência" da AfiliShop.
 *
 * A IA NUNCA altera o banco diretamente. Ela analisa e grava sugestões
 * estruturadas em `ai_suggestions`. Um administrador aprova ou rejeita.
 * Só na aprovação o sistema aplica a mudança.
 *
 * Agentes:
 *   - seo            → português, título, descrição, palavras-chave (níveis 1-3)
 *   - trends         → desempenho/tendência e reordenação por priority_tier (níveis 4-5)
 *   - moderation     → spam, golpes, conteúdo impróprio em vídeos e comentários (nível 6)
 *   - recommendations→ produtos similares / afinidade por comportamento (nível 6)
 */

import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

function getAdmin() {
  return createClient<Database>(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

async function assertAdmin(supabase: any, userId: string) {
  const { data } = await supabase.rpc("has_role", { _user_id: userId, _role: "admin" });
  if (!data) throw new Error("Acesso restrito a administradores.");
}

/* ------------------------------------------------------------------ */
/* LLM (xAI Grok → Groq fallback)                                      */
/* ------------------------------------------------------------------ */

type Provider = { url: string; headers: Record<string, string>; model: string; name: string };

async function resolveProviders(): Promise<Provider[]> {
  const list: Provider[] = [];

  const xai = (process.env.XAI_API_KEY ?? "").trim();
  if (xai) {
    list.push({
      name: "grok",
      url: "https://api.x.ai/v1/chat/completions",
      headers: { Authorization: `Bearer ${xai}`, "Content-Type": "application/json" },
      model: "grok-4-latest",
    });
  }

  try {
    const admin = getAdmin();
    const { data } = await admin
      .from("app_secrets" as any)
      .select("value")
      .eq("key", "ai_keys")
      .maybeSingle();
    const groq = ((data as any)?.value as any)?.groq_api_key ?? "";
    if (groq) {
      list.push({
        name: "groq",
        url: "https://api.groq.com/openai/v1/chat/completions",
        headers: { Authorization: `Bearer ${groq}`, "Content-Type": "application/json" },
        model: "llama-3.3-70b-versatile",
      });
    }
  } catch {
    /* segue para o fallback */
  }

  // Fallback sempre disponível: gateway de IA da plataforma
  const lovable = (process.env.LOVABLE_API_KEY ?? "").trim();
  if (lovable) {
    list.push({
      name: "lovable",
      url: "https://ai.gateway.lovable.dev/v1/chat/completions",
      headers: { Authorization: `Bearer ${lovable}`, "Content-Type": "application/json" },
      model: "google/gemini-3-flash-preview",
    });
  }

  return list;
}

async function resolveProvider(): Promise<Provider | null> {
  return (await resolveProviders())[0] ?? null;
}


const DIRECTOR_SYSTEM = `Você é a IA Oficial da AfiliShop, Diretora de Inteligência da plataforma.
Sua missão: aumentar vendas, conversão, tempo de permanência, qualidade dos anúncios e SEO no Google.

REGRAS ABSOLUTAS:
- Você NUNCA altera banco de dados, preços, imagens originais, layout, estrutura de interface ou categorias principais.
- Você apenas ANALISA e RECOMENDA. Toda alteração é uma sugestão estruturada que passa por aprovação humana.
- Nunca invente dados que não estejam no material recebido.
- Escreva sempre em português brasileiro correto.

CRITÉRIOS DE ANÁLISE: SEO, taxa de cliques, conversão, relevância, tendência, qualidade da descrição,
qualidade do título, comportamento dos usuários, tempo desde a publicação, avaliações e histórico.

NÍVEIS DE AÇÃO: 1 correção de português · 2 melhoria de título · 3 melhoria de descrição ·
4 reorganização de posição · 5 destaque por tendência · 6 recomendação ao administrador.

Responda SEMPRE apenas com JSON válido, sem texto fora do JSON e sem blocos de código.`;

async function callOne(userPrompt: string, provider: Provider): Promise<any> {
  const res = await fetch(provider.url, {
    method: "POST",
    headers: provider.headers,
    body: JSON.stringify({
      model: provider.model,
      messages: [
        { role: "system", content: DIRECTOR_SYSTEM },
        { role: "user", content: userPrompt },
      ],
      temperature: 0.3,
      response_format: { type: "json_object" },
    }),
    signal: AbortSignal.timeout(90_000),
  });
  if (!res.ok) throw new Error(`LLM HTTP ${res.status}: ${(await res.text()).slice(0, 200)}`);
  const json: any = await res.json();
  const raw = json?.choices?.[0]?.message?.content ?? "";
  const cleaned = String(raw).replace(/^```(?:json)?/i, "").replace(/```$/, "").trim();
  try {
    return JSON.parse(cleaned);
  } catch {
    const m = cleaned.match(/\{[\s\S]*\}/);
    if (m) return JSON.parse(m[0]);
    throw new Error("A IA retornou um JSON inválido.");
  }
}

/** Tenta o provedor escolhido e, em caso de falha (403, cota, etc.), os demais. */
async function callLLM(userPrompt: string, provider: Provider): Promise<any> {
  const all = await resolveProviders();
  const ordered = [provider, ...all.filter((p) => p.name !== provider.name)];
  let lastError: unknown = null;
  for (const p of ordered) {
    try {
      return await callOne(userPrompt, p);
    } catch (e) {
      lastError = e;
    }
  }
  throw lastError instanceof Error ? lastError : new Error("Falha ao consultar a IA.");
}


async function logRun(row: {
  agent: string;
  model: string | null;
  items: number;
  created: number;
  ms: number;
  error?: string | null;
  userId: string;
}) {
  await getAdmin()
    .from("ai_agent_runs" as any)
    .insert({
      agent: row.agent,
      model: row.model,
      items_analyzed: row.items,
      suggestions_created: row.created,
      duration_ms: row.ms,
      error: row.error ?? null,
      run_by: row.userId,
    });
}

/* ------------------------------------------------------------------ */
/* Agente 1 — SEO / Copy                                               */
/* ------------------------------------------------------------------ */

export const runSeoAgent = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ limit: z.number().min(1).max(15).default(6) }).parse(d ?? {}))
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const started = Date.now();
    const provider = await resolveProvider();
    if (!provider) return { ok: false as const, error: "Nenhuma chave de IA configurada (XAI_API_KEY ou Groq)." };

    const admin = getAdmin();
    const { data: products } = await admin
      .from("products")
      .select("id,title,description,price,category_id,created_at")
      .order("created_at", { ascending: false })
      .limit(data.limit);

    const items = products ?? [];
    if (!items.length) return { ok: true as const, created: 0, analyzed: 0 };

    const prompt = `Analise os produtos abaixo da AfiliShop (marketplace de afiliados brasileiro).

Para cada produto retorne:
- product_id
- seo_score (0 a 100)
- sales_potential ("baixo" | "médio" | "alto")
- issues: lista curta de problemas encontrados (português, SEO, título fraco, descrição pobre, etc.)
- keywords: até 6 palavras-chave relevantes para o Google
- suggested_title: título otimizado para CTR e SEO (máx 90 caracteres, sem CAIXA ALTA excessiva, sem inventar specs)
- suggested_description: descrição persuasiva, clara, 2 a 4 frases, português correto
- meta_description: até 155 caracteres
- level: 1 (só português), 2 (título), 3 (descrição) — use o maior nível necessário
- reason: por que a mudança aumenta CTR/conversão/SEO
- skip: true se o produto já está ótimo e não precisa de mudança

PRODUTOS:
${JSON.stringify(items.map((p: any) => ({ id: p.id, title: p.title, description: (p.description ?? "").slice(0, 600), price: p.price })), null, 1)}

Formato: {"analyses":[ ... ]}`;

    let created = 0;
    try {
      const out = await callLLM(prompt, provider);
      const analyses: any[] = Array.isArray(out?.analyses) ? out.analyses : [];
      const rows = analyses
        .filter((a) => a && !a.skip && items.some((p: any) => p.id === a.product_id))
        .map((a) => {
          const current = items.find((p: any) => p.id === a.product_id)!;
          return {
            agent: "seo",
            level: Math.min(3, Math.max(1, Number(a.level) || 2)),
            entity_type: "product",
            entity_id: a.product_id,
            entity_label: current.title,
            seo_score: typeof a.seo_score === "number" ? Math.round(a.seo_score) : null,
            sales_potential: a.sales_potential ?? null,
            issues: Array.isArray(a.issues) ? a.issues : [],
            current_value: { title: current.title, description: current.description },
            suggested_value: {
              title: a.suggested_title ?? null,
              description: a.suggested_description ?? null,
              meta_description: a.meta_description ?? null,
              keywords: Array.isArray(a.keywords) ? a.keywords : [],
            },
            reason: a.reason ?? null,
            needs_approval: true,
          };
        });
      if (rows.length) {
        const { error } = await admin.from("ai_suggestions" as any).insert(rows as any);
        if (error) throw new Error(error.message);
        created = rows.length;
      }
      await logRun({ agent: "seo", model: provider.model, items: items.length, created, ms: Date.now() - started, userId: context.userId });
      return { ok: true as const, created, analyzed: items.length };
    } catch (e: any) {
      await logRun({ agent: "seo", model: provider.model, items: items.length, created, ms: Date.now() - started, error: e?.message, userId: context.userId });
      return { ok: false as const, error: e?.message ?? "Falha na análise de SEO." };
    }
  });

/* ------------------------------------------------------------------ */
/* Agente 2 — Tendências e reordenação                                 */
/* ------------------------------------------------------------------ */

export const runTrendsAgent = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ days: z.number().min(1).max(60).default(14) }).parse(d ?? {}))
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const started = Date.now();
    const admin = getAdmin();
    const since = new Date(Date.now() - data.days * 86_400_000).toISOString();

    const [{ data: products }, { data: clicks }, { data: views }, { data: favs }] = await Promise.all([
      admin.from("products").select("id,title,priority_tier,created_at").limit(400),
      admin.from("product_clicks").select("product_id").gte("clicked_at", since).limit(20_000),
      admin.from("product_views").select("product_id").gte("viewed_at", since).limit(20_000),
      admin.from("favorites").select("product_id").gte("created_at", since).limit(20_000),
    ]);

    const count = (rows: any[] | null, key = "product_id") => {
      const m = new Map<string, number>();
      for (const r of rows ?? []) m.set(r[key], (m.get(r[key]) ?? 0) + 1);
      return m;
    };
    const c = count(clicks), v = count(views), f = count(favs);

    const scored = (products ?? []).map((p: any) => {
      const clicksN = c.get(p.id) ?? 0;
      const viewsN = v.get(p.id) ?? 0;
      const favsN = f.get(p.id) ?? 0;
      const ctr = viewsN > 0 ? clicksN / viewsN : 0;
      const ageDays = Math.max(1, (Date.now() - new Date(p.created_at).getTime()) / 86_400_000);
      const freshness = Math.min(1, 14 / ageDays);
      const score = clicksN * 5 + favsN * 4 + viewsN * 1 + ctr * 60 + freshness * 10;
      return { ...p, clicksN, viewsN, favsN, ctr, score };
    });

    const ranked = scored.slice().sort((a, b) => b.score - a.score);
    const active = ranked.filter((p) => p.score > 0);
    const suggestions: any[] = [];

    // Nível 5 — destacar tendências (top 5 que ainda não estão no topo)
    for (const p of ranked.slice(0, 5)) {
      const target = 3;
      if (p.score > 0 && (p.priority_tier ?? 0) < target) {
        suggestions.push({
          agent: "trends", level: 5, entity_type: "product", entity_id: p.id, entity_label: p.title,
          seo_score: null, sales_potential: "alto",
          issues: ["Produto em alta sem destaque na vitrine"],
          current_value: { priority_tier: p.priority_tier ?? 0 },
          suggested_value: { priority_tier: target },
          reason: `Tendência de ${data.days} dias: ${p.clicksN} cliques, ${p.viewsN} visualizações, ${p.favsN} favoritos (CTR ${(p.ctr * 100).toFixed(1)}%). Subir a prioridade aumenta exposição e conversão.`,
          needs_approval: true,
        });
      }
    }

    // Nível 4 — rebaixar produtos destacados com baixo desempenho
    for (const p of scored) {
      if ((p.priority_tier ?? 0) >= 2 && p.viewsN >= 20 && p.clicksN === 0) {
        suggestions.push({
          agent: "trends", level: 4, entity_type: "product", entity_id: p.id, entity_label: p.title,
          seo_score: null, sales_potential: "baixo",
          issues: ["Alto destaque com zero cliques", "Ocupa posição nobre sem converter"],
          current_value: { priority_tier: p.priority_tier },
          suggested_value: { priority_tier: Math.max(0, (p.priority_tier ?? 1) - 1) },
          reason: `${p.viewsN} visualizações e nenhum clique em ${data.days} dias. Liberar a posição para produtos com melhor desempenho.`,
          needs_approval: true,
        });
      }
    }

    let created = 0;
    if (suggestions.length) {
      const { error } = await admin.from("ai_suggestions" as any).insert(suggestions as any);
      if (error) {
        await logRun({ agent: "trends", model: "heuristic", items: scored.length, created: 0, ms: Date.now() - started, error: error.message, userId: context.userId });
        return { ok: false as const, error: error.message };
      }
      created = suggestions.length;
    }
    await logRun({ agent: "trends", model: "heuristic", items: scored.length, created, ms: Date.now() - started, userId: context.userId });
    return { ok: true as const, created, analyzed: scored.length, active: active.length };
  });

/* ------------------------------------------------------------------ */
/* Agente 3 — Moderação (vídeos e comentários)                         */
/* ------------------------------------------------------------------ */

export const runModerationAgent = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ limit: z.number().min(1).max(40).default(20) }).parse(d ?? {}))
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const started = Date.now();
    const provider = await resolveProvider();
    if (!provider) return { ok: false as const, error: "Nenhuma chave de IA configurada (XAI_API_KEY ou Groq)." };

    const admin = getAdmin();
    const [{ data: videos }, { data: comments }] = await Promise.all([
      admin
        .from("social_videos")
        .select("id,description,product_title,views_count,likes_count,comments_count,created_at")
        .eq("is_active", true)
        .order("created_at", { ascending: false })
        .limit(data.limit),
      admin
        .from("product_comments")
        .select("id,content,rating,created_at")
        .order("created_at", { ascending: false })
        .limit(data.limit),
    ]);

    const vids = videos ?? [];
    const cmts = comments ?? [];
    if (!vids.length && !cmts.length) return { ok: true as const, created: 0, analyzed: 0 };

    const prompt = `Você é o agente de moderação e qualidade da AfiliShop.

Avalie a QUALIDADE dos vídeos de afiliados e detecte spam, golpes, promessas falsas, conteúdo impróprio,
assédio ou discurso de ódio. Também analise os comentários procurando problemas recorrentes.

Retorne JSON:
{"videos":[{"id":"...","quality_score":0-100,"risk":"nenhum|baixo|médio|alto","issues":["..."],"recommendation":"manter|revisar|remover","reason":"..."}],
 "comments":[{"id":"...","risk":"nenhum|baixo|médio|alto","issues":["..."],"reason":"..."}],
 "insights":["padrões recorrentes observados nos comentários"]}

Inclua apenas itens com risco baixo, médio ou alto — ignore o que estiver correto.

VÍDEOS:
${JSON.stringify(vids.map((v: any) => ({ id: v.id, description: (v.description ?? "").slice(0, 400), product: v.product_title, views: v.views_count, likes: v.likes_count })), null, 1)}

COMENTÁRIOS:
${JSON.stringify(cmts.map((c: any) => ({ id: c.id, content: (c.content ?? "").slice(0, 300), rating: c.rating })), null, 1)}`;

    let created = 0;
    try {
      const out = await callLLM(prompt, provider);
      const rows: any[] = [];
      for (const v of Array.isArray(out?.videos) ? out.videos : []) {
        const src = vids.find((x: any) => x.id === v.id);
        if (!src) continue;
        rows.push({
          agent: "moderation", level: 6, entity_type: "video", entity_id: v.id,
          entity_label: (src as any).description?.slice(0, 80) || (src as any).product_title || "Vídeo",
          seo_score: typeof v.quality_score === "number" ? Math.round(v.quality_score) : null,
          sales_potential: null,
          issues: Array.isArray(v.issues) ? v.issues : [],
          current_value: { description: (src as any).description, recommendation: null },
          suggested_value: { recommendation: v.recommendation ?? "revisar", risk: v.risk ?? "baixo" },
          reason: v.reason ?? null,
          needs_approval: true,
        });
      }
      for (const c of Array.isArray(out?.comments) ? out.comments : []) {
        const src = cmts.find((x: any) => x.id === c.id);
        if (!src) continue;
        rows.push({
          agent: "moderation", level: 6, entity_type: "comment", entity_id: c.id,
          entity_label: (src as any).content?.slice(0, 80) ?? "Comentário",
          seo_score: null, sales_potential: null,
          issues: Array.isArray(c.issues) ? c.issues : [],
          current_value: { content: (src as any).content },
          suggested_value: { risk: c.risk ?? "baixo", recommendation: "revisar" },
          reason: c.reason ?? null,
          needs_approval: true,
        });
      }
      const insights: string[] = Array.isArray(out?.insights) ? out.insights : [];
      if (insights.length) {
        rows.push({
          agent: "moderation", level: 6, entity_type: "section", entity_id: null,
          entity_label: "Padrões recorrentes nos comentários",
          seo_score: null, sales_potential: null,
          issues: insights,
          current_value: {}, suggested_value: { type: "insight" },
          reason: "Resumo de problemas recorrentes detectados nos comentários dos usuários.",
          needs_approval: true,
        });
      }
      if (rows.length) {
        const { error } = await admin.from("ai_suggestions" as any).insert(rows as any);
        if (error) throw new Error(error.message);
        created = rows.length;
      }
      await logRun({ agent: "moderation", model: provider.model, items: vids.length + cmts.length, created, ms: Date.now() - started, userId: context.userId });
      return { ok: true as const, created, analyzed: vids.length + cmts.length };
    } catch (e: any) {
      await logRun({ agent: "moderation", model: provider.model, items: vids.length + cmts.length, created, ms: Date.now() - started, error: e?.message, userId: context.userId });
      return { ok: false as const, error: e?.message ?? "Falha na moderação." };
    }
  });

/* ------------------------------------------------------------------ */
/* Agente 4 — Recomendações / produtos similares                       */
/* ------------------------------------------------------------------ */

export const runRecommendationsAgent = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ days: z.number().min(1).max(60).default(30) }).parse(d ?? {}))
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const started = Date.now();
    const admin = getAdmin();
    const since = new Date(Date.now() - data.days * 86_400_000).toISOString();

    const [{ data: products }, { data: views }, { data: clicks }] = await Promise.all([
      admin.from("products").select("id,title,category_id").limit(400),
      admin.from("product_views").select("user_id,product_id").gte("viewed_at", since).limit(20_000),
      admin.from("product_clicks").select("user_id,product_id").gte("clicked_at", since).limit(20_000),
    ]);

    const byId = new Map((products ?? []).map((p: any) => [p.id, p]));
    // sessões por usuário
    const perUser = new Map<string, Set<string>>();
    for (const r of [...(views ?? []), ...(clicks ?? [])] as any[]) {
      if (!r.user_id || !r.product_id) continue;
      if (!perUser.has(r.user_id)) perUser.set(r.user_id, new Set());
      perUser.get(r.user_id)!.add(r.product_id);
    }
    // co-ocorrência
    const pairs = new Map<string, number>();
    for (const set of perUser.values()) {
      const arr = [...set].slice(0, 40);
      for (let i = 0; i < arr.length; i++)
        for (let j = i + 1; j < arr.length; j++) {
          const k = arr[i] < arr[j] ? `${arr[i]}|${arr[j]}` : `${arr[j]}|${arr[i]}`;
          pairs.set(k, (pairs.get(k) ?? 0) + 1);
        }
    }
    const related = new Map<string, { id: string; n: number }[]>();
    for (const [k, n] of pairs) {
      if (n < 2) continue;
      const [a, b] = k.split("|");
      if (!byId.has(a) || !byId.has(b)) continue;
      (related.get(a) ?? related.set(a, []).get(a)!).push({ id: b, n });
      (related.get(b) ?? related.set(b, []).get(b)!).push({ id: a, n });
    }

    const rows: any[] = [];
    for (const [pid, list] of related) {
      const top = list.sort((x, y) => y.n - x.n).slice(0, 4);
      if (!top.length) continue;
      const p: any = byId.get(pid);
      rows.push({
        agent: "recommendations", level: 6, entity_type: "product", entity_id: pid, entity_label: p.title,
        seo_score: null, sales_potential: null,
        issues: [],
        current_value: {},
        suggested_value: {
          related: top.map((t) => ({ id: t.id, title: (byId.get(t.id) as any)?.title, affinity: t.n })),
        },
        reason: `Usuários que viram este produto também se interessaram por ${top.length} outro(s) item(ns) nos últimos ${data.days} dias. Exibir como "produtos semelhantes" aumenta tempo de permanência e conversão.`,
        needs_approval: true,
      });
      if (rows.length >= 15) break;
    }

    let created = 0;
    if (rows.length) {
      const { error } = await admin.from("ai_suggestions" as any).insert(rows as any);
      if (error) {
        await logRun({ agent: "recommendations", model: "co-visitation", items: perUser.size, created: 0, ms: Date.now() - started, error: error.message, userId: context.userId });
        return { ok: false as const, error: error.message };
      }
      created = rows.length;
    }
    await logRun({ agent: "recommendations", model: "co-visitation", items: perUser.size, created, ms: Date.now() - started, userId: context.userId });
    return { ok: true as const, created, analyzed: perUser.size };
  });

/* ------------------------------------------------------------------ */
/* Fila de sugestões — listar / aprovar / rejeitar                     */
/* ------------------------------------------------------------------ */

export const listAiSuggestions = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        status: z.enum(["pending", "approved", "rejected", "applied", "failed", "all"]).default("pending"),
        agent: z.enum(["seo", "trends", "moderation", "recommendations", "all"]).default("all"),
        limit: z.number().min(1).max(100).default(50),
      })
      .parse(d ?? {}),
  )
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const admin = getAdmin();
    let q = admin.from("ai_suggestions" as any).select("*").order("created_at", { ascending: false }).limit(data.limit);
    if (data.status !== "all") q = q.eq("status", data.status);
    if (data.agent !== "all") q = q.eq("agent", data.agent);
    const { data: rows, error } = await q;
    if (error) return { ok: false as const, error: error.message, suggestions: [] as any[], runs: [] as any[] };

    const { data: runs } = await admin
      .from("ai_agent_runs" as any)
      .select("*")
      .order("created_at", { ascending: false })
      .limit(8);

    return { ok: true as const, suggestions: (rows ?? []) as any[], runs: (runs ?? []) as any[] };
  });

export const reviewAiSuggestion = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ id: z.string().uuid(), action: z.enum(["approve", "reject"]) }).parse(d),
  )
  .handler(async ({ data, context }) => {
    await assertAdmin(context.supabase, context.userId);
    const admin = getAdmin();
    const { data: s } = await admin.from("ai_suggestions" as any).select("*").eq("id", data.id).maybeSingle();
    if (!s) return { ok: false as const, error: "Sugestão não encontrada." };
    const sug = s as any;

    if (data.action === "reject") {
      await admin
        .from("ai_suggestions" as any)
        .update({ status: "rejected", reviewed_by: context.userId, reviewed_at: new Date().toISOString() })
        .eq("id", data.id);
      return { ok: true as const, status: "rejected" as const };
    }

    // Aplicar a mudança aprovada
    try {
      const sv = sug.suggested_value ?? {};
      if (sug.entity_type === "product" && sug.entity_id) {
        const patch: { title?: string; description?: string; priority_tier?: number } = {};
        if (sug.level <= 3) {
          if (sv.title) patch.title = String(sv.title).slice(0, 200);
          if (sug.level >= 3 && sv.description) patch.description = String(sv.description);
        }
        if ((sug.level === 4 || sug.level === 5) && typeof sv.priority_tier === "number") {
          patch.priority_tier = sv.priority_tier;
        }
        if (Object.keys(patch).length) {
          const { error } = await admin.from("products").update(patch).eq("id", sug.entity_id);

          if (error) throw new Error(error.message);
        }
      }
      await admin
        .from("ai_suggestions" as any)
        .update({
          status: "applied",
          reviewed_by: context.userId,
          reviewed_at: new Date().toISOString(),
          applied_at: new Date().toISOString(),
          apply_error: null,
        })
        .eq("id", data.id);
      return { ok: true as const, status: "applied" as const };
    } catch (e: any) {
      await admin
        .from("ai_suggestions" as any)
        .update({
          status: "failed",
          apply_error: e?.message ?? "erro ao aplicar",
          reviewed_by: context.userId,
          reviewed_at: new Date().toISOString(),
        })
        .eq("id", data.id);
      return { ok: false as const, error: e?.message ?? "Falha ao aplicar a sugestão." };
    }
  });
