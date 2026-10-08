import {digest, runJob, type Job, type WorkerIO} from "./worker.ts";
import {categorize} from "./provider.ts";

export type BackendConfig = {url: string; serviceKey: string; workerSecret: string};
export function createBackend(config: BackendConfig, fetcher: typeof fetch = fetch) {
  const headers = {apikey: config.serviceKey, Authorization: `Bearer ${config.serviceKey}`};
  const pathUrl = (bucket: string, path: string) => `${config.url}/storage/v1/object/${bucket}/${path.split("/").map(encodeURIComponent).join("/")}`;
  async function rpc(name: string, args: Record<string, unknown>) {
    const response = await fetcher(`${config.url}/rest/v1/rpc/${name}`, {
      method: "POST", headers: {...headers, "Content-Type": "application/json"}, body: JSON.stringify(args),
      signal: AbortSignal.timeout(10_000),
    });
    if (!response.ok) throw new Error("database_unavailable");
    const text = await response.text();
    return text ? JSON.parse(text) : null;
  }
  const io: WorkerIO = {
    rpc,
    scan: (file, name) => categorize(file, name, fetcher),
    async download(path) {
      const response = await fetcher(pathUrl("media-pending", path), {headers, signal: AbortSignal.timeout(15_000)});
      if (!response.ok) throw new Error("storage_unavailable");
      const length = Number(response.headers.get("content-length"));
      if (length > 40 * 1024 * 1024) throw new Error("invalid_media");
      return response.blob();
    },
    async promote(path, file, hash) {
      const response = await fetcher(pathUrl("videos", path), {method: "POST",
        headers: {...headers, "Content-Type": file.type || "application/octet-stream", "x-upsert": "false"},
        body: file, signal: AbortSignal.timeout(20_000)});
      if (response.ok) return;
      // Crash between upload and DB acknowledgement: verify exact bytes before reusing.
      if (![400,409].includes(response.status)) throw new Error("storage_unavailable");
      const existing = await fetcher(pathUrl("videos", path), {headers, signal: AbortSignal.timeout(15_000)});
      if (!existing.ok || await digest(await existing.blob()) !== hash) throw new Error("asset_changed");
    },
  };
  async function work(id: string | null) {
    const job = await rpc("claim_media_job", {_id: id}) as Job | null;
    const continueJob = job && await runJob(job, io);
    try {
      const candidate = await rpc("media_cleanup_candidate", {}) as {id: string; paths: string[]} | null;
      if (candidate) {
        const removed = await fetcher(`${config.url}/storage/v1/object/media-pending`, {method: "DELETE",
          headers: {...headers, "Content-Type": "application/json"}, body: JSON.stringify({prefixes: candidate.paths}),
          signal: AbortSignal.timeout(10_000)});
        if (removed.ok) await rpc("mark_media_cleanup_done", {_id: candidate.id});
      }
    } catch { console.error("media_staging_cleanup_pending"); } // Scheduler retries; scan logs remain.
    if (job && continueJob) {
      // The scheduler is the durable fallback if this continuation fails.
      await fetcher(`${config.url}/functions/v1/media-moderation`, {method: "POST",
        headers: {"Content-Type": "application/json", "x-media-worker-secret": config.workerSecret},
        body: JSON.stringify({id: job.id}), signal: AbortSignal.timeout(10_000)});
    }
  }
  return {rpc, work};
}

export function createHandler(config: BackendConfig, background: (promise: Promise<unknown>) => void, fetcher: typeof fetch = fetch) {
  const backend = createBackend(config, fetcher);
  return async (request: Request): Promise<Response> => {
    // Android uses authenticated fetch. No CORS wildcard / anonymous scanning proxy.
    if (request.method !== "POST") return Response.json({error: "method_not_allowed"}, {status: 405});
    let body: {id?: string};
    try { body = await request.json(); } catch { return Response.json({error: "invalid_request"}, {status: 400}); }
    const id = body?.id ?? null;
    if (id !== null && !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)) {
      return Response.json({error: "invalid_id"}, {status: 400});
    }
    const internal = config.workerSecret.length >= 32 && request.headers.get("x-media-worker-secret") === config.workerSecret;
    if (!internal) {
      const authorization = request.headers.get("Authorization") ?? "";
      if (!id || !authorization.startsWith("Bearer ")) return Response.json({error: "authentication_required"}, {status: 401});
      // A user's JWT is validated by GoTrue and the owner-only status RPC, not decoded locally.
      const user = await fetcher(`${config.url}/auth/v1/user`, {headers: {apikey: config.serviceKey, Authorization: authorization}, signal: AbortSignal.timeout(10_000)});
      if (!user.ok) return Response.json({error: "authentication_required"}, {status: 401});
      const status = await fetcher(`${config.url}/rest/v1/rpc/media_upload_status`, {method: "POST",
        headers: {apikey: config.serviceKey, Authorization: authorization, "Content-Type": "application/json"},
        body: JSON.stringify({_id: id}), signal: AbortSignal.timeout(10_000)});
      if (!status.ok) return Response.json({error: "upload_not_found"}, {status: 403});
    }
    background(backend.work(id).catch(() => {
      // Lease expiry + persisted retry state recover; don't log tokens, URLs or media.
      console.error("media_moderation_worker_unavailable");
    }));
    return Response.json({status: "pending"}, {status: 202});
  };
}
