import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

/**
 * Salva a seleção temporária do Assistente VIP usando o client autenticado.
 * A tabela vip_pending_publications já possui RLS que limita todas as operações
 * ao próprio auth.uid(), portanto esta operação não precisa de service role.
 */
export const assistantSelectProduct = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        productId: z.string().trim().min(3).max(64),
        permalink: z.string().trim().max(2048).optional(),
        title: z.string().trim().max(500).optional(),
        thumbnail: z.string().trim().max(2048).optional(),
        price: z.number().nonnegative().optional(),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    const db = context.supabase;

    const { error: cleanupError } = await db
      .from("vip_pending_publications" as any)
      .delete()
      .eq("user_id", context.userId);
    if (cleanupError) throw new Error(cleanupError.message);

    const { data: row, error } = await db
      .from("vip_pending_publications" as any)
      .insert({
        user_id: context.userId,
        ml_product_id: data.productId,
        permalink: data.permalink ?? null,
        title: data.title ?? null,
        thumbnail: data.thumbnail ?? null,
        price: data.price ?? null,
      })
      .select("id")
      .single();

    if (error) throw new Error(error.message);
    return { ok: true as const, pendingId: (row as any).id as string };
  });
