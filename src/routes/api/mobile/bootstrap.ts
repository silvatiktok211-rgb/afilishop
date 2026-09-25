import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

function createPublicClient() {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;

  if (!url || !key) {
    throw new Error("Supabase público não configurado.");
  }

  return createClient(url, key, {
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

export const Route = createFileRoute("/api/mobile/bootstrap")({
  server: {
    handlers: {
      GET: async () => {
        try {
          const supabase = createPublicClient();
          const [
            products,
            categories,
            banners,
            premiumProducts,
            profiles,
            videos,
            plans,
            planFeatures,
            siteSettings,
            contentSettings,
          ] = await Promise.all([
            supabase
              .from("products")
              .select(
                "id,title,price,currency,image_url,old_price,discount_percentage,free_shipping,affiliate_url,original_affiliate_url,priority_tier,category_id,created_at",
              )
              .order("priority_tier", { ascending: false })
              .order("created_at", { ascending: false })
              .limit(1000),
            supabase.from("categories").select("id,name,slug,icon").order("name").limit(1000),
            supabase
              .from("banners")
              .select("id,type,media_url,title,subtitle,link_url")
              .eq("is_active", true)
              .order("sort_order", { ascending: true })
              .limit(200),
            supabase
              .from("ml_products")
              .select(
                "id,ml_item_id,affiliate_link,original_affiliate_url,title,current_price,original_price,discount_percentage,thumbnail,images,user_id,availability",
              )
              .eq("availability", true)
              .order("last_updated", { ascending: false })
              .limit(500),
            supabase
              .from("profiles_public")
              .select("id,display_name,avatar_url,bio,verification_type,is_admin,followers_count,following_count")
              .limit(1000),
            supabase
              .from("social_videos")
              .select(
                "id,video_url,thumbnail_url,description,is_active,is_featured,product_id,product_external_url,product_title,product_price,product_image,shares_count,views_count,user_id,likes_count,comments_count,saves_count,created_at",
              )
              .eq("is_active", true)
              .order("created_at", { ascending: false })
              .limit(100),
            supabase
              .from("subscription_plans")
              .select("id,code,name,price_brl,slots,tier,duration_days,is_active,benefits")
              .eq("is_active", true)
              .order("sort_order", { ascending: true })
              .limit(100),
            supabase
              .from("plan_features")
              .select("key,name,min_tier,limit_value,limit_period,sort_order,is_active")
              .eq("is_active", true)
              .order("sort_order", { ascending: true })
              .limit(500),
            supabase.from("site_settings").select("key,value").limit(1000),
            supabase.from("content_settings").select("key,value").limit(1000),
          ]);

          const results = {
            products,
            categories,
            banners,
            premiumProducts,
            profiles,
            videos,
            plans,
            planFeatures,
            siteSettings,
            contentSettings,
          };

          const warnings = Object.entries(results)
            .filter(([, result]) => result.error)
            .map(([name]) => name);

          return Response.json(
            {
              generatedAt: new Date().toISOString(),
              products: products.data ?? [],
              categories: categories.data ?? [],
              banners: banners.data ?? [],
              premiumProducts: premiumProducts.data ?? [],
              profiles: profiles.data ?? [],
              videos: videos.data ?? [],
              plans: plans.data ?? [],
              planFeatures: planFeatures.data ?? [],
              siteSettings: siteSettings.data ?? [],
              contentSettings: contentSettings.data ?? [],
              warnings,
            },
            {
              status: products.error ? 503 : 200,
              headers: {
                "Cache-Control": "no-store",
              },
            },
          );
        } catch (error) {
          console.error(
            "[mobile-bootstrap] failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            {
              generatedAt: new Date().toISOString(),
              products: [],
              categories: [],
              banners: [],
              premiumProducts: [],
              profiles: [],
              videos: [],
              plans: [],
              planFeatures: [],
              siteSettings: [],
              contentSettings: [],
              warnings: ["bootstrap"],
            },
            {
              status: 503,
              headers: {
                "Cache-Control": "no-store",
              },
            },
          );
        }
      },
    },
  },
});
