import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { escapeVideoTextQuery } from "@/lib/video-search";

const schema = z.object({ query: z.string().trim().min(2).max(120) });

/** Same search engine and viewer permissions as the web video feed. */
export const Route = createFileRoute("/api/mobile/video-search")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "") ?? "";
        if (!token) return Response.json({ error: "unauthorized" }, { status: 401 });
        const url = process.env["SUPABASE_URL"];
        const key = process.env["SUPABASE_PUBLISHABLE_KEY"] || process.env["SUPABASE_ANON_KEY"];
        if (!url || !key) return Response.json({ error: "server_not_configured" }, { status: 503 });
        let raw: unknown;
        try { raw = await request.json(); } catch { return Response.json({ error: "bad_json" }, { status: 400 }); }
        const parsed = schema.safeParse(raw);
        if (!parsed.success) return Response.json({ error: "invalid_query" }, { status: 400 });
        const query = escapeVideoTextQuery(parsed.data.query);
        if (query.length < 2) return Response.json({ videos: [], creators: [], semantic: false });
        const userDb = createClient(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
          global: { headers: { Authorization: `Bearer ${token}` } },
        });
        const { data: auth, error } = await userDb.auth.getUser(token);
        if (error || !auth.user) return Response.json({ error: "unauthorized" }, { status: 401 });
        try {
          const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
          const { searchVideosByMeaning } = await import("@/lib/srv/video-search.server");
          const result = await searchVideosByMeaning(supabaseAdmin, userDb, query);
          // Never send the large embedding or unrelated database fields to mobile.
          const fields = ["id","user_id","video_url","thumbnail_url","cover_url","description","category_id","is_active","is_featured","product_id","product_external_url","product_title","product_price","product_image","sound_id","sound_title","sound_owner_name","sound_uses_count","sound_source_video_url","shares_count","views_count","likes_count","comments_count","saves_count","created_at","ai_topics","made_for_kids","profile","media_type","photo_urls","photos","photo_album"];
          const videos = result.videos.map(row => Object.fromEntries(Object.entries(row).filter(([key]) => fields.includes(key))));
          return Response.json({ videos, creators: result.creators, semantic: result.semantic }, { headers: { "Cache-Control": "private, no-store" } });
        } catch {
          return Response.json({ error: "search_failed" }, { status: 503 });
        }
      },
    },
  },
});
