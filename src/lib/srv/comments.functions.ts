import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";
import { moderateCommunityText } from "@/lib/srv/openai-moderation.server";

const commentSchema = z.object({
  productId: z.string().uuid(),
  content: z.string().min(1).max(1000),
  rating: z.number().min(1).max(5),
});

export const addComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => commentSchema.parse(d))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const moderation = await moderateCommunityText({ text: data.content, surface: "comment", userId });
    if (moderation.decision !== "allow") throw new Error("Seu comentário foi encaminhado para revisão por conter conteúdo que pode violar as regras da comunidade.");
    const { error } = await supabase.from("product_comments").insert({
      product_id: data.productId,
      user_id: userId,
      content: data.content,
      rating: data.rating,
    });
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const listComments = createServerFn({ method: "GET" })
  .inputValidator((d: unknown) => z.object({ productId: z.string().uuid() }).parse(d))
  .handler(async ({ data }) => {
    const { supabase } = await import("@/integrations/supabase/client");
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { data: comments, error } = await supabase
      .from("product_comments")
      .select("*")
      .eq("product_id", data.productId)
      .order("is_promoted", { ascending: false })
      .order("created_at", { ascending: false });

    if (error) throw new Error(error.message);

    const userIds = Array.from(new Set((comments ?? []).map((c: any) => c.user_id).filter(Boolean)));
    let profilesMap: Record<string, { display_name: string | null; avatar_url: string | null }> = {};
    if (userIds.length) {
      // Read only safe display columns via admin client (RLS now restricts authenticated reads to own row).
      const { data: profiles } = await supabaseAdmin
        .from("profiles")
        .select("id, display_name, avatar_url")
        .in("id", userIds);
      profilesMap = Object.fromEntries((profiles ?? []).map((p: any) => [p.id, { display_name: p.display_name, avatar_url: p.avatar_url }]));
    }

    const enriched = (comments ?? []).map((c: any) => ({ ...c, profile: profilesMap[c.user_id] ?? null }));
    return { comments: enriched };
  });

export const promoteComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ commentId: z.string().uuid(), promote: z.boolean() }).parse(d))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    // Check admin
    const { data: role } = await supabase.from("user_roles").select("role").eq("user_id", userId).eq("role", "admin").maybeSingle();
    if (!role) throw new Error("Forbidden");

    const { error } = await supabase.from("product_comments").update({ is_promoted: data.promote }).eq("id", data.commentId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ commentId: z.string().uuid() }).parse(d))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    // User can delete own, or admin can delete any
    const { data: comment } = await supabase.from("product_comments").select("user_id").eq("id", data.commentId).single();
    const { data: role } = await supabase.from("user_roles").select("role").eq("user_id", userId).eq("role", "admin").maybeSingle();
    
    if (comment?.user_id !== userId && !role) throw new Error("Forbidden");

    const { error } = await supabase.from("product_comments").delete().eq("id", data.commentId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });


const videoCommentSchema = z.object({
  videoId: z.string().uuid(),
  content: z.string().trim().min(1).max(500),
  parentId: z.string().uuid().nullable().optional(),
});

export const addVideoComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => videoCommentSchema.parse(d))
  .handler(async ({ data, context }) => {
    const moderation = await moderateCommunityText({
      text: data.content,
      surface: "comment",
      userId: context.userId,
    });
    if (moderation.decision !== "allow") {
      throw new Error("Seu comentário foi encaminhado para revisão por conter conteúdo que pode violar as regras da comunidade.");
    }
    const { error } = await context.supabase.from("video_comments").insert({
      video_id: data.videoId,
      user_id: context.userId,
      content: data.content,
      parent_id: data.parentId ?? null,
    });
    if (error) throw new Error(error.message);
    return { ok: true };
  });
