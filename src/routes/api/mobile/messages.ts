import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

const inputSchema = z.object({
  conversationId: z.string().uuid(),
  content: z.string().trim().min(1).max(4000),
  requestId: z.string().uuid().optional(),
  replyToId: z.string().uuid().nullable().optional(),
});

/** Android message sending with the same pre-delivery moderation used by the site. */
export const Route = createFileRoute("/api/mobile/messages")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "") ?? "";
        if (!token) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        const url = process.env["SUPABASE_URL"];
        const key = process.env["SUPABASE_PUBLISHABLE_KEY"] || process.env["SUPABASE_ANON_KEY"];
        if (!url || !key) return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });

        let raw: unknown;
        try { raw = await request.json(); } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400 }); }
        const parsed = inputSchema.safeParse(raw);
        if (!parsed.success) return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });

        const userDb = createClient(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
          global: { headers: { Authorization: `Bearer ${token}` } },
        });
        const { data: authData, error: authError } = await userDb.auth.getUser(token);
        if (authError || !authData.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });

        try {
          const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
          const { sendModeratedMessage } = await import("@/lib/srv/ai-moderation.server");
          const result = await sendModeratedMessage({
            userDb,
            db: supabaseAdmin,
            userId: authData.user.id,
            conversationId: parsed.data.conversationId,
            content: parsed.data.content,
            requestId: parsed.data.requestId,
            replyToId: parsed.data.replyToId ?? null,
          });
          return Response.json({ ok: true, ...result });
        } catch (error) {
          console.error("[mobile-message]", error instanceof Error ? error.message : "failed");
          return Response.json({ ok: false, error: "Não foi possível enviar a mensagem." }, { status: 500 });
        }
      },
    },
  },
});
