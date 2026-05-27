/**
 * ai.functions.ts
 *
 * Server-side functions for dual-AI processing:
 *  1. saveAiKeys       – Admin saves Gemini + Groq API keys to site_settings
 *  2. getAiKeys        – Admin reads masked keys from site_settings
 *  3. extractWithAI    – Background pipeline: Groq (sanitize/resolve) → Gemini (extract MLB ID) → ML public API
 *  4. aiStrategyChat   – Parallel Gemini + Groq chat for the "AI Strategy Chamber"
 */

import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

// ─── Supabase admin client ────────────────────────────────────────────────────

function getAdmin() {
  const url = process.env.SUPABASE_URL!;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY!;
  return createClient<Database>(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

// ─── Helpers ──────────────────────────────────────────────────────────────────

async function requireAdmin(userId: string) {
  const admin = getAdmin();
  const { data } = await admin
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  if (!data) throw new Error("Acesso restrito a administradores");
}

async function loadAiKeys(): Promise<{ geminiKey: string; groqKey: string }> {
  const admin = getAdmin();
  const { data } = await admin
    .from("app_secrets" as any)
    .select("value")
    .eq("key", "ai_keys")
    .maybeSingle();

  const val = ((data as any)?.value as any) ?? {};
  return {
    geminiKey: val.gemini_api_key ?? "",
    groqKey: val.groq_api_key ?? "",
  };
}

function maskKey(key: string): string {
  if (!key || key.length < 8) return key ? "••••••••" : "";
  return key.slice(0, 4) + "••••••••" + key.slice(-4);
}

// ─── MLB resolution helpers ───────────────────────────────────────────────────

function isRealMLBId(id: string): boolean {
  return /^MLB\d{6,15}$/.test((id || "").toUpperCase());
}

function normalizeMLB(value: string | null | undefined): string | null {
  if (!value) return null;
  // Capture only the numeric digits after MLB, ignoring hyphens
  const match = value.match(/MLB-?(\d+)/i);
  return match ? `MLB${match[1]}` : null;
}

/**
 * Groq step: sanitize a raw URL / short link and resolve it.
 * Returns the resolved URL (or the original if Groq fails).
 */
async function groqResolveUrl(rawInput: string, groqKey: string): Promise<string> {
  if (!groqKey) {
    console.warn("[AI] Groq key not set, skipping Groq step");
    return rawInput;
  }

  try {
    const prompt = `You are a URL resolver. Given the following raw input (which may be a shortened URL like meli.la, a tracking URL, or a standard Mercado Livre URL), your task is:
1. If it looks like a shortened URL (meli.la, bit.ly, etc.), return the string "NEEDS_REDIRECT:<original_url>" so the system can follow the redirect.
2. If it already looks like a full Mercado Livre URL or contains an MLB ID, extract and return ONLY the clean product URL in the format: https://produto.mercadolivre.com.br/MLB-XXXXXXXXXX or just the MLB ID like MLB1234567890.
3. If it's another type of URL, return it as-is.
Return ONLY the URL or ID, no explanation.

Input: ${rawInput}`;

    const res = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${groqKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: "llama-3.3-70b-versatile",
        messages: [{ role: "user", content: prompt }],
        max_tokens: 200,
        temperature: 0,
      }),
      signal: AbortSignal.timeout(10000),
    });

    if (!res.ok) {
      const err = await res.text();
      console.error("[AI] Groq API error:", res.status, err);
      return rawInput;
    }

    const json: any = await res.json();
    const content = json.choices?.[0]?.message?.content?.trim() ?? "";
    console.log("[AI] Groq resolved:", content);

    if (content.startsWith("NEEDS_REDIRECT:")) {
      // Follow the redirect server-side — strictly limited to ML hosts to prevent SSRF
      // via prompt injection of the admin-supplied raw input.
      const urlToFollow = content.replace("NEEDS_REDIRECT:", "").trim();
      const ML_HOSTS = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.ar|mercadolibre\.com\.mx|meli\.la|mlstatic\.com)$/i;
      let parsed: URL;
      try {
        parsed = new URL(urlToFollow);
      } catch {
        console.warn("[AI] Groq returned invalid URL, ignoring:", urlToFollow);
        return rawInput;
      }
      if (!(parsed.protocol === "https:" || parsed.protocol === "http:") || !ML_HOSTS.test(parsed.hostname)) {
        console.warn("[AI] Groq redirect target not on ML allowlist, blocking:", parsed.hostname);
        return rawInput;
      }
      try {
        const redirectRes = await fetch(parsed.toString(), {
          method: "GET",
          redirect: "follow",
          headers: {
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
          },
          signal: AbortSignal.timeout(12000),
        });
        const finalUrl = redirectRes.url || parsed.toString();
        // Validate final URL after redirects also stays on allowlist
        try {
          const finalParsed = new URL(finalUrl);
          if (!ML_HOSTS.test(finalParsed.hostname)) {
            console.warn("[AI] Groq redirect resolved off-allowlist, blocking:", finalParsed.hostname);
            return rawInput;
          }
        } catch {
          return rawInput;
        }
        console.log("[AI] Groq redirect resolved to:", finalUrl);
        return finalUrl;
      } catch {
        return rawInput;
      }
    }

    return content || rawInput;
  } catch (e) {
    console.error("[AI] Groq step failed:", e);
    return rawInput;
  }
}

/**
 * Gemini step: extract the clean MLB ID from a resolved URL.
 * Returns the MLB ID string or null.
 */
async function geminiExtractMLBId(resolvedUrl: string, geminiKey: string): Promise<string | null> {
  if (!geminiKey) {
    console.warn("[AI] Gemini key not set, skipping Gemini step");
    return null;
  }

  try {
    const prompt = `Extract the Mercado Livre product ID from this URL. The ID format is "MLB" followed by 8 to 12 digits (e.g., MLB1234567890). Ignore all affiliate tags, tracking parameters, subdomains, and other junk. Return ONLY the MLB ID (e.g., MLB1234567890), nothing else. If you cannot find a valid MLB ID, return the word "NOT_FOUND".

URL: ${resolvedUrl}`;

    const res = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${geminiKey}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ parts: [{ text: prompt }] }],
          generationConfig: { maxOutputTokens: 50, temperature: 0 },
        }),
        signal: AbortSignal.timeout(10000),
      }
    );

    if (!res.ok) {
      const err = await res.text();
      console.error("[AI] Gemini API error:", res.status, err);
      return null;
    }

    const json: any = await res.json();
    const content = json.candidates?.[0]?.content?.parts?.[0]?.text?.trim() ?? "";
    console.log("[AI] Gemini extracted:", content);

    if (content === "NOT_FOUND" || !content) return null;

    const normalized = normalizeMLB(content);
    if (normalized && isRealMLBId(normalized)) {
      return normalized;
    }

    return null;
  } catch (e) {
    console.error("[AI] Gemini step failed:", e);
    return null;
  }
}

/**
 * Fallback: extract MLB ID from URL using regex (no AI needed).
 */
function regexExtractMLBId(url: string): string | null {
  // Try various patterns
  const patterns = [
    /(?:wid=|item_id(?:[:=]))(MLB\d+)/i,
    /\/p\/(MLB\d+)/i,
    /MLB-?(\d+)/i,
  ];

  for (const pattern of patterns) {
    const match = url.match(pattern);
    if (match) {
      const id = match[1] ? `MLB${match[1]}` : match[0];
      const normalized = normalizeMLB(id);
      if (normalized && isRealMLBId(normalized)) return normalized;
    }
  }
  return null;
}

// ─── Exported Server Functions ────────────────────────────────────────────────

/**
 * Save Gemini and Groq API keys to site_settings (admin only).
 */
export const saveAiKeys = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        gemini_api_key: z.string().trim().max(500).optional().default(""),
        groq_api_key: z.string().trim().max(500).optional().default(""),
      })
      .parse(d)
  )
  .handler(async ({ data, context }) => {
    const { userId } = context;
    await requireAdmin(userId);

    const admin = getAdmin();

    // Load existing keys to preserve ones not being updated
    const { data: existing } = await admin
      .from("app_secrets" as any)
      .select("value")
      .eq("key", "ai_keys")
      .maybeSingle();

    const current = ((existing as any)?.value as any) ?? {};

    const newValue = {
      gemini_api_key: data.gemini_api_key !== undefined ? data.gemini_api_key : (current.gemini_api_key ?? ""),
      groq_api_key: data.groq_api_key !== undefined ? data.groq_api_key : (current.groq_api_key ?? ""),
    };

    const { error } = await admin
      .from("app_secrets" as any)
      .upsert({ key: "ai_keys", value: newValue, updated_at: new Date().toISOString() }, { onConflict: "key" });

    if (error) throw new Error("Erro ao salvar chaves: " + error.message);

    return { ok: true, message: "Chaves AI salvas com sucesso!" };
  });

/**
 * Get masked AI keys for display in admin UI (admin only).
 */
export const getAiKeys = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { userId } = context;
    await requireAdmin(userId);

    const { geminiKey, groqKey } = await loadAiKeys();

    return {
      ok: true,
      gemini_key_set: geminiKey.length > 0,
      groq_key_set: groqKey.length > 0,
      gemini_key_masked: maskKey(geminiKey),
      groq_key_masked: maskKey(groqKey),
    };
  });

/**
 * AI-powered ML product extraction pipeline:
 * 1. Groq: sanitize/resolve URL
 * 2. Gemini: extract MLB ID
 * 3. ML public API: fetch product data
 *
 * Falls back to regex extraction if AI steps fail.
 */
export const extractWithAI = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        raw_input: z.string().trim().min(1).max(2048),
      })
      .parse(d)
  )
  .handler(async ({ data, context }) => {
    const { userId } = context;
    await requireAdmin(userId);

    const { geminiKey, groqKey } = await loadAiKeys();
    const rawInput = data.raw_input;

    console.log("[AI Pipeline] Starting for:", rawInput);

    // Step 1: Groq – resolve/sanitize URL
    let resolvedUrl = await groqResolveUrl(rawInput, groqKey);
    console.log("[AI Pipeline] After Groq:", resolvedUrl);

    // Step 2: Gemini – extract MLB ID
    let mlbId = await geminiExtractMLBId(resolvedUrl, geminiKey);
    console.log("[AI Pipeline] After Gemini:", mlbId);

    // Step 3: Fallback to regex if AI failed
    if (!mlbId) {
      mlbId = regexExtractMLBId(resolvedUrl) || regexExtractMLBId(rawInput);
      console.log("[AI Pipeline] After regex fallback:", mlbId);
    }

    if (!mlbId) {
      return {
        ok: false as const,
        error: "Não foi possível extrair o ID do produto Mercado Livre. Verifique o link e tente novamente.",
        pipeline_log: {
          raw_input: rawInput,
          resolved_url: resolvedUrl,
          mlb_id: null,
          ai_used: { groq: !!groqKey, gemini: !!geminiKey },
        },
      };
    }

    // Step 4: Fetch from official ML public API
    try {
      const mlRes = await fetch(`https://api.mercadolibre.com/items/${mlbId}`, {
        headers: {
          Accept: "application/json",
          "User-Agent": "Mozilla/5.0",
        },
        signal: AbortSignal.timeout(12000),
      });

      if (!mlRes.ok) {
        const errBody = await mlRes.text();
        console.error("[AI Pipeline] ML API error:", mlRes.status, errBody);
        return {
          ok: false as const,
          error: `Produto não encontrado na API do Mercado Livre (${mlRes.status}). ID extraído: ${mlbId}`,
          pipeline_log: {
            raw_input: rawInput,
            resolved_url: resolvedUrl,
            mlb_id: mlbId,
            ai_used: { groq: !!groqKey, gemini: !!geminiKey },
          },
        };
      }

      const item: any = await mlRes.json();

      // Map response to product fields
      const images: string[] = (item.pictures ?? [])
        .map((p: any) => (p.url || p.secure_url || "").replace(/-I\.(jpg|jpeg|png|webp)/i, "-O.$1"))
        .filter(Boolean);

      const thumbnail = (item.thumbnail || images[0] || "").replace(/-I\.(jpg|jpeg|png|webp)/i, "-O.$1");

      // Get description
      let description: string | null = null;
      try {
        const descRes = await fetch(`https://api.mercadolibre.com/items/${mlbId}/description`, {
          headers: { Accept: "application/json" },
          signal: AbortSignal.timeout(6000),
        });
        if (descRes.ok) {
          const descData: any = await descRes.json();
          description = descData.plain_text || descData.text || null;
        }
      } catch {
        // Description is optional
      }

      const currentPrice = item.price ?? item.sale_price ?? null;
      const originalPrice = item.original_price ?? null;
      const discountPct =
        originalPrice && currentPrice && originalPrice > currentPrice
          ? Math.round(((originalPrice - currentPrice) / originalPrice) * 100)
          : null;

      return {
        ok: true as const,
        product: {
          title: item.title ?? null,
          description: description?.slice(0, 2000) ?? null,
          image_url: thumbnail,
          images: images.slice(0, 20),
          price: currentPrice != null ? Number(currentPrice) : null,
          old_price: originalPrice != null ? Number(originalPrice) : null,
          discount_percentage: discountPct,
          currency: item.currency_id ?? "BRL",
          free_shipping: item.shipping?.free_shipping ?? false,
          source_url: item.permalink ?? `https://produto.mercadolivre.com.br/${mlbId}`,
          original_affiliate_url: rawInput,
          store: "Mercado Livre",
          mlb_id: mlbId,
        },
        pipeline_log: {
          raw_input: rawInput,
          resolved_url: resolvedUrl,
          mlb_id: mlbId,
          ai_used: { groq: !!groqKey, gemini: !!geminiKey },
        },
      };
    } catch (e: any) {
      console.error("[AI Pipeline] ML API fetch failed:", e);
      return {
        ok: false as const,
        error: "Erro ao buscar produto na API do Mercado Livre: " + (e?.message || "Erro desconhecido"),
        pipeline_log: {
          raw_input: rawInput,
          resolved_url: resolvedUrl,
          mlb_id: mlbId,
          ai_used: { groq: !!groqKey, gemini: !!geminiKey },
        },
      };
    }
  });

/**
 * AI Strategy Chamber: send a message to both Gemini and Groq simultaneously.
 * Returns both responses for side-by-side display.
 */
export const aiStrategyChat = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        message: z.string().trim().min(1).max(4000),
        history: z
          .array(
            z.object({
              role: z.enum(["user", "gemini", "groq"]),
              content: z.string(),
            })
          )
          .max(20)
          .optional()
          .default([]),
      })
      .parse(d)
  )
  .handler(async ({ data, context }) => {
    const { userId } = context;
    await requireAdmin(userId);

    const { geminiKey, groqKey } = await loadAiKeys();

    if (!geminiKey && !groqKey) {
      return {
        ok: false as const,
        error: "Nenhuma chave de API configurada. Configure as chaves Gemini e Groq nas Configurações.",
      };
    }

    const SYSTEM_PROMPT = `You are part of a unified AI advisory board working directly for Stark (the admin). Read the user message, collaborate conceptually, debate pros/cons if necessary, agree on the best approach, and present a coordinated plan or response to Stark. Be direct, strategic, and actionable. Respond in the same language as the user's message (Portuguese if they write in Portuguese).`;

    // Build conversation history for context
    const historyText = (data.history ?? [])
      .slice(-10)
      .map((h) => `[${h.role === "user" ? "Stark" : h.role === "gemini" ? "Gemini" : "Groq"}]: ${h.content}`)
      .join("\n");

    const fullUserMessage = historyText
      ? `Previous conversation:\n${historyText}\n\nStark's new message: ${data.message}`
      : data.message;

    // Run both API calls in parallel
    const [geminiResult, groqResult] = await Promise.allSettled([
      // Gemini call
      (async () => {
        if (!geminiKey) return { ok: false, error: "Chave Gemini não configurada", content: "" };
        const res = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${geminiKey}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
              contents: [{ role: "user", parts: [{ text: fullUserMessage }] }],
              generationConfig: { maxOutputTokens: 1500, temperature: 0.7 },
            }),
            signal: AbortSignal.timeout(25000),
          }
        );
        if (!res.ok) {
          const err = await res.text();
          let userMsg = "Erro na API do Gemini";
          try {
            const parsed = JSON.parse(err);
            if (parsed.error?.message) userMsg = parsed.error.message;
          } catch {}
          return { ok: false, error: userMsg, content: "" };
        }
        const json: any = await res.json();
        const content = json.candidates?.[0]?.content?.parts?.[0]?.text?.trim() ?? "";
        return { ok: true, content, error: null };
      })(),

      // Groq call
      (async () => {
        if (!groqKey) return { ok: false, error: "Chave Groq não configurada", content: "" };
        const res = await fetch("https://api.groq.com/openai/v1/chat/completions", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${groqKey}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            model: "llama-3.3-70b-versatile",
            messages: [
              { role: "system", content: SYSTEM_PROMPT },
              { role: "user", content: fullUserMessage },
            ],
            max_tokens: 1500,
            temperature: 0.7,
          }),
          signal: AbortSignal.timeout(25000),
        });
        if (!res.ok) {
          const err = await res.text();
          let userMsg = "Erro na API do Groq";
          try {
            const parsed = JSON.parse(err);
            if (parsed.error?.message) userMsg = parsed.error.message;
          } catch {}
          return { ok: false, error: userMsg, content: "" };
        }
        const json: any = await res.json();
        const content = json.choices?.[0]?.message?.content?.trim() ?? "";
        return { ok: true, content, error: null };
      })(),
    ]);

    const gemini =
      geminiResult.status === "fulfilled"
        ? geminiResult.value
        : { ok: false, error: "Timeout ou erro de rede no Gemini", content: "" };

    const groq =
      groqResult.status === "fulfilled"
        ? groqResult.value
        : { ok: false, error: "Timeout ou erro de rede no Groq", content: "" };

    return {
      ok: true as const,
      gemini,
      groq,
    };
  });
