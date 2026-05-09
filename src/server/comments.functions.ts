import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";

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
    const { data: comments, error } = await supabase
      .from("product_comments")
      .select("*, profile:profiles(display_name, avatar_url)")
      .eq("product_id", data.productId)
      .order("is_promoted", { ascending: false })
      .order("created_at", { ascending: false });
    
    if (error) throw new Error(error.message);
    return { comments };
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
