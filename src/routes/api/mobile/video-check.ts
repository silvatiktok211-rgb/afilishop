import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

const schema = z.object({
  text: z.string().max(5000).default(""),
  image: z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/).nullable().default(null),
  images: z.array(z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/)).max(3).default([]),
});

/** Android pre-publish adult-content check. Same logic as the web post screen; fails open. */
export const Route = createFileRoute("/api/mobile/video-check")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const auth = request.headers.get("authorization") || "";
        const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
        if (!token) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
        if (!url || !key) return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });
        const sb = createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false } });
        const { data: u, error } = await sb.auth.getUser(token);
        if (error || !u.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        let raw: unknown;
        try { raw = await request.json(); } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400 }); }
        const parsed = schema.safeParse(raw);
        if (!parsed.success) return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });
        const { checkVideoAdultContent } = await import("@/lib/srv/ai-moderation.server");
        const r = await checkVideoAdultContent(
          parsed.data.text,
          parsed.data.image ?? parsed.data.images[0] ?? null,
          parsed.data.image ? parsed.data.images : parsed.data.images.slice(1),
        );
        return Response.json({
          ok: true,
          allowed: !r.adult,
          checked: r.checked,
          reason: r.reason,
          message: r.adult ? "Este vídeo não pôde ser publicado por violar as diretrizes da comunidade (conteúdo adulto/inadequado)." : "",
        });
      },
    },
  },
});
