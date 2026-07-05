import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";
import { sendFcmToTokens } from "@/lib/srv/fcm.server";

const saveFcmTokenSchema = z.object({
  token: z.string().min(20).max(4096),
});

function getAdmin() {
  const SUPABASE_URL = process.env.SUPABASE_URL!;
  const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
  if (!SUPABASE_URL || !SERVICE_KEY) {
    throw new Error("Backend sem configuração para push.");
  }
  return createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export const saveFcmToken = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => saveFcmTokenSchema.parse(input))
  .handler(async ({ data, context }) => {
    const admin = getAdmin();

    // Keep profiles.fcm_token for backwards compatibility (single most-recent device).
    const { error: profErr } = await admin
      .from("profiles")
      .update({ fcm_token: data.token, updated_at: new Date().toISOString() })
      .eq("id", context.userId);
    if (profErr) throw new Error(`Não foi possível salvar o token push: ${profErr.message}`);

    // Multi-device support: upsert into user_push_tokens.
    const { error: tokenErr } = await admin
      .from("user_push_tokens")
      .upsert(
        {
          user_id: context.userId,
          token: data.token,
          platform: "web",
          updated_at: new Date().toISOString(),
        },
        { onConflict: "token" },
      );
    if (tokenErr) console.warn("[fcm] user_push_tokens upsert failed:", tokenErr.message);

    return { ok: true };
  });

/**
 * Envia um push real (via FCM HTTP v1) para o próprio usuário logado.
 * Permite confirmar que a entrega funciona com o app em segundo plano / Android.
 */
export const sendTestPushToSelf = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const admin = getAdmin();

    const { data: prof, error } = await admin
      .from("profiles")
      .select("fcm_token")
      .eq("id", context.userId)
      .maybeSingle();

    if (error) throw new Error(error.message);
    const token = prof?.fcm_token;
    if (!token) {
      return { ok: false, reason: "no-token" as const };
    }

    const res = await sendFcmToTokens([token], {
      title: "🔔 Notificações ativadas",
      body: "Tudo certo! Você receberá ofertas, novidades e quedas de preço — mesmo com o app fechado.",
      link: "/",
      type: "admin",
    });
    return { ok: true, ...res };
  });
