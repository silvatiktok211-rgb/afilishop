// FCM HTTP v1 sender — sends data messages via service account JWT.
// Requires FIREBASE_SERVICE_ACCOUNT secret (full JSON of the service account key).

type ServiceAccount = {
  client_email: string;
  private_key: string;
  project_id: string;
  token_uri?: string;
};

let cachedToken: { token: string; exp: number } | null = null;

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const b64 = pem
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s+/g, "");
  const bin = atob(b64);
  const buf = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) buf[i] = bin.charCodeAt(i);
  return buf.buffer;
}

function b64url(input: ArrayBuffer | string): string {
  let str: string;
  if (typeof input === "string") {
    str = btoa(unescape(encodeURIComponent(input)));
  } else {
    const bytes = new Uint8Array(input);
    let s = "";
    for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
    str = btoa(s);
  }
  return str.replace(/=+$/, "").replace(/\+/g, "-").replace(/\//g, "_");
}

async function getAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cachedToken && cachedToken.exp - 60 > now) return cachedToken.token;

  const header = { alg: "RS256", typ: "JWT" };
  const claim = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: sa.token_uri || "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  };

  const toSign = `${b64url(JSON.stringify(header))}.${b64url(JSON.stringify(claim))}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key.replace(/\\n/g, "\n")),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(toSign),
  );
  const jwt = `${toSign}.${b64url(sig)}`;

  const res = await fetch(sa.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!res.ok) {
    throw new Error(
      `FCM token exchange failed: ${res.status} ${await res.text()}`,
    );
  }
  const json = (await res.json()) as { access_token: string; expires_in: number };
  cachedToken = { token: json.access_token, exp: now + json.expires_in };
  return json.access_token;
}

export type FcmPayload = {
  title: string;
  body?: string;
  link?: string;
  tag?: string;
  type?: string;
  image?: string;
  notificationId?: string;
  count?: number;
};

export async function sendFcmToTokens(tokens: string[], payload: FcmPayload) {
  // Safety gate for the old admin path. sendAdminNotification historically sent
  // directly to FCM *and* inserted into notifications, whose DB trigger sent the
  // same event again. The legacy path is identifiable by its explicit
  // "afilishop-<timestamp>-<random>" tag. Production delivery now comes from the
  // notifications DB dispatcher. Diagnostic/test sends do not use this tag.
  if (payload.tag && /^afilishop-\d+-[a-z0-9]+$/i.test(payload.tag)) {
    console.warn(
      "[fcm] legacy direct notification dispatch blocked; DB dispatcher is authoritative",
    );
    return {
      sent: 0,
      failed: 0,
      invalidTokens: [] as string[],
      skipped: true as const,
      reason: "legacy-direct-dispatch-disabled" as const,
    };
  }

  const uniqueTokens = Array.from(
    new Set(tokens.map((token) => token.trim()).filter((token) => token.length > 10)),
  );
  if (uniqueTokens.length === 0) {
    return {
      sent: 0,
      failed: 0,
      invalidTokens: [] as string[],
      skipped: true as const,
      reason: "no-tokens" as const,
    };
  }

  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!raw) {
    console.warn("[fcm] FIREBASE_SERVICE_ACCOUNT not set — skipping push delivery");
    return {
      sent: 0,
      failed: 0,
      invalidTokens: [] as string[],
      skipped: true as const,
      reason: "no-service-account" as const,
    };
  }

  let sa: ServiceAccount;
  try {
    sa = JSON.parse(raw);
  } catch {
    console.error("[fcm] FIREBASE_SERVICE_ACCOUNT is not valid JSON");
    return {
      sent: 0,
      failed: 0,
      invalidTokens: [] as string[],
      skipped: true as const,
      reason: "invalid-service-account" as const,
    };
  }

  const token = await getAccessToken(sa);
  const endpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const deliveryTag =
    payload.tag?.trim() ||
    payload.notificationId?.trim() ||
    `afilishop-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;

  // Data-only payload lets the Android FirebaseMessagingService build a true
  // native notification and lets the web service worker render its own banner.
  const dataObj: Record<string, string> = {
    title: payload.title,
    body: payload.body ?? "",
    url: payload.link ?? "/",
    tag: deliveryTag,
    type: payload.type ?? "admin",
    sentAt: String(Date.now()),
  };
  if (payload.image) dataObj.image = payload.image;
  if (payload.notificationId) dataObj.notification_id = payload.notificationId;
  if (Number.isFinite(payload.count) && Number(payload.count) > 0) {
    dataObj.count = String(Math.floor(Number(payload.count)));
  }

  let sent = 0;
  let failed = 0;
  const invalidTokens: string[] = [];

  await Promise.all(
    uniqueTokens.map(async (targetToken) => {
      try {
        const res = await fetch(endpoint, {
          method: "POST",
          headers: {
            Authorization: `Bearer ${token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            message: {
              token: targetToken,
              data: dataObj,
              android: {
                priority: "HIGH",
                ttl: "86400s",
              },
              webpush: {
                headers: { Urgency: "high", TTL: "86400" },
                fcm_options: { link: payload.link || "/" },
              },
              apns: {
                headers: {
                  "apns-priority": "10",
                  "apns-push-type": "background",
                },
                payload: { aps: { "content-available": 1 } },
              },
            },
          }),
        });
        if (res.ok) {
          sent++;
        } else {
          failed++;
          const errorText = await res.text();
          if (isUnregisteredFcmToken(res.status, errorText)) {
            invalidTokens.push(targetToken);
          }
          console.warn(
            `[fcm] send failed for token ${targetToken.slice(0, 12)}…: ${res.status} ${errorText}`,
          );
        }
      } catch (error) {
        failed++;
        console.warn("[fcm] send threw", error);
      }
    }),
  );

  return { sent, failed, invalidTokens, tag: deliveryTag };
}

function isUnregisteredFcmToken(status: number, responseBody: string): boolean {
  if (status !== 404) return false;
  try {
    const parsed = JSON.parse(responseBody) as {
      error?: {
        status?: string;
        details?: Array<{ errorCode?: string }>;
      };
    };
    if (parsed.error?.status === "UNREGISTERED") return true;
    return parsed.error?.details?.some(
      (detail) => detail.errorCode === "UNREGISTERED",
    ) === true;
  } catch {
    return responseBody.includes("UNREGISTERED");
  }
}
