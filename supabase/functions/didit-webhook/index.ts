import "jsr:@supabase/functions-js/edge-runtime.d.ts";

type Json = null | boolean | number | string | Json[] | { [key: string]: Json };
type DiditPayload = {
  event_id?: string;
  webhook_type?: string;
  timestamp?: number;
  session_id?: string;
  session_kind?: string;
  status?: string;
  vendor_data?: string;
  environment?: string;
  decision?: { id_verifications?: Array<Record<string, unknown>> };
};

const bridgeUrl = (Deno.env.get("SUPABASE_URL") ?? "").replace(/\/$/, "");
const bridgeServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
const lovableUrl = (Deno.env.get("LOVABLE_SUPABASE_URL") ?? "https://mdfmqslxlpwjczleyfjn.supabase.co").replace(/\/$/, "");
const lovableServiceKey = Deno.env.get("LOVABLE_SERVICE_ROLE_KEY") ?? "";
const diditSecret = Deno.env.get("DIDIT_WEBHOOK_SECRET") ?? "";

const utf8 = new TextEncoder();
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const SESSION_EVENTS = new Set(["status.updated", "data.updated"]);

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {"content-type": "application/json; charset=utf-8", "cache-control": "no-store"},
  });
}

function compareCodePoints(a: string, b: string): number {
  const aa = Array.from(a);
  const bb = Array.from(b);
  const n = Math.min(aa.length, bb.length);
  for (let i = 0; i < n; i++) {
    const ac = aa[i].codePointAt(0)!;
    const bc = bb[i].codePointAt(0)!;
    if (ac !== bc) return ac - bc;
  }
  return aa.length - bb.length;
}

function canonicalize(value: Json): Json {
  if (Array.isArray(value)) return value.map(canonicalize);
  if (value !== null && typeof value === "object") {
    const out: Record<string, Json> = {};
    for (const key of Object.keys(value).sort(compareCodePoints)) {
      out[key] = canonicalize(value[key]);
    }
    return out;
  }
  return value;
}

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex: string): Uint8Array | null {
  if (!/^[0-9a-f]+$/i.test(hex) || hex.length % 2 !== 0) return null;
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) out[i] = Number.parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  return out;
}

function constantTimeHexEqual(a: string, b: string): boolean {
  const aa = hexToBytes(a);
  const bb = hexToBytes(b);
  if (!aa || !bb || aa.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < aa.length; i++) diff |= aa[i] ^ bb[i];
  return diff === 0;
}

async function hmacHex(secret: string, data: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw", utf8.encode(secret), {name: "HMAC", hash: "SHA-256"}, false, ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, utf8.encode(data));
  return bytesToHex(new Uint8Array(sig));
}

async function sha256Hex(data: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", utf8.encode(data));
  return bytesToHex(new Uint8Array(digest));
}

async function bridgeRpc(name: string, args: Record<string, unknown>) {
  const response = await fetch(`${bridgeUrl}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: {
      apikey: bridgeServiceKey,
      Authorization: `Bearer ${bridgeServiceKey}`,
      "content-type": "application/json",
    },
    body: JSON.stringify(args),
    signal: AbortSignal.timeout(2500),
  });
  if (!response.ok) throw new Error("bridge_database_unavailable");
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

async function markEvent(eventId: string, state: "processed" | "failed", error: string | null = null) {
  const response = await fetch(
    `${bridgeUrl}/rest/v1/didit_webhook_events?event_id=eq.${encodeURIComponent(eventId)}`,
    {
      method: "PATCH",
      headers: {
        apikey: bridgeServiceKey,
        Authorization: `Bearer ${bridgeServiceKey}`,
        "content-type": "application/json",
        Prefer: "return=minimal",
      },
      body: JSON.stringify({
        state,
        processed_at: state === "processed" ? new Date().toISOString() : null,
        last_error: error,
        last_received_at: new Date().toISOString(),
      }),
      signal: AbortSignal.timeout(2500),
    },
  );
  if (!response.ok) throw new Error("bridge_database_unavailable");
}

function ageAt(dateOfBirth: string, epochSeconds: number): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateOfBirth);
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const dob = new Date(Date.UTC(year, month - 1, day));
  if (
    dob.getUTCFullYear() !== year ||
    dob.getUTCMonth() !== month - 1 ||
    dob.getUTCDate() !== day
  ) return null;

  const at = new Date(epochSeconds * 1000);
  let age = at.getUTCFullYear() - year;
  const beforeBirthday =
    at.getUTCMonth() < month - 1 ||
    (at.getUTCMonth() === month - 1 && at.getUTCDate() < day);
  if (beforeBirthday) age--;
  return age >= 0 && age <= 125 ? age : null;
}

function approvedDob(payload: DiditPayload): string | null {
  const items = payload.decision?.id_verifications;
  if (!Array.isArray(items)) return null;
  const dates = new Set<string>();
  for (const item of items) {
    if (item?.status !== "Approved") continue;
    const dob = item?.date_of_birth;
    if (typeof dob === "string" && dob) dates.add(dob);
  }
  return dates.size === 1 ? [...dates][0] : null;
}

async function upsertAgeStatus(userId: string, status: "verified_18_plus" | "restricted_under_18") {
  if (!lovableServiceKey) throw new Error("lovable_service_role_missing");
  const now = new Date().toISOString();
  const headers = {
    apikey: lovableServiceKey,
    Authorization: `Bearer ${lovableServiceKey}`,
    "content-type": "application/json",
  };

  const patch = await fetch(
    `${lovableUrl}/rest/v1/account_age_assurance?user_id=eq.${encodeURIComponent(userId)}&select=user_id`,
    {
      method: "PATCH",
      headers: {...headers, Prefer: "return=representation"},
      body: JSON.stringify({
        status,
        verification_provider: "didit:id_verification",
        age_lower: null,
        age_upper: null,
        install_id_hash: null,
        verified_at: status === "verified_18_plus" ? now : null,
        last_checked_at: now,
        updated_at: now,
      }),
      signal: AbortSignal.timeout(3000),
    },
  );
  if (!patch.ok) throw new Error("lovable_age_update_failed");
  const rows = await patch.json();
  if (Array.isArray(rows) && rows.length > 0) return;

  const insert = await fetch(`${lovableUrl}/rest/v1/account_age_assurance`, {
    method: "POST",
    headers: {...headers, Prefer: "return=minimal"},
    body: JSON.stringify({
      user_id: userId,
      status,
      verification_provider: "didit:id_verification",
      verified_at: status === "verified_18_plus" ? now : null,
      last_checked_at: now,
      updated_at: now,
    }),
    signal: AbortSignal.timeout(3000),
  });
  if (!insert.ok) throw new Error("lovable_age_insert_failed");
}

Deno.serve(async (request: Request): Promise<Response> => {
  if (request.method !== "POST") return json({error: "method_not_allowed"}, 405);
  if (!bridgeUrl || !bridgeServiceKey || !diditSecret || lovableUrl !== "https://mdfmqslxlpwjczleyfjn.supabase.co") {
    return json({error: "webhook_not_configured"}, 503);
  }

  const rawBody = await request.text();
  let payload: DiditPayload;
  try {
    payload = JSON.parse(rawBody);
  } catch {
    return json({error: "invalid_json"}, 400);
  }

  const signatureV2 = request.headers.get("x-signature-v2")?.trim() ?? "";
  const signatureRaw = request.headers.get("x-signature")?.trim() ?? "";
  let signatureValid = false;

  if (signatureV2) {
    const canonical = JSON.stringify(canonicalize(payload as unknown as Json));
    signatureValid = constantTimeHexEqual(
      await hmacHex(diditSecret, canonical),
      signatureV2,
    );
  }
  if (!signatureValid && signatureRaw) {
    signatureValid = constantTimeHexEqual(
      await hmacHex(diditSecret, rawBody),
      signatureRaw,
    );
  }
  if (!signatureValid) return json({error: "invalid_signature"}, 401);

  const bodyTimestamp = payload.timestamp;
  if (!Number.isSafeInteger(bodyTimestamp)) return json({error: "invalid_timestamp"}, 400);
  const nowSeconds = Math.floor(Date.now() / 1000);
  if (Math.abs(nowSeconds - bodyTimestamp!) > 300) {
    return json({error: "stale_webhook"}, 401);
  }

  if (!payload.event_id || !UUID.test(payload.event_id)) return json({error: "invalid_event_id"}, 400);
  const eventId = payload.event_id;
  const sessionId = payload.session_id && UUID.test(payload.session_id) ? payload.session_id : null;
  const payloadHash = await sha256Hex(rawBody);

  const claim = await bridgeRpc("claim_didit_webhook_event", {
    _event_id: eventId,
    _webhook_type: payload.webhook_type ?? "unknown",
    _session_id: sessionId,
    _vendor_data: payload.vendor_data ?? null,
    _status: payload.status ?? null,
    _environment: payload.environment ?? null,
    _body_timestamp: bodyTimestamp,
    _payload_sha256: payloadHash,
  });

  if (claim === "duplicate") return json({ok: true, duplicate: true}, 200);
  if (claim === "busy") return json({ok: true, processing: true}, 202);
  if (claim !== "claimed") return json({error: "idempotency_unavailable"}, 503);

  try {
    if (
      SESSION_EVENTS.has(payload.webhook_type ?? "") &&
      payload.session_kind !== "business" &&
      payload.status === "Approved" &&
      typeof payload.vendor_data === "string" &&
      UUID.test(payload.vendor_data)
    ) {
      const dob = approvedDob(payload);
      if (dob) {
        const age = ageAt(dob, bodyTimestamp!);
        if (age !== null) {
          await upsertAgeStatus(
            payload.vendor_data,
            age >= 18 ? "verified_18_plus" : "restricted_under_18",
          );
        }
      }
    }

    await markEvent(eventId, "processed");
    return json({ok: true}, 200);
  } catch (error) {
    const code = error instanceof Error ? error.message : "processing_failed";
    try { await markEvent(eventId, "failed", code); } catch { /* Didit will retry on 5xx. */ }
    console.error("didit_webhook_processing_failed", code);
    return json({error: "processing_failed"}, 503);
  }
});
