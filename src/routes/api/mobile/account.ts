import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

function createUserClient(accessToken: string) {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;

  if (!url || !key) throw new Error("Supabase público não configurado.");

  return createClient(url, key, {
    global: {
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    },
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

export const Route = createFileRoute("/api/mobile/account")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        const accessToken = authorization.startsWith("Bearer ")
          ? authorization.slice(7).trim()
          : "";
        if (!accessToken) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        try {
          const supabase = createUserClient(accessToken);
          const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
          const user = userData.user;
          if (userError || !user) {
            return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
          }

          const userId = user.id;
          const [
            profile,
            privateProfile,
            subscription,
            roles,
            effectiveTier,
            conversations,
            notificationPreferences,
            notifications,
            favorites,
            likes,
            saves,
            points,
            pointTransactions,
            blockedUsers,
          ] = await Promise.all([
            supabase
              .from("profiles")
              .select("id,display_name,avatar_url,bio,hide_last_seen,welcome_type,welcome_video_url,verification_type,is_admin")
              .eq("id", userId)
              .maybeSingle(),
            supabase.rpc("get_my_private_profile"),
            supabase
              .from("user_subscriptions")
              .select("tier,status,plan_id,expires_at,slots_total,slots_used")
              .eq("user_id", userId)
              .maybeSingle(),
            supabase
              .from("user_roles")
              .select("role")
              .eq("user_id", userId),
            supabase.rpc("effective_tier", { _user_id: userId }),
            supabase
              .from("conversations")
              .select("id,user_a,user_b,status,last_message_preview,last_message_at")
              .or(`user_a.eq.${userId},user_b.eq.${userId}`)
              .order("last_message_at", { ascending: false })
              .limit(100),
            supabase
              .from("notification_preferences")
              .select("allow_promo,allow_price_alerts")
              .eq("user_id", userId)
              .maybeSingle(),
            supabase
              .from("notifications")
              .select(
                "id,user_id,title,body,type,link,product_id,read_at,created_at,is_system_protected,actor_id,count",
              )
              .or(`user_id.eq.${userId},user_id.is.null`)
              .order("created_at", { ascending: false })
              .limit(80),
            supabase
              .from("favorites")
              .select("product_id")
              .eq("user_id", userId)
              .limit(500),
            supabase
              .from("video_likes")
              .select("video_id")
              .eq("user_id", userId)
              .limit(1000),
            supabase
              .from("video_saves")
              .select("video_id")
              .eq("user_id", userId)
              .limit(1000),
            supabase
              .from("user_points")
              .select("balance,updated_at")
              .eq("user_id", userId)
              .maybeSingle(),
            supabase
              .from("point_transactions")
              .select("id,delta,reason,ref_id,created_at")
              .eq("user_id", userId)
              .order("created_at", { ascending: false })
              .limit(100),
            supabase
              .from("blocked_users")
              .select("blocked_id,created_at")
              .eq("blocker_id", userId)
              .order("created_at", { ascending: false })
              .limit(100),
          ]);

          const blockedIds = Array.from(
            new Set((blockedUsers.data ?? []).map((row) => row.blocked_id).filter(Boolean)),
          );
          const blockedProfiles = blockedIds.length
            ? await supabase
                .from("profiles_public")
                .select("id,display_name,avatar_url")
                .in("id", blockedIds)
            : { data: [], error: null };
          const blockedProfilesById = new Map(
            (blockedProfiles.data ?? []).map((row) => [row.id, row]),
          );

          const broadcastIds = (notifications.data ?? [])
            .filter((item) => !item.user_id)
            .map((item) => item.id);

          const notificationStates = broadcastIds.length
            ? await supabase
                .from("notification_user_states")
                .select("notification_id,read_at,dismissed_at")
                .eq("user_id", userId)
                .in("notification_id", broadcastIds)
            : { data: [], error: null };

          const states = new Map(
            (notificationStates.data ?? []).map((item) => [item.notification_id, item]),
          );

          const resolvedNotifications = (notifications.data ?? [])
            .map((item) => {
              if (item.user_id) return item;
              const state = states.get(item.id);
              if (state?.dismissed_at) return null;
              return {
                ...item,
                read_at: state?.read_at ?? item.read_at,
              };
            })
            .filter(Boolean);

          const warnings = [
            ["profile", profile.error],
            ["privateProfile", privateProfile.error],
            ["subscription", subscription.error],
            ["roles", roles.error],
            ["effectiveTier", effectiveTier.error],
            ["conversations", conversations.error],
            ["notificationPreferences", notificationPreferences.error],
            ["notifications", notifications.error],
            ["notificationStates", notificationStates.error],
            ["favorites", favorites.error],
            ["likes", likes.error],
            ["saves", saves.error],
            ["points", points.error],
            ["pointTransactions", pointTransactions.error],
            ["blockedUsers", blockedUsers.error],
            ["blockedProfiles", blockedProfiles.error],
          ]
            .filter(([, error]) => Boolean(error))
            .map(([name]) => name);

          const subscriptionTier =
            subscription.data?.status === "active"
              ? Number(subscription.data?.tier ?? 0)
              : 0;
          const tier = Math.max(
            Number(effectiveTier.data ?? 0),
            Number.isFinite(subscriptionTier) ? subscriptionTier : 0,
          );

          return Response.json(
            {
              ok: true,
              userId,
              profile: profile.data ?? null,
              subscription: subscription.data ?? null,
              isAdmin: (roles.data ?? []).some((row) => row.role === "admin"),
              effectiveTier: Number.isFinite(tier) ? tier : 0,
              conversations: conversations.data ?? [],
              notificationPreferences:
                notificationPreferences.data ?? {
                  allow_promo: true,
                  allow_price_alerts: true,
                },
              notifications: resolvedNotifications,
              favoriteIds: (favorites.data ?? []).map((row) => row.product_id),
              likedVideoIds: (likes.data ?? []).map((row) => row.video_id),
              savedVideoIds: (saves.data ?? []).map((row) => row.video_id),
              points: points.data ?? null,
              pointTransactions: pointTransactions.data ?? [],
              settings: {
                displayName: profile.data?.display_name ?? "",
                avatarUrl: profile.data?.avatar_url ?? null,
                bio: profile.data?.bio ?? "",
                phone: Array.isArray(privateProfile.data)
                  ? privateProfile.data[0]?.phone ?? ""
                  : (privateProfile.data as any)?.phone ?? "",
                welcomeType: profile.data?.welcome_type ?? "animation",
                welcomeVideoUrl: profile.data?.welcome_video_url ?? null,
                activityStatusEnabled: profile.data?.hide_last_seen !== true,
                allowPromo: notificationPreferences.data?.allow_promo ?? true,
                allowPriceAlerts: notificationPreferences.data?.allow_price_alerts ?? true,
                blockedAccounts: (blockedUsers.data ?? []).map((row) => {
                  const blocked = blockedProfilesById.get(row.blocked_id);
                  return {
                    id: row.blocked_id,
                    displayName: blocked?.display_name?.trim() || "Usuário da AfiliShop",
                    avatarUrl: blocked?.avatar_url ?? null,
                    blockedAt: row.created_at ?? null,
                  };
                }),
              },
              warnings,
            },
            {
              headers: {
                "Cache-Control": "no-store",
              },
            },
          );
        } catch (error) {
          console.error(
            "[mobile-account] failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json({ ok: false, error: "account_unavailable" }, { status: 503 });
        }
      },
    },
  },
});
