import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { activatePlayBillingForUser } from "@/lib/srv/play-billing-core";

export const Route = createFileRoute("/api/mobile/billing/activate")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authHeader = request.headers.get("authorization") || "";
        const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
        if (!accessToken) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        const supabase = createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY!, { auth: { persistSession: false, autoRefreshToken: false } });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        let payload: { sku?: string; purchaseToken?: string };
        try {
          payload = (await request.json()) as { sku?: string; purchaseToken?: string };
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }
        if (!payload.sku || !payload.purchaseToken || payload.sku.length > 64 || payload.purchaseToken.length > 4096) {
          return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });
        }
        try {
          const result = await activatePlayBillingForUser(userData.user.id, payload.sku, payload.purchaseToken);
          return Response.json(result);
        } catch (error: any) {
          return Response.json({ ok: false, error: error?.message || "billing_activation_failed" }, { status: 400 });
        }
      },
    },
  },
});
