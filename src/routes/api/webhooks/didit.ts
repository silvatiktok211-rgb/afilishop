import { createHash, createHmac, timingSafeEqual } from "node:crypto";
import { createFileRoute } from "@tanstack/react-router";
import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { verifiedIdentityHmac } from "@/lib/srv/age-identity.server";

type Json =
  | null
  | boolean
  | number
  | string
  | Json[]
  | { [key: string]: Json };

type DiditDecision = {
  id_verifications?: Array<Record<string, unknown>>;
};

type DiditPayload = {
  event_id?: string;
  webhook_type?: string;
  timestamp?: number;
  created_at?: number;
  application_id?: string;
  environment?: string;
  session_id?: string;
  session_kind?: string;
  status?: string;
  vendor_data?: string;
  decision?: DiditDecision;
  resubmit_info?: unknown;
};

const headers = {
  "Cache-Control": "no-store",
  "Content-Type": "application/json; charset=utf-8",
  "X-Content-Type-Options": "nosniff",
};

const MAX_BODY_BYTES = 2 * 1024 * 1024;
const MAX_CLOCK_SKEW_SECONDS = 300;
const UUID_RE =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const SESSION_EVENTS = new Set(["status.updated", "data.updated"]);

function response(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers });
}

function canonicalize(value: Json): Json {
  if (Array.isArray(value)) return value.map(canonicalize);

  if (value !== null && typeof value === "object") {
    const sorted: Record<string, Json> = {};
    // Match Didit's official Node.js canonicalization exactly.
    for (const key of Object.keys(value).sort()) {
      sorted[key] = canonicalize(value[key]);
    }
    return sorted;
  }

  return value;
}

function secureHexEqual(actual: string, expected: string) {
  if (!/^[0-9a-f]{64}$/i.test(actual) || !/^[0-9a-f]{64}$/i.test(expected)) {
    return false;
  }
  const a = Buffer.from(actual, "hex");
  const b = Buffer.from(expected, "hex");
  return a.length === b.length && timingSafeEqual(a, b);
}

function hmacHex(secret: string, body: Buffer | string) {
  return createHmac("sha256", secret).update(body).digest("hex");
}

function sha256Hex(body: Buffer | string) {
  return createHash("sha256").update(body).digest("hex");
}

function approvedBirthDate(decision: DiditDecision | undefined) {
  const checks = decision?.id_verifications;
  if (!Array.isArray(checks)) return null;

  const dates = new Set<string>();
  for (const check of checks) {
    if (check?.status !== "Approved") continue;
    const dob = check?.date_of_birth;
    if (typeof dob === "string" && /^\d{4}-\d{2}-\d{2}$/.test(dob)) {
      dates.add(dob);
    }
  }

  return dates.size === 1 ? [...dates][0] : null;
}

async function fetchDecision(sessionId: string): Promise<DiditDecision | null> {
  const apiKey = process.env.DIDIT_API_KEY;
  if (!apiKey) return null;

  const result = await fetch(
    `https://verification.didit.me/v3/session/${encodeURIComponent(sessionId)}/decision/`,
    {
      method: "GET",
      headers: {
        "x-api-key": apiKey,
        Accept: "application/json",
      },
      signal: AbortSignal.timeout(3500),
    },
  );

  if (!result.ok) {
    throw new Error(`didit_decision_fetch_${result.status}`);
  }

  return (await result.json()) as DiditDecision;
}

async function markEvent(
  eventId: string,
  state: "processed" | "failed",
  error: string | null = null,
) {
  const { error: updateError } = await (supabaseAdmin as any)
    .from("didit_webhook_events")
    .update({
      state,
      processed_at: state === "processed" ? new Date().toISOString() : null,
      last_error: error,
      last_received_at: new Date().toISOString(),
    })
    .eq("event_id", eventId);

  if (updateError) throw new Error("didit_event_mark_failed");
}

export const Route = createFileRoute("/api/webhooks/didit")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const webhookSecret = process.env.DIDIT_WEBHOOK_SECRET;
        if (!webhookSecret) {
          console.error("[didit-webhook] DIDIT_WEBHOOK_SECRET missing");
          return response({ error: "webhook_not_configured" }, 503);
        }

        const declaredLength = Number(request.headers.get("content-length") || "0");
        if (Number.isFinite(declaredLength) && declaredLength > MAX_BODY_BYTES) {
          return response({ error: "payload_too_large" }, 413);
        }

        const rawBytes = Buffer.from(await request.arrayBuffer());
        if (rawBytes.byteLength > MAX_BODY_BYTES) {
          return response({ error: "payload_too_large" }, 413);
        }

        const rawText = rawBytes.toString("utf8");
        let payload: DiditPayload;

        try {
          payload = JSON.parse(rawText) as DiditPayload;
        } catch {
          return response({ error: "invalid_json" }, 400);
        }

        const signatureV2 = request.headers.get("x-signature-v2")?.trim() || "";
        const signatureRaw = request.headers.get("x-signature")?.trim() || "";
        const signatureSimple = request.headers.get("x-signature-simple")?.trim() || "";

        let signatureTrust: "full" | "simple" | null = null;

        if (signatureV2) {
          const canonical = JSON.stringify(
            canonicalize(payload as unknown as Json),
          );
          const expected = hmacHex(webhookSecret, canonical);
          if (secureHexEqual(signatureV2, expected)) {
            signatureTrust = "full";
          }
        }

        if (!signatureTrust && signatureRaw) {
          const expected = hmacHex(webhookSecret, rawBytes);
          if (secureHexEqual(signatureRaw, expected)) {
            signatureTrust = "full";
          }
        }

        if (!signatureTrust && signatureSimple) {
          const simple = [
            payload.timestamp ?? "",
            payload.session_id ?? "",
            payload.status ?? "",
            payload.webhook_type ?? "",
          ].join(":");
          const expected = hmacHex(webhookSecret, simple);
          if (secureHexEqual(signatureSimple, expected)) {
            signatureTrust = "simple";
          }
        }

        if (!signatureTrust) {
          // Do not persist or print raw identity payloads on failures.
          console.warn("[didit-webhook] invalid signature", {
            payload_sha256: sha256Hex(rawBytes),
            bytes: rawBytes.byteLength,
          });
          return response({ error: "invalid_signature" }, 401);
        }

        if (!Number.isSafeInteger(payload.timestamp)) {
          return response({ error: "invalid_timestamp" }, 400);
        }

        const now = Math.floor(Date.now() / 1000);
        if (Math.abs(now - payload.timestamp!) > MAX_CLOCK_SKEW_SECONDS) {
          return response({ error: "stale_webhook" }, 401);
        }

        // The signed body timestamp is authoritative. If Didit's companion
        // X-Timestamp header is present, require it to agree with the body.
        const timestampHeader = request.headers.get("x-timestamp");
        if (
          timestampHeader &&
          Number.parseInt(timestampHeader, 10) !== payload.timestamp
        ) {
          return response({ error: "timestamp_mismatch" }, 401);
        }

        // Business Console "Try Webhook" deliveries are cryptographically
        // verified above but must never mutate a real AfiliShop account.
        if (
          request.headers.get("x-didit-test-webhook")?.toLowerCase() === "true"
        ) {
          return response({ ok: true, test: true }, 200);
        }

        if (!payload.event_id || !UUID_RE.test(payload.event_id)) {
          return response({ error: "invalid_event_id" }, 400);
        }

        const eventId = payload.event_id;
        const sessionId =
          typeof payload.session_id === "string" && UUID_RE.test(payload.session_id)
            ? payload.session_id
            : null;

        let userId: string | null = null;
        if (SESSION_EVENTS.has(payload.webhook_type ?? "") && payload.session_kind !== "business") {
          if (!sessionId) {
            return response({ error: "invalid_session_id" }, 400);
          }

          const { data: mapping, error: mappingError } = await (supabaseAdmin as any)
            .from("didit_verification_sessions")
            .select("user_id")
            .eq("session_id", sessionId)
            .maybeSingle();

          // A webhook can race the backend by a few milliseconds after Didit
          // creates the session. Ask Didit to retry instead of dropping it.
          if (mappingError || !mapping?.user_id) {
            console.warn("[didit-webhook] session mapping not ready", {
              event_id: eventId,
              session_id: sessionId,
            });
            return response({ error: "session_mapping_unavailable" }, 503);
          }

          userId = String(mapping.user_id);
          const signedVendorData =
            typeof payload.vendor_data === "string" && UUID_RE.test(payload.vendor_data)
              ? payload.vendor_data
              : null;

          if (signedVendorData && signedVendorData !== userId) {
            console.error("[didit-webhook] vendor/session user mismatch", {
              event_id: eventId,
              session_id: sessionId,
            });
            return response({ error: "session_user_mismatch" }, 409);
          }
        }

        let decision: DiditDecision | undefined = payload.decision;

        // X-Signature-Simple does not authenticate decision/vendor_data.
        // Re-fetch the server-of-record before acting on it.
        if (signatureTrust === "simple" && sessionId) {
          const fetched = await fetchDecision(sessionId);
          if (!fetched) {
            return response({ error: "didit_api_key_required" }, 503);
          }
          decision = fetched;
        }

        const payloadHash = sha256Hex(rawBytes);
        const decisionHash = decision
          ? sha256Hex(
              JSON.stringify(canonicalize(decision as unknown as Json)),
            )
          : null;

        const { data: claim, error: claimError } = await (supabaseAdmin as any).rpc(
          "claim_didit_webhook_event",
          {
            _event_id: eventId,
            _webhook_type: payload.webhook_type ?? "unknown",
            _session_id: sessionId,
            _user_id: userId,
            _status: payload.status ?? null,
            _environment: payload.environment ?? null,
            _payload_sha256: payloadHash,
            _decision_sha256: decisionHash,
          },
        );

        if (claimError) {
          console.error("[didit-webhook] idempotency claim failed", claimError.code);
          return response({ error: "database_unavailable" }, 503);
        }

        if (claim === "duplicate") {
          return response({ ok: true, duplicate: true }, 200);
        }
        if (claim === "busy") {
          return response({ ok: true, processing: true }, 202);
        }
        if (claim !== "claimed") {
          return response({ error: "idempotency_unavailable" }, 503);
        }

        try {
          if (
            SESSION_EVENTS.has(payload.webhook_type ?? "") &&
            payload.session_kind !== "business" &&
            userId
          ) {
            let verifiedDob: string | null = null;

            if (payload.status === "Approved") {
              verifiedDob = approvedBirthDate(decision);

              // status.updated can arrive without the full decision body. Reconcile
              // from Didit's authoritative session API before granting 18+ access.
              if (!verifiedDob && sessionId) {
                const fetched = await fetchDecision(sessionId);
                decision = fetched ?? undefined;
                verifiedDob = approvedBirthDate(fetched ?? undefined);
              }

              if (!verifiedDob) {
                throw new Error("approved_decision_missing_birth_date");
              }
            }

            const { error: assuranceError } = await (supabaseAdmin as any).rpc(
              "apply_didit_age_assurance",
              {
                _user_id: userId,
                _didit_status: payload.status ?? "",
                _verified_birth_date: verifiedDob,
                _session_id: sessionId,
              },
            );

            if (assuranceError) {
              throw new Error(
                `didit_age_assurance_${assuranceError.code || "rpc_error"}`,
              );
            }
            if (payload.status === "Approved") {
              const identity = verifiedIdentityHmac(decision, process.env.AGE_IDENTITY_HMAC_SECRET);
              if (identity) {
                const {error: identityError} = await (supabaseAdmin as any).rpc("register_verified_age_identity", {
                  _user:userId,_session:sessionId,_identity_hmac:identity,
                });
                if (identityError && !["PGRST202","42883"].includes(identityError.code)) {
                  throw new Error("verified_identity_registration_failed");
                }
              }
            }
          } else if (
            SESSION_EVENTS.has(payload.webhook_type ?? "") &&
            payload.session_kind !== "business" &&
            !userId
          ) {
            console.warn("[didit-webhook] session without UUID vendor_data", {
              event_id: eventId,
              session_id: sessionId,
            });
          }

          await markEvent(eventId, "processed");
          return response({ ok: true }, 200);
        } catch (error) {
          const code =
            error instanceof Error ? error.message : "processing_failed";

          try {
            await markEvent(eventId, "failed", code);
          } catch {
            // The 5xx response below asks Didit to retry even if audit update failed.
          }

          console.error("[didit-webhook] processing failed", code);
          return response({ error: "processing_failed" }, 503);
        }
      },
    },
  },
});


