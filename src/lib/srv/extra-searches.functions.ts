import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

/** Preço unitário oficial das buscas extras (espelha public.vip_extra_search_unit_price). */
export const EXTRA_SEARCH_UNIT_PRICE_BRL = 3;

/** Saldo de créditos extras + solicitações recentes do próprio usuário. */
export const getMyExtraSearchCredits = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    const { supabase, userId } = context;
    const { data: balance } = await supabase.rpc("get_my_extra_search_credits" as any);
    const { data: requests } = await supabase
      .from("vip_extra_search_purchases" as any)
      .select("id,quantity,unit_price_brl,total_brl,status,created_at")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(5);
    return {
      balance: Number((balance as any) ?? 0),
      unitPrice: EXTRA_SEARCH_UNIT_PRICE_BRL,
      requests: (requests || []) as any[],
    };
  });

/** Cria uma solicitação pendente. O preço é sempre calculado no servidor/banco. */
export const createExtraSearchRequest = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z
      .object({
        quantity: z.number().int().min(1).max(100),
        provider: z.enum(["whatsapp", "google_play", "manual"]).optional(),
      })
      .parse(d),
  )
  .handler(async ({ data, context }) => {
    const { data: row, error } = await context.supabase.rpc("create_extra_search_request" as any, {
      _quantity: data.quantity,
      _provider: data.provider ?? "whatsapp",
    } as any);
    if (error) throw new Error(error.message);
    const request = Array.isArray(row) ? row[0] : row;
    return { request };
  });

/** Lista solicitações de buscas extras (somente admin, garantido por RLS + checagem). */
export const adminListExtraSearchRequests = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ status: z.enum(["pending", "approved", "rejected"]).optional() }).optional().parse(d),
  )
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const { data: isAdmin } = await supabase.rpc("has_role" as any, {
      _user_id: userId,
      _role: "admin",
    } as any);
    if (!isAdmin) throw new Error("Acesso restrito a administradores.");

    const { data: rows, error } = await supabase
      .from("vip_extra_search_purchases" as any)
      .select("id,user_id,quantity,unit_price_brl,total_brl,provider,status,created_at")
      .eq("status", data?.status ?? "pending")
      .order("created_at", { ascending: false })
      .limit(100);
    if (error) throw new Error(error.message);

    const ids = Array.from(new Set((rows || []).map((r: any) => r.user_id)));
    const byId: Record<string, string | null> = {};
    if (ids.length) {
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name")
        .in("id", ids);
      (profs || []).forEach((p: any) => (byId[p.id] = p.display_name));
    }
    return { requests: (rows || []).map((r: any) => ({ ...r, display_name: byId[r.user_id] ?? null })) };
  });

/** Aprova (idempotente) uma solicitação e credita o saldo exatamente uma vez. */
export const adminApproveExtraSearchRequest = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => z.object({ requestId: z.string().uuid() }).parse(d))
  .handler(async ({ data, context }) => {
    const { error } = await context.supabase.rpc("admin_approve_extra_search_request" as any, {
      _request_id: data.requestId,
    } as any);
    if (error) throw new Error(error.message);
    return { ok: true };
  });

/** Rejeita uma solicitação pendente. */
export const adminRejectExtraSearchRequest = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) =>
    z.object({ requestId: z.string().uuid(), notes: z.string().max(500).optional() }).parse(d),
  )
  .handler(async ({ data, context }) => {
    const { error } = await context.supabase.rpc("admin_reject_extra_search_request" as any, {
      _request_id: data.requestId,
      _notes: data.notes ?? null,
    } as any);
    if (error) throw new Error(error.message);
    return { ok: true };
  });
