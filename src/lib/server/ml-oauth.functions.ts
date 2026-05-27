import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { requireSupabaseAuth } from "@/integrations/supabase/auth-middleware";
import type { Database } from "@/integrations/supabase/types";

const ML_API = "https://api.mercadolibre.com";
const ML_TOKEN_URL = `${ML_API}/oauth/token`;

function admin() {
  return createClient<Database>(
    process.env.SUPABASE_URL!,
    process.env.SUPABASE_SERVICE_ROLE_KEY!,
    { auth: { persistSession: false, autoRefreshToken: false } }
  );
}

function getEnvCreds() {
  const client_id = process.env.ML_CLIENT_ID;
  const client_secret = process.env.ML_CLIENT_SECRET;
  const redirect_uri = process.env.ML_REDIRECT_URI;
  if (!client_id || !client_secret || !redirect_uri) {
    throw new Error("Credenciais do Mercado Livre não configuradas no servidor.");
  }
  return { client_id, client_secret, redirect_uri };
}

async function isAdmin(userId: string) {
  const { data } = await admin()
    .from("user_roles")
    .select("role")
    .eq("user_id", userId)
    .eq("role", "admin")
    .maybeSingle();
  return !!data;
}

async function getIntegrationRow() {
  const db = admin();
  const { data, error } = await db.from("ml_integration").select("*").limit(1).maybeSingle();
  if (error) throw new Error(error.message);
  if (data) return data as any;
  const { data: created, error: err2 } = await db
    .from("ml_integration")
    .insert({ status: "disconnected" })
    .select("*")
    .single();
  if (err2) throw new Error(err2.message);
  return created as any;
}

async function saveTokens(row: any, tokens: { access_token: string; refresh_token: string; expires_in: number; user_id?: number | string; nickname?: string | null }) {
  const expires_at = new Date(Date.now() + (tokens.expires_in - 60) * 1000).toISOString();
  await admin()
    .from("ml_integration")
    .update({
      access_token: tokens.access_token,
      refresh_token: tokens.refresh_token,
      expires_at,
      connected_at: new Date().toISOString(),
      ml_user_id: tokens.user_id ? String(tokens.user_id) : row.ml_user_id,
      ml_nickname: tokens.nickname ?? row.ml_nickname,
      status: "connected",
      last_error: null,
    })
    .eq("id", row.id);
}

async function markError(rowId: string, status: string, message: string) {
  await admin()
    .from("ml_integration")
    .update({ status, last_error: message })
    .eq("id", rowId);
}

export async function refreshAccessTokenInternal(): Promise<{ ok: boolean; error?: string }> {
  const row = await getIntegrationRow();
  if (!row.refresh_token) return { ok: false, error: "Sem refresh_token. Reconecte." };
  const creds = getEnvCreds();
  const body = new URLSearchParams({
    grant_type: "refresh_token",
    client_id: creds.client_id,
    client_secret: creds.client_secret,
    refresh_token: row.refresh_token,
  });
  const r = await fetch(ML_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
    body,
  });
  const data: any = await r.json().catch(() => ({}));
  if (!r.ok) {
    const msg = data?.message || data?.error_description || data?.error || "Falha ao renovar token";
    await markError(row.id, "expired", msg);
    return { ok: false, error: msg };
  }
  let nickname = row.ml_nickname;
  let userId = row.ml_user_id;
  try {
    const u = await fetch(`${ML_API}/users/me`, { headers: { Authorization: `Bearer ${data.access_token}` } });
    if (u.ok) {
      const j: any = await u.json();
      nickname = j.nickname ?? nickname;
      userId = j.id ?? userId;
    }
  } catch {}
  await saveTokens(row, {
    access_token: data.access_token,
    refresh_token: data.refresh_token,
    expires_in: data.expires_in,
    user_id: userId,
    nickname,
  });
  return { ok: true };
}

async function ensureValidToken(): Promise<string> {
  const row = await getIntegrationRow();
  if (!row.access_token) throw new Error("Mercado Livre não conectado.");
  const expMs = row.expires_at ? new Date(row.expires_at).getTime() : 0;
  if (expMs > Date.now() + 60_000) return row.access_token;
  const r = await refreshAccessTokenInternal();
  if (!r.ok) throw new Error(r.error || "Token expirado");
  const fresh = await getIntegrationRow();
  return fresh.access_token!;
}

export const mlExchangeCode = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input) =>
    z.object({
      code: z.string().min(1).max(500),
      code_verifier: z.string().min(43).max(128),
    }).parse(input)
  )
  .handler(async ({ data, context }) => {
    if (!(await isAdmin(context.userId))) {
      throw new Error("Acesso restrito a administradores.");
    }
    const creds = getEnvCreds();
    const row = await getIntegrationRow();

    const body = new URLSearchParams({
      grant_type: "authorization_code",
      client_id: creds.client_id,
      client_secret: creds.client_secret,
      code: data.code,
      redirect_uri: creds.redirect_uri,
      code_verifier: data.code_verifier,
    });

    const r = await fetch(ML_TOKEN_URL, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
      body,
    });
    const tok: any = await r.json().catch(() => ({}));

    if (!r.ok) {
      const code = tok?.error || "unknown_error";
      let userMsg = tok?.message || tok?.error_description || "Falha na autenticação";
      if (code === "invalid_grant" || code === "invalid_code") {
        userMsg = "O código de autorização expirou ou já foi usado. Clique para gerar um novo.";
      } else if (code === "invalid_client") {
        userMsg = "Credenciais inválidas. Verifique as variáveis de ambiente.";
      }
      await markError(row.id, "error", userMsg);
      return { ok: false, error: userMsg };
    }

    let nickname: string | null = null;
    let userId: any = tok.user_id;
    try {
      const u = await fetch(`${ML_API}/users/me`, { headers: { Authorization: `Bearer ${tok.access_token}` } });
      if (u.ok) {
        const j: any = await u.json();
        nickname = j.nickname ?? null;
        userId = j.id ?? userId;
      }
    } catch {}

    await saveTokens(row, {
      access_token: tok.access_token,
      refresh_token: tok.refresh_token,
      expires_in: tok.expires_in,
      user_id: userId,
      nickname,
    });

    return { ok: true, nickname };
  });

export const mlRefreshNow = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .handler(async ({ context }) => {
    if (!(await isAdmin(context.userId))) throw new Error("Acesso restrito a administradores.");
    return refreshAccessTokenInternal();
  });

export const mlGetStatus = createServerFn({ method: "GET" })
  .middleware([requireSupabaseAuth])
  .handler(async ({ context }) => {
    if (!(await isAdmin(context.userId))) throw new Error("Acesso restrito a administradores.");
    const row = await getIntegrationRow();
    const expMs = row.expires_at ? new Date(row.expires_at).getTime() : 0;
    const now = Date.now();
    let computed: "disconnected" | "connected" | "expiring" | "expired" | "error" = "disconnected";
    if (row.status === "expired") computed = "expired";
    else if (row.status === "error") computed = "error";
    else if (row.access_token && expMs > now + 30 * 60_000) computed = "connected";
    else if (row.access_token && expMs > now) computed = "expiring";
    else if (row.access_token) computed = "expired";
    return {
      status: computed,
      raw_status: row.status,
      nickname: row.ml_nickname,
      ml_user_id: row.ml_user_id,
      connected_at: row.connected_at,
      expires_at: row.expires_at,
      last_error: row.last_error,
      redirect_uri: getEnvCreds().redirect_uri,
      client_id: getEnvCreds().client_id,
    };
  });

export const mlDisconnect = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .handler(async ({ context }) => {
    if (!(await isAdmin(context.userId))) throw new Error("Acesso restrito a administradores.");
    const row = await getIntegrationRow();
    await admin()
      .from("ml_integration")
      .update({
        access_token: null,
        refresh_token: null,
        expires_at: null,
        connected_at: null,
        status: "disconnected",
        last_error: null,
      })
      .eq("id", row.id);
    return { ok: true };
  });

export const mlFetchProductOAuth = createServerFn({ method: "POST" })
  .middleware([requireSupabaseAuth])
  .inputValidator((input) =>
    z.object({ link_or_id: z.string().min(3).max(1000) }).parse(input)
  )
  .handler(async ({ data }) => {
    let id: string | null = null;
    const m = data.link_or_id.match(/MLB-?(\d{6,})/i);
    if (m) id = `MLB${m[1]}`;
    else {
      // SSRF guard: only follow redirects on known Mercado Livre/Libre hosts.
      const ML_HOSTS = /(^|\.)(mercadolivre\.com\.br|mercadolibre\.com|mercadolibre\.com\.ar|mercadolibre\.com\.mx|meli\.la|mlstatic\.com)$/i;
      let allowed = false;
      try {
        if (/^https?:\/\//i.test(data.link_or_id)) {
          allowed = ML_HOSTS.test(new URL(data.link_or_id).hostname);
        }
      } catch {}
      if (allowed) {
        try {
          const res = await fetch(data.link_or_id, { method: "GET", redirect: "follow" });
          const m2 = res.url.match(/MLB-?(\d{6,})/i);
          if (m2) id = `MLB${m2[1]}`;
        } catch {}
      }
    }
    if (!id) throw new Error("Link inválido — não foi possível identificar o ID MLB.");

    const token = await ensureValidToken();
    const r = await fetch(`${ML_API}/items/${id}`, { headers: { Authorization: `Bearer ${token}` } });
    if (!r.ok) {
      if (r.status === 401) {
        await refreshAccessTokenInternal();
        const t2 = await ensureValidToken();
        const r2 = await fetch(`${ML_API}/items/${id}`, { headers: { Authorization: `Bearer ${t2}` } });
        if (!r2.ok) throw new Error(`Erro ML (${r2.status})`);
        const j2: any = await r2.json();
        return mapItem(j2, data.link_or_id);
      }
      throw new Error(`Erro ML (${r.status})`);
    }
    const j: any = await r.json();
    return mapItem(j, data.link_or_id);
  });

function mapItem(j: any, originalInput?: string) {
  const thumb = (j.thumbnail || j.pictures?.[0]?.url || "").replace("-I.jpg", "-O.jpg");
  return {
    id: j.id,
    title: j.title as string,
    price: j.price as number,
    original_price: (j.original_price ?? null) as number | null,
    thumbnail: thumb as string,
    permalink: j.permalink as string,
    condition: j.condition as string,
    available_quantity: j.available_quantity as number,
    original_affiliate_url: originalInput || j.permalink,
  };
}
