import {createHandler} from "./backend.ts";
declare const EdgeRuntime: {waitUntil(promise: Promise<unknown>): void};

// This function runs on the separate R2 bridge project but must query the
// original Lovable Cloud database and validate its users' JWTs.
// Never fall back to the bridge project's automatically injected credentials.
const url = (Deno.env.get("LOVABLE_SUPABASE_URL") ?? "").replace(/\/$/, "");
const serviceKey = Deno.env.get("LOVABLE_SERVICE_ROLE_KEY") ?? "";
const bridgeUrl = (Deno.env.get("SUPABASE_URL") ?? "").replace(/\/$/, "");
const workerSecret = Deno.env.get("MEDIA_MODERATION_WORKER_SECRET") ?? "";
const r2 = {
  accountId: Deno.env.get("MEDIA_R2_ACCOUNT_ID") ?? "",
  accessKeyId: Deno.env.get("MEDIA_R2_ACCESS_KEY_ID") ?? "",
  secretAccessKey: Deno.env.get("MEDIA_R2_SECRET_ACCESS_KEY") ?? "",
  stagingBucket: Deno.env.get("MEDIA_R2_PRIVATE_STAGING_BUCKET") ?? "",
  publicBucket: Deno.env.get("MEDIA_R2_PUBLIC_BUCKET") ?? "",
  publicBaseUrl: Deno.env.get("MEDIA_R2_PUBLIC_BASE_URL") ?? "",
};
if (!url || !bridgeUrl || !serviceKey || workerSecret.length < 32 ||
    !r2.accountId || !r2.accessKeyId || !r2.secretAccessKey ||
    !r2.stagingBucket || !r2.publicBucket || !r2.publicBaseUrl ||
    r2.stagingBucket === r2.publicBucket) {
  throw new Error("Media moderation R2 server configuration missing");
}
Deno.serve(createHandler({url, serviceKey, workerSecret, functionUrl: `${bridgeUrl}/functions/v1/media-moderation`, r2},
  promise => EdgeRuntime.waitUntil(promise)));
