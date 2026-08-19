import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

const sendSchema = z.object({
  title: z.string().trim().min(1).max(120),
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
  userIds: z.array(z.string().uuid()).max(1000).optional(),
  link: z.string().url().optional().or(z.string().length(0)),
});

async function assertAdminUser(context: any) {
  const { supabase, userId } = context;
  const { data: roleRow, error } = await supabase
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();

  if (error || roleRow?.role !== "admin") {
    throw new Error("Forbidden: acesso restrito a administradores.");
  }
}

function createAdminClient() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) throw new Error("Servidor sem configuração para notificações.");

  return createClient<Database>(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

async function findUserByEmail(
  admin: ReturnType<typeof createClient<Database>>,
  email: string,
) {
  const wanted = email.trim().toLowerCase();
  const perPage = 1000;

  for (let page = 1; page <= 10; page++) {
    const { data, error } = await admin.auth.admin.listUsers({ page, perPage });
    if (error) throw new Error("Não foi possível localizar o usuário.");

    const match = data.users.find((user) => user.email?.toLowerCase() === wanted);
    if (match) return match;
    if (data.users.length < perPage) break;
  }

  return null;
}

/**
 * Única responsabilidade desta função: registrar a notificação oficial.
 *
 * Ela NÃO chama FCM diretamente. O único caminho de push de produção é:
 * notifications -> trigger Supabase -> /api/public/send-push -> FCM.
 * Isso impede que o mesmo clique do ADM gere duas notificações push.
 */
export const sendAdminNotification = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => sendSchema.parse(input))
  .handler(async ({ data, context }) => {
    await assertAdminUser(context);
    const admin = createAdminClient();

    const common = {
      title: data.title,
      body: data.body?.trim() || null,
      type: data.type,
      link: data.link || null,
      is_system_protected: data.type === "admin",
    } as const;

    if (data.target === "all") {
      const { data: inserted, error } = await admin
        .from("notifications")
        .insert({ user_id: null, ...common })
        .select("id")
        .single();
      if (error) throw new Error("Não foi possível registrar a notificação.");

      return {
        ok: true,
        sentTo: "all" as const,
        notificationIds: [inserted.id],
        dispatch: "database" as const,
      };
    }

    if (data.target === "multiple") {
      const userIds = Array.from(new Set(data.userIds ?? []));
      if (userIds.length === 0) {
        throw new Error("Pelo menos um usuário deve ser selecionado.");
      }

      const { data: inserted, error } = await admin
        .from("notifications")
        .insert(userIds.map((userId) => ({ user_id: userId, ...common })))
        .select("id");
      if (error) throw new Error("Não foi possível registrar as notificações.");

      return {
        ok: true,
        sentTo: userIds.length,
        notificationIds: (inserted ?? []).map((row) => row.id),
        dispatch: "database" as const,
      };
    }

    if (!data.userEmail) {
      throw new Error("Informe o email do destinatário.");
    }

    const target = await findUserByEmail(admin, data.userEmail);
    if (!target) throw new Error("Usuário não encontrado.");

    const { data: inserted, error } = await admin
      .from("notifications")
      .insert({ user_id: target.id, ...common })
      .select("id")
      .single();
    if (error) throw new Error("Não foi possível registrar a notificação.");

    return {
      ok: true,
      sentTo: target.id,
      notificationIds: [inserted.id],
      dispatch: "database" as const,
    };
  });
