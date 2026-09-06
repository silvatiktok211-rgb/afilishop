// Authoritative push dispatcher for rows in public.notifications.
// Called only by the Supabase DB trigger and protected by PUSH_DISPATCH_SECRET.
import { createFileRoute } from "@tanstack/react-router";
import { createClient } from "@supabase/supabase-js";

// Generic admin client alias: table types are resolved at runtime here.
// eslint-disable-next-line @typescript-eslint/no-explicit-any
type AdminClient = ReturnType<typeof createClient<any, any, any>>;
import { sendFcmToTokens } from "@/lib/srv/fcm.server";

type Payload = {
  user_id?: string | null;
  title?: string;
  body?: string;
  link?: string;
  type?: string;
  notification_id?: string;
};

type PreferenceRow = {
  user_id: string;
  allow_promo: boolean | null;
  allow_price_alerts: boolean | null;
};

type DeviceRow = { user_id: string; token: string | null };
type LegacyTokenRow = { id: string; fcm_token: string | null };

type NotificationRow = {
  id: string;
  user_id: string | null;
  title: string;
  body: string | null;
  link: string | null;
  type: string;
  count: number | null;
  created_at: string;
};

const PROMO_TYPES = new Set([
  "promo",
  "new_product",
  "abandoned_cart",
  "opportunity",
  "upgrade_suggestion",
]);

const PRICE_TYPES = new Set([
  "price_drop",
  "price_up",
  "product_back",
  "price_reduction",
  "favorite_discount",
]);

function allowsType(type: string, preference?: PreferenceRow) {
  if (type === "admin") return true;
  if (PROMO_TYPES.has(type)) return preference?.allow_promo !== false;
  if (PRICE_TYPES.has(type)) return preference?.allow_price_alerts !== false;
  return true;
}

async function fetchPaged<T>(
  fetchPage: (
    from: number,
    to: number,
  ) => PromiseLike<{ data: T[] | null; error: { message?: string } | null }>,
): Promise<T[]> {
  const rows: T[] = [];
  const pageSize = 1000;

  for (let from = 0; ; from += pageSize) {
    const { data, error } = await fetchPage(from, from + pageSize - 1);
    if (error) throw new Error(error.message || "Falha ao paginar tokens push");
    const page = data ?? [];
    rows.push(...page);
    if (page.length < pageSize) break;
  }

  return rows;
}

async function collectTokens(
  admin: AdminClient,
  userId: string | null,
  type: string,
): Promise<string[]> {
  if (userId) {
    const [deviceResult, legacyResult, preferenceResult] = await Promise.all([
      admin
        .from("user_push_tokens")
        .select("user_id,token")
        .eq("user_id", userId),
      admin.from("profiles").select("id,fcm_token").eq("id", userId).maybeSingle(),
      admin
        .from("notification_preferences")
        .select("user_id,allow_promo,allow_price_alerts")
        .eq("user_id", userId)
        .maybeSingle(),
    ]);

    if (deviceResult.error) throw new Error(deviceResult.error.message);
    if (legacyResult.error) throw new Error(legacyResult.error.message);
    if (preferenceResult.error) throw new Error(preferenceResult.error.message);

    const preference = preferenceResult.data as PreferenceRow | null;
    if (!allowsType(type, preference ?? undefined)) return [];

    const canonicalTokens = Array.from(
      new Set(
        ((deviceResult.data ?? []) as DeviceRow[])
          .map((row) => row.token?.trim())
          .filter((token): token is string => !!token && token.length > 10),
      ),
    );

    // Once the user has canonical device rows, never mix the legacy profile
    // field back in. This prevents the same/stale token from being delivered via
    // two stores.
    if (canonicalTokens.length > 0) return canonicalTokens;

    const legacy = (legacyResult.data as LegacyTokenRow | null)?.fcm_token?.trim();
    if (!legacy || legacy.length <= 10) return [];

    // If this legacy token already has a canonical owner, only that owner may
    // receive pushes through it. This avoids cross-account delivery after a
    // device changes login.
    const { data: owner, error: ownerError } = await admin
      .from("user_push_tokens")
      .select("user_id")
      .eq("token", legacy)
      .maybeSingle();
    if (ownerError) throw new Error(ownerError.message);
    if (owner && (owner as { user_id: string }).user_id !== userId) return [];

    return [legacy];
  }

  // Broadcast: user_push_tokens is canonical. profiles.fcm_token is considered
  // only when a token has no canonical owner yet (rolling migration fallback).
  const [devices, legacyProfiles, preferences] = await Promise.all([
    fetchPaged<DeviceRow>((from, to) =>
      admin
        .from("user_push_tokens")
        .select("user_id,token")
        .range(from, to),
    ),
    fetchPaged<LegacyTokenRow>((from, to) =>
      admin
        .from("profiles")
        .select("id,fcm_token")
        .not("fcm_token", "is", null)
        .range(from, to),
    ),
    fetchPaged<PreferenceRow>((from, to) =>
      admin
        .from("notification_preferences")
        .select("user_id,allow_promo,allow_price_alerts")
        .range(from, to),
    ),
  ]);

  const preferencesByUser = new Map(
    preferences.map((row) => [row.user_id, row] as const),
  );
  const canonicalTokenOwners = new Map<string, string>();
  const tokens = new Set<string>();

  for (const row of devices) {
    const token = row.token?.trim();
    if (!token || token.length <= 10) continue;
    canonicalTokenOwners.set(token, row.user_id);
    if (allowsType(type, preferencesByUser.get(row.user_id))) {
      tokens.add(token);
    }
  }

  for (const row of legacyProfiles) {
    const token = row.fcm_token?.trim();
    if (!token || token.length <= 10) continue;

    // A canonical owner always wins over a possibly stale profiles.fcm_token.
    if (canonicalTokenOwners.has(token)) continue;

    if (allowsType(type, preferencesByUser.get(row.id))) {
      tokens.add(token);
    }
  }

  return [...tokens];
}

async function removeInvalidTokens(
  admin: AdminClient,
  invalidTokens: string[],
) {
  const tokens = Array.from(
    new Set(invalidTokens.map((token) => token.trim()).filter(Boolean)),
  );
  if (tokens.length === 0) return;

  const [{ error: canonicalError }, { error: legacyError }] = await Promise.all([
    admin.from("user_push_tokens").delete().in("token", tokens),
    admin.from("profiles").update({ fcm_token: null }).in("fcm_token", tokens),
  ]);

  if (canonicalError) {
    console.warn("[push] failed to remove expired canonical tokens:", canonicalError.message);
  }
  if (legacyError) {
    console.warn("[push] failed to remove expired legacy tokens:", legacyError.message);
  }
}

async function acquireReceipt(
  admin: AdminClient,
  dispatchKey: string,
  notificationId: string | null,
) {
  const { error } = await admin.from("push_dispatch_receipts").insert({
    dispatch_key: dispatchKey,
    notification_id: notificationId,
    status: "processing",
  });

  if (!error) return true;
  if ((error as { code?: string }).code === "23505") return false;

  // During a rolling deploy the migration can briefly lag behind the app.
  // Delivery remains available, but without the persistent retry guard.
  if ((error as { code?: string }).code === "42P01") {
    console.warn("[push] receipt table not applied yet; continuing without receipt");
    return true;
  }

  throw new Error(error.message);
}

async function completeReceipt(
  admin: AdminClient,
  dispatchKey: string,
  result: { sent?: number; failed?: number },
) {
  const { error } = await admin
    .from("push_dispatch_receipts")
    .update({
      status: "done",
      sent: result.sent ?? 0,
      failed: result.failed ?? 0,
      completed_at: new Date().toISOString(),
    })
    .eq("dispatch_key", dispatchKey);

  if (error && (error as { code?: string }).code !== "42P01") {
    console.warn("[push] failed to complete receipt:", error.message);
  }
}

async function releaseReceipt(
  admin: AdminClient,
  dispatchKey: string,
) {
  const { error } = await admin
    .from("push_dispatch_receipts")
    .delete()
    .eq("dispatch_key", dispatchKey)
    .eq("status", "processing");
  if (error && (error as { code?: string }).code !== "42P01") {
    console.warn("[push] failed to release receipt:", error.message);
  }
}

async function updateDispatchAttempt(
  admin: AdminClient,
  notificationId: string | null,
  status: "delivered" | "no_tokens" | "failed",
  detail?: string,
) {
  if (!notificationId) return;
  try {
    const { error } = await admin
      .from("push_dispatch_attempts")
      .update({
        status,
        detail: detail?.slice(0, 500) || null,
        attempted_at: new Date().toISOString(),
      })
      .eq("notification_id", notificationId);

    // The route may be deployed a few seconds before its migration.
    if (error && (error as { code?: string }).code !== "42P01") {
      console.warn("[push] failed to update dispatch diagnostic:", error.message);
    }
  } catch (error) {
    // Diagnostics must never hide the original delivery result or block cleanup.
    console.warn("[push] dispatch diagnostic request failed:", error);
  }
}

async function resolveDispatchSecret(admin: AdminClient): Promise<string> {
  const { data, error } = await admin
    .from("app_secrets")
    .select("value")
    .eq("key", "PUSH_DISPATCH_SECRET")
    .maybeSingle();

  if (error) {
    console.warn("[push] database dispatch secret lookup failed:", error.message);
  }

  const databaseSecret = (data as { value?: unknown } | null)?.value;
  if (typeof databaseSecret === "string" && databaseSecret.trim()) {
    return databaseSecret.trim();
  }

  // Keeps old deployments available while the database migration rolls out.
  return process.env.PUSH_DISPATCH_SECRET?.trim() || "";
}

export const Route = createFileRoute("/api/public/send-push")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const provided = request.headers.get("x-dispatch-secret")?.trim() || "";
        if (provided.length < 16) {
          return new Response("unauthorized", { status: 401 });
        }

        const url = process.env.SUPABASE_URL;
        const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
        if (!url || !key) {
          return Response.json({ ok: false, reason: "no supabase env" }, { status: 503 });
        }

        // Untyped here intentionally: push_dispatch_receipts is introduced by the
        // accompanying migration and generated Supabase types may lag one deploy.
        const admin = createClient(url, key, {
          auth: { persistSession: false, autoRefreshToken: false },
        });

        // The database trigger and dispatcher now read the same canonical
        // secret. This avoids 401s when an environment value becomes stale.
        const expected = await resolveDispatchSecret(admin);
        if (!expected || provided !== expected) {
          return new Response("unauthorized", { status: 401 });
        }

        let payload: Payload;
        try {
          payload = (await request.json()) as Payload;
        } catch {
          return new Response("bad json", { status: 400 });
        }

        let canonical: NotificationRow | null = null;
        if (payload.notification_id) {
          const { data, error } = await admin
            .from("notifications")
            .select("id,user_id,title,body,link,type,count,created_at")
            .eq("id", payload.notification_id)
            .maybeSingle();
          if (error) {
            return Response.json({ ok: false, reason: "notification lookup failed" }, { status: 500 });
          }
          canonical = data as NotificationRow | null;
        }

        const userId = canonical?.user_id ?? payload.user_id ?? null;
        const title = (canonical?.title || payload.title || "AfiliShop").slice(0, 120);
        const bodyText = (canonical?.body || payload.body || "").slice(0, 500);
        const link = canonical?.link || payload.link || "/";
        const type = canonical?.type || payload.type || "admin";
        const notificationId = canonical?.id || payload.notification_id || null;

        // count + created_at changes whenever a grouped unread notification is
        // refreshed. This means each real group increment can push once, while
        // retries of the same DB event are suppressed.
        const revision = canonical
          ? `${canonical.count ?? 1}:${canonical.created_at}`
          : "1";
        const dispatchKey = `${notificationId || "legacy"}:${revision}`;

        let receiptAcquired = false;
        try {
          receiptAcquired = await acquireReceipt(admin, dispatchKey, notificationId);
          if (!receiptAcquired) {
            return Response.json({ ok: true, duplicate: true, sent: 0, failed: 0 });
          }

          const tokens = await collectTokens(admin, userId, type);
          if (tokens.length === 0) {
            await updateDispatchAttempt(admin, notificationId, "no_tokens", "Nenhum token FCM ativo");
            await completeReceipt(admin, dispatchKey, { sent: 0, failed: 0 });
            return Response.json({ ok: true, sent: 0, failed: 0, recipients: 0 });
          }

          const result = await sendFcmToTokens(tokens, {
            title,
            body: bodyText,
            link,
            type,
            tag: notificationId ?? undefined,
            notificationId: notificationId ?? undefined,
            count: canonical?.count ?? 1,
          });

          if (result.invalidTokens.length > 0) {
            await removeInvalidTokens(admin, result.invalidTokens);
          }
          const deliveryResult = {
            sent: result.sent,
            failed: result.failed,
            tag: "tag" in result ? result.tag : undefined,
          };

          if ("skipped" in result && result.skipped) {
            const reason = String(result.reason || "fcm-unavailable");
            await updateDispatchAttempt(admin, notificationId, "failed", reason);
            await releaseReceipt(admin, dispatchKey);
            console.error(`[push] FCM dispatch unavailable: ${reason}`);
            return Response.json(
              { ok: false, recipients: tokens.length, ...deliveryResult, reason },
              { status: 503 },
            );
          }

          if (result.sent === 0 && result.failed > 0) {
            await updateDispatchAttempt(
              admin,
              notificationId,
              "failed",
              `FCM recusou ${result.failed} token(s)`,
            );
            await releaseReceipt(admin, dispatchKey);
            return Response.json(
              { ok: false, reason: "all-fcm-sends-failed", recipients: tokens.length, ...deliveryResult },
              { status: 503 },
            );
          }

          await updateDispatchAttempt(
            admin,
            notificationId,
            "delivered",
            `sent=${result.sent}; failed=${result.failed}`,
          );
          await completeReceipt(admin, dispatchKey, deliveryResult);
          return Response.json({
            ok: true,
            recipients: tokens.length,
            broadcast: userId === null,
            ...deliveryResult,
            expiredTokensRemoved: result.invalidTokens.length,
          });
        } catch (error) {
          await updateDispatchAttempt(
            admin,
            notificationId,
            "failed",
            error instanceof Error ? error.message : "dispatch failed",
          );
          if (receiptAcquired) await releaseReceipt(admin, dispatchKey);
          console.error("[push] dispatcher failed:", error);
          return Response.json({ ok: false, reason: "dispatch failed" }, { status: 500 });
        }
      },

      OPTIONS: async () => new Response(null, { status: 204 }),
    },
  },
});
