import { createHash } from "node:crypto";

export type VideoFingerprint = Readonly<{ sha256: string; byteLength: number }>;

/**
 * Fingerprint bytes read from a server-controlled, immutable storage object.
 * Do not use a digest claimed by the uploader as moderation evidence.
 * The caller must enforce storage authorization, a network timeout and a size
 * limit, and bind the result to the exact object version being published.
 */
export async function fingerprintVideo(
  stream: ReadableStream<Uint8Array>,
  maxBytes: number,
): Promise<VideoFingerprint> {
  if (!Number.isSafeInteger(maxBytes) || maxBytes <= 0) {
    throw new RangeError("invalid_video_size_limit");
  }
  const reader = stream.getReader();
  const hash = createHash("sha256");
  let byteLength = 0;
  let complete = false;
  try {
    for (;;) {
      const { done, value } = await reader.read();
      if (done) {
        complete = true;
        break;
      }
      if (value.byteLength > maxBytes - byteLength) {
        throw new RangeError("video_size_limit_exceeded");
      }
      byteLength += value.byteLength;
      hash.update(value);
    }
    if (byteLength === 0) throw new RangeError("empty_video");
    return { sha256: hash.digest("hex"), byteLength };
  } finally {
    if (!complete) {
      // Do not mask the original failure with a cancellation error.
      await reader.cancel().catch(() => {});
    }
    reader.releaseLock();
  }
}

/** Byte equality is evidence of duplication, never proof of copyright ownership. */
export function isExactVideoDuplicate(a: VideoFingerprint, b: VideoFingerprint): boolean {
  return a.byteLength > 0 && Number.isSafeInteger(a.byteLength)
    && a.byteLength === b.byteLength
    && /^[0-9a-f]{64}$/.test(a.sha256)
    && a.sha256 === b.sha256;
}
