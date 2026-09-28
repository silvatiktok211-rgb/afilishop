import { createHash, createHmac, randomBytes, timingSafeEqual } from "node:crypto";
import { supabaseAdmin } from "@/integrations/supabase/client.server";

const MP_API = "https://api.mercadopago.com";
const db = supabaseAdmin as any;

export function required(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`${name} is not configured`);
  return value;
}

export async function authenticatedUser(request: Request) {
  const token = request.headers.get("authorization")?.match(/^Bearer (.+)$/i)?.[1];
  if (!token) return null;
  const { data, error } = await supabaseAdmin.auth.getUser(token);
  return error ? null : data.user;
}

export const jsonHeaders = { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" };

export async function createCheckout(userId: string, planId: string) {
  const { data: plan, error } = await db.from("subscription_plans")
    .select("id,name,price_brl,is_active,code").eq("id", planId).single();
  if (error || !plan?.is_active || plan.code === "free" || Number(plan.price_brl) <= 0)
    throw new Error("Plano indisponível");

  const { data: transaction, error: insertError } = await db.from("transactions")
    .insert({ user_id: userId, plan_id: plan.id, amount: plan.price_brl })
    .select("id").single();
  if (insertError) throw insertError;

  const base = new URL(required("APP_BASE_URL"));
  if (base.protocol !== "https:") throw new Error("APP_BASE_URL must use HTTPS");
  const response = await fetch(`${MP_API}/checkout/preferences`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${required("MERCADOPAGO_ACCESS_TOKEN")}`,
      "Content-Type": "application/json",
      "X-Idempotency-Key": transaction.id,
    },
    body: JSON.stringify({
      items: [{ id: plan.id, title: `AfiliShop ${plan.name}`, quantity: 1,
        currency_id: "BRL", unit_price: Number(plan.price_brl) }],
      external_reference: transaction.id,
      notification_url: new URL("/api/webhooks/mercadopago", base).toString(),
      back_urls: {
        success: new URL("/planos", base).toString(),
        failure: new URL("/planos", base).toString(),
        pending: new URL("/planos", base).toString(),
      },
      auto_return: "approved",
    }),
  });
  const preference = await response.json() as { init_point?: string };
  if (!response.ok || !preference.init_point) throw new Error("Checkout indisponível");
  const checkout = new URL(preference.init_point);
  if (checkout.protocol !== "https:" || !/\.(mercadopago\.com(\.br)?|mercadopago\.com)$/.test(checkout.hostname))
    throw new Error("Invalid checkout URL");
  return { transactionId: transaction.id, checkoutUrl: checkout.toString() };
}

export function verifyWebhook(request: Request, dataId: string): boolean {
  const header = request.headers.get("x-signature") || "";
  const requestId = request.headers.get("x-request-id") || "";
  const parts = Object.fromEntries(header.split(",").map((part) => part.trim().split("=", 2)));
  if (!parts.ts || !/^\d+$/.test(parts.ts) || !/^[0-9a-f]{64}$/i.test(parts.v1 || "") || !requestId)
    return false;
  const timestamp = Number(parts.ts);
  const timeMs = timestamp > 1e12 ? timestamp : timestamp * 1000;
  if (Math.abs(Date.now() - timeMs) > 10 * 60_000) return false;
  const manifest = `id:${dataId.toLowerCase()};request-id:${requestId};ts:${parts.ts};`;
  const expected = createHmac("sha256", required("MERCADOPAGO_WEBHOOK_SECRET"))
    .update(manifest).digest();
  return timingSafeEqual(expected, Buffer.from(parts.v1, "hex"));
}

export async function reconcilePayment(paymentId: string) {
  if (!/^\d{1,30}$/.test(paymentId)) throw new Error("Invalid payment ID");
  const response = await fetch(`${MP_API}/v1/payments/${paymentId}`, {
    headers: { Authorization: `Bearer ${required("MERCADOPAGO_ACCESS_TOKEN")}` },
  });
  if (!response.ok) throw new Error("Payment verification failed");
  const payment = await response.json() as {
    id: number; external_reference?: string; status?: string;
    transaction_amount?: number; payment_method_id?: string;
  };
  if (String(payment.id) !== paymentId || !/^[0-9a-f-]{36}$/i.test(payment.external_reference || ""))
    throw new Error("Payment reference mismatch");
  const status = payment.status === "charged_back" ? "charged_back"
    : payment.status === "refunded" ? "refunded"
    : payment.status === "cancelled" ? "cancelled"
    : payment.status === "rejected" ? "rejected"
    : payment.status === "approved" ? "approved" : "pending";
  const { error } = await db.rpc("apply_mercadopago_payment", {
    p_transaction_id: payment.external_reference,
    p_payment_id: paymentId,
    p_status: status,
    p_amount: payment.transaction_amount,
    p_payment_method: payment.payment_method_id || null,
  });
  if (error) throw error;
}

export async function startSellerOAuth(userId: string) {
  const nonce = randomBytes(32).toString("base64url");
  const hash = createHash("sha256").update(nonce).digest("hex");
  const { error } = await db.from("mp_oauth_states").insert({
    nonce_hash: hash, user_id: userId,
    expires_at: new Date(Date.now() + 10 * 60_000).toISOString(),
  });
  if (error) throw error;
  const url = new URL("https://auth.mercadopago.com/authorization");
  url.search = new URLSearchParams({ client_id: required("MERCADOPAGO_CLIENT_ID"),
    response_type: "code", platform_id: "mp", state: nonce,
    redirect_uri: required("MERCADOPAGO_REDIRECT_URI") }).toString();
  return url.toString();
}

export async function finishSellerOAuth(code: string, nonce: string) {
  if (!code || code.length > 512 || !/^[A-Za-z0-9_-]{40,100}$/.test(nonce)) throw new Error("Invalid OAuth response");
  const hash = createHash("sha256").update(nonce).digest("hex");
  const { data: state, error: stateError } = await db.from("mp_oauth_states")
    .delete().eq("nonce_hash", hash).gte("expires_at", new Date().toISOString())
    .select("user_id").maybeSingle();
  if (stateError || !state) throw new Error("OAuth state expired");
  const response = await fetch(`${MP_API}/oauth/token`, { method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ grant_type: "authorization_code", code,
      client_id: required("MERCADOPAGO_CLIENT_ID"),
      client_secret: required("MERCADOPAGO_CLIENT_SECRET"),
      redirect_uri: required("MERCADOPAGO_REDIRECT_URI") }),
  });
  if (!response.ok) throw new Error("OAuth exchange failed");
  const token = await response.json() as { access_token: string; refresh_token: string;
    expires_in: number; user_id: number };
  if (!token.access_token || !token.refresh_token || !token.user_id) throw new Error("Incomplete OAuth response");
  const { error } = await db.from("users").update({
    mercadopago_user_id: String(token.user_id),
    mercadopago_access_token: token.access_token,
    mercadopago_refresh_token: token.refresh_token,
    mercadopago_token_expires_at: new Date(Date.now() + Number(token.expires_in) * 1000).toISOString(),
  }).eq("id", state.user_id);
  if (error) throw error;
}

/** Server-only access for seller integrations. Never return either token to a browser. */
export async function sellerAccessToken(userId: string): Promise<string> {
  const { data: account, error } = await db.from("users")
    .select("mercadopago_access_token,mercadopago_refresh_token,mercadopago_token_expires_at")
    .eq("id", userId).single();
  if (error || !account?.mercadopago_refresh_token) throw new Error("Mercado Pago account not connected");
  if (account.mercadopago_access_token &&
    new Date(account.mercadopago_token_expires_at).getTime() > Date.now() + 5 * 60_000)
    return account.mercadopago_access_token;
  const response = await fetch(`${MP_API}/oauth/token`, { method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ grant_type: "refresh_token", refresh_token: account.mercadopago_refresh_token,
      client_id: required("MERCADOPAGO_CLIENT_ID"),
      client_secret: required("MERCADOPAGO_CLIENT_SECRET") }),
  });
  if (!response.ok) throw new Error("Mercado Pago account needs reauthorization");
  const token = await response.json() as { access_token: string; refresh_token: string; expires_in: number };
  if (!token.access_token || !token.refresh_token) throw new Error("Incomplete refresh response");
  const { error: updateError } = await db.from("users").update({
    mercadopago_access_token: token.access_token,
    mercadopago_refresh_token: token.refresh_token,
    mercadopago_token_expires_at: new Date(Date.now() + Number(token.expires_in) * 1000).toISOString(),
  }).eq("id", userId);
  if (updateError) throw updateError;
  return token.access_token;
}
