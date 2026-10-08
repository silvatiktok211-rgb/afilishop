import {categorize, type Decision} from "./provider.ts";

export type Asset = {path: string; ordinal: number; mime: string; status: string; sha256: string | null; published: boolean};
export type Job = {id: string; lease: string; state: string; assets: Asset[]};
export type WorkerIO = {
  rpc(name: string, args: Record<string, unknown>): Promise<unknown>;
  download(path: string): Promise<Blob>;
  promote(path: string, file: Blob, digest: string): Promise<void>;
  scan?: (file: Blob, name: string) => Promise<Decision>;
};
export async function digest(file: Blob): Promise<string> {
  return Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", await file.arrayBuffer())))
    .map(value => value.toString(16).padStart(2, "0")).join("");
}
export async function validMedia(file: Blob, mime: string): Promise<boolean> {
  if (file.size < 12 || file.size > 40 * 1024 * 1024) return false;
  const head = new Uint8Array(await file.slice(0, 12).arrayBuffer());
  return mime === "image/jpeg" ? head[0] === 0xff && head[1] === 0xd8 && head[2] === 0xff
    : mime === "video/mp4" && String.fromCharCode(...head.slice(4, 8)) === "ftyp";
}

// Two objects per invocation bound memory and wall time. Re-entry resumes saved progress.
export async function runJob(job: Job, io: WorkerIO): Promise<boolean> {
  let handled = 0;
  try {
    for (const asset of job.assets) {
      if (job.state === "pending" && asset.status !== "pending") continue;
      if (job.state === "promoting" && asset.published) continue;
      if (handled++ === 2) break;
      const file = await io.download(asset.path);
      if (!await validMedia(file, asset.mime)) throw new Error("invalid_media");
      const hash = await digest(file);
      if (job.state === "pending") {
        const decision = await (io.scan ?? categorize)(file, asset.path.split("/").at(-1)!);
        const receipt = await io.rpc("record_media_asset", {_id: job.id, _lease: job.lease,
          _path: asset.path, _status: decision.status, _result: decision.result, _sha256: hash}) as {status: string};
        if (decision.status === "rejected" || receipt.status === "rejected") return false;
        if (decision.status === "pending") {
          await io.rpc("release_media_job", {_id: job.id, _lease: job.lease, _reason: decision.reason,
            _delay: decision.reason === "quota_exhausted" ? 86400 : 300});
          return false;
        }
      } else if (job.state === "promoting") {
        if (asset.status !== "approved" || asset.sha256 !== hash) throw new Error("asset_changed");
        // No public write occurs until all assets in the job are classified clean.
        await io.promote(asset.path, file, hash);
        await io.rpc("mark_media_published", {_id: job.id, _lease: job.lease, _path: asset.path});
      }
    }
    await io.rpc("release_media_job", {_id: job.id, _lease: job.lease, _reason: "queued", _delay: 0});
    return true; // A continuation claims the next batch (or finds the job completed).
  } catch (error) {
    const reason = error instanceof Error && ["invalid_media", "asset_changed"].includes(error.message)
      ? error.message : "worker_unavailable";
    await io.rpc("release_media_job", {_id: job.id, _lease: job.lease, _reason: reason, _delay: 300});
    return false;
  }
}
