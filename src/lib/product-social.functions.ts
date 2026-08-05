import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";

function getAdmin() {
  return createClient<Database>(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export type SocialProfile = { display_name: string | null; avatar_url: string | null };

/**
 * Feed social de um único produto: comentários (com respostas), fotos enviadas
 * por usuários e resumo das avaliações. Tudo escopado por product_id.
 */
export const getProductSocial = createServerFn({ method: "POST" })
  .inputValidator((input: unknown) =>
    z
      .object({
        productId: z.string().uuid(),
        limit: z.number().int().min(1).max(50).optional(),
        offset: z.number().int().min(0).max(5000).optional(),
        sort: z.enum(["relevant", "recent", "liked", "photos"]).optional(),
      })
      .parse(input),
  )
  .handler(async ({ data }) => {
    const admin = getAdmin();
    const limit = data.limit ?? 10;
    const offset = data.offset ?? 0;
    const sort = data.sort ?? "relevant";

    let rootQuery = admin
      .from("product_comments")
      .select("*", { count: "exact" })
      .eq("product_id", data.productId)
      .is("parent_id", null);

    if (sort === "photos") rootQuery = rootQuery.not("image_url", "is", null);

    if (sort === "recent") rootQuery = rootQuery.order("created_at", { ascending: false });
    else if (sort === "liked")
      rootQuery = rootQuery.order("likes_count", { ascending: false }).order("created_at", { ascending: false });
    else
      rootQuery = rootQuery
        .order("is_promoted", { ascending: false })
        .order("likes_count", { ascending: false })
        .order("created_at", { ascending: false });

    const { data: roots, count } = await rootQuery.range(offset, offset + limit - 1);
    const rootIds = (roots ?? []).map((c: any) => c.id);

    const [{ data: replies }, { data: photos }, { data: ratings }] = await Promise.all([
      rootIds.length
        ? admin
            .from("product_comments")
            .select("*")
            .in("parent_id", rootIds)
            .order("created_at", { ascending: true })
        : Promise.resolve({ data: [] as any[] } as any),
      admin
        .from("product_photos")
        .select("*")
        .eq("product_id", data.productId)
        .order("likes_count", { ascending: false })
        .order("created_at", { ascending: false })
        .limit(30),
      admin.from("product_ratings").select("rating").eq("product_id", data.productId),
    ]);

    const userIds = Array.from(
      new Set(
        [...(roots ?? []), ...(replies ?? []), ...(photos ?? [])]
          .map((r: any) => r.user_id)
          .filter(Boolean),
      ),
    );

    const profiles: Record<string, SocialProfile> = {};
    if (userIds.length) {
      const { data: rows } = await admin
        .from("profiles")
        .select("id, display_name, avatar_url")
        .in("id", userIds);
      for (const p of rows ?? []) {
        profiles[(p as any).id] = {
          display_name: (p as any).display_name,
          avatar_url: (p as any).avatar_url,
        };
      }
    }

    const dist: Record<1 | 2 | 3 | 4 | 5, number> = { 1: 0, 2: 0, 3: 0, 4: 0, 5: 0 };
    for (const r of (ratings ?? []) as any[]) {
      const v = Number(r.rating);
      if (v >= 1 && v <= 5) dist[v as 1 | 2 | 3 | 4 | 5] += 1;
    }
    const total = (ratings ?? []).length;
    const average = total
      ? Number(
          (
            (dist[1] * 1 + dist[2] * 2 + dist[3] * 3 + dist[4] * 4 + dist[5] * 5) /
            total
          ).toFixed(2),
        )
      : 0;

    const withProfile = (r: any) => ({ ...r, profile: profiles[r.user_id] ?? null });

    return {
      comments: (roots ?? []).map((r: any) => ({
        ...withProfile(r),
        replies: (replies ?? []).filter((x: any) => x.parent_id === r.id).map(withProfile),
      })),
      totalComments: count ?? 0,
      photos: (photos ?? []).map(withProfile),
      ratings: { average, total, distribution: dist },
    };
  });
