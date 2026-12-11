import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { createHmac, timingSafeEqual } from "node:crypto";

const schema = z.object({
  text: z.string().max(5000).default(""),
  image: z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/).nullable().default(null),
  images: z.array(z.string().max(3_000_000).regex(/^data:image\/(jpeg|png|webp);base64,/)).max(3).default([]),
  publicationId: z.string().uuid().optional(),
});

// The signed receipt carries only advisory search metadata, never a moderation
// authorization. It binds the model output to the authenticated owner and one
// proposed publication ID. As with web frame analysis, it is not proof of asset identity.
const receiptSchema = z.object({
  owner: z.string().uuid(),
  videoId: z.string().uuid(),
  topics: z.array(z.string().min(1).max(40)).min(1).max(8),
  expires: z.number().int(),
});
const indexSchema = z.object({ action: z.literal("index"), videoId: z.string().uuid(), receipt: z.string().max(4096) });
function receiptMac(payload: string, secret: string) {
  return createHmac("sha256", secret).update("afilishop-mobile-video-topics-v1:" + payload).digest();
}
function issueReceipt(owner: string, videoId: string, topics: string[], secret: string) {
  const payload = Buffer.from(JSON.stringify({ owner, videoId, topics, expires: Date.now() + 24 * 60 * 60 * 1000 })).toString("base64url");
  return payload + "." + receiptMac(payload, secret).toString("base64url");
}
function readReceipt(value: string, secret: string) {
  const pieces = value.split(".");
  if (pieces.length !== 2 || !pieces.every(p => /^[A-Za-z0-9_-]+$/.test(p))) return null;
  const [payload, signature] = pieces;
  try {
    const supplied = Buffer.from(signature, "base64url");
    const expected = receiptMac(payload, secret);
    if (supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) return null;
    const parsed = receiptSchema.safeParse(JSON.parse(Buffer.from(payload, "base64url").toString("utf8")));
    return parsed.success && parsed.data.expires > Date.now() ? parsed.data : null;
  } catch { return null; }
}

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
        const sb = createClient(url, key, { auth: { persistSession: false, autoRefreshToken: false }, global: { headers: { Authorization: `Bearer ${token}` } } });
        const { data: u, error } = await sb.auth.getUser(token);
        if (error || !u.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        let raw: unknown;
        try { raw = await request.json(); } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400 }); }
        // Reuse the existing mobile endpoint, avoiding an additional model
        // invocation. Index only a visible, active, owner-authored publication.
        if (raw && typeof raw === "object" && "action" in raw) {
          const parsedIndex = indexSchema.safeParse(raw);
          if (!parsedIndex.success) return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });
          const secret = process.env.SUPABASE_SERVICE_ROLE_KEY;
          if (!secret) return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });
          const receipt = readReceipt(parsedIndex.data.receipt, secret);
          if (!receipt || receipt.owner !== u.user.id || receipt.videoId !== parsedIndex.data.videoId) {
            return Response.json({ ok: false, error: "invalid_receipt" }, { status: 403 });
          }
          try {
            const { data: video, error: readError } = await sb.from("social_videos")
              .select("id,user_id,video_url,description,product_title,ai_topics,search_indexed_at")
              .eq("id", receipt.videoId).eq("user_id", u.user.id).eq("is_active", true).eq("moderation_disabled", false).maybeSingle();
            if (readError || !video) return Response.json({ ok: false, error: "video_not_found" }, { status: 404 });
            const sameTopics = JSON.stringify(video.ai_topics) === JSON.stringify(receipt.topics);
            if (sameTopics && video.search_indexed_at) return Response.json({ ok: true, indexed: 1 });
            const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
            if (!sameTopics) {
              const { data: saved, error: saveError } = await supabaseAdmin.from("social_videos")
                .update({ ai_topics: receipt.topics }).eq("id", video.id).eq("user_id", u.user.id)
                .eq("video_url", video.video_url).eq("is_active", true).eq("moderation_disabled", false)
                .select("id").maybeSingle();
              if (saveError || !saved) throw new Error("topics_not_saved");
            }
            const { indexVideos } = await import("@/lib/srv/video-search.server");
            const indexed = await indexVideos(supabaseAdmin, [{ ...video, ai_topics: receipt.topics }]);
            return Response.json({ ok: true, indexed });
          } catch {
            // If the tags were saved but embedding failed, existing pending
            // indexing can retry them. Do not undo a successful publication.
            return Response.json({ ok: false, error: "index_failed" }, { status: 503 });
          }
        }
        const parsed = schema.safeParse(raw);
        if (!parsed.success) return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });
        const { checkVideoAdultContent } = await import("@/lib/srv/ai-moderation.server");
        const r = await checkVideoAdultContent(
          parsed.data.text,
          parsed.data.image ?? parsed.data.images[0] ?? null,
          parsed.data.image ? parsed.data.images : parsed.data.images.slice(1),
        );
        const topics = r.checked && !r.adult && "topics" in r && Array.isArray(r.topics) ? r.topics : [];
        const secret = process.env.SUPABASE_SERVICE_ROLE_KEY;
        const indexReceipt = secret && parsed.data.publicationId && topics.length
          ? issueReceipt(u.user.id, parsed.data.publicationId, topics, secret) : undefined;
        return Response.json({
          ok: true,
          allowed: !r.adult,
          indexReceipt,
          checked: r.checked,
          reason: r.reason,
          message: r.adult ? "Este vídeo não pôde ser publicado por violar as diretrizes da comunidade (conteúdo adulto/inadequado)." : "",
        });
      },
    },
  },
});
