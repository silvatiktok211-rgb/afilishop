import { createFileRoute } from "@tanstack/react-router";
import { createClient } from "@supabase/supabase-js";
import { timingSafeEqual } from "crypto";

function secretsMatch(provided: string | null, expected: string | undefined) {
  if (!provided || !expected) return false;
  const providedBytes = Buffer.from(provided);
  const expectedBytes = Buffer.from(expected);
  return providedBytes.length === expectedBytes.length
    && timingSafeEqual(providedBytes, expectedBytes);
}

/**
 * Expira assinaturas vencidas (rebaixa para o plano gratuito, sem apagar
 * produtos). Deve ser chamado por um agendador com o header x-cron-secret.
 */
export const Route = createFileRoute("/api/public/hooks/expire-subscriptions")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const secret = request.headers.get("x-cron-secret");
        if (!secretsMatch(secret, process.env["CRON_SECRET"])) {
          return new Response("Unauthorized", { status: 401 });
        }
        const admin = createClient(
          process.env["SUPABASE_URL"]!,
          process.env["SUPABASE_SERVICE_ROLE_KEY"]!,
          { auth: { persistSession: false, autoRefreshToken: false } },
        );
        const { data, error } = await admin.rpc("expire_subscriptions" as any);
        if (error) {
          console.error("[expire-subscriptions] database operation failed");
          return new Response(JSON.stringify({ error: "subscription_expiry_failed" }), {
            status: 500,
            headers: { "Content-Type": "application/json" },
          });
        }
        return new Response(JSON.stringify({ ok: true, expired: data ?? 0 }), {
          headers: { "Content-Type": "application/json" },
        });
      },
    },
  },
});
