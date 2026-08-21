import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantGetUsage } from "@/lib/srv/assistant.functions";
import { assistantSearch as previousAssistantSearch } from "@/lib/srv/assistant-search-v3.functions";
import { callML, parseMLUrl } from "@/lib/srv/ml.functions";

function normalizeMLB(value: unknown): string {
  const raw = String(value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
  return raw.match(/MLB\d{6,15}/)?.[0] || "";
}

function isMercadoLivreHost(hostname: string): boolean {
  return /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.[a-z]{2,3}|meli\.la)$/i.test(hostname);
}

function isDirectMercadoLivreInput(value: string): boolean {
  const input = value.trim();
  if (/^(?:MLB-?\d{6,15}|MLBU\d{6,18}|\d{6,15})$/i.test(input)) return true;
  if (!/^https?:\/\//i.test(input)) return false;
  try {
    return isMercadoLivreHost(new URL(input).hostname);
  } catch {
    return false;
  }
}

function looksLikePermissionDenied(status: number, body: string): boolean {
  if (status !== 403) return false;
  const text = body.toLowerCase();
  return (
    text.includes("access_denied") ||
    text.includes("policyagent") ||
    text.includes("pa_unauthorized_result_from_policies") ||
    text.includes("forbidden") ||
    text.includes("unauthorized")
  );
}

async function getUsageSafely() {
  try {
    return await assistantGetUsage();
  } catch {
    return undefined;
  }
}

/**
 * Busca VIP V4
 *
 * Corrige um caso importante dos links compartilhados do Mercado Livre:
 * um item pode continuar público/comprável no site e, ainda assim, a API
 * responder 403 por falta da permissão funcional "Publicação e sincronização".
 * Isso NÃO é 404 e não significa que o anúncio deixou de existir.
 *
 * A V4 faz um probe curto no item antes do importador legado. Se o Mercado Livre
 * negar o recurso por PolicyAgent/access_denied, devolvemos um erro semântico
 * próprio e nunca mascaramos o problema como "anúncio não encontrado".
 * Texto normal e MLBU continuam seguindo o fluxo V3/V2 existente.
 */
export const assistantSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) =>
    z
      .object({
        query: z.string().trim().min(2).max(2048),
        expand: z.boolean().optional(),
      })
      .parse(data),
  )
  .handler(async ({ data }) => {
    if (!isDirectMercadoLivreInput(data.query)) {
      return previousAssistantSearch({ data });
    }

    const parsed = parseMLUrl(data.query);
    const isCatalogPath = /^https?:\/\//i.test(data.query) && /\/p\/MLB-?\d{6,15}/i.test(data.query);
    const itemId = normalizeMLB(
      parsed.itemId || (!isCatalogPath ? parsed.mlb || data.query : ""),
    );

    // MLBU puro não possui item_id até resolvermos o User Product. Deixe a V3
    // fazer a ponte MLBU -> seller -> items/search -> MLB.
    const isBareMlbu = /^MLBU\d{6,18}$/i.test(data.query.trim());
    if (!itemId || isBareMlbu) {
      return previousAssistantSearch({ data });
    }

    try {
      const response = await callML(`/items/${itemId}`, {
        signal: AbortSignal.timeout(8000),
      });

      if (!response.ok) {
        const body = await response.text().catch(() => "");
        if (looksLikePermissionDenied(response.status, body)) {
          const fallback: any = await previousAssistantSearch({ data }).catch(() => null);
          if (Array.isArray(fallback?.results) && fallback.results.length > 0) return fallback;
          const usage = await getUsageSafely();
          return {
            ok: true as const,
            results: [],
            usage,
            directLink: true,
            error: "ml_permission_required" as const,
            permission: "publication_sync_read" as const,
            itemId,
            message:
              "O link está válido e o anúncio pode continuar à venda, mas a API do Mercado Livre bloqueou a leitura desse item para a integração da AfiliShop (403). O administrador precisa habilitar a permissão ‘Publicação e sincronização’ com acesso de leitura no DevCenter e reconectar o Mercado Livre. Depois disso, cole este mesmo link novamente.",
          };
        }

        // Se for um erro realmente diferente (404, 5xx etc.), a V3 mantém os
        // fallbacks já existentes de MLB, MLBU e catálogo.
        return previousAssistantSearch({ data });
      }
    } catch {
      // Falha de rede no probe não deve bloquear os fallbacks existentes.
      return previousAssistantSearch({ data });
    }

    return previousAssistantSearch({ data });
  });
