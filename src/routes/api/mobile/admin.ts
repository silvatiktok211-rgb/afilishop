import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

async function authorize(request: Request) {
  const authHeader = request.headers.get("authorization") || "";
  const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
  if (!accessToken) return null;
  const supabase = createClient(
    process.env.SUPABASE_URL!,
    process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY!,
    {
      auth: { persistSession: false, autoRefreshToken: false },
      // getUser(token) verifies a JWT but does NOT log that token into this
      // Supabase client. Every subsequent RLS query must explicitly use it.
      global: { headers: { Authorization: `Bearer ${accessToken}` } },
    },
  );
  const { data: userData, error } = await supabase.auth.getUser(accessToken);
  if (error || !userData.user) return null;
  const [{ data: role, error: roleError }, { data: profile, error: profileError }] = await Promise.all([
    supabase.from("user_roles")
      .select("role").eq("user_id", userData.user.id).eq("role", "admin").maybeSingle(),
    supabase.from("profiles")
      .select("status,is_banned").eq("id", userData.user.id).maybeSingle(),
  ]);
  if (roleError || profileError || role?.role !== "admin" ||
      !profile || profile.status !== "active" || profile.is_banned === true) return null;
  return { supabase, userId: userData.user.id };
}

type AdminPayload = {
  action?: string;
  id?: string;
  userId?: string;
  role?: string;
  type?: string;
  title?: string;
  subtitle?: string;
  mediaUrl?: string;
  linkUrl?: string;
  isActive?: boolean;
  sortOrder?: number;
  reviewJobId?: string;
  reviewDecision?: "approved" | "rejected" | "needs_more_info";
  aiOriginAssessment?: "suspected_ai" | "no_indication" | "unknown";
  reason?: string;
};

const optionalText = (value: string | undefined) => {
  if (value === undefined) return undefined;
  const trimmed = value.trim();
  return trimmed || null;
};

export const Route = createFileRoute("/api/mobile/admin")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        const auth = await authorize(request);
        if (!auth) return Response.json({ ok: false, error: "forbidden" }, { status: 403 });
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const [products, videos, profiles, banners, notifications, lives] = await Promise.all([
          supabaseAdmin.from("products").select("id", { count: "exact", head: true }),
          supabaseAdmin.from("social_videos").select("id", { count: "exact", head: true }).eq("is_active", true),
          supabaseAdmin.from("profiles").select("id,display_name,avatar_url,created_at").order("created_at", { ascending: false }).limit(100),
          supabaseAdmin.from("banners").select("id,type,title,subtitle,media_url,link_url,is_active,sort_order").order("sort_order", { ascending: true }).limit(100),
          supabaseAdmin.from("notifications").select("id", { count: "exact", head: true }).is("read_at", null),
          supabaseAdmin.from("lives").select("id", { count: "exact", head: true }).eq("is_live", true),
        ]);
        // Advisory AI candidates are visible ONLY after server-validated admin auth.
        // A missing migration must not prevent the remaining admin dashboard from loading.
        const { data: reviewJobs, error: reviewQueueError } = await supabaseAdmin
          .from("secondary_ai_review_jobs")
          .select("id,video_id,status,candidate,created_at")
          .in("status", ["candidate", "pending", "processing", "manual_review"])
          .order("created_at", { ascending: false })
          .limit(40);
        const jobRows = reviewQueueError ? [] : (reviewJobs ?? []);
        const videoIds = Array.from(new Set(jobRows.map(row => row.video_id)));
        const { data: reviewVideos } = videoIds.length
          ? await supabaseAdmin.from("social_videos")
              .select("id,user_id,video_url,thumbnail_url,description,is_active,moderation_disabled")
              .in("id", videoIds)
          : { data: [] };
        const ownerIds = Array.from(new Set((reviewVideos ?? []).map(v => v.user_id)));
        const { data: reviewOwners } = ownerIds.length
          ? await supabaseAdmin.from("profiles")
              .select("id,display_name")
              .in("id", ownerIds)
          : { data: [] };
        // Check migration readiness even when there are no candidate jobs.
        const decisionQuery = (supabaseAdmin as any)
          .from("admin_video_review_decisions")
          .select("job_id,decision,ai_origin_assessment,reason,reviewed_at");
        const { data: reviewDecisions, error: decisionsError } = jobRows.length
          ? await decisionQuery.in("job_id", jobRows.map(j => j.id))
          : await decisionQuery.limit(1);
        const byVideo = new Map((reviewVideos ?? []).map(v => [v.id, v]));
        const byOwner = new Map((reviewOwners ?? []).map(p => [p.id, p.display_name]));
        const byDecision = new Map(((reviewDecisions ?? []) as any[]).map(v => [v.job_id, v]));
        const reviewQueue = jobRows.map(job => {
          const video = byVideo.get(job.video_id);
          return {
            id: job.id,
            videoId: job.video_id,
            videoUrl: video?.video_url || null,
            thumbnailUrl: video?.thumbnail_url || null,
            authorName: byOwner.get(video?.user_id || "") || "Usuário",
            description: video?.description || "",
            status: job.status,
            candidate: job.candidate,
            decision: byDecision.get(job.id)?.decision || null,
            reviewerAssessment: byDecision.get(job.id)?.ai_origin_assessment || null,
            reviewerReason: byDecision.get(job.id)?.reason || null,
            reviewedAt: byDecision.get(job.id)?.reviewed_at || null,
            isActive: video?.is_active === true,
            moderationDisabled: video?.moderation_disabled === true,
          };
        });
        const reviewActionsReady = !decisionsError;
        return Response.json({
          ok: true,
          reviewQueue,
          reviewActionsReady,
          stats: {
            products: products.count || 0,
            videos: videos.count || 0,
            users: profiles.data?.length || 0,
            unreadNotifications: notifications.count || 0,
            activeLives: lives.count || 0,
          },
          users: profiles.data || [],
          banners: banners.data || [],
        });
      },
      POST: async ({ request }) => {
        const auth = await authorize(request);
        if (!auth) return Response.json({ ok: false, error: "forbidden" }, { status: 403 });
        let payload: AdminPayload;
        try {
          payload = (await request.json()) as AdminPayload;
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        try {
          if (payload.action === "deactivate_video" && payload.id) {
            const { error } = await supabaseAdmin
              .from("social_videos")
              .update({ is_active: false })
              .eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "review_video" && payload.reviewJobId) {
            if (!/^[0-9a-f-]{36}$/i.test(payload.reviewJobId) ||
                !["approved", "rejected", "needs_more_info"].includes(payload.reviewDecision || "") ||
                !["unknown", "suspected_ai", "no_indication"].includes(payload.aiOriginAssessment || "") ||
                !payload.reason || payload.reason.trim().length < 3 || payload.reason.trim().length > 500) {
              return Response.json({ ok: false, error: "invalid_review" }, { status: 400 });
            }
            // Run under the verified user's JWT, never the service role:
            // the database RPC checks auth.uid() and commits decision + audit atomically.
            const { error: reviewError } = await (auth.supabase as any)
              .rpc("admin_decide_secondary_video", {
                _job_id: payload.reviewJobId,
                _decision: payload.reviewDecision,
                _ai_origin_assessment: payload.aiOriginAssessment,
                _reason: payload.reason.trim(),
              });
            if (reviewError) throw reviewError;
          } else if (payload.action === "set_role" && payload.userId && payload.role) {
            const role =
              payload.role === "admin" || payload.role === "user" || payload.role === "editor"
                ? payload.role
                : null;
            if (!role) return Response.json({ ok: false, error: "invalid_role" }, { status: 400 });
            const { error } = await supabaseAdmin
              .from("user_roles")
              .upsert({ user_id: payload.userId, role }, { onConflict: "user_id,role" });
            if (error) throw error;
          } else if (payload.action === "create_banner") {
            const title = optionalText(payload.title);
            const mediaUrl = optionalText(payload.mediaUrl);
            if (!mediaUrl) {
              return Response.json({ ok: false, error: "banner_media_required" }, { status: 400 });
            }
            const { error } = await supabaseAdmin.from("banners").insert({
              type: payload.type === "video" ? "video" : "image",
              media_url: mediaUrl,
              title: title ?? null,
              subtitle: optionalText(payload.subtitle) ?? null,
              link_url: optionalText(payload.linkUrl) ?? null,
              is_active: payload.isActive ?? true,
              sort_order:
                typeof payload.sortOrder === "number" && Number.isFinite(payload.sortOrder)
                  ? payload.sortOrder
                  : 0,
              created_by: auth.userId,
            });
            if (error) throw error;
          } else if (payload.action === "update_banner" && payload.id) {
            const update: {
              type?: string;
              title?: string | null;
              subtitle?: string | null;
              media_url?: string;
              link_url?: string | null;
              is_active?: boolean;
              sort_order?: number;
            } = {};
            if (payload.type !== undefined) update.type = payload.type === "video" ? "video" : "image";
            if (payload.title !== undefined) update.title = optionalText(payload.title) ?? null;
            if (payload.subtitle !== undefined) update.subtitle = optionalText(payload.subtitle) ?? null;
            if (payload.mediaUrl !== undefined) {
              const mediaUrl = optionalText(payload.mediaUrl);
              if (!mediaUrl) {
                return Response.json({ ok: false, error: "banner_media_required" }, { status: 400 });
              }
              update.media_url = mediaUrl;
            }
            if (payload.linkUrl !== undefined) update.link_url = optionalText(payload.linkUrl) ?? null;
            if (payload.isActive !== undefined) update.is_active = payload.isActive;
            if (typeof payload.sortOrder === "number" && Number.isFinite(payload.sortOrder)) {
              update.sort_order = payload.sortOrder;
            }
            if (Object.keys(update).length === 0) {
              return Response.json({ ok: false, error: "empty_banner_update" }, { status: 400 });
            }
            const { error } = await supabaseAdmin.from("banners").update(update).eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "delete_banner" && payload.id) {
            const { error } = await supabaseAdmin.from("banners").delete().eq("id", payload.id);
            if (error) throw error;
          } else {
            return Response.json({ ok: false, error: "unknown_action" }, { status: 400 });
          }
          return Response.json({ ok: true });
        } catch (error: any) {
          return Response.json(
            { ok: false, error: error?.message || "admin_action_failed" },
            { status: 400 },
          );
        }
      },
    },
  },
});
