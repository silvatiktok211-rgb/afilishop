import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";
import { sendFcmToTokens } from "@/lib/srv/fcm.server";

const saveFcmTokenSchema = z.object({
  token: z.string().trim().min(20).max(4096),
  platform: z.enum(["web", "android", "ios"]).default("web"),
  userAgent: z.string().max(512).optional(),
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
    const token = data.token.trim();
    const now = new Date().toISOString();

    // A canonical token can belong to only one current user. If the same device
    // changes accounts, the upsert transfers ownership instead of leaving a stale
    // copy that could receive another user's notification.
    const { error: tokenErr } = await admin
      .from("user_push_tokens")
      .upsert(
        {
          user_id: context.userId,
          token,
          platform: data.platform,
          user_agent: data.userAgent?.trim() || null,
          updated_at: now,
        },
        { onConflict: "token" },
      );
    if (tokenErr) {
      throw new Error(`Não foi possível salvar o token push: ${tokenErr.message}`);
    }

    // Remove a mesma credencial do campo legado de qualquer outra conta. Esse
    // campo fica apenas como fallback temporário durante a migração.
    await admin
      .from("profiles")
      .update({ fcm_token: null })
      .eq("fcm_token", token)
      .neq("id", context.userId);

    // Mantém o perfil atual sincronizado apenas por compatibilidade com código
    // legado; novos envios usam user_push_tokens como fonte oficial.
    const { error: profileError } = await admin
      .from("profiles")
      .update({ fcm_token: token, updated_at: now })
      .eq("id", context.userId);
    if (profileError) {
      console.warn("[fcm] legacy profile token sync failed:", profileError.message);
    }

    return { ok: true, platform: data.platform };
  });

/**
 * Envia um push real para todos os dispositivos ativos do próprio usuário.
 * Isso valida o mesmo caminho multi-device usado em produção.
 */
export const sendTestPushToSelf = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const admin = getAdmin();

    const { data: rows, error } = await admin
      .from("user_push_tokens")
      .select("token")
      .eq("user_id", context.userId);
    if (error) throw new Error(error.message);

    const tokens = Array.from(
      new Set(
        (rows ?? [])
          .map((row) => row.token?.trim())
          .filter((token): token is string => !!token && token.length > 10),
      ),
    );

    if (tokens.length === 0) {
      return { ok: false, reason: "no-token" as const };
    }

    const result = await sendFcmToTokens(tokens, {
      title: "🔔 Notificações ativadas",
      body: "Tudo certo! Você receberá ofertas, novidades e quedas de preço — mesmo com o app fechado.",
      link: "/",
      type: "admin",
    });

    return { ok: true, devices: tokens.length, ...result };
  });
