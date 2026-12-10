import assert from "node:assert/strict";
import test from "node:test";
import { createHash } from "node:crypto";
import { scanOneVideo, scanObjectUrl, type ScanBackend } from "../src/lib/srv/video-copy-worker.server.ts";

function fixture(checks = [true, true], save = true) {
  const results: unknown[] = [];
  const backend: ScanBackend = {
    claimOne: async () => ({ id: "job", video_id: "video", object_key: "owner/file.mp4", object_version: "v1", attempts: 1 }),
    isCurrentOwnedObject: async () => checks.shift() ?? false,
    finish: async (_, result) => { results.push(result); return save; },
  };
  return { backend, results };
}
const response = () => new Response("abc", { headers: { "content-type": "video/mp4", "content-length": "3" } });
test("hashes a bounded response and rejects redirects", async () => {
  const {backend, results} = fixture();
  assert.equal(await scanOneVideo(backend, async (url, init) => {
    assert.equal(String(url), "https://mdfmqslxlpwjczleyfjn.supabase.co/storage/v1/object/public/videos/owner/file.mp4");
    assert.equal(init?.redirect, "error");
    return response();
  }), "checked");
  assert.deepEqual(results, [{sha256: createHash("sha256").update("abc").digest("hex"), byteLength: 3}]);
});
test("rejects changed objects before fetching", async () => {
  const {backend, results} = fixture([false]);
  let fetched = false;
  assert.equal(await scanOneVideo(backend, async () => { fetched = true; return response(); }), "retry");
  assert.equal(fetched, false);
  assert.deepEqual(results, [null]);
});
test("discards a digest if metadata changes during read", async () => {
  const {backend, results} = fixture([true, false]);
  assert.equal(await scanOneVideo(backend, async () => response()), "retry");
  assert.deepEqual(results, [null]);
});
test("rejects unsafe keys and keeps a fixed origin", () => {
  for (const key of ["../x", "a/../x", "a//x", "a\\b", "https://other.example/x", "a/\u0000b"]) assert.throws(() => scanObjectUrl(key));
  assert.ok(scanObjectUrl("a/%2e%2e").endsWith("/a/%252e%252e"));
});
test("rejects oversized, partial and non-video responses", async () => {
  for (const res of [new Response("abc", {headers:{"content-type":"video/mp4","content-length":"52428801"}}),new Response("abc", {status:206}),new Response("abc", {headers:{"content-type":"text/html"}})]) {
    const {backend, results} = fixture();
    assert.equal(await scanOneVideo(backend, async () => res), "retry");
    assert.deepEqual(results, [null]);
  }
});
test("reports stale completion and empty queue", async () => {
  const {backend} = fixture([true,true], false);
  assert.equal(await scanOneVideo(backend, async () => response()), "stale");
  backend.claimOne = async () => null;
  assert.equal(await scanOneVideo(backend, async () => { throw Error("unexpected fetch"); }), "empty");
});
