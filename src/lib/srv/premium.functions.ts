import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

export const markPremiumTutorialDone = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;
    const { error } = await supabase
      .from("profiles")
      .update({ premium_tutorial_done: true })
      .eq("id", userId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const requestExtraSlots = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({
      qty: z.number().int().min(1).max(500),
      payment_method: z.enum(["pix", "google_play"]),
    }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    // Read price from settings (fallback 4.90)
    const { data: setting } = await supabase
      .from("site_settings")
      .select("value")
      .eq("key", "premium_extra_slot_price")
      .maybeSingle();
    const unit = Number((setting?.value as any) ?? 4.9) || 4.9;
    const total = +(unit * data.qty).toFixed(2);
    const { error, data: row } = await supabase
      .from("extra_slot_requests")
      .insert({
        user_id: userId,
        qty: data.qty,
        unit_price_brl: unit,
        total_brl: total,
        payment_method: data.payment_method,
      })
      .select()
      .single();
    if (error) throw new Error(error.message);
    return { request: row };
  });

export const getPremiumSettings = createServerFn({ method: "GET" })
  .handler(async () => {
    const { createClient } = await import("@supabase/supabase-js");
    const sb = createClient(
      process.env.SUPABASE_URL!,
      process.env.SUPABASE_PUBLISHABLE_KEY!,
      { auth: { storage: undefined as any, persistSession: false, autoRefreshToken: false } },
    );
    const { data } = await sb
      .from("site_settings")
      .select("key,value")
      .in("key", [
        "premium_tutorial_video_url",
        "premium_support_whatsapp",
        "premium_extra_slot_price",
      ]);
    const map: Record<string, any> = {};
    (data || []).forEach((r: any) => { map[r.key] = r.value; });
    return {
      videoUrl: (map.premium_tutorial_video_url as string) || "",
      whatsapp: (map.premium_support_whatsapp as string) || "",
      slotPrice: Number(map.premium_extra_slot_price ?? 4.9) || 4.9,
    };
  });
