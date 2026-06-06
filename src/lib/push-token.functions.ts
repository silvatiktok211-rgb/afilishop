import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

const saveFcmTokenSchema = z.object({
  token: z.string().min(20).max(4096),
});

export const saveFcmToken = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => saveFcmTokenSchema.parse(input))
  .handler(async ({ data, context }) => {
    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;

    if (!SUPABASE_URL || !SERVICE_KEY) {
      throw new Error("Backend sem configuração para salvar o token push.");
    }

    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { data: updated, error } = await admin
      .from("profiles")
      .update({ fcm_token: data.token, updated_at: new Date().toISOString() })
      .eq("id", context.userId)
      .select("id")
      .maybeSingle();

    if (error) throw new Error(`Não foi possível salvar o token push: ${error.message}`);
    if (!updated) throw new Error("Perfil do usuário não encontrado para salvar o token push.");

    return { ok: true };
  });