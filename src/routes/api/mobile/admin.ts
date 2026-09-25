import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

async function authorize(request: Request) {
  const authHeader = request.headers.get("authorization") || "";
  const accessToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
  if (!accessToken) return null;
  const supabase = createClient(
    process.env.SUPABASE_URL!,
    process.env.SUPABASE_PUBLISHABLE_KEY || process.env.SUPABASE_ANON_KEY!,
    {
      global: { headers: { Authorization: `Bearer ${accessToken}` } },
      auth: { persistSession: false, autoRefreshToken: false },
    },
  );
  const { data: userData, error } = await supabase.auth.getUser(accessToken);
  if (error || !userData.user) return null;
  const { data: role } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", userData.user.id)
    .eq("role", "admin")
    .maybeSingle();
  return role?.role === "admin" ? { supabase, userId: userData.user.id } : null;
}

const MONETIZATION_DEFINITIONS = [
  {
    key: "premium_extra_slot_price",
    label: "Slot extra VIP",
    description: "Preço unitário de um slot adicional de produto.",
    defaultValue: 4.90,
    valueType: "currency",
    min: 0.01,
    max: 10000,
  },
  {
    key: "vip_extra_search_price",
    label: "Busca extra da IA VIP",
    description: "Preço de cada busca adicional depois do limite do plano.",
    defaultValue: 3.00,
    valueType: "currency",
    min: 0.01,
    max: 10000,
  },
  {
    key: "commercial_monthly_price",
    label: "Conta comercial mensal",
    description: "Mensalidade de acesso ao painel comercial.",
    defaultValue: 19.90,
    valueType: "currency",
    min: 0,
    max: 100000,
  },
  {
    key: "commercial_base_slots",
    label: "Slots incluídos na conta comercial",
    description: "Quantidade de anúncios que a empresa pode manter ativos ao mesmo tempo.",
    defaultValue: 3,
    valueType: "integer",
    min: 1,
    max: 1000,
  },
  {
    key: "commercial_extra_slot_price",
    label: "Slot extra comercial",
    description: "Preço mensal de cada slot adicional de anúncio.",
    defaultValue: 4.90,
    valueType: "currency",
    min: 0.01,
    max: 10000,
  },
  {
    key: "commercial_qualified_view_price",
    label: "Visualização qualificada de anúncio",
    description: "Valor descontado do saldo da empresa por visualização qualificada.",
    defaultValue: 0.02,
    valueType: "currency",
    min: 0.001,
    max: 100,
  },
  {
    key: "commercial_min_campaign_budget",
    label: "Orçamento mínimo de campanha",
    description: "Valor mínimo que uma empresa precisa reservar para iniciar uma campanha.",
    defaultValue: 10.00,
    valueType: "currency",
    min: 1,
    max: 1000000,
  },
  {
    key: "video_watch_reward_points",
    label: "Moedas por vídeo assistido",
    description: "Quantidade de moedas creditadas quando uma visualização de vídeo é recompensada.",
    defaultValue: 1,
    valueType: "integer",
    min: 1,
    max: 1000,
  },
  {
    key: "video_watch_daily_cap",
    label: "Limite diário de recompensas",
    description: "Quantidade máxima de vídeos recompensados por usuário a cada dia.",
    defaultValue: 20,
    valueType: "integer",
    min: 1,
    max: 10000,
  },
] as const;

const numericSettingValue = (value: unknown, fallback: number) => {
  const raw =
    typeof value === "object" && value !== null && "value" in value
      ? (value as { value?: unknown }).value
      : value;
  const numberValue = typeof raw === "number" ? raw : Number(raw);
  return Number.isFinite(numberValue) ? numberValue : fallback;
};

const adminPayloadSchema = z.discriminatedUnion("action", [
  z.object({ action: z.literal("deactivate_video"), id: z.string().uuid() }),
  z.object({
    action: z.literal("set_role"),
    userId: z.string().uuid(),
    role: z.enum(["admin", "editor", "user"]),
  }),
  z.object({
    action: z.literal("create_banner"),
    type: z.enum(["image", "video"]).optional(),
    title: z.string().max(160).optional(),
    subtitle: z.string().max(300).optional(),
    mediaUrl: z.string().url().max(2048),
    linkUrl: z.string().url().max(2048).optional().or(z.literal("")),
    isActive: z.boolean().optional(),
    sortOrder: z.number().int().min(-10000).max(10000).optional(),
  }),
  z.object({
    action: z.literal("update_banner"),
    id: z.string().uuid(),
    type: z.enum(["image", "video"]).optional(),
    title: z.string().max(160).optional(),
    subtitle: z.string().max(300).optional(),
    mediaUrl: z.string().url().max(2048).optional(),
    linkUrl: z.string().url().max(2048).optional().or(z.literal("")),
    isActive: z.boolean().optional(),
    sortOrder: z.number().int().min(-10000).max(10000).optional(),
  }),
  z.object({ action: z.literal("delete_banner"), id: z.string().uuid() }),
  z.object({
    action: z.literal("update_plan_pricing"),
    id: z.string().uuid(),
    priceBrl: z.number().finite().min(0).max(1000000),
    slots: z.number().int().min(0).max(10000),
    durationDays: z.number().int().min(1).max(3650),
    isActive: z.boolean(),
  }),
  z.object({
    action: z.literal("update_monetization_setting"),
    key: z.string().min(1).max(100),
    numericValue: z.number().finite().min(0).max(1000000),
  }),
  z.object({
    action: z.literal("approve_commercial_account"),
    userId: z.string().uuid(),
    reviewNote: z.string().max(500).optional(),
  }),
  z.object({
    action: z.literal("reject_commercial_account"),
    userId: z.string().uuid(),
    reviewNote: z.string().max(500).optional(),
  }),
]);

type AdminPayload = z.infer<typeof adminPayloadSchema>;

const optionalText = (value: string | undefined) => {
  if (value === undefined) return undefined;
  const trimmed = value.trim();
  return trimmed || null;
};

export const Route = createFileRoute("/api/mobile/admin")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        const auth = await authorize(request);
        if (!auth) return Response.json({ ok: false, error: "forbidden" }, { status: 403 });
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const adminDb = supabaseAdmin as any;
        const [products, videos, profiles, banners, notifications, lives, plans, pricingRows, commercialAccounts, commercialDocuments] = await Promise.all([
          supabaseAdmin.from("products").select("id", { count: "exact", head: true }),
          supabaseAdmin.from("social_videos").select("id", { count: "exact", head: true }).eq("is_active", true),
          supabaseAdmin.from("profiles").select("id,display_name,avatar_url,created_at").order("created_at", { ascending: false }).limit(100),
          supabaseAdmin.from("banners").select("id,type,title,subtitle,media_url,link_url,is_active,sort_order").order("sort_order", { ascending: true }).limit(100),
          supabaseAdmin.from("notifications").select("id", { count: "exact", head: true }).is("read_at", null),
          supabaseAdmin.from("lives").select("id", { count: "exact", head: true }).eq("is_live", true),
          supabaseAdmin
            .from("subscription_plans")
            .select("id,code,name,price_brl,slots,tier,duration_days,is_active,benefits")
            .order("tier", { ascending: true }),
          supabaseAdmin
            .from("site_settings")
            .select("key,value")
            .in("key", MONETIZATION_DEFINITIONS.map((item) => item.key)),
          adminDb
            .from("commercial_accounts")
            .select("user_id,account_type,company_name,cnpj,website,segment,status,billing_status,billing_expires_at,billing_provider,review_note,approved_at,approved_by,created_at,updated_at")
            .order("created_at", { ascending: false })
            .limit(200),
          adminDb
            .from("commercial_account_documents")
            .select("id,user_id,kind,storage_path,file_name,content_type,size_bytes,created_at,updated_at")
            .order("created_at", { ascending: true })
            .limit(1000),
        ]);
        const pricingMap = new Map(
          (pricingRows.data || []).map((row: any) => [String(row.key), row.value]),
        );
        return Response.json({
          ok: true,
          stats: {
            products: products.count || 0,
            videos: videos.count || 0,
            users: profiles.data?.length || 0,
            unreadNotifications: notifications.count || 0,
            activeLives: lives.count || 0,
          },
          users: profiles.data || [],
          banners: banners.data || [],
          plans: plans.data || [],
          monetization: MONETIZATION_DEFINITIONS.map((definition) => ({
            key: definition.key,
            label: definition.label,
            description: definition.description,
            value: numericSettingValue(pricingMap.get(definition.key), definition.defaultValue),
            valueType: definition.valueType,
          })),
          commercialAccounts: (commercialAccounts.data || []).sort((a: any, b: any) => {
            const order: Record<string, number> = { pending: 0, approved: 1, rejected: 2, suspended: 3 };
            const statusDiff = (order[String(a.status)] ?? 9) - (order[String(b.status)] ?? 9);
            if (statusDiff !== 0) return statusDiff;
            return String(b.created_at || "").localeCompare(String(a.created_at || ""));
          }),
          commercialDocuments: commercialDocuments.data || [],
        });
      },
      POST: async ({ request }) => {
        const auth = await authorize(request);
        if (!auth) return Response.json({ ok: false, error: "forbidden" }, { status: 403 });
        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }
        const parsed = adminPayloadSchema.safeParse(raw);
        if (!parsed.success) {
          return Response.json({ ok: false, error: "invalid_payload" }, { status: 400 });
        }
        const payload: AdminPayload = parsed.data;
        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const adminDb = supabaseAdmin as any;
        try {
          if (payload.action === "deactivate_video" && payload.id) {
            const { error } = await supabaseAdmin
              .from("social_videos")
              .update({ is_active: false })
              .eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "set_role") {
            // Insert the target role first, then remove stale roles. This avoids
            // leaving the account with no role if the second operation fails.
            const { error: upsertError } = await supabaseAdmin
              .from("user_roles")
              .upsert(
                { user_id: payload.userId, role: payload.role },
                { onConflict: "user_id,role" },
              );
            if (upsertError) throw upsertError;

            const { error: cleanupError } = await supabaseAdmin
              .from("user_roles")
              .delete()
              .eq("user_id", payload.userId)
              .neq("role", payload.role);
            if (cleanupError) throw cleanupError;

            const { error: profileError } = await supabaseAdmin
              .from("profiles")
              .update({
                role: payload.role,
                is_admin: payload.role === "admin",
              })
              .eq("id", payload.userId);
            if (profileError) throw profileError;
          } else if (payload.action === "create_banner") {
            const title = optionalText(payload.title);
            const mediaUrl = optionalText(payload.mediaUrl);
            if (!mediaUrl) {
              return Response.json({ ok: false, error: "banner_media_required" }, { status: 400 });
            }
            const { error } = await supabaseAdmin.from("banners").insert({
              type: payload.type === "video" ? "video" : "image",
              media_url: mediaUrl,
              title: title ?? null,
              subtitle: optionalText(payload.subtitle) ?? null,
              link_url: optionalText(payload.linkUrl) ?? null,
              is_active: payload.isActive ?? true,
              sort_order:
                typeof payload.sortOrder === "number" && Number.isFinite(payload.sortOrder)
                  ? payload.sortOrder
                  : 0,
              created_by: auth.userId,
            });
            if (error) throw error;
          } else if (payload.action === "update_banner" && payload.id) {
            const update: {
              type?: string;
              title?: string | null;
              subtitle?: string | null;
              media_url?: string;
              link_url?: string | null;
              is_active?: boolean;
              sort_order?: number;
            } = {};
            if (payload.type !== undefined) update.type = payload.type === "video" ? "video" : "image";
            if (payload.title !== undefined) update.title = optionalText(payload.title) ?? null;
            if (payload.subtitle !== undefined) update.subtitle = optionalText(payload.subtitle) ?? null;
            if (payload.mediaUrl !== undefined) {
              const mediaUrl = optionalText(payload.mediaUrl);
              if (!mediaUrl) {
                return Response.json({ ok: false, error: "banner_media_required" }, { status: 400 });
              }
              update.media_url = mediaUrl;
            }
            if (payload.linkUrl !== undefined) update.link_url = optionalText(payload.linkUrl) ?? null;
            if (payload.isActive !== undefined) update.is_active = payload.isActive;
            if (typeof payload.sortOrder === "number" && Number.isFinite(payload.sortOrder)) {
              update.sort_order = payload.sortOrder;
            }
            if (Object.keys(update).length === 0) {
              return Response.json({ ok: false, error: "empty_banner_update" }, { status: 400 });
            }
            const { error } = await supabaseAdmin.from("banners").update(update).eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "delete_banner" && payload.id) {
            const { error } = await supabaseAdmin.from("banners").delete().eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "update_plan_pricing") {
            const { error } = await supabaseAdmin
              .from("subscription_plans")
              .update({
                price_brl: payload.priceBrl,
                slots: payload.slots,
                duration_days: payload.durationDays,
                is_active: payload.isActive,
              })
              .eq("id", payload.id);
            if (error) throw error;
          } else if (payload.action === "update_monetization_setting") {
            const definition = MONETIZATION_DEFINITIONS.find(
              (item) => item.key === payload.key,
            );
            if (!definition) {
              return Response.json({ ok: false, error: "unknown_monetization_key" }, { status: 400 });
            }
            let nextValue = payload.numericValue;
            if (definition.valueType === "integer") nextValue = Math.round(nextValue);
            if (nextValue < definition.min || nextValue > definition.max) {
              return Response.json({ ok: false, error: "monetization_value_out_of_range" }, { status: 400 });
            }
            const { error } = await supabaseAdmin
              .from("site_settings")
              .upsert(
                {
                  key: definition.key,
                  value: nextValue,
                  updated_at: new Date().toISOString(),
                },
                { onConflict: "key" },
              );
            if (error) throw error;
          } else if (payload.action === "approve_commercial_account") {
            const { data: requiredDocuments, error: documentError } = await adminDb
              .from("commercial_account_documents")
              .select("kind")
              .eq("user_id", payload.userId)
              .in("kind", ["responsible_id", "activity_proof"]);
            if (documentError) throw documentError;
            const requiredKinds = new Set((requiredDocuments || []).map((item: any) => String(item.kind)));
            if (!requiredKinds.has("responsible_id") || !requiredKinds.has("activity_proof")) {
              return Response.json(
                { ok: false, error: "commercial_required_documents_missing" },
                { status: 400 },
              );
            }

            const now = new Date().toISOString();
            const { data: updated, error } = await adminDb
              .from("commercial_accounts")
              .update({
                status: "approved",
                approved_at: now,
                approved_by: auth.userId,
                review_note: optionalText(payload.reviewNote) ?? null,
              })
              .eq("user_id", payload.userId)
              .eq("status", "pending")
              .select("user_id,company_name")
              .maybeSingle();
            if (error) throw error;
            if (!updated) {
              return Response.json({ ok: false, error: "commercial_request_not_found" }, { status: 404 });
            }
            const { error: notificationError } = await supabaseAdmin
              .from("notifications")
              .insert({
                user_id: payload.userId,
                title: "Conta comercial aprovada",
                body: "Sua solicitação foi aprovada. Abra Conta comercial e finalize a assinatura pela Google Play para liberar anúncios.",
                type: "admin",
                link: "commercial-account",
                is_system_protected: true,
              });
            if (notificationError) {
              console.warn("[admin] commercial approval notification failed", notificationError);
            }
          } else if (payload.action === "reject_commercial_account") {
            const { data: updated, error } = await adminDb
              .from("commercial_accounts")
              .update({
                status: "rejected",
                review_note: optionalText(payload.reviewNote) ?? "Solicitação não aprovada. Revise os dados e envie novamente.",
                approved_at: null,
                approved_by: null,
              })
              .eq("user_id", payload.userId)
              .eq("status", "pending")
              .select("user_id")
              .maybeSingle();
            if (error) throw error;
            if (!updated) {
              return Response.json({ ok: false, error: "commercial_request_not_found" }, { status: 404 });
            }
            const { error: notificationError } = await supabaseAdmin
              .from("notifications")
              .insert({
                user_id: payload.userId,
                title: "Solicitação comercial revisada",
                body: optionalText(payload.reviewNote) ?? "Revise os dados da conta comercial e envie novamente.",
                type: "admin",
                link: "commercial-account",
                is_system_protected: true,
              });
            if (notificationError) {
              console.warn("[admin] commercial rejection notification failed", notificationError);
            }
          } else {
            return Response.json({ ok: false, error: "unknown_action" }, { status: 400 });
          }
          return Response.json({ ok: true });
        } catch (error) {
          console.error("[mobile-admin] action failed", error instanceof Error ? error.name : "unknown_error");
          return Response.json(
            { ok: false, error: "admin_action_failed" },
            { status: 400 },
          );
        }
      },
    },
  },
});
