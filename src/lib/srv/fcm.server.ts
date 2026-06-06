// FCM HTTP v1 sender — sends Data Messages (and optional notification) via service account JWT.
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
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(toSign));
  const jwt = `${toSign}.${b64url(sig)}`;

  const res = await fetch(sa.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!res.ok) throw new Error(`FCM token exchange failed: ${res.status} ${await res.text()}`);
  const json = (await res.json()) as { access_token: string; expires_in: number };
  cachedToken = { token: json.access_token, exp: now + json.expires_in };
  return json.access_token;
}

export type FcmPayload = {
  title: string;
  body?: string;
  link?: string;
  tag?: string; // unique per message
  type?: string;
  image?: string;
};

export async function sendFcmToTokens(tokens: string[], payload: FcmPayload) {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!raw) {
    console.warn("[fcm] FIREBASE_SERVICE_ACCOUNT not set — skipping push delivery");
    return { sent: 0, failed: 0, skipped: true as const };
  }
  let sa: ServiceAccount;
  try {
    sa = JSON.parse(raw);
  } catch (e) {
    console.error("[fcm] FIREBASE_SERVICE_ACCOUNT is not valid JSON");
    return { sent: 0, failed: 0, skipped: true as const };
  }

  const token = await getAccessToken(sa);
  const endpoint = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const uniqueTag =
    payload.tag || `afilishop-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;

  // Data-only message (so the Android app can intercept in background/foreground).
  // Data values MUST be strings.
  const dataObj: Record<string, string> = {
    title: payload.title,
    body: payload.body ?? "",
    url: payload.link ?? "/",
    tag: uniqueTag,
    type: payload.type ?? "admin",
    sentAt: String(Date.now()),
  };
  if (payload.image) dataObj.image = payload.image;

  let sent = 0;
  let failed = 0;
  // Send sequentially (small admin batches); use limited concurrency if needed.
  await Promise.all(
    tokens.map(async (t) => {
      try {
        const res = await fetch(endpoint, {
          method: "POST",
          headers: {
            Authorization: `Bearer ${token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            message: {
              token: t,
              // Data-only payload — Android FirebaseMessagingService.onMessageReceived
              // fires even when the app is in background.
              data: dataObj,
              android: {
                priority: "HIGH",
                // No "notification" block here on purpose: pure data message.
              },
              // Web: include webpush so browsers still show a banner via the SW.
              webpush: {
                headers: { Urgency: "high", TTL: "86400" },
                notification: {
                  title: payload.title,
                  body: payload.body ?? "",
                  icon: "/icons/icon-192x192.png",
                  badge: "/icons/icon-96x96.png",
                  tag: uniqueTag,
                  renotify: true,
                },
                fcm_options: { link: payload.link || "/" },
              },
              // iOS (if ever used): keep data-only by omitting "alert".
              apns: {
                headers: { "apns-priority": "10", "apns-push-type": "background" },
                payload: { aps: { "content-available": 1 } },
              },
            },
          }),
        });
        if (res.ok) {
          sent++;
        } else {
          failed++;
          const text = await res.text();
          console.warn(`[fcm] send failed for token ${t.slice(0, 12)}…: ${res.status} ${text}`);
        }
      } catch (e) {
        failed++;
        console.warn("[fcm] send threw", e);
      }
    }),
  );

  return { sent, failed, tag: uniqueTag };
}
