import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { supabaseAdmin } from "@/integrations/supabase/client.server";

const headers = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

const UUID_RE =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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

type DiditSessionResponse = {
  session_id?: unknown;
  session_token?: unknown;
  session_kind?: unknown;
  status?: unknown;
  workflow_id?: unknown;
  vendor_data?: unknown;
  environment?: unknown;
};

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

          if (assurance?.status === "verified_18_plus") {
            return Response.json(
              {
                ok: true,
                already_verified: true,
                status: "verified_18_plus",
              },
              { headers },
            );
          }

          if (
            assurance?.status === "restricted_under_18" ||
            assurance?.age_band === "under_13" ||
            assurance?.age_band === "teen_13_17" ||
            assurance?.age_band === "age_13_17"
          ) {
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
              }),
              signal: AbortSignal.timeout(8000),
            },
          );

          let didit: DiditSessionResponse = {};
          try {
            didit = (await diditResponse.json()) as DiditSessionResponse;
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

          const sessionId =
            typeof didit.session_id === "string" ? didit.session_id : "";
          const sessionToken =
            typeof didit.session_token === "string" ? didit.session_token : "";

          const returnedVendor =
            typeof didit.vendor_data === "string" ? didit.vendor_data : null;
          const returnedWorkflow =
            typeof didit.workflow_id === "string" ? didit.workflow_id : null;
          const returnedKind =
            typeof didit.session_kind === "string" ? didit.session_kind : null;

          if (
            !UUID_RE.test(sessionId) ||
            !sessionToken ||
            returnedKind !== "user" ||
            (returnedVendor !== null && returnedVendor !== user.id) ||
            (returnedWorkflow !== null && returnedWorkflow !== workflowId)
          ) {
            console.error("[didit-session] invalid provider response");
            return Response.json(
              { ok: false, error: "verification_provider_invalid_response" },
              { status: 502, headers },
            );
          }

          const { error: mappingError } = await (supabaseAdmin as any)
            .from("didit_verification_sessions")
            .insert({
              session_id: sessionId,
              user_id: user.id,
              workflow_id:
                typeof didit.workflow_id === "string"
                  ? didit.workflow_id
                  : workflowId,
              status:
                typeof didit.status === "string"
                  ? didit.status
                  : "Not Started",
              environment:
                typeof didit.environment === "string"
                  ? didit.environment
                  : null,
              updated_at: new Date().toISOString(),
            });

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

          return Response.json(
            {
              ok: true,
              session_id: sessionId,
              session_token: sessionToken,
              status:
                typeof didit.status === "string"
                  ? didit.status
                  : "Not Started",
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
