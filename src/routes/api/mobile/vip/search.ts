import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { adultAccessDeniedResponse, hasVerifiedAdultAccess } from "@/lib/srv/age-assurance.server";

const searchSchema = z.object({
  action: z.literal("search").optional(),
  query: z.string().trim().min(2).max(2048),
  expand: z.boolean().optional().default(false),
});

const payloadSchema = z.discriminatedUnion("action", [
  z.object({ action: z.literal("config") }),
  z.object({ action: z.literal("usage") }),
  z.object({
    action: z.literal("select"),
    productId: z.string().trim().min(3).max(64),
    permalink: z.string().trim().max(2048).optional(),
    title: z.string().trim().max(500).optional(),
    thumbnail: z.string().trim().max(2048).optional(),
    price: z.number().nonnegative().optional(),
  }),
  z.object({
    action: z.literal("detail"),
    productId: z.string().trim().min(3).max(64),
    pendingId: z.string().uuid().optional(),
  }),
  z.object({
    action: z.literal("validate"),
    pendingId: z.string().uuid(),
    affiliateUrl: z.string().trim().min(8).max(2048),
  }),
  z.object({
    action: z.literal("publish"),
    pendingId: z.string().uuid(),
    affiliateUrl: z.string().trim().min(8).max(2048),
  }),
  z.object({
    action: z.literal("delete"),
    slotNumber: z.number().int().min(1).max(100),
  }),
]);

function stringSetting(value: unknown, fallback: string): string {
  return typeof value === "string" && value.trim() ? value.trim() : fallback;
}

function booleanSetting(value: unknown, fallback: boolean): boolean {
  if (typeof value === "boolean") return value;
  if (typeof value === "string") {
    if (value.toLowerCase() === "true") return true;
    if (value.toLowerCase() === "false") return false;
  }
  return fallback;
}

async function readAssistantConfig(supabase: ReturnType<typeof createClient>) {
  const keys = [
    "ai_assistant_avatar_url",
    "ai_assistant_name",
    "ai_assistant_enabled",
    "ai_assistant_status_message",
  ];
  const { data } = await supabase.from("site_settings").select("key,value").in("key", keys);
  const values = new Map((data || []).map((row: any) => [String(row.key), row.value]));
  const enabled = booleanSetting(values.get("ai_assistant_enabled"), true);

  return {
    name: stringSetting(values.get("ai_assistant_name"), "IA AfiliShop"),
    avatarUrl: stringSetting(values.get("ai_assistant_avatar_url"), ""),
    enabled,
    statusMessage: stringSetting(
      values.get("ai_assistant_status_message"),
      enabled ? "Online agora" : "Em manutenção",
    ),
  };
}

export const Route = createFileRoute("/api/mobile/vip/search")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        const accessToken = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
        if (!accessToken) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY;
        if (!url || !key) {
          return Response.json({ ok: false, error: "server_not_configured" }, { status: 503 });
        }

        const supabase = createClient(url, key, {
          global: { headers: { Authorization: `Bearer ${accessToken}` } },
          auth: { persistSession: false, autoRefreshToken: false },
        });
        const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
        if (userError || !userData.user) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        // VIP search, affiliate validation/publication and slot management are
        // 18+ features. Enforce this on the server as well as in Android UI.
        if (!(await hasVerifiedAdultAccess(supabase, userData.user.id))) {
          return adultAccessDeniedResponse({
            "Cache-Control": "no-store",
            "X-Content-Type-Options": "nosniff",
          });
        }

        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }

        const legacySearch = searchSchema.safeParse(raw);
        const actionPayload = payloadSchema.safeParse(raw);
        if (!legacySearch.success && !actionPayload.success) {
          return Response.json(
            { ok: false, error: "invalid_request", message: "Solicitação inválida para a IA VIP." },
            { status: 400 },
          );
        }

        try {
          const {
            assistantGetUsage,
            assistantSearch,
            assistantSelectProduct,
            assistantFetchProductDetail,
            assistantValidateAffiliate,
            assistantPublish,
            deleteMLProduct,
          } = await import("@/lib/srv/vip-engine.functions");

          let result: unknown;
          if (legacySearch.success) {
            result = await assistantSearch({
              data: { query: legacySearch.data.query, expand: legacySearch.data.expand },
            });
          } else if (actionPayload.success) {
            const data = actionPayload.data;
            switch (data.action) {
              case "config":
                result = { ok: true, config: await readAssistantConfig(supabase) };
                break;
              case "usage":
                result = { ok: true, usage: await assistantGetUsage() };
                break;
              case "select":
                result = await assistantSelectProduct({
                  data: {
                    productId: data.productId,
                    permalink: data.permalink,
                    title: data.title,
                    thumbnail: data.thumbnail,
                    price: data.price,
                  },
                });
                break;
              case "detail":
                result = await assistantFetchProductDetail({
                  data: { productId: data.productId, pendingId: data.pendingId },
                });
                break;
              case "validate":
                result = await assistantValidateAffiliate({
                  data: { pendingId: data.pendingId, affiliateUrl: data.affiliateUrl },
                });
                break;
              case "publish":
                result = await assistantPublish({
                  data: { pendingId: data.pendingId, affiliateUrl: data.affiliateUrl },
                });
                break;
              case "delete":
                result = await deleteMLProduct({ data: { slot_number: data.slotNumber } });
                break;
            }
          }

          return Response.json(result, {
            headers: {
              "Cache-Control": "no-store",
              "X-Content-Type-Options": "nosniff",
            },
          });
        } catch (error) {
          console.error("[mobile-vip] action failed", error instanceof Error ? error.name : "unknown_error");
          return Response.json(
            {
              ok: false,
              error: "vip_action_failed",
              message: "A IA VIP está temporariamente indisponível.",
            },
            {
              status: 500,
              headers: {
                "Cache-Control": "no-store",
                "X-Content-Type-Options": "nosniff",
              },
            },
          );
        }
      },
    },
  },
});
