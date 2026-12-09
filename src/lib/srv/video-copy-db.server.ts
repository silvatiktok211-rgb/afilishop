import { createClient } from "@supabase/supabase-js";
import { scanOneVideo, type ScanBackend, type ScanJob } from "./video-copy-worker.server";

const expectedOrigin = "https://mdfmqslxlpwjczleyfjn.supabase.co";

/** Manual staging entrypoint; never invoke from an unauthenticated request. */
export async function runOneStagedVideoScan() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || url.replace(/\/$/, "") !== expectedOrigin || !key) {
    throw new Error("unexpected_scan_project");
  }
  const db = createClient(expectedOrigin, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const backend: ScanBackend = {
    async claimOne() {
      const { data, error } = await db.rpc("video_copy_claim_jobs", { p_limit: 1 });
      if (error) throw new Error("scan_claim_failed");
      if (!Array.isArray(data)) throw new Error("scan_claim_invalid");
      return (data[0] ?? null) as ScanJob | null;
    },
    async isCurrentOwnedObject(job) {
      const { data, error } = await db.rpc("video_copy_validate_job", {
        p_job_id: job.id, p_attempt: job.attempts,
      });
      if (error) throw new Error("scan_validation_failed");
      return data === true;
    },
    async finish(job, result) {
      const { data, error } = await db.rpc("video_copy_finish_job", {
        p_job_id: job.id,
        p_attempt: job.attempts,
        p_sha256: result?.sha256 ?? null,
        p_byte_length: result?.byteLength ?? null,
      });
      if (error) throw new Error("scan_finish_failed");
      return data === true;
    },
  };
  return scanOneVideo(backend);
}
