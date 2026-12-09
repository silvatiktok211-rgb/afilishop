import { fingerprintVideo } from "./video-fingerprint.server.ts";

export type ScanJob = {
  id: string;
  video_id: string;
  object_key: string;
  object_version: string;
  attempts: number;
};

export type ScanBackend = {
  claimOne(): Promise<ScanJob | null>;
  // Must verify the current video URL, bucket, uploader and storage version
  // against trusted database metadata, never a client-supplied URL.
  isCurrentOwnedObject(job: ScanJob): Promise<boolean>;
  finish(job: ScanJob, result: { sha256: string; byteLength: number } | null): Promise<boolean>;
};

const origin = "https://mdfmqslxlpwjczleyfjn.supabase.co";
const maxBytes = 50 * 1024 * 1024;

export function scanObjectUrl(key: string): string {
  const parts = key.split("/");
  if (!key || key.length > 1024 || parts.some(p =>
    !p || p === "." || p === ".." || p.includes(String.fromCharCode(92)) ||
    [...p].some(c => c.charCodeAt(0) < 32 || c.charCodeAt(0) === 127)
  )) throw new Error("invalid_storage_key");
  return origin + "/storage/v1/object/public/videos/" +
    parts.map(p => encodeURIComponent(p)).join("/");
}

/**
 * Bounded, manually invoked staging worker. No publishing or blocking.
 * Metadata checks before/after reading detect ordinary replacements, but do
 * not prove an immutable version was read through a public CDN. Do not use
 * these results to enforce moderation until version-bound reads are verified.
 */
export async function scanOneVideo(
  backend: ScanBackend,
  fetchObject: typeof fetch = fetch,
): Promise<"empty" | "checked" | "retry" | "stale"> {
  const job = await backend.claimOne();
  if (!job) return "empty";
  let result: { sha256: string; byteLength: number } | null = null;
  try {
    [...p].some(c => c.charCodeAt(0) < 32 || c.charCodeAt(0) === 127)
  )) throw new Error("invalid_storage_key");
    const response = await fetchObject(scanObjectUrl(job.object_key), {
      redirect: "error",
      cache: "no-store",
      signal: AbortSignal.timeout(45000),
    });
    if (response.status !== 200 || !response.body) {
      await response.body?.cancel().catch(() => {});
      throw new Error("storage_read_failed");
    }
    const contentType = response.headers.get("content-type")?.split(";")[0].trim().toLowerCase();
    if (!contentType?.startsWith("video/") && contentType !== "application/octet-stream") {
      await response.body.cancel().catch(() => {});
      throw new Error("invalid_video_response");
    }
    const length = response.headers.get("content-length");
    if (length !== null && (!/^[0-9]+$/.test(length) || Number(length) > maxBytes || Number(length) < 1)) {
      await response.body.cancel().catch(() => {});
      throw new Error("invalid_video_length");
    }
    const fingerprint = await fingerprintVideo(response.body, maxBytes);
    if (length !== null && Number(length) !== fingerprint.byteLength) throw new Error("length_mismatch");
    [...p].some(c => c.charCodeAt(0) < 32 || c.charCodeAt(0) === 127)
  )) throw new Error("invalid_storage_key");
    result = fingerprint;
  } catch {
    // No automatic penalties on storage errors or changing objects.
  }
  const saved = await backend.finish(job, result);
  return !saved ? "stale" : result ? "checked" : "retry";
}
