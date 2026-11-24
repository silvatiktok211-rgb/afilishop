import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";
import { moderateCommunityText } from "@/lib/srv/openai-moderation.server";

const ML_BASE = "https://api.mercadolibre.com";

function getAdmin() {
  return createClient<Database>(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

function upgradeImg(url: string | null | undefined): string {
  return url ? url.replace(/-I\.(jpg|jpeg|png|webp)/i, "-O.$1") : "";
}

function normalizeMLB(value: string | null | undefined): string | null {
  const match = value?.match(/MLB-?(\d{6,15})/i);
  return match ? `MLB${match[1]}` : null;
}

const ML_HOST_ALLOWLIST = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.ar|mercadolibre\.com\.mx|meli\.la|mlstatic\.com)$/i;

function isAllowedMLHost(url: string): boolean {
  try {
    const u = new URL(url);
    if (u.protocol !== "https:" && u.protocol !== "http:") return false;
    return ML_HOST_ALLOWLIST.test(u.hostname);
  } catch {
    return false;
  }
}

async function resolveMLB(input: string): Promise<string | null> {
  const direct = normalizeMLB(input);
  if (direct) return direct;
  if (!/^https?:\/\//i.test(input)) return null;
  if (!isAllowedMLHost(input)) return null;
  try {
    const res = await fetch(input, { method: "GET", redirect: "follow", signal: AbortSignal.timeout(12000) });
    const decoded = decodeURIComponent(res.url || input);
    return normalizeMLB(decoded);
  } catch {
    return null;
  }
}

async function callML(path: string): Promise<Response> {
  return fetch(`${ML_BASE}${path}`, { headers: { Accept: "application/json" } });
}

const visitorEventSchema = z.object({
  productId: z.string().uuid(),
  visitorKey: z.string().uuid(),
});

async function productExists(productId: string) {
  const admin = getAdmin();
  const { data, error } = await admin
    .from("products")
    .select("id")
    .eq("id", productId)
    .maybeSingle();
  return !error && !!data;
}

export const trackProductDetailView = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) => visitorEventSchema.parse(input))
  .handler(async ({ data }) => {
    if (!(await productExists(data.productId))) return { ok: false as const };

    const admin = getAdmin();
    const viewedDay = new Date().toISOString().slice(0, 10);
    const { error } = await admin.from("product_views").upsert(
      {
        product_id: data.productId,
        visitor_key: data.visitorKey,
        viewed_day: viewedDay,
      } as any,
      {
        onConflict: "product_id,visitor_key,viewed_day",
        ignoreDuplicates: true,
      },
    );

    return { ok: !error };
  });

export const trackProductOutboundClick = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) =>
    visitorEventSchema
      .extend({ storeName: z.string().trim().min(1).max(80).default("Direct") })
      .parse(input),
  )
  .handler(async ({ data }) => {
    if (!(await productExists(data.productId))) return { ok: false as const };

    const admin = getAdmin();
    const clickedDay = new Date().toISOString().slice(0, 10);
    const { error } = await admin.from("product_clicks").upsert(
      {
        product_id: data.productId,
        visitor_key: data.visitorKey,
        clicked_day: clickedDay,
        store_name: data.storeName,
      } as any,
      {
        onConflict: "product_id,visitor_key,clicked_day",
        ignoreDuplicates: true,
      },
    );

    return { ok: !error };
  });

export const listProductComments = createServerFn({ method: "GET" })
  .inputValidator((input: unknown) => z.object({ productId: z.string().uuid() }).parse(input))
  .handler(async ({ data }) => {
    const admin = getAdmin();
    const { data: comments, error } = await admin
      .from("product_comments")
      .select("*")
      .eq("product_id", data.productId)
      .order("is_promoted", { ascending: false })
      .order("created_at", { ascending: false });

    if (error) throw new Error(error.message);

    const userIds = Array.from(new Set((comments ?? []).map((c: any) => c.user_id).filter(Boolean)));
    const profilesMap: Record<string, { display_name: string | null; avatar_url: string | null }> = {};
    if (userIds.length) {
      const { data: profiles } = await admin.from("profiles").select("id, display_name, avatar_url").in("id", userIds);
      for (const profile of profiles ?? []) {
        profilesMap[(profile as any).id] = { display_name: (profile as any).display_name, avatar_url: (profile as any).avatar_url };
      }
    }

    return { comments: (comments ?? []).map((comment: any) => ({ ...comment, profile: profilesMap[comment.user_id] ?? null })) };
  });

export const addProductComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ productId: z.string().uuid(), content: z.string().max(1000).default(""), rating: z.number().min(1).max(5).nullable().optional(), parentId: z.string().uuid().nullable().optional(), imageUrl: z.string().url().nullable().optional() }).parse(input))
  .handler(async ({ data, context }) => {
    if (!data.content.trim() && !data.imageUrl) throw new Error("Escreva um comentário ou selecione uma foto.");
    const moderation = data.content.trim() ? await moderateCommunityText({
      text: data.content,
      surface: "comment",
      userId: context.userId,
    }) : { decision: "allow" as const };
    if (moderation.decision !== "allow") {
      surface: "comment",
      userId: context.userId,
    });
    if (moderation.decision !== "allow") {
      throw new Error("Seu comentário foi encaminhado para revisão por conter conteúdo que pode violar as regras da comunidade.");
    }
    const { error } = await context.supabase.from("product_comments").insert({
      product_id: data.productId,
      user_id: context.userId,
      content: data.content,
      rating: data.rating ?? null,
      parent_id: data.parentId ?? null,
      image_url: data.imageUrl ?? null,
    });
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const promoteProductComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ commentId: z.string().uuid(), promote: z.boolean() }).parse(input))
  .handler(async ({ data, context }) => {
    const { data: role } = await context.supabase.from("user_roles").select("role").eq("user_id", context.userId).eq("role", "admin").maybeSingle();
    if (!role) throw new Error("Forbidden");
    const { error } = await context.supabase.from("product_comments").update({ is_promoted: data.promote }).eq("id", data.commentId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteProductComment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ commentId: z.string().uuid() }).parse(input))
  .handler(async ({ data, context }) => {
    const { data: comment } = await context.supabase.from("product_comments").select("user_id").eq("id", data.commentId).single();
    const { data: role } = await context.supabase.from("user_roles").select("role").eq("user_id", context.userId).eq("role", "admin").maybeSingle();
    if (comment?.user_id !== context.userId && !role) throw new Error("Forbidden");
    const { error } = await context.supabase.from("product_comments").delete().eq("id", data.commentId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const getProductMLEnrichment = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ input: z.string().trim().min(3).max(2048) }).parse(input))
  .handler(async ({ data }) => {
    const mlbId = await resolveMLB(data.input);
    if (!mlbId) return { ok: false as const, pictures: [] as string[], error: "MLB id não encontrado" };
    try {
      const [itemRes, descRes] = await Promise.all([callML(`/items/${mlbId}`), callML(`/items/${mlbId}/description`)]);
      if (!itemRes.ok) return { ok: false as const, pictures: [] as string[], error: `HTTP ${itemRes.status}` };
      const item: any = await itemRes.json();
      const desc: any = descRes.ok ? await descRes.json() : null;
      const pictures = Array.isArray(item.pictures) ? item.pictures.map((p: any) => upgradeImg(p.secure_url || p.url)).filter(Boolean) : [];
      return {
        ok: true as const,
        ml_item_id: item.id as string,
        pictures,
        thumbnail: upgradeImg(item.secure_thumbnail || item.thumbnail) || pictures[0] || "",
        description: (desc?.plain_text || desc?.text || "").slice(0, 8000),
      };
    } catch (error: any) {
      return { ok: false as const, pictures: [] as string[], error: error?.message || "Falha ao enriquecer" };
    }
  });