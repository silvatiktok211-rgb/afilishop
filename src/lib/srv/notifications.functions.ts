import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";
import { sendFcmToTokens } from "./fcm.server";

const PROMO_NOTIFICATION_TYPES = new Set([
  "promo",
  "new_product",
  "abandoned_cart",
  "opportunity",
  "upgrade_suggestion",
]);
const PRICE_NOTIFICATION_TYPES = new Set([
  "price_drop",
  "price_up",
  "product_back",
  "price_reduction",
  "favorite_discount",
]);

async function collectFcmTokens(
  admin: ReturnType<typeof createClient<Database>>,
  scope: { all?: boolean; userIds?: string[] },
  notificationType: string,
): Promise<string[]> {
  let q = admin
    .from("profiles")
    .select("id,fcm_token")
    .not("fcm_token", "is", null);
  if (!scope.all && scope.userIds?.length) q = q.in("id", scope.userIds);
  const { data, error } = await q;
  if (error) {
    console.warn("[notifications] fetch fcm_tokens failed:", error);
    return [];
  }

  const profileRows = (data ?? []) as Array<{
    id: string;
    fcm_token: string | null;
  }>;
  if (profileRows.length === 0) return [];

  const { data: preferenceRows, error: preferenceError } = await admin
    .from("notification_preferences")
    .select("user_id,allow_promo,allow_price_alerts")
    .in(
      "user_id",
      profileRows.map((row) => row.id),
    );
  if (preferenceError) {
    console.warn(
      "[notifications] fetch notification preferences failed:",
      preferenceError,
    );
  }
  const preferencesByUser = new Map(
    (preferenceRows ?? []).map(
      (row: any) =>
        [
          row.user_id as string,
          {
            allowPromo: row.allow_promo !== false,
            allowPriceAlerts: row.allow_price_alerts !== false,
          },
        ] as const,
    ),
  );

  return Array.from(
    new Set(
      profileRows
        .filter((row) => {
          const preferences = preferencesByUser.get(row.id);
          if (PROMO_NOTIFICATION_TYPES.has(notificationType)) {
            return preferences?.allowPromo ?? true;
          }
          if (PRICE_NOTIFICATION_TYPES.has(notificationType)) {
            return preferences?.allowPriceAlerts ?? true;
          }
          return true;
        })
        .map((row) => row.fcm_token)
        .filter((t): t is string => !!t && t.length > 10),
    ),
  );
}

const sendSchema = z.object({
  title: z.string().min(1).max(120),
  body: z.string().max(500).optional(),
  type: z
    .enum([
      "admin",
      "promo",
      "new_product",
      "price_reduction",
      "abandoned_cart",
      "favorite_discount",
    ])
    .default("admin"),
  target: z.enum(["all", "user", "multiple"]),
  userEmail: z.string().email().optional(),
  userIds: z.array(z.string().uuid()).optional(),
  link: z.string().url().optional().or(z.string().length(0)),
});

async function assertAdminUser(context: any, source: string) {
  const { supabase, userId } = context;
  console.log(`[${source}] checking admin permission`, { userId });

  // Admin status is authoritative ONLY via the user_roles table.
  // Never trust profiles.role or profiles.is_admin for privileged decisions.
  const { data: roleRow, error: roleError } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();

  if (roleError) {
    console.error(`[${source}] user_roles admin check failed:`, roleError);
    throw new Error("Forbidden: não foi possível validar permissões.");
  }

  if (roleRow?.role !== "admin") {
    throw new Error("Forbidden: Acesso restrito a administradores.");
  }
}

export const sendAdminNotification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => sendSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "sendAdminNotification");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const uniqueTag = `afilishop-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;

    if (data.target === "all") {
      const { error } = await admin.from("notifications").insert({
        user_id: null,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
        link: data.link || null,
        is_system_protected: data.type === "admin",
      });
      if (error) throw new Error(error.message);

      const tokens = await collectFcmTokens(admin, { all: true }, data.type);
      const push = await sendFcmToTokens(tokens, {
        title: data.title,
        body: data.body,
        link: data.link || "/",
        tag: uniqueTag,
        type: data.type,
      });
      return { ok: true, sentTo: "all", push };
    }

    if (data.target === "multiple") {
      if (!data.userIds || data.userIds.length === 0) {
        throw new Error("Pelo menos um usuário deve ser selecionado");
      }
      const inserts = data.userIds.map((uid) => ({
        user_id: uid,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
        link: data.link || null,
        is_system_protected: data.type === "admin",
      }));
      const { error } = await admin.from("notifications").insert(inserts);
      if (error) throw new Error(error.message);

      const tokens = await collectFcmTokens(
        admin,
        { userIds: data.userIds },
        data.type,
      );
      const push = await sendFcmToTokens(tokens, {
        title: data.title,
        body: data.body,
        link: data.link || "/",
        tag: uniqueTag,
        type: data.type,
      });
      return { ok: true, sentTo: data.userIds.length, push };
    }

    if (data.target === "user") {
      if (!data.userEmail) {
        throw new Error("userEmail is required when target=user");
      }
      const { data: usersList, error: listErr } =
        await admin.auth.admin.listUsers({
          page: 1,
          perPage: 200,
        });
      if (listErr) throw new Error(listErr.message);
      const target = usersList.users.find(
        (u) => u.email?.toLowerCase() === data.userEmail!.toLowerCase(),
      );
      if (!target) throw new Error("Usuário não encontrado");

      const { error } = await admin.from("notifications").insert({
        user_id: target.id,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
        link: data.link || null,
        is_system_protected: data.type === "admin",
      });
      if (error) throw new Error(error.message);

      const tokens = await collectFcmTokens(
        admin,
        { userIds: [target.id] },
        data.type,
      );
      const push = await sendFcmToTokens(tokens, {
        title: data.title,
        body: data.body,
        link: data.link || "/",
        tag: uniqueTag,
        type: data.type,
      });
      return { ok: true, sentTo: target.id, push };
    }

    return { ok: false, error: "Alvo inválido" };
  });

const updateRoleSchema = z.object({
  userId: z.string().uuid(),
  role: z.enum(["admin", "editor", "user"]),
});

export const setUserRole = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => updateRoleSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "setUserRole");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    // Insert the requested role before removing stale roles so a transient
    // failure cannot leave the account without any authorization row.
    const { error: upsertError } = await admin
      .from("user_roles")
      .upsert(
        { user_id: data.userId, role: data.role },
        { onConflict: "user_id,role" },
      );
    if (upsertError) throw new Error("Não foi possível atualizar a permissão.");

    const { error: cleanupError } = await admin
      .from("user_roles")
      .delete()
      .eq("user_id", data.userId)
      .neq("role", data.role);
    if (cleanupError) throw new Error("Não foi possível concluir a atualização da permissão.");

    // Legacy profile fields are kept synchronized for presentation only.
    const { error: profileError } = await admin
      .from("profiles")
      .update({
        role: data.role,
        is_admin: data.role === "admin",
      })
      .eq("id", data.userId);
    if (profileError) throw new Error("Permissão alterada, mas o perfil legado não foi sincronizado.");
    return { ok: true };
  });

export const listUsersWithRoles = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { userId } = context;

    console.log(`[listUsersWithRoles] Start for user: ${userId}`);
    await assertAdminUser(context, "listUsersWithRoles");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;

    if (!SUPABASE_URL || !SERVICE_KEY) {
      console.error(
        "[listUsersWithRoles] Server misconfigured: Missing env vars",
      );
      throw new Error("Erro interno: Servidor não configurado corretamente.");
    }

    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    // Source of truth: profiles
    console.log("[listUsersWithRoles] Querying profiles table...");
    const { data: profiles, error: profErr } = await admin
      .from("profiles")
      .select(
        "id, status, display_name, phone, created_at, verification_type, role, is_admin, live_permission",
      )
      .order("created_at", { ascending: false });

    if (profErr) {
      console.error("[listUsersWithRoles] Profiles query failed:", profErr);
      throw new Error(`Erro ao buscar perfis: ${profErr.message}`);
    }

    console.log(`[listUsersWithRoles] Found ${profiles?.length || 0} profiles`);

    const ids = (profiles ?? []).map((p) => p.id);
    let roles: Array<{ user_id: string; role: string }> = [];
    if (ids.length > 0) {
      console.log("[listUsersWithRoles] Querying user_roles table...");
      const { data: roleRows, error: rolesErr } = await admin
        .from("user_roles")
        .select("user_id, role")
        .in("user_id", ids);

      if (rolesErr) {
        console.error("[listUsersWithRoles] Roles query failed:", rolesErr);
      } else {
        roles = (roleRows ?? []) as Array<{ user_id: string; role: string }>;
      }
    }

    const rolesByUser = new Map<string, string[]>();
    (roles ?? []).forEach((r) => {
      const arr = rolesByUser.get(r.user_id) ?? [];
      arr.push(r.role as string);
      rolesByUser.set(r.user_id, arr);
    });

    // Try to enrich with email via auth admin (best-effort, paginated)
    const emailById = new Map<string, string>();
    try {
      console.log("[listUsersWithRoles] fetching auth users...");
      const { data: list, error } = await admin.auth.admin.listUsers({
        page: 1,
        perPage: 1000,
      });
      if (error) {
        console.error("[listUsersWithRoles] auth listUsers failed:", error);
      } else {
        const users = list?.users ?? [];
        console.log(`[listUsersWithRoles] found ${users.length} auth users`);
        users.forEach((u) => {
          if (u.email) emailById.set(u.id, u.email);
        });
      }
    } catch (e) {
      console.error("[listUsersWithRoles] auth listUsers critical failure:", e);
    }

    return {
      users: (profiles ?? []).map((p) => {
        // user_roles is the sole authorization source. Legacy profile fields
        // are deliberately not promoted back into the effective roles list.
        const pRoles = rolesByUser.get(p.id) ?? [];

        return {
          id: p.id,
          email: emailById.get(p.id) ?? "",
          created_at: p.created_at,
          roles: Array.from(new Set(pRoles)),
          status: p.status ?? "active",
          display_name: p.display_name ?? null,
          phone: p.phone ?? null,
          verification_type: (p.verification_type as any) ?? "none",
          live_permission: (p as any).live_permission ?? false,
        };
      }),
    };
  });

const setVerificationSchema = z.object({
  userId: z.string().uuid(),
  type: z.enum(["none", "verified", "partner", "vip"]),
});

export const setUserVerification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => setVerificationSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "setUserVerification");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin
      .from("profiles")
      .update({ verification_type: data.type })
      .eq("id", data.userId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

const setStatusSchema = z.object({
  userId: z.string().uuid(),
  status: z.enum(["active", "suspended", "banned"]),
});

export const setUserStatus = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => setStatusSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "setUserStatus");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin
      .from("profiles")
      .update({
        status: data.status,
        is_banned: data.status === "banned",
      })
      .eq("id", data.userId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

const setLivePermissionSchema = z.object({
  userId: z.string().uuid(),
  allow: z.boolean(),
});

export const setUserLivePermission = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => setLivePermissionSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "setUserLivePermission");
    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { error } = await admin
      .from("profiles")
      .update({ live_permission: data.allow } as any)
      .eq("id", data.userId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteNotification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z.object({ id: z.string().uuid() }).parse(input),
  )
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;

    // First check if the user is an admin
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();

    let query = supabase.from("notifications").delete().eq("id", data.id);

    // If not admin, they can only delete their own
    if (!roleRow) {
      query = query.eq("user_id", userId);
    }

    const { error } = await query;
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteGlobalNotification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) =>
    z.object({ id: z.string().uuid() }).parse(input),
  )
  .handler(async ({ data, context }) => {
    await assertAdminUser(context, "deleteGlobalNotification");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin
      .from("notifications")
      .delete()
      .eq("id", data.id)
      .is("user_id", null);
    if (error) throw new Error(error.message);
    return { ok: true };
  });
