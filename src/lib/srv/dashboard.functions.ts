import { createServerFn } from "@tanstack/react-start";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

/**
 * Admin-only dashboard aggregations.
 * Uses the service-role client AFTER verifying the caller is an admin.
 */
export const getDashboardStats = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;

    // 1. Verify admin
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) throw new Error("Forbidden: admin only");

    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const since7d = new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString();
    const since14d = new Date(Date.now() - 14 * 24 * 60 * 60 * 1000).toISOString();

    // 2. TOP 10 produtos mais visualizados (últimos 7 dias)
    const { data: views7d } = await supabaseAdmin
      .from("product_views")
      .select("product_id")
      .gte("viewed_at", since7d);

    const viewCounts: Record<string, number> = {};
    (views7d ?? []).forEach((v: any) => {
      viewCounts[v.product_id] = (viewCounts[v.product_id] ?? 0) + 1;
    });
    const topViewedIds = Object.entries(viewCounts)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 10)
      .map(([id]) => id);

    const { data: topViewedProducts } = topViewedIds.length
      ? await supabaseAdmin
          .from("products")
          .select("id,title,image_url,affiliate_url,original_affiliate_url")
          .in("id", topViewedIds)
      : { data: [] as any[] };

    // clicks in last 7d for CTR
    const { data: clicks7d } = await supabaseAdmin
      .from("product_clicks")
      .select("product_id")
      .gte("clicked_at", since7d)
      .in("product_id", topViewedIds.length ? topViewedIds : ["00000000-0000-0000-0000-000000000000"]);

    const clickCounts: Record<string, number> = {};
    (clicks7d ?? []).forEach((c: any) => {
      clickCounts[c.product_id] = (clickCounts[c.product_id] ?? 0) + 1;
    });

    const topProducts = topViewedIds.map((id) => {
      const p = (topViewedProducts ?? []).find((x: any) => x.id === id);
      const v = viewCounts[id] ?? 0;
      const c = clickCounts[id] ?? 0;
      return {
        id,
        title: p?.title ?? "—",
        image_url: p?.image_url ?? null,
        url: p?.original_affiliate_url ?? p?.affiliate_url ?? null,
        views: v,
        clicks: c,
        ctr_pct: v > 0 ? Math.round((c / v) * 1000) / 10 : 0,
      };
    });

    // 3. TOP 5 vídeos mais assistidos (com retenção)
    const { data: videos } = await supabaseAdmin
      .from("social_videos")
      .select("id,user_id,description,thumbnail_url,video_url,likes_count,comments_count,views_count,product_title")
      .eq("is_active", true)
      .order("views_count", { ascending: false })
      .limit(20);

    const videoIds = (videos ?? []).map((v: any) => v.id);
    const { data: viewEvents } = videoIds.length
      ? await supabaseAdmin
          .from("video_view_events")
          .select("video_id,progress_pct,completed")
          .in("video_id", videoIds)
      : { data: [] as any[] };

    const videoStats: Record<string, { total: number; completed: number; avgProgress: number; sumProgress: number }> = {};
    (viewEvents ?? []).forEach((e: any) => {
      const s = (videoStats[e.video_id] ??= { total: 0, completed: 0, avgProgress: 0, sumProgress: 0 });
      s.total++;
      s.sumProgress += e.progress_pct;
      if (e.completed || e.progress_pct >= 80) s.completed++;
    });
    Object.values(videoStats).forEach((s) => {
      s.avgProgress = s.total > 0 ? Math.round(s.sumProgress / s.total) : 0;
    });

    // load creators
    const creatorIds = Array.from(new Set((videos ?? []).map((v: any) => v.user_id)));
    const { data: creators } = creatorIds.length
      ? await supabaseAdmin.from("profiles").select("id,display_name,avatar_url").in("id", creatorIds)
      : { data: [] as any[] };
    const creatorMap = new Map((creators ?? []).map((c: any) => [c.id, c]));

    const topVideos = (videos ?? [])
      .map((v: any) => {
        const s = videoStats[v.id] ?? { total: 0, completed: 0, avgProgress: 0, sumProgress: 0 };
        return {
          id: v.id,
          description: v.description,
          thumbnail_url: v.thumbnail_url,
          product_title: v.product_title,
          creator: creatorMap.get(v.user_id) ?? null,
          retention_pct: s.avgProgress,
          completed_views: s.completed,
          views: v.views_count,
          likes: v.likes_count,
          comments: v.comments_count,
        };
      })
      .sort((a, b) => b.completed_views - a.completed_views || b.views - a.views)
      .slice(0, 5);

    // 4. PRODUTOS PARADOS — todas as views por produto (count e last)
    const { data: allViews } = await supabaseAdmin
      .from("product_views")
      .select("product_id,viewed_at")
      .order("viewed_at", { ascending: false })
      .limit(10000);

    const lastView: Record<string, string> = {};
    const views7dById: Record<string, number> = {};
    (allViews ?? []).forEach((v: any) => {
      if (!lastView[v.product_id]) lastView[v.product_id] = v.viewed_at;
      if (v.viewed_at >= since7d) views7dById[v.product_id] = (views7dById[v.product_id] ?? 0) + 1;
    });

    const { data: allProducts } = await supabaseAdmin
      .from("products")
      .select("id,title,image_url")
      .limit(500);

    const stalled = (allProducts ?? [])
      .map((p: any) => ({
        id: p.id,
        title: p.title,
        image_url: p.image_url,
        last_view: lastView[p.id] ?? null,
        views_7d: views7dById[p.id] ?? 0,
        at_risk: (views7dById[p.id] ?? 0) < 50,
      }))
      .sort((a, b) => a.views_7d - b.views_7d)
      .slice(0, 15);

    // 5. TOP 3 vídeos com mais compartilhamentos
    const { data: allShares } = await supabaseAdmin
      .from("video_shares")
      .select("video_id")
      .gte("created_at", since14d);
    const shareCounts: Record<string, number> = {};
    (allShares ?? []).forEach((s: any) => {
      shareCounts[s.video_id] = (shareCounts[s.video_id] ?? 0) + 1;
    });
    const topShareIds = Object.entries(shareCounts)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 3)
      .map(([id]) => id);
    const { data: topShareVideos } = topShareIds.length
      ? await supabaseAdmin
          .from("social_videos")
          .select("id,description,thumbnail_url,user_id")
          .in("id", topShareIds)
      : { data: [] as any[] };
    const topShares = topShareIds.map((id) => {
      const v = (topShareVideos ?? []).find((x: any) => x.id === id);
      return {
        id,
        description: v?.description ?? "—",
        thumbnail_url: v?.thumbnail_url ?? null,
        creator: v ? creatorMap.get(v.user_id) ?? null : null,
        shares: shareCounts[id] ?? 0,
      };
    });

    // 6. TOP 3 usuários que mais postam vídeos
    const { data: allVideoCreators } = await supabaseAdmin
      .from("social_videos")
      .select("user_id")
      .eq("is_active", true);
    const creatorCounts: Record<string, number> = {};
    (allVideoCreators ?? []).forEach((v: any) => {
      creatorCounts[v.user_id] = (creatorCounts[v.user_id] ?? 0) + 1;
    });
    const topCreatorIds = Object.entries(creatorCounts)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 3)
      .map(([id]) => id);
    const { data: topCreatorProfiles } = topCreatorIds.length
      ? await supabaseAdmin.from("profiles").select("id,display_name,avatar_url").in("id", topCreatorIds)
      : { data: [] as any[] };

    // clicks per creator (proxy for vendas geradas)
    const { data: creatorProducts } = topCreatorIds.length
      ? await supabaseAdmin.from("products").select("id,created_by").in("created_by", topCreatorIds)
      : { data: [] as any[] };
    const productIdsByCreator: Record<string, string[]> = {};
    (creatorProducts ?? []).forEach((p: any) => {
      (productIdsByCreator[p.created_by] ??= []).push(p.id);
    });
    const allCreatorProductIds = Object.values(productIdsByCreator).flat();
    const { data: creatorClicks } = allCreatorProductIds.length
      ? await supabaseAdmin
          .from("product_clicks")
          .select("product_id")
          .in("product_id", allCreatorProductIds)
      : { data: [] as any[] };
    const clicksByProduct: Record<string, number> = {};
    (creatorClicks ?? []).forEach((c: any) => {
      clicksByProduct[c.product_id] = (clicksByProduct[c.product_id] ?? 0) + 1;
    });

    const topCreators = topCreatorIds.map((id) => {
      const profile = (topCreatorProfiles ?? []).find((p: any) => p.id === id);
      const totalClicks = (productIdsByCreator[id] ?? []).reduce(
        (acc, pid) => acc + (clicksByProduct[pid] ?? 0),
        0,
      );
      return {
        id,
        display_name: profile?.display_name ?? "—",
        avatar_url: profile?.avatar_url ?? null,
        video_count: creatorCounts[id],
        click_count: totalClicks,
      };
    });

    return {
      topProducts,
      topVideos,
      stalled,
      topShares,
      topCreators,
      generated_at: new Date().toISOString(),
    };
  });

/**
 * A public view starts on actual playback, not after an arbitrary watch threshold.
 * The impression id makes retries/re-renders idempotent.
 */
export const recordVideoStart = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) => {
    const value = input as { videoId: string; impressionId: string };
    if (typeof value?.videoId !== "string" || !value.videoId) throw new Error("videoId required");
    if (typeof value?.impressionId !== "string" || !value.impressionId) {
      throw new Error("impressionId required");
    }
    return { videoId: value.videoId, impressionId: value.impressionId };
  })
  .handler(async ({ data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: inserted, error } = await supabaseAdmin.rpc("record_video_view", {
      _video_id: data.videoId,
      _impression_id: data.impressionId,
      _source: "web_feed",
    });
    if (error) throw new Error("Não foi possível registrar a reprodução.");
    return { ok: true, inserted: Boolean(inserted) };
  });

/**
 * Retention updates the same playback impression and never creates another public
 * view. This keeps web analytics consistent with the native Android feed.
 */
export const recordVideoProgress = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) => {
    const value = input as {
      videoId: string;
      impressionId: string;
      progressPct: number;
      durationSeconds?: number;
    };
    if (typeof value?.videoId !== "string" || !value.videoId) throw new Error("videoId required");
    if (typeof value?.impressionId !== "string" || !value.impressionId) {
      throw new Error("impressionId required");
    }
    return {
      videoId: value.videoId,
      impressionId: value.impressionId,
      progressPct: Math.max(0, Math.min(100, Math.round(value.progressPct))),
      durationSeconds: value.durationSeconds,
    };
  })
  .handler(async ({ data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { error } = await supabaseAdmin
      .from("video_view_events")
      .update({
        progress_pct: data.progressPct,
        completed: data.progressPct >= 98,
        duration_seconds: data.durationSeconds,
      })
      .eq("video_id", data.videoId)
      .eq("impression_id", data.impressionId);
    if (error) throw new Error("Não foi possível atualizar a retenção do vídeo.");
    return { ok: true };
  });

/**
 * Record a share completed by the browser.
 */
export const recordVideoShare = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) => {
    const value = input as { videoId: string; channel?: string };
    if (typeof value?.videoId !== "string") throw new Error("videoId required");
    return { videoId: value.videoId, channel: value.channel ?? "native" };
  })
  .handler(async ({ data }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { error } = await supabaseAdmin.from("video_shares").insert({
      video_id: data.videoId,
      channel: data.channel,
    });
    if (error) throw new Error(error.message);

    const { count } = await supabaseAdmin
      .from("video_shares")
      .select("id", { count: "exact", head: true })
      .eq("video_id", data.videoId);
    await supabaseAdmin
      .from("social_videos")
      .update({ shares_count: count ?? 0 })
      .eq("id", data.videoId);

    return { ok: true };
  });
