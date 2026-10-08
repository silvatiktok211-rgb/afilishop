import {runJob, type Job, type WorkerIO} from "./worker.ts";
import {type R2Config, deleteStage, downloadStage, presignStagePut, promoteToPublic} from "./r2.ts";
import {categorize} from "./provider.ts";

export type BackendConfig = {url: string; serviceKey: string; workerSecret: string; r2: R2Config};
export function createBackend(config: BackendConfig, fetcher: typeof fetch = fetch) {
  const headers = {apikey: config.serviceKey, Authorization: `Bearer ${config.serviceKey}`};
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
    download: path => downloadStage(config.r2, path, fetcher),
    async promote(path, file, hash) {
      // The exact same key becomes public only after every file is approved.
      const mime = path.endsWith(".jpg") ? "image/jpeg" : "video/mp4";
      await promoteToPublic(config.r2, path, new Blob([file], {type:mime}), hash, fetcher);
    },
  };
  async function work(id: string | null) {
    const job = await rpc("claim_media_job", {_id: id}) as Job | null;
    const continueJob = job && await runJob(job, io);
    try {
      const candidate = await rpc("media_cleanup_candidate", {}) as {id: string; paths: string[]} | null;
      if (candidate) {
        // Never touch the existing public R2 bucket during draft cleanup.
        for (const path of candidate.paths) await deleteStage(config.r2,path,fetcher);
        await rpc("mark_media_cleanup_done", {_id:candidate.id});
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
    let body: {id?: string; action?: string; path?: string; contentType?: string; sizeBytes?: number};
    try { body = await request.json(); } catch { return Response.json({error: "invalid_request"}, {status: 400}); }
    if (!body || typeof body !== "object" || Array.isArray(body) ||
        (body.action !== undefined && body.action !== "upload-url")) {
      return Response.json({error:"invalid_request"}, {status:400});
    }
    const id = body.id ?? null;
    if (id !== null && !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)) {
      return Response.json({error: "invalid_id"}, {status: 400});
    }
    const internal = config.workerSecret.length >= 32 && request.headers.get("x-media-worker-secret") === config.workerSecret;
    if (!internal || body.action === "upload-url") {
      const authorization = request.headers.get("Authorization") ?? "";
      if (!id || !authorization.startsWith("Bearer ")) return Response.json({error:"authentication_required"}, {status:401});
      const user = await fetcher(`${config.url}/auth/v1/user`, {
        headers:{apikey:config.serviceKey,Authorization:authorization},signal:AbortSignal.timeout(10_000),
      });
      if (!user.ok) return Response.json({error:"authentication_required"}, {status:401});
      if (body.action === "upload-url") {
        // The public RPC checks the JWT owner, draft state, exact manifest path,
        // immutable MIME and allowed byte length before signing a private R2 PUT.
        if (!body.path || !["video/mp4","image/jpeg"].includes(body.contentType ?? "") ||
            !Number.isSafeInteger(body.sizeBytes) || body.sizeBytes! < 12 ||
            body.sizeBytes! > 40 * 1024 * 1024) {
          return Response.json({error:"invalid_asset"}, {status:400});
        }
        const allowed = await fetcher(`${config.url}/rest/v1/rpc/media_asset_upload_authorized`, {
          method:"POST",headers:{apikey:config.serviceKey,Authorization:authorization,"Content-Type":"application/json"},
          body:JSON.stringify({_id:id,_path:body.path,_mime:body.contentType,_size:body.sizeBytes}),
          signal:AbortSignal.timeout(10_000),
        });
        if (!allowed.ok || await allowed.text() !== "true") {
          return Response.json({error:"asset_not_authorized"}, {status:403});
        }
        return Response.json({uploadUrl:await presignStagePut(config.r2,body.path,body.contentType as "image/jpeg" | "video/mp4")}, {status:200});
      }
      const status = await fetcher(`${config.url}/rest/v1/rpc/media_upload_status`, {
        method:"POST",headers:{apikey:config.serviceKey,Authorization:authorization,"Content-Type":"application/json"},
        body:JSON.stringify({_id:id}),signal:AbortSignal.timeout(10_000),
      });
      if (!status.ok) return Response.json({error:"upload_not_found"}, {status:403});
    } else if (body.action) {
      return Response.json({error:"unknown_action"}, {status:400});
    }
    background(backend.work(id).catch(() => {
      // Lease expiry + persisted retry state recover; don't log tokens, URLs or media.
      console.error("media_moderation_worker_unavailable");
    }));
    return Response.json({status: "pending"}, {status: 202});
  };
}
