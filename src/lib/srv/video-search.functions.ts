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
  .inputValidator((input: unknown) => z.object({ videoId: z.string().uuid() }).parse(input))
  .handler(async ({ data, context }) => {
    const { data: video, error } = await context.supabase
      .from("social_videos")
      .select("id,user_id,description,product_title")
      .eq("id", data.videoId)
      .eq("user_id", context.userId)
      .single();
    if (error || !video) throw new Error("Vídeo não encontrado para indexação.");
    const { indexVideos } = await import("./video-search.server");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const indexed = await indexVideos(supabaseAdmin, [video]);
    return { ok: true, indexed };
  });
