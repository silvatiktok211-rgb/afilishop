import assert from "node:assert/strict";
import test from "node:test";
import { probeCloudflareAI, classifyVideoPilot } from "../src/lib/srv/cloudflare-video-pilot.server.ts";
const env = { CLOUDFLARE_ACCOUNT_ID: "a".repeat(32), CLOUDFLARE_API_TOKEN: "fake-test-token" };
test("probe uses only server credentials and a fixed harmless question", async () => {
  const result = await probeCloudflareAI(env, async (url, init) => {
    assert.equal(String(url), "https://api.cloudflare.com/client/v4/accounts/" + env.CLOUDFLARE_ACCOUNT_ID + "/ai/run/@cf/cloudflare/clef-omni");
    assert.equal(new Headers(init?.headers).get("authorization"), "Bearer fake-test-token");
    assert.equal(init?.redirect, "error");
    const body = JSON.parse(String(init?.body));
    assert.equal(body.model, "clef-omni");
    assert.equal(body.questions.apple.type, "noul");
    assert.equal(body.videos, undefined);
    return Response.json({success: true, result: {answers: {apple: 0.99}}});
  });
  assert.deepEqual(result, {status: "ok", scores: {apple: 0.99}});
});
test("missing configuration makes no request", async () => {
  let called = false;
  const result = await probeCloudflareAI({}, async () => { called = true; throw Error(); });
  assert.equal(called, false);
  assert.deepEqual(result, {status: "unavailable", reason: "configuration"});
});
test("quota and malformed responses never become approvals", async () => {
  assert.deepEqual(await probeCloudflareAI(env, async () => new Response("", {status: 429})), {status: "unavailable", reason: "quota_or_rate"});
  assert.deepEqual(await probeCloudflareAI(env, async () => Response.json({success: true, result: {answers: {apple: 2}}})), {status: "unavailable", reason: "invalid_score"});
});
test("rejects clips beyond the pilot limits without network", async () => {
  let called = false;
  const result = await classifyVideoPilot({bytes: new Uint8Array([1]), verifiedDurationSeconds: 61}, env, async () => { called = true; throw Error(); });
  assert.equal(called, false);
  assert.deepEqual(result, {status: "unavailable", reason: "media_limits"});
});
test("sends a bounded embedded clip and returns advisory scores only", async () => {
  const result = await classifyVideoPilot({bytes: new Uint8Array([1,2,3]), verifiedDurationSeconds: 1}, env, async (_, init) => {
    const body = JSON.parse(String(init?.body));
    assert.deepEqual(body.videos, ["data:video/mp4;base64,AQID"]);
    assert.ok(body.questions.severe_violence);
    assert.ok(body.questions.possible_synthetic);
    const answers = Object.fromEntries(Object.keys(body.questions).map(k => [k, 0.5]));
    return Response.json({success: true, result: {answers}});
  });
  assert.equal(result.status, "ok");
  assert.equal("allowed" in result, false);
  assert.equal("confirmedAI" in result, false);
});
