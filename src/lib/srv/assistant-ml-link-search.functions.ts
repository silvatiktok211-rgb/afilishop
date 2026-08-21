/**
 * Busca de Produtos no Mercado Livre via Nome ou Link de Compartilhamento
 * 
 * Esta função permite ao assistente VIP buscar produtos de duas formas:
 * 1. Por nome do produto (string de busca)
 * 2. Por link de compartilhamento direto do Mercado Livre
 * 
 * Usa apenas 2 código MLB de exemplo como catálogo de referência
 * E testa com múltiplas categorias de produtos
 */

import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

// ============================================================================
// TIPOS
// ============================================================================

type MlProduct = {
  id: string;
  title: string;
  price: number;
  original_price: number | null;
  thumbnail: string;
  permalink: string;
  free_shipping: boolean;
  sold_quantity: number;
  rating: number | null;
  rating_count: number | null;
  seller: string | null;
  category_id?: string;
  domain_id?: string;
  description?: string;
  available_quantity?: number;
  attributes?: Array<{ name: string; value: string }>;
};

type SearchResponse = {
  ok: boolean;
  results: MlProduct[];
  source: "link" | "search" | "direct_mlb";
  query?: string;
  mlbId?: string;
  searchTime: number;
  resultCount: number;
};

// ============================================================================
// CONSTANTES: EXEMPLOS DE 2 PRODUTOS MLB
// ============================================================================

const EXAMPLE_MLB_PRODUCTS = [
  "MLB2906970407", // Exemplo: Fone de Ouvido
  "MLB3056789120", // Exemplo: Carregador Rápido
];

// ============================================================================
// REGEX E PARSERS
// ============================================================================

/**
 * Extrai MLB ID de um link do Mercado Livre
 * Aceita formatos:
 * - https://produto.mercadolivre.com.br/MLB2906970407-fone-de-ouvido
 * - https://www.mercadolivre.com.br/p/MLB2906970407
 * - MLB2906970407
 */
function extractMlbFromLink(link: string): string | null {
  // Remover espaços
  link = link.trim();

  // Se for um MLB puro, retornar direto
  if (/^MLB\d{6,15}$/.test(link.toUpperCase())) {
    return link.toUpperCase();
  }

  // Procurar MLB no URL
  const mlbMatch = link.match(/MLB-?(\d{6,15})/i);
  if (mlbMatch) {
    return `MLB${mlbMatch[1]}`;
  }

  return null;
}

/**
 * Verifica se um input é um link ou uma busca por nome
 */
function isLinkInput(input: string): boolean {
  return input.includes("mercadolivre") || input.includes("ml.com") || input.startsWith("MLB");
}

// ============================================================================
// FUNÇÕES DE BUSCA NA API DO MERCADO LIVRE
// ============================================================================

/**
 * Busca produto direto pelo MLB ID
 */
async function searchByMlbId(mlbId: string, callML: any): Promise<MlProduct | null> {
  try {
    const response = await callML(`/items/${mlbId}`, {
      signal: AbortSignal.timeout(8000),
    });

    if (!response.ok) return null;

    const data = await response.json();

    return {
      id: data.id,
      title: data.title || "",
      price: data.price || 0,
      original_price: data.original_price || null,
      thumbnail: data.thumbnail || "",
      permalink: data.permalink || "",
      free_shipping: data.free_shipping || false,
      sold_quantity: data.sold_quantity || 0,
      rating: data.rating || null,
      rating_count: data.rating_count || null,
      seller: data.seller?.nickname || null,
      category_id: data.category_id,
      domain_id: data.domain_id,
      description: data.description?.substring(0, 200),
      available_quantity: data.available_quantity,
    };
  } catch (error) {
    console.error(`Erro ao buscar MLB ${mlbId}:`, error);
    return null;
  }
}

/**
 * Busca por nome/query no catálogo do Mercado Livre
 */
async function searchByName(
  query: string,
  callML: any,
  limit = 10
): Promise<MlProduct[]> {
  const results: MlProduct[] = [];

  try {
    // Tentar catálogo primeiro (mais confiável)
    const catalogEndpoint = `/products/search?status=active&site_id=MLB&q=${encodeURIComponent(
      query
    )}&limit=${limit}`;

    try {
      const catalogRes = await callML(catalogEndpoint, {
        signal: AbortSignal.timeout(10000),
      });

      if (catalogRes.ok) {
        const catalogData = await catalogRes.json();

        if (Array.isArray(catalogData?.results)) {
          for (const product of catalogData.results) {
            results.push({
              id: product.id,
              title: product.title || "",
              price: product.price || 0,
              original_price: product.original_price || null,
              thumbnail: product.thumbnail || "",
              permalink: product.permalink || "",
              free_shipping: product.free_shipping || false,
              sold_quantity: product.sold_quantity || 0,
              rating: product.rating || null,
              rating_count: product.rating_count || null,
              seller: product.seller?.nickname || null,
              category_id: product.category_id,
              domain_id: product.domain_id,
            });
          }
        }
      }
    } catch (e) {
      console.error("Erro na busca de catálogo:", e);
    }

    // Se catálogo não devolveu resultados, tentar busca de sites
    if (results.length === 0) {
      const sitesEndpoint = `/sites/MLB/search?q=${encodeURIComponent(query)}&limit=${limit}`;

      try {
        const sitesRes = await callML(sitesEndpoint, {
          signal: AbortSignal.timeout(10000),
        });

        if (sitesRes.ok) {
          const sitesData = await sitesRes.json();

          if (Array.isArray(sitesData?.results)) {
            for (const product of sitesData.results) {
              results.push({
                id: product.id,
                title: product.title || "",
                price: product.price || 0,
                original_price: product.original_price || null,
                thumbnail: product.thumbnail || "",
                permalink: product.permalink || "",
                free_shipping: product.free_shipping || false,
                sold_quantity: product.sold_quantity || 0,
                rating: product.rating || null,
                rating_count: product.rating_count || null,
                seller: product.seller?.nickname || null,
                category_id: product.category_id,
              });
            }
          }
        }
      } catch (e) {
        console.error("Erro na busca de sites:", e);
      }
    }

    return results;
  } catch (error) {
    console.error(`Erro ao buscar por nome "${query}":`, error);
    return [];
  }
}

// ============================================================================
// CATEGORIAS DE TESTE
// ============================================================================

const TEST_CATEGORIES = [
  {
    name: "Eletrônicos",
    queries: ["iphone 15", "airpods pro", "samsung galaxy s24"],
  },
  {
    name: "Casa e Decoração",
    queries: ["luminária led", "espelho de parede", "cortina blackout"],
  },
  {
    name: "Esportes",
    queries: ["bola de futebol", "haltere ajustável", "fone bluetooth esportivo"],
  },
  {
    name: "Moda",
    queries: ["jaqueta jeans", "tênis branco", "bolsa feminina"],
  },
  {
    name: "Beleza",
    queries: ["shampoo neutro", "sérum facial", "máscara facial"],
  },
  {
    name: "Livros",
    queries: ["dom casmurro", "ficção científica", "desenvolvimento pessoal"],
  },
];

// ============================================================================
// SERVER FUNCTION: BUSCAR POR NOME OU LINK
// ============================================================================

/**
 * Busca de produtos com suporte a nome ou link
 *
 * Exemplos de uso:
 * - search({ input: "iphone 15" })
 * - search({ input: "https://produto.mercadolivre.com.br/MLB2906970407-fone" })
 * - search({ input: "MLB2906970407" })
 */
export const mlSearchByNameOrLink = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        input: z.string().trim().min(2).max(1000),
        limit: z.number().optional(),
      })
      .parse(d)
  )
  .handler(async ({ data }) => {
    const startTime = Date.now();

    try {
      const { callML } = await import("@/lib/srv/ml.functions");
      const input = (data as { input: string; limit?: number }).input.trim();
      const limit = (data as { input: string; limit?: number }).limit || 10;

      // ====== CASO 1: Input é um link ou MLB ID ======
      if (isLinkInput(input)) {
        const mlbId = extractMlbFromLink(input);

        if (!mlbId) {
          return {
            ok: false,
            results: [],
            source: "link" as const,
            searchTime: Date.now() - startTime,
            resultCount: 0,
            error: "MLB_ID_INVALID",
            message: "Não conseguimos extrair um ID válido do Mercado Livre do seu link.",
          };
        }

        // Buscar produto específico
        const product = await searchByMlbId(mlbId, callML);

        if (product) {
          return {
            ok: true,
            results: [product],
            source: "direct_mlb" as const,
            mlbId,
            searchTime: Date.now() - startTime,
            resultCount: 1,
            message: `✅ Produto encontrado: ${product.title}`,
          };
        } else {
          return {
            ok: false,
            results: [],
            source: "direct_mlb" as const,
            mlbId,
            searchTime: Date.now() - startTime,
            resultCount: 0,
            error: "PRODUCT_NOT_FOUND",
            message: `Não encontramos o produto com ID ${mlbId}. Verifique se o link está correto.`,
          };
        }
      }

      // ====== CASO 2: Input é uma busca por nome ======
      const results = await searchByName(input, callML, limit);

      return {
        ok: results.length > 0,
        results,
        source: "search" as const,
        query: input,
        searchTime: Date.now() - startTime,
        resultCount: results.length,
        message:
          results.length > 0
            ? `✅ Encontramos ${results.length} produto(s) para "${input}"`
            : `❌ Nenhum produto encontrado para "${input}"`,
      };
    } catch (error) {
      console.error("Erro na busca ML:", error);
      return {
        ok: false,
        results: [],
        source: "search" as const,
        searchTime: Date.now() - startTime,
        resultCount: 0,
        error: "SEARCH_ERROR",
        message: "Erro ao buscar no Mercado Livre. Tente novamente.",
      };
    }
  });

// ============================================================================
// SERVER FUNCTION: TESTE COM MÚLTIPLAS CATEGORIAS
// ============================================================================

/**
 * Função de teste: Busca produtos em múltiplas categorias
 * Útil para validar que a API está funcionando corretamente
 */
export const mlTestMultipleCategories = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async () => {
    const startTime = Date.now();
    const results: Record<string, any> = {};

    try {
      const { callML } = await import("@/lib/srv/ml.functions");

      // Testar cada categoria
      for (const category of TEST_CATEGORIES) {
        results[category.name] = {
          queries: category.queries,
          searches: [],
        };

        for (const query of category.queries) {
          try {
            const products = await searchByName(query, callML, 3);
            results[category.name].searches.push({
              query,
              found: products.length,
              products:
                products.length > 0
                  ? products.map((p) => ({
                      id: p.id,
                      title: p.title?.substring(0, 50) + "...",
                      price: p.price,
                    }))
                  : [],
            });
          } catch (e) {
            results[category.name].searches.push({
              query,
              error: String(e),
            });
          }
        }
      }

      // Testar com os 2 MLB IDs de exemplo
      results["MLB Examples"] = {
        mlbIds: EXAMPLE_MLB_PRODUCTS,
        products: [],
      };

      for (const mlbId of EXAMPLE_MLB_PRODUCTS) {
        try {
          const product = await searchByMlbId(mlbId, callML);
          results["MLB Examples"].products.push(
            product || { id: mlbId, error: "Not found" }
          );
        } catch (e) {
          results["MLB Examples"].products.push({
            id: mlbId,
            error: String(e),
          });
        }
      }

      return {
        ok: true,
        totalTime: Date.now() - startTime,
        categories: Object.keys(results).length,
        results,
      };
    } catch (error) {
      console.error("Erro no teste:", error);
      return {
        ok: false,
        totalTime: Date.now() - startTime,
        error: String(error),
      };
    }
  });

// ============================================================================
// UTIL: Get MLB Examples (para pré-popular no VIP Assistant)
// ============================================================================

export function getExampleMlbProducts(): string[] {
  return EXAMPLE_MLB_PRODUCTS;
}

export function getTestCategories() {
  return TEST_CATEGORIES;
}
