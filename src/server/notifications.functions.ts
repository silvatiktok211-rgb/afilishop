import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { requireSupabaseAuth } from "@/integrations/supabase/auth-middleware";
import type { Database } from "@/integrations/supabase/types";

const sendSchema = z.object({
  title: z.string().min(1).max(120),
  body: z.string().max(500).optional(),
  type: z.enum(["admin", "promo", "new_product"]).default("admin"),
  target: z.enum(["all", "user"]),
  userEmail: z.string().email().optional(),
});

export const sendAdminNotification = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input: unknown) => sendSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;

    // Verify admin
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) {
      throw new Response("Forbidden", { status: 403 });
    }

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    if (data.target === "all") {
      const { error } = await admin.from("notifications").insert({
        user_id: null,
        title: data.title,
        body: data.body ?? null,
        type: data.type,
      });
      if (error) throw new Response(error.message, { status: 500 });
      return { ok: true, sentTo: "all" as const };
    }

    if (!data.userEmail) {
      throw new Response("userEmail is required when target=user", { status: 400 });
    }

    // Find user by email via admin auth
    const { data: usersList, error: listErr } = await admin.auth.admin.listUsers({ page: 1, perPage: 200 });
    if (listErr) throw new Response(listErr.message, { status: 500 });
    const target = usersList.users.find((u) => u.email?.toLowerCase() === data.userEmail!.toLowerCase());
    if (!target) throw new Response("Usuário não encontrado", { status: 404 });

    const { error } = await admin.from("notifications").insert({
      user_id: target.id,
      title: data.title,
      body: data.body ?? null,
      type: data.type,
    });
    if (error) throw new Response(error.message, { status: 500 });
    return { ok: true, sentTo: target.id };
  });

const updateRoleSchema = z.object({
  userId: z.string().uuid(),
  role: z.enum(["admin", "editor", "user"]),
});

export const setUserRole = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input: unknown) => updateRoleSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) throw new Response("Forbidden", { status: 403 });

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    await admin.from("user_roles").delete().eq("user_id", data.userId);
    if (data.role !== "user") {
      const { error } = await admin.from("user_roles").insert({ user_id: data.userId, role: data.role });
      if (error) throw new Response(error.message, { status: 500 });
    } else {
      await admin.from("user_roles").insert({ user_id: data.userId, role: "user" });
    }
    return { ok: true };
  });

export const listUsersWithRoles = createServerFn({ method: "GET" })
  .middleware([requireSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) throw new Response("Forbidden", { status: 403 });

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { data: usersList } = await admin.auth.admin.listUsers({ page: 1, perPage: 200 });
    const ids = usersList?.users.map((u) => u.id) ?? [];
    const [{ data: roles }, { data: profiles }] = await Promise.all([
      admin.from("user_roles").select("user_id, role").in("user_id", ids),
      admin.from("profiles").select("id, status, display_name, phone").in("id", ids),
    ]);
    const rolesByUser = new Map<string, string[]>();
    (roles ?? []).forEach((r) => {
      const arr = rolesByUser.get(r.user_id) ?? [];
      arr.push(r.role as string);
      rolesByUser.set(r.user_id, arr);
    });
    const profileByUser = new Map((profiles ?? []).map((p) => [p.id, p]));
    return {
      users: (usersList?.users ?? []).map((u) => {
        const p = profileByUser.get(u.id);
        return {
          id: u.id,
          email: u.email ?? "",
          created_at: u.created_at,
          roles: rolesByUser.get(u.id) ?? [],
          status: p?.status ?? "active",
          display_name: p?.display_name ?? null,
          phone: p?.phone ?? null,
        };
      }),
    };
  });

const setStatusSchema = z.object({
  userId: z.string().uuid(),
  status: z.enum(["active", "suspended", "banned"]),
});

export const setUserStatus = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input: unknown) => setStatusSchema.parse(input))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) throw new Response("Forbidden", { status: 403 });

    const SUPABASE_URL = process.env.SUPABASE_URL!;
    const SERVICE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY!;
    const admin = createClient<Database>(SUPABASE_URL, SERVICE_KEY, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { error } = await admin.from("profiles").update({ status: data.status }).eq("id", data.userId);
    if (error) throw new Response(error.message, { status: 500 });
    return { ok: true };
  });
