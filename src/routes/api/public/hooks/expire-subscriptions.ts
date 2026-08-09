import { createFileRoute } from "@tanstack/react-router";
import { createClient } from "@supabase/supabase-js";

/**
 * Expira assinaturas vencidas (rebaixa para o plano gratuito, sem apagar
 * produtos). Deve ser chamado por um agendador com o header x-cron-secret.
 */
export const Route = createFileRoute("/api/public/hooks/expire-subscriptions")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const secret = request.headers.get("x-cron-secret");
        if (!secret || secret !== process.env["CRON_SECRET"]) {
          return new Response("Unauthorized", { status: 401 });
        }
        const admin = createClient(
          process.env["SUPABASE_URL"]!,
          process.env["SUPABASE_SERVICE_ROLE_KEY"]!,
          { auth: { persistSession: false, autoRefreshToken: false } },
        );
        const { data, error } = await admin.rpc("expire_subscriptions" as any);
        if (error) {
          return new Response(JSON.stringify({ error: error.message }), {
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
