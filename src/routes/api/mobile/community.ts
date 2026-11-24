import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { adultAccessDeniedResponse, hasAgeReadAccess, hasSocialAccess } from "@/lib/srv/age-assurance.server";
import { moderateCommunityText } from "@/lib/srv/openai-moderation.server";

function createUserClient(accessToken: string) {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;

  if (!url || !key) throw new Error("Supabase público não configurado.");

  return createClient(url, key, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

async function authenticate(request: Request) {
  const authorization = request.headers.get("authorization") || "";
  const accessToken = authorization.startsWith("Bearer ")
    ? authorization.slice(7).trim()
    : "";
  if (!accessToken) return null;

  const supabase = createUserClient(accessToken);
  const { data, error } = await supabase.auth.getUser(accessToken);
  if (error || !data.user) return null;
  return { supabase, userId: data.user.id };
}

const fullConversationSelect =
  "id,user_a,user_b,status,requested_by,last_message_at,last_message_preview,last_message_sender,pinned_by_a,pinned_by_b,unread_a,unread_b";
const minimalConversationSelect =
  "id,user_a,user_b,status,requested_by,last_message_at";
const messageSelect =
  "id,conversation_id,sender_id,content,created_at,read_at,delivered_at,reply_to_id,attachment_type,attachment_url,is_flagged";

async function loadConversations(supabase: ReturnType<typeof createUserClient>, userId: string) {
  let result: { data: any[] | null; error: any } = await supabase
    .from("conversations")
    .select(fullConversationSelect)
    .or(`user_a.eq.${userId},user_b.eq.${userId}`)
    .order("last_message_at", { ascending: false })
    .limit(100);

  if (result.error) {
    result = await supabase
      .from("conversations")
      .select(minimalConversationSelect)
      .or(`user_a.eq.${userId},user_b.eq.${userId}`)
      .order("last_message_at", { ascending: false })
      .limit(100);
  }

  if (result.error) throw result.error;
  return result.data ?? [];
}

async function loadProfiles(
  supabase: ReturnType<typeof createUserClient>,
  ids: string[],
) {
  const uniqueIds = Array.from(new Set(ids.filter(Boolean)));
  if (!uniqueIds.length) return [];

  const [chat, publicProfiles] = await Promise.all([
    supabase
      .from("profiles_chat")
      .select("id,display_name,avatar_url,bio,verification_type,is_admin,last_seen_at")
      .in("id", uniqueIds),
    supabase
      .from("profiles_public")
      .select("id,display_name,avatar_url,bio,verification_type,is_admin")
      .in("id", uniqueIds),
  ]);

  const byId = new Map<string, any>();
  for (const profile of publicProfiles.data ?? []) byId.set(profile.id, profile);
  for (const profile of chat.data ?? []) byId.set(profile.id, profile);
  return Array.from(byId.values());
}

export const Route = createFileRoute("/api/mobile/community")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        const auth = await authenticate(request);
        if (!auth) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }
        // Community and private conversations are not public read-only content.
        if (!(await hasAgeReadAccess(auth.supabase, auth.userId))) {
          return adultAccessDeniedResponse({ "Cache-Control": "no-store" });
        }

        try {
          const url = new URL(request.url);
          const conversationId = url.searchParams.get("conversationId")?.trim() || "";
          const { supabase, userId } = auth;

          if (conversationId) {
            const conversationResult = await supabase
              .from("conversations")
              .select(fullConversationSelect)
              .eq("id", conversationId)
              .maybeSingle();

            let conversation: any = conversationResult.data;
            if (conversationResult.error || !conversation) {
              const minimal = await supabase
                .from("conversations")
                .select(minimalConversationSelect)
                .eq("id", conversationId)
                .maybeSingle();
              if (minimal.error) throw minimal.error;
              conversation = minimal.data;
            }

            if (
              !conversation ||
              (conversation.user_a !== userId && conversation.user_b !== userId)
            ) {
              return Response.json({ ok: false, error: "not_found" }, { status: 404 });
            }

            const messages = await supabase
              .from("messages")
              .select(messageSelect)
              .eq("conversation_id", conversationId)
              .order("created_at", { ascending: true })
              .limit(200);
            if (messages.error) throw messages.error;

            const otherId =
              conversation.user_a === userId
                ? conversation.user_b
                : conversation.user_a;
            const profiles = await loadProfiles(supabase, [otherId]);

            return Response.json(
              {
                ok: true,
                conversation,
                profiles,
                messages: messages.data ?? [],
              },
              { headers: { "Cache-Control": "no-store" } },
            );
          }

          const conversations = await loadConversations(supabase, userId);
          const otherIds = conversations.map((row: any) =>
            row.user_a === userId ? row.user_b : row.user_a,
          );
          const profiles = await loadProfiles(supabase, otherIds);

          return Response.json(
            {
              ok: true,
              conversations,
              profiles,
              messages: [],
            },
            { headers: { "Cache-Control": "no-store" } },
          );
        } catch (error) {
          console.error(
            "[mobile-community] GET failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            { ok: false, error: "community_unavailable" },
            { status: 503 },
          );
        }
      },

      POST: async ({ request }) => {
        const auth = await authenticate(request);
        if (!auth) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }
        if (!(await hasSocialAccess(auth.supabase, auth.userId))) {
          return adultAccessDeniedResponse({ "Cache-Control": "no-store" });
        }

        try {
          const raw = await request.json();
          const action = typeof raw?.action === "string" ? raw.action : "";
          if (action === "add_video_comment" || action === "add_product_comment") {
            const content = typeof raw?.content === "string" ? raw.content.trim() : "";
            const videoId = typeof raw?.videoId === "string" ? raw.videoId : "";
            const productId = typeof raw?.productId === "string" ? raw.productId : "";
            const parentId = typeof raw?.parentId === "string" ? raw.parentId : null;
            if (!content || content.length > 1000 ||
              (action === "add_video_comment" && !videoId) ||
              (action === "add_product_comment" && !productId)) {
              return Response.json({ ok: false, error: "invalid_comment" }, { status: 400 });
            }
            const moderation = await moderateCommunityText({
              text: content,
              surface: "comment",
              userId: auth.userId,
            });
            if (moderation.decision !== "allow") {
              return Response.json(
                { ok: false, error: moderation.error === "provider_unavailable" ? "moderation_unavailable" : "comment_needs_review" },
                { status: 422 },
              );
            }

            const table = action === "add_video_comment" ? "video_comments" : "product_comments";
            const payload = action === "add_video_comment"
              ? { video_id: videoId, user_id: auth.userId, content, parent_id: parentId }
              : { product_id: productId, user_id: auth.userId, content, parent_id: parentId };
            const { error } = await auth.supabase.from(table).insert(payload as any);
            if (error) throw error;
            return Response.json({ ok: true }, { headers: { "Cache-Control": "no-store" } });
          }

          if (action !== "send_message") {
            return Response.json({ ok: false, error: "unsupported_action" }, { status: 400 });
          }

          const conversationId =
            typeof raw?.conversationId === "string" ? raw.conversationId.trim() : "";
          const content =
            typeof raw?.content === "string" ? raw.content.trim() : "";
          if (!conversationId || !content || content.length > 5000) {
            return Response.json({ ok: false, error: "invalid_message" }, { status: 400 });
          }

          const { data: conversation, error: conversationError } = await auth.supabase
            .from("conversations")
            .select("id,user_a,user_b,status")
            .eq("id", conversationId)
            .maybeSingle();
          if (conversationError || !conversation ||
            (conversation.user_a !== auth.userId && conversation.user_b !== auth.userId)) {
            return Response.json({ ok: false, error: "conversation_not_found" }, { status: 404 });
          }
          if (conversation.status !== "accepted") {
            return Response.json({ ok: false, error: "conversation_not_accepted" }, { status: 403 });
          }

          const moderation = await moderateCommunityText({
            text: content,
            surface: "direct_message",
            userId: auth.userId,
          });
          if (moderation.decision !== "allow") {
            return Response.json(
              { ok: false, error: moderation.error === "provider_unavailable" ? "moderation_unavailable" : "message_needs_review" },
              { status: 422 },
            );
          }

          const { data, error } = await auth.supabase
            .from("messages")
            .insert({
              conversation_id: conversationId,
              sender_id: auth.userId,
              content,
            })
            .select(messageSelect)
            .single();

          if (error) throw error;

          return Response.json(
            { ok: true, message: data },
            { headers: { "Cache-Control": "no-store" } },
          );
        } catch (error) {
          console.error(
            "[mobile-community] POST failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            { ok: false, error: "message_unavailable" },
            { status: 503 },
          );
        }
      },
    },
  },
});

