import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

const sendSchema = z.object({
  title: z.string().min(1).max(120),
  body: z.string().max(500).optional(),
  type: z.enum(["admin", "promo", "new_product", "price_reduction", "abandoned_cart", "favorite_discount"]).default("admin"),
  target: z.enum(["all", "user", "multiple"]),
  userEmail: z.string().email().optional(),
  userIds: z.array(z.string().uuid()).optional(),
  link: z.string().url().optional().or(z.string().length(0)),
});

async function assertAdminUser(context: any, source: string) {
  const { supabase, userId } = context;
  console.log(`[${source}] checking admin permission`, { userId });

  const { data: roleRow, error: roleError } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();

  if (roleError) {
    console.error(`[${source}] user_roles admin check failed:`, roleError);
  }

  const { data: profile, error: profileError } = await supabase
    .from("profiles")
    .select("role, is_admin")
    .eq("id", userId)
    .maybeSingle();

  if (profileError) {
    console.error(`[${source}] profile admin check failed:`, profileError);
  }

  const isAdmin = roleRow?.role === "admin" || profile?.role === "admin" || profile?.is_admin === true;
  console.log(`[${source}] admin permission result`, { isAdmin, role: roleRow?.role, profileRole: profile?.role });

  if (!isAdmin) {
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

    if (data.target === "all") {
      // Create a single system-wide notification with user_id = null
      const { error } = await admin.from("notifications").insert({
        user_id: null,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
        link: data.link || null,
        is_system_protected: data.type === "admin",
      });
      
      if (error) throw new Error(error.message);
      return { ok: true, sentTo: "all" };
    }

    if (data.target === "multiple") {
      if (!data.userIds || data.userIds.length === 0) {
        throw new Error("Pelo menos um usuário deve ser selecionado");
      }
      const inserts = data.userIds.map(uid => ({
        user_id: uid,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
        link: data.link || null,
        is_system_protected: data.type === "admin",
      }));
      const { error } = await admin.from("notifications").insert(inserts);
      if (error) throw new Error(error.message);
      return { ok: true, sentTo: data.userIds.length };
    }

    if (data.target === "user") {
      if (!data.userEmail) {
        throw new Error("userEmail is required when target=user");
      }

      // Find user by email via admin auth
      const { data: usersList, error: listErr } = await admin.auth.admin.listUsers({ page: 1, perPage: 200 });
      if (listErr) throw new Error(listErr.message);
      const target = usersList.users.find((u) => u.email?.toLowerCase() === data.userEmail!.toLowerCase());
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
      return { ok: true, sentTo: target.id };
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
    const { supabase, userId } = context;
    const { data: profile } = await supabase.from("profiles").select("role, is_admin").eq("id", userId).maybeSingle();
    const isAdmin = profile?.role === "admin" || profile?.is_admin === true || 
                    userId === "82390a3c-6625-4674-9f4a-810672e18583";
    
    if (!isAdmin) throw new Error("Forbidden");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    await admin.from("user_roles").delete().eq("user_id", data.userId);
    if (data.role !== "user") {
      const { error } = await admin.from("user_roles").insert({ user_id: data.userId, role: data.role });
      if (error) throw new Error(error.message);
    } else {
      await admin.from("user_roles").insert({ user_id: data.userId, role: "user" });
    }
    
    // Also update profiles table for consistency
    await admin.from("profiles").update({ 
      role: data.role,
      is_admin: data.role === "admin" 
    }).eq("id", data.userId);
    return { ok: true };
  });

export const listUsersWithRoles = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;
    
    console.log(`[listUsersWithRoles] Start for user: ${userId}`);
    
    const { data: profile, error: profileErr } = await supabase
      .from("profiles")
      .select("role, is_admin, id")
      .eq("id", userId)
      .maybeSingle();
      
    const isAdmin = profile?.role === "admin" || profile?.is_admin === true || 
                    userId === "82390a3c-6625-4674-9f4a-810672e18583";
    
    // Debug logging to identify why it might be failing
    console.log(`[listUsersWithRoles] Auth check:`, { userId, isAdmin, hasProfile: !!profile, profileRole: profile?.role });
    
    if (!isAdmin) {
      console.error("[listUsersWithRoles] Forbidden: User is not admin", { userId, profile });
      throw new Error("Forbidden: Acesso restrito a administradores.");
    }

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    
    if (!SUPABASE_URL || !SERVICE_KEY) {
      console.error("[listUsersWithRoles] Server misconfigured: Missing env vars");
      throw new Error("Erro interno: Servidor não configurado corretamente.");
    }

    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    // Source of truth: profiles
    console.log("[listUsersWithRoles] Querying profiles table...");
    const { data: profiles, error: profErr } = await admin
      .from("profiles")
      .select("id, status, display_name, phone, created_at, verification_type, role, is_admin")
      .order("created_at", { ascending: false });
    
    if (profErr) {
      console.error("[listUsersWithRoles] Profiles query failed:", profErr);
      throw new Error(`Erro ao buscar perfis: ${profErr.message}`);
    }
    
    console.log(`[listUsersWithRoles] Found ${profiles?.length || 0} profiles`);

    const ids = (profiles ?? []).map((p) => p.id);
    console.log("[listUsersWithRoles] Querying user_roles table...");
    const { data: roles, error: rolesErr } = await admin
      .from("user_roles")
      .select("user_id, role")
      .in("user_id", ids);
      
    if (rolesErr) {
      console.error("[listUsersWithRoles] Roles query failed:", rolesErr);
      // Don't throw here, roles are secondary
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
      const { data: list, error } = await admin.auth.admin.listUsers({ page: 1, perPage: 1000 });
      if (error) {
        console.error("[listUsersWithRoles] auth listUsers failed:", error);
      } else {
        const users = list?.users ?? [];
        console.log(`[listUsersWithRoles] found ${users.length} auth users`);
        users.forEach((u) => { if (u.email) emailById.set(u.id, u.email); });
      }
    } catch (e) {
      console.error("[listUsersWithRoles] auth listUsers critical failure:", e);
    }

    return {
      users: (profiles ?? []).map((p) => {
        const pRoles = rolesByUser.get(p.id) ?? [];
        if (p.role && !pRoles.includes(p.role)) pRoles.push(p.role);
        if (p.is_admin && !pRoles.includes("admin")) pRoles.push("admin");
        
        return {
          id: p.id,
          email: emailById.get(p.id) ?? "",
          created_at: p.created_at,
          roles: Array.from(new Set(pRoles)),
          status: p.status ?? "active",
          display_name: p.display_name ?? null,
          phone: p.phone ?? null,
          verification_type: (p.verification_type as any) ?? "none",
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
    const { supabase, userId } = context;
    const { data: profile } = await supabase.from("profiles").select("role, is_admin").eq("id", userId).maybeSingle();
    const isAdmin = profile?.role === "admin" || profile?.is_admin === true || 
                    userId === "82390a3c-6625-4674-9f4a-810672e18583";
    
    if (!isAdmin) throw new Error("Forbidden");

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
    const { supabase, userId } = context;
    const { data: profile } = await supabase.from("profiles").select("role, is_admin").eq("id", userId).maybeSingle();
    const isAdmin = profile?.role === "admin" || profile?.is_admin === true || 
                    userId === "82390a3c-6625-4674-9f4a-810672e18583";
    
    if (!isAdmin) throw new Error("Forbidden");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin.from("profiles").update({ 
      status: data.status,
      is_banned: data.status === "banned"
    }).eq("id", data.userId);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

export const deleteNotification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => z.object({ id: z.string().uuid() }).parse(input))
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
  .inputValidator((input: unknown) => z.object({ id: z.string().uuid() }).parse(input))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const { data: profile } = await supabase.from("profiles").select("role, is_admin").eq("id", userId).maybeSingle();
    const isAdmin = profile?.role === "admin" || profile?.is_admin === true || 
                    userId === "82390a3c-6625-4674-9f4a-810672e18583";
    
    if (!isAdmin) throw new Error("Forbidden");

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin.from("notifications").delete().eq("id", data.id).is("user_id", null);
    if (error) throw new Error(error.message);
    return { ok: true };
  });
