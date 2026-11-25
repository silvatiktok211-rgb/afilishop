// Called only by the database trigger (pg_net) after a comment/message insert. Protected by AI_MODERATION_SECRET.
import { createFileRoute } from "@tanstack/react-router";
import { timingSafeEqual } from "node:crypto";

export const Route = createFileRoute("/api/public/ai-moderation")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const provided = request.headers.get("x-moderation-secret") ?? "";
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const { data } = await (supabaseAdmin as any).from("app_secrets").select("value").eq("key", "AI_MODERATION_SECRET").maybeSingle();
        const expected = typeof data?.value === "string" ? data.value : "";
        const a = Buffer.from(provided), b = Buffer.from(expected);
        if (!expected || a.length !== b.length || !timingSafeEqual(a, b)) return new Response("Unauthorized", { status: 401 });

        let body: any;
        try { body = await request.json(); } catch { return new Response("Bad request", { status: 400 }); }
        const type = body?.content_type;
        const id = body?.content_id;
        if (!["product_comment", "video_comment", "message"].includes(type) || typeof id !== "string" || !/^[0-9a-f-]{36}$/i.test(id)) {
          return new Response("Bad request", { status: 400 });
        }
        const { analyzeContent } = await import("@/lib/srv/ai-moderation.server");
        try {
          const result = await analyzeContent(type, id);
          return Response.json(result);
        } catch (e) {
          console.error("[ai-moderation]", e);
          return Response.json({ error: "internal" }, { status: 500 });
        }
      },
    },
  },
});
