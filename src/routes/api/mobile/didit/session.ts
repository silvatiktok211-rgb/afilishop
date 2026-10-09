import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { registerDiditSession, validateDiditSession } from "@/lib/srv/didit-session.server";
import { reserveAgeAttempt, reservationHttpStatus } from "@/lib/srv/progressive-age.server";

const headers = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

function createUserClient(accessToken: string) {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;

  if (!url || !key) throw new Error("Supabase público não configurado.");

  return createClient(url, key, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

export const Route = createFileRoute("/api/mobile/didit/session")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        const accessToken = authorization.startsWith("Bearer ")
          ? authorization.slice(7).trim()
          : "";

        if (!accessToken) {
          return Response.json(
            { ok: false, error: "unauthorized" },
            { status: 401, headers },
          );
        }

        const apiKey = process.env.DIDIT_API_KEY?.trim();
        const workflowId = process.env.DIDIT_WORKFLOW_ID?.trim() || "c5a6ff98-37e5-4d61-95cf-3c580b0e2e0c";

        if (!apiKey || !workflowId) {
          console.error("[didit-session] server configuration missing");
          return Response.json(
            { ok: false, error: "verification_not_configured" },
            { status: 503, headers },
          );
        }

        try {
          const supabase = createUserClient(accessToken);
          const { data: userData, error: userError } =
            await supabase.auth.getUser(accessToken);
          const user = userData.user;

          if (userError || !user) {
            return Response.json(
              { ok: false, error: "unauthorized" },
              { status: 401, headers },
            );
          }

          const { data: assurance, error: assuranceError } =
            await (supabaseAdmin as any)
              .from("account_age_assurance")
              .select("declared_birth_date,status,age_band")
              .eq("user_id", user.id)
              .maybeSingle();

          if (assuranceError) {
            console.error(
              "[didit-session] age assurance lookup failed",
              assuranceError.code || "query_error",
            );
            return Response.json(
              { ok: false, error: "verification_unavailable" },
              { status: 503, headers },
            );
          }

          const progressive = await reserveAgeAttempt(supabaseAdmin as any, user.id,
            process.env.PROGRESSIVE_AGE_REQUIRED === "true");
          if (progressive.error) {
            return Response.json({ok: false, error: progressive.error},
              {status: reservationHttpStatus(progressive.error), headers});
          }

          if (!progressive.enabled && assurance?.status === "verified_18_plus") {
            return Response.json(
              {
                ok: true,
                already_verified: true,
                status: "verified_18_plus",
              },
              { headers },
            );
          }

          if (!progressive.enabled && (
            assurance?.status === "restricted_under_18" ||
            assurance?.age_band === "under_13" ||
            assurance?.age_band === "teen_13_17" ||
            assurance?.age_band === "age_13_17"
          )) {
            return Response.json(
              {
                ok: false,
                error: "restricted_under_18",
                status: "restricted_under_18",
              },
              { status: 403, headers },
            );
          }

          if (!assurance?.declared_birth_date) {
            return Response.json(
              {
                ok: false,
                error: "birth_date_required",
                status: "age_unverified",
              },
              { status: 409, headers },
            );
          }

          const diditResponse = await fetch(
            "https://verification.didit.me/v3/session/",
            {
              method: "POST",
              headers: {
                "x-api-key": apiKey,
                "Content-Type": "application/json",
                Accept: "application/json",
              },
              body: JSON.stringify({
                workflow_id: workflowId,
                vendor_data: user.id,
                language: "pt",
                metadata: {
                  source: "android",
                  app: "afilishop",
                  version: "1.4.24",
                },
                expected_details: {
                  date_of_birth: assurance.declared_birth_date,
                },
                ...(request.headers.get("x-afilishop-platform") === "web" ? {
                  callback: process.env.DIDIT_CALLBACK_URL || "https://afilishop.lovable.app/",
                } : {}),
              }),
              signal: AbortSignal.timeout(8000),
            },
          );

          let didit: unknown = null;
          try {
            didit = await diditResponse.json();
          } catch {
            // Keep the public response free of upstream payload details.
          }

          if (!diditResponse.ok) {
            console.error("[didit-session] Didit rejected session creation", {
              status: diditResponse.status,
            });
            return Response.json(
              { ok: false, error: "verification_provider_unavailable" },
              { status: 502, headers },
            );
          }

          const verifiedSession = validateDiditSession(didit, user.id, workflowId);
          if (!verifiedSession) {
            console.error("[didit-session] invalid provider response");
            return Response.json(
              { ok: false, error: "verification_provider_invalid_response" },
              { status: 502, headers },
            );
          }

          const mappingError = await registerDiditSession(
            (supabaseAdmin as any).from("didit_verification_sessions"),
            {
              session_id: verifiedSession.sessionId,
              user_id: user.id,
              workflow_id: workflowId,
              status: verifiedSession.status,
              environment: verifiedSession.environment,
              updated_at: new Date().toISOString(),
            },
          );

          if (mappingError) {
            console.error(
              "[didit-session] session mapping failed",
              mappingError.code || "insert_error",
            );
            return Response.json(
              { ok: false, error: "verification_unavailable" },
              { status: 503, headers },
            );
          }

          if (progressive.enabled) {
            const {error: bindingError} = await (supabaseAdmin as any).rpc("bind_progressive_age_session", {
              _attempt: progressive.attempt_id, _session: verifiedSession.sessionId,
            });
            if (bindingError) throw new Error("progressive_session_binding_failed");
          }

          return Response.json(
            {
              ok: true,
              session_id: verifiedSession.sessionId,
              session_token: verifiedSession.sessionToken,
              status: verifiedSession.status,
              review_id: progressive.review_id,
              verification_url: verifiedSession.verificationUrl,
            },
            { status: 201, headers },
          );
        } catch (error) {
          console.error(
            "[didit-session] failed",
            error instanceof Error ? error.name : "unknown_error",
          );
          return Response.json(
            { ok: false, error: "verification_unavailable" },
            { status: 503, headers },
          );
        }
      },
    },
  },
});

