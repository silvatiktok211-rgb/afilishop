import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { escapeVideoTextQuery, normalizeVideoQuery } from "@/lib/video-search";

export const searchVideoTopics = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z.object({ query: z.string().trim().min(2).max(120) }).parse(input),
  )
  .handler(async ({ data, context }) => {
    const query = escapeVideoTextQuery(normalizeVideoQuery(data.query));
    if (query.length < 2) return { videos: [], creators: [], semantic: false, indexed: 0 };
    const { searchVideosByMeaning } = await import("./video-search.server");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    return searchVideosByMeaning(supabaseAdmin, context.supabase, query);
  });

export const indexPendingVideoSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async () => {
    const { indexPendingVideos } = await import("./video-search.server");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const indexed = await indexPendingVideos(supabaseAdmin, 12);
    return { ok: true, indexed };
  });

export const indexVideoForSearch = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ videoId: z.string().uuid(), topics: z.array(z.string().max(40)).max(8).optional(), topicsSignature: z.string().max(200).optional() }).parse(input))
  .handler(async ({ data, context }) => {
    const { data: video, error } = await context.supabase
      .from("social_videos")
      .select("id,user_id,description,product_title,ai_topics")
      .eq("id", data.videoId)
      .eq("user_id", context.userId)
      .single();
    if (error || !video) throw new Error("Vídeo não encontrado para indexação.");
    const { indexVideos } = await import("./video-search.server");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { verifyVideoTopics } = await import("./ai-moderation.server");
    const claimed = data.topics ?? [];
    const trusted = await verifyVideoTopics(context.userId, claimed, data.topicsSignature ?? "");
    const topics = trusted ? claimed : [];
    if (topics.length) {
      await (supabaseAdmin as any).from("social_videos").update({ ai_topics: topics }).eq("id", video.id);
    }
    const indexed = await indexVideos(supabaseAdmin, [{ ...video, ai_topics: topics.length ? topics : video.ai_topics }]);
    return { ok: true, indexed };
  });

/** Ordered video ids for the signed-in user's "For you" feed (no AI cost: pure SQL ranking). */
export const getPersonalizedFeed = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z.object({ limit: z.number().int().min(1).max(50).default(5), offset: z.number().int().min(0).default(0) }).parse(input),
  )
  .handler(async ({ data, context }) => {
    const { data: rows, error } = await (context.supabase as any).rpc("personalized_video_feed", {
      _limit: data.limit,
      _offset: data.offset,
    });
    if (error) return { ids: [] as string[] };
    return { ids: ((rows ?? []) as { video_id: string }[]).map((r) => r.video_id) };
  });
