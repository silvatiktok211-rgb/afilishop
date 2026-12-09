import assert from "node:assert/strict";
import test from "node:test";
import { createHash } from "node:crypto";
import { fingerprintVideo, isExactVideoDuplicate } from "../src/lib/srv/video-fingerprint.server.ts";

const encoder = new TextEncoder();
function bytes(...chunks: string[]): ReadableStream<Uint8Array> {
  return new ReadableStream({
    start(controller) {
      for (const chunk of chunks) controller.enqueue(encoder.encode(chunk));
      controller.close();
    },
  });
}

test("same bytes across different chunk boundaries produce the same fingerprint", async () => {
  const a = await fingerprintVideo(bytes("abc"), 3);
  const b = await fingerprintVideo(bytes("a", "bc"), 10);
  assert.equal(a.sha256, createHash("sha256").update("abc").digest("hex"));
  assert.equal(a.byteLength, 3);
  assert.ok(isExactVideoDuplicate(a, b));
});

test("a changed byte is not an exact duplicate", async () => {
  const a = await fingerprintVideo(bytes("abc"), 10);
  const b = await fingerprintVideo(bytes("abd"), 10);
  assert.equal(isExactVideoDuplicate(a, b), false);
});

test("rejects malformed fingerprints, empty streams and invalid limits", async () => {
  assert.equal(isExactVideoDuplicate({sha256: "bad", byteLength: 3}, {sha256: "bad", byteLength: 3}), false);
  await assert.rejects(fingerprintVideo(bytes(), 10), /empty_video/);
  await assert.rejects(fingerprintVideo(bytes("abc"), 0), /invalid_video_size_limit/);
});

test("cancels oversized uploads instead of returning a partial digest", async () => {
  let cancelled = false;
  const stream = new ReadableStream<Uint8Array>({
    start(controller) { controller.enqueue(encoder.encode("1234")); },
    cancel() { cancelled = true; },
  });
  await assert.rejects(fingerprintVideo(stream, 3), /video_size_limit_exceeded/);
  assert.equal(cancelled, true);
  assert.equal(stream.locked, false);
});

test("propagates storage errors and does not create a partial fingerprint", async () => {
  const stream = new ReadableStream<Uint8Array>({
    start(controller) { controller.error(new Error("storage_failure")); },
  });
  await assert.rejects(fingerprintVideo(stream, 10), /storage_failure/);
  assert.equal(stream.locked, false);
});
