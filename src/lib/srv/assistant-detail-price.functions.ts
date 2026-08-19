import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { assistantFetchProductDetail as baseAssistantFetchProductDetail } from "@/lib/srv/assistant.functions";

function positive(value: unknown): number {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? n : 0;
}

/**
 * Mantém o preço válido que veio da busca quando o endpoint de detalhe do
 * Mercado Livre responde com price=0 para um produto de catálogo.
 *
 * A seleção já salva o preço da busca em vip_pending_publications. Lemos esse
 * valor antes de carregar o detalhe, porque a função base pode receber um
 * snapshot sem preço. Se isso acontecer, restauramos o preço anterior tanto na
 * resposta para a UI quanto no pending/snapshot usado na publicação.
 */
export const assistantFetchProductDetail = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      productId: z.string().trim().min(3).max(64),
      pendingId: z.string().uuid().optional(),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    let preservedPrice = 0;

    if (data.pendingId) {
      const { data: pending } = await context.supabase
        .from("vip_pending_publications" as any)
        .select("price")
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId)
        .maybeSingle();

      preservedPrice = positive((pending as any)?.price);
    }

    const detail: any = await baseAssistantFetchProductDetail({ data });
    if (!detail?.ok) return detail;

    const detailPrice = positive(detail.price);
    if (detailPrice > 0 || preservedPrice <= 0) return detail;

    const merged = {
      ...detail,
      price: preservedPrice,
    };

    if (data.pendingId) {
      // A função base pode ter acabado de gravar price=0. Restauramos o preço
      // válido e o snapshot já corrigido, sem tocar nos demais dados do produto.
      await context.supabase
        .from("vip_pending_publications" as any)
        .update({
          price: preservedPrice,
          product_snapshot: merged as any,
        } as any)
        .eq("id", data.pendingId)
        .eq("user_id", context.userId)
        .eq("ml_product_id", data.productId);
    }

    return merged;
  });
