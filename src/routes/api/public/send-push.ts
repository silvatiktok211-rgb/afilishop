// Public endpoint called by the DB trigger (dispatch_push_on_notification)
// whenever a new row lands in public.notifications. Authorized via the
// x-dispatch-secret header (PUSH_DISPATCH_SECRET env / app_secrets).
import { createFileRoute } from "@tanstack/react-router";
import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";
import { sendFcmToTokens } from "@/lib/srv/fcm.server";

type Payload = {
  user_id?: string;
  title?: string;
  body?: string;
  link?: string;
  type?: string;
  notification_id?: string;
};

export const Route = createFileRoute("/api/public/send-push")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const expected = process.env.PUSH_DISPATCH_SECRET;
        const provided = request.headers.get("x-dispatch-secret");
        if (!expected || !provided || provided !== expected) {
          return new Response("unauthorized", { status: 401 });
        }

        let payload: Payload;
        try {
          payload = (await request.json()) as Payload;
        } catch {
          return new Response("bad json", { status: 400 });
        }

        const userId = payload.user_id;
        const title = (payload.title || "Afilishop").slice(0, 120);
        const bodyText = (payload.body || "").slice(0, 300);
        const link = payload.link || "/";
        const type = payload.type || "admin";

        if (!userId) return Response.json({ ok: false, reason: "no user_id" });

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
        if (!url || !key) return Response.json({ ok: false, reason: "no supabase env" });

        const admin = createClient<Database>(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
        });

        // Collect tokens from both stores.
        const [profRes, tokensRes] = await Promise.all([
          admin.from("profiles").select("fcm_token").eq("id", userId).maybeSingle(),
          admin.from("user_push_tokens").select("token").eq("user_id", userId),
        ]);

        const tokens = new Set<string>();
        if (profRes.data?.fcm_token) tokens.add(profRes.data.fcm_token);
        for (const row of tokensRes.data ?? []) if (row.token) tokens.add(row.token);

        if (tokens.size === 0) return Response.json({ ok: true, sent: 0 });

        const result = await sendFcmToTokens([...tokens], {
          title,
          body: bodyText,
          link,
          type,
        });

        return Response.json({ ok: true, ...result });
      },

      OPTIONS: async () =>
        new Response(null, {
          status: 204,
          headers: {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Methods": "POST, OPTIONS",
            "Access-Control-Allow-Headers": "content-type, x-dispatch-secret",
          },
        }),
    },
  },
});
