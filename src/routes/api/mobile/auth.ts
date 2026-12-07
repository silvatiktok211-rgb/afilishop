import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

function createAuthClient() {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;

  if (!url || !key) throw new Error("Supabase público não configurado.");

  return createClient(url, key, {
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

function safeMessage(error: unknown) {
  if (!error || typeof error !== "object") return "auth_unavailable";
  const message = "message" in error && typeof (error as any).message === "string"
    ? (error as any).message
    : "";
  if (/invalid login credentials/i.test(message)) return "invalid_credentials";
  if (/email not confirmed/i.test(message)) return "email_not_confirmed";
  if (/user already registered/i.test(message)) return "already_registered";
  if (/password/i.test(message)) return "invalid_password";
  if (/email/i.test(message)) return "invalid_email";
  return "auth_unavailable";
}

export const Route = createFileRoute("/api/mobile/auth")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        try {
          const raw = await request.json().catch(() => null);
          if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
            return Response.json({ ok: false, error: "invalid_payload" }, {
              status: 400, headers: { "Cache-Control": "no-store" },
            });
          }
          const action = typeof raw?.action === "string" ? raw.action : "";
          const email = typeof raw?.email === "string" ? raw.email.trim() : "";
          const password = typeof raw?.password === "string" ? raw.password : "";
          const displayName =
            typeof raw?.displayName === "string" ? raw.displayName.trim().slice(0, 120) : "";
          const refreshToken =
            typeof raw?.refreshToken === "string" ? raw.refreshToken.trim() : "";

          const supabase = createAuthClient();

          if (action === "sign_in") {
            if (!email || !password) {
              return Response.json({ ok: false, error: "invalid_credentials" }, { status: 400 });
            }
            const { data, error } = await supabase.auth.signInWithPassword({ email, password });
            if (error || !data.session) {
              return Response.json(
                { ok: false, error: safeMessage(error) },
                { status: error?.status || 401, headers: { "Cache-Control": "no-store" } },
              );
            }
            return Response.json(
              { ok: true, session: data.session },
              { headers: { "Cache-Control": "no-store" } },
            );
          }

          if (action === "sign_up") {
            if (!email || !password) {
              return Response.json({ ok: false, error: "invalid_signup" }, { status: 400 });
            }
            const { data, error } = await supabase.auth.signUp({
              email,
              password,
              options: {
                data: displayName ? { display_name: displayName } : {},
              },
            });
            if (error) {
              return Response.json(
                { ok: false, error: safeMessage(error) },
                { status: error.status || 400, headers: { "Cache-Control": "no-store" } },
              );
            }
            return Response.json(
              {
                ok: true,
                session: data.session,
                userId: data.user?.id ?? null,
                requiresEmailConfirmation: !data.session,
              },
              { headers: { "Cache-Control": "no-store" } },
            );
          }

          if (action === "refresh") {
            if (!refreshToken) {
              return Response.json({ ok: false, error: "missing_refresh_token" }, { status: 400 });
            }
            const { data, error } = await supabase.auth.refreshSession({
              refresh_token: refreshToken,
            });
            if (error || !data.session) {
              return Response.json(
                { ok: false, error: safeMessage(error) },
                { status: error?.status || 401, headers: { "Cache-Control": "no-store" } },
              );
            }
            return Response.json(
              { ok: true, session: data.session },
              { headers: { "Cache-Control": "no-store" } },
            );
          }

          if (action === "recover") {
            if (!email) {
              return Response.json({ ok: false, error: "invalid_email" }, { status: 400 });
            }
            const { error } = await supabase.auth.resetPasswordForEmail(email);
            if (error) {
              return Response.json(
                { ok: false, error: safeMessage(error) },
                { status: error.status || 400, headers: { "Cache-Control": "no-store" } },
              );
            }
            return Response.json(
              { ok: true },
              { headers: { "Cache-Control": "no-store" } },
            );
          }

          return Response.json({ ok: false, error: "unsupported_action" }, { status: 400 });
        } catch (error) {
          console.error(
            "[mobile-auth] failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            { ok: false, error: "auth_unavailable" },
            { status: 503, headers: { "Cache-Control": "no-store" } },
          );
        }
      },
    },
  },
});
