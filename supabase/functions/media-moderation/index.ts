import {createHandler} from "./backend.ts";
declare const EdgeRuntime: {waitUntil(promise: Promise<unknown>): void};

const url = Deno.env.get("SUPABASE_URL")!.replace(/\/$/, "");
const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const workerSecret = Deno.env.get("MEDIA_MODERATION_WORKER_SECRET") ?? "";
if (!url || !serviceKey || workerSecret.length < 32) throw new Error("Media moderation server configuration missing");
Deno.serve(createHandler({url, serviceKey, workerSecret}, promise => EdgeRuntime.waitUntil(promise)));
