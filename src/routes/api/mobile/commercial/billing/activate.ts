import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { activateCommercialPlayBillingForUser } from "@/lib/srv/commercial-billing-core";
import { adultAccessDeniedResponse, hasVerifiedAdultAccess } from "@/lib/srv/age-assurance.server";

const payloadSchema = z.object({
  sku: z.string().min(1).max(80),
  purchaseToken: z.string().min(1).max(4096),
});

const headers = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

export const Route = createFileRoute("/api/mobile/commercial/billing/activate")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authHeader = request.headers.get("authorization") || "";
        const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
        if (!accessToken) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401, headers });
        }

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
        if (!url || !key) {
          return Response.json({ ok: false, error: "server_not_configured" }, { status: 503, headers });
        }

        const supabase = createClient(url, key, {
          global: { headers: { Authorization: `Bearer ${accessToken}` } },
          auth: { persistSession: false, autoRefreshToken: false },
        });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401, headers });
        }
        if (!(await hasVerifiedAdultAccess(supabase, userData.user.id))) {
          return adultAccessDeniedResponse(headers);
        }

        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400, headers });
        }
        const parsed = payloadSchema.safeParse(raw);
        if (!parsed.success) {
          return Response.json({ ok: false, error: "invalid_payload" }, { status: 400, headers });
        }

        try {
          const result = await activateCommercialPlayBillingForUser(
            userData.user.id,
            parsed.data.sku,
            parsed.data.purchaseToken,
          );
          return Response.json(result, { headers });
        } catch (error) {
          console.warn("[commercial-billing] activation failed", error);
          return Response.json(
            { ok: false, error: "commercial_billing_activation_failed" },
            { status: 400, headers },
          );
        }
      },
    },
  },
});
