import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

const payloadSchema = z.object({
  query: z.string().trim().min(2).max(250),
  expand: z.boolean().optional().default(false),
});

export const Route = createFileRoute("/api/mobile/vip/search")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        const accessToken = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
        if (!accessToken) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
        if (!url || !key) {
          return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });
        }

        const supabase = createClient(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
        });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }
        const parsed = payloadSchema.safeParse(raw);
        if (!parsed.success) {
          return Response.json({ ok: false, error: "invalid_query", message: "Informe uma busca válida." }, { status: 400 });
        }

        try {
          const { assistantSearch } = await import("@/lib/srv/assistant-search-price.functions");
          const result = await assistantSearch({ data: parsed.data });
          return Response.json(result, {
            headers: {
              "Cache-Control": "no-store",
              "X-Content-Type-Options": "nosniff",
            },
          });
        } catch {
          return Response.json(
            { ok: false, error: "vip_search_failed", message: "A busca VIP está temporariamente indisponível." },
            {
              status: 500,
              headers: {
                "Cache-Control": "no-store",
                "X-Content-Type-Options": "nosniff",
              },
            },
          );
        }
      },
    },
  },
});
