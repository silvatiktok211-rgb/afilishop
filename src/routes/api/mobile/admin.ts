import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

async function authorize(request: Request) {
  const authHeader = request.headers.get("authorization") || "";
  const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
  if (!accessToken) return null;
  const supabase = createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY!, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: userData, error } = await supabase.auth.getUser(accessToken);
  if (error || !userData.user) return null;
  const { data: role } = await supabase.from("user_roles").select("role").eq("user_id", userData.user.id).eq("role", "admin").maybeSingle();
  return role?.role === "admin" ? { supabase, userId: userData.user.id } : null;
}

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
          supabaseAdmin.from("banners").select("id,title,media_url,is_active,sort_order").order("sort_order", { ascending: true }).limit(100),
          supabaseAdmin.from("notifications").select("id", { count: "exact", head: true }).is("read_at", null),
          supabaseAdmin.from("lives").select("id", { count: "exact", head: true }).eq("is_live", true),
        ]);
        return Response.json({ ok: true, stats: { products: products.count || 0, videos: videos.count || 0, users: profiles.data?.length || 0, unreadNotifications: notifications.count || 0, activeLives: lives.count || 0 }, users: profiles.data || [], banners: banners.data || [] });
      },
      POST: async ({ request }) => {
        const auth = await authorize(request);
        if (!auth) return Response.json({ ok: false, error: "forbidden" }, { status: 403 });
        let payload: { action?: string; id?: string; userId?: string; role?: string; title?: string; mediaUrl?: string; isActive?: boolean; sortOrder?: number };
        try { payload = (await request.json()) as typeof payload; } catch { return Response.json({ ok: false, error: "bad_json" }, { status: 400 }); }
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        try {
          if (payload.action === "deactivate_video" && payload.id) {
            const { error } = await supabaseAdmin.from("social_videos").update({ is_active: false }).eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "set_role" && payload.userId && payload.role) {
            const role = payload.role === "admin" || payload.role === "user" || payload.role === "editor" ? payload.role : null;
            if (!role) return Response.json({ ok: false, error: "invalid_role" }, { status: 400 });
            const { error } = await supabaseAdmin.from("user_roles").upsert({ user_id: payload.userId, role }, { onConflict: "user_id,role" });
            if (error) throw error;
          } else if (payload.action === "update_banner" && payload.id) {
            const { error } = await supabaseAdmin.from("banners").update({ title: payload.title, media_url: payload.mediaUrl, is_active: payload.isActive, sort_order: payload.sortOrder }).eq("id", payload.id);
            if (error) throw error;
          } else return Response.json({ ok: false, error: "unknown_action" }, { status: 400 });
          return Response.json({ ok: true });
        } catch (error: any) {
          return Response.json({ ok: false, error: error?.message || "admin_action_failed" }, { status: 400 });
        }
      },
    },
  },
});
