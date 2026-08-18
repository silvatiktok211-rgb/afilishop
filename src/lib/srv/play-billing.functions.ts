import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { activatePlayBillingForUser } from "@/lib/srv/play-billing-core";

const inputSchema = z.object({
  sku: z.string().min(1).max(64),
  purchaseToken: z.string().min(1).max(4096),
});

/**
 * Ativa uma assinatura somente após a Android Publisher API confirmar o token,
 * o SKU e o período de acesso. As credenciais de serviço ficam no servidor.
 */
export const activatePlayBillingPurchase = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => inputSchema.parse(input))
  .handler(async ({ data, context }) => activatePlayBillingForUser(context.userId, data.sku, data.purchaseToken));
