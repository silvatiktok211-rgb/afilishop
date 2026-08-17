import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

const analyticsInput = z.object({
  days: z.union([z.literal(7), z.literal(30)]).default(30),
});

const topProductSchema = z.object({
  id: z.string().uuid(),
  title: z.string(),
  image_url: z.string().nullable(),
  views: z.coerce.number().int().nonnegative(),
  clicks: z.coerce.number().int().nonnegative(),
  ctr_pct: z.coerce.number().nonnegative(),
});

const analyticsSchema = z.object({
  product_views: z.coerce.number().int().nonnegative(),
  product_clicks: z.coerce.number().int().nonnegative(),
  product_ctr_pct: z.coerce.number().nonnegative(),
  video_views: z.coerce.number().int().nonnegative(),
  lifetime_video_views: z.coerce.number().int().nonnegative(),
  lifetime_video_likes: z.coerce.number().int().nonnegative(),
  product_count: z.coerce.number().int().nonnegative(),
  video_count: z.coerce.number().int().nonnegative(),
  top_products: z.array(topProductSchema),
  generated_at: z.string(),
});

export type CreatorVipAnalytics = z.infer<typeof analyticsSchema> & {
  days: 7 | 30;
};

/**
 * Private creator analytics. The database RPC derives the owner from auth.uid()
 * and enforces PRO/VIP (or staff) before reading aggregate engagement data.
 */
export const getCreatorVipAnalytics = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => analyticsInput.parse(input))
  .handler(async ({ data, context }): Promise<CreatorVipAnalytics> => {
    const since = new Date(
      Date.now() - data.days * 24 * 60 * 60 * 1000,
    ).toISOString();
    const { data: raw, error } = await (context.supabase as any).rpc(
      "get_creator_vip_analytics",
      { _since: since },
    );

    if (error) throw new Error(error.message);

    const parsed = analyticsSchema.safeParse(raw);
    if (!parsed.success) {
      console.error(
        "Invalid creator analytics payload",
        parsed.error.flatten(),
      );
      throw new Error("Não foi possível carregar as métricas do perfil.");
    }

    return { ...parsed.data, days: data.days };
  });
