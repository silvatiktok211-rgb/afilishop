import { createFileRoute } from "@tanstack/react-router";
import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";

// Public cron endpoint — called every 5h by pg_cron to keep tokens fresh.
// Safe to be public: no parameters, no PII returned, only refreshes existing tokens.
export const Route = createFileRoute("/api/public/hooks/ml-refresh")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        // Shared-secret auth for cron caller
        const expected = process.env.CRON_SECRET;
        const provided = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "")
          ?? request.headers.get("x-cron-secret");
        if (!expected || !provided || provided !== expected) {
          return new Response("Unauthorized", { status: 401 });
        }
        try {
          const db = createClient<Database>(
            process.env.SUPABASE_URL!,
            process.env.SUPABASE_SERVICE_ROLE_KEY!,
            { auth: { persistSession: false, autoRefreshToken: false } }
          );

          const { data: row } = await db.from("ml_integration").select("*").limit(1).maybeSingle();
          if (!row || !(row as any).refresh_token) {
            return Response.json({ ok: false, skipped: true, reason: "no_refresh_token" });
          }

          const r = await fetch("https://api.mercadolibre.com/oauth/token", {
            method: "POST",
            headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
            body: new URLSearchParams({
              grant_type: "refresh_token",
              client_id: process.env.ML_CLIENT_ID!,
              client_secret: process.env.ML_CLIENT_SECRET!,
              refresh_token: (row as any).refresh_token,
            }),
          });
          const data: any = await r.json().catch(() => ({}));

          if (!r.ok) {
            await db
              .from("ml_integration")
              .update({
                status: "expired",
                last_error: data?.message || data?.error_description || "Refresh failed",
              })
              .eq("id", (row as any).id);
            return Response.json({ ok: false, error: "refresh_failed" }, { status: 200 });
          }

          const expires_at = new Date(Date.now() + (data.expires_in - 60) * 1000).toISOString();
          await db
            .from("ml_integration")
            .update({
              access_token: data.access_token,
              refresh_token: data.refresh_token,
              expires_at,
              status: "connected",
              last_error: null,
            })
            .eq("id", (row as any).id);

          return Response.json({ ok: true });
        } catch (e: any) {
          return Response.json({ ok: false, error: "internal" }, { status: 500 });
        }
      },
    },
  },
});
