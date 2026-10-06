import assert from "node:assert/strict";
import test from "node:test";
import { evaluateStartupPlayIntegrityPayload } from "../src/lib/srv/google-play.server.ts";

const packageName = "com.afilishop.app";
const requestHash = "x".repeat(43);
const now = 1_700_000_000_000;

function payload(overrides: any = {}) {
  return {
    tokenPayloadExternal: {
      requestDetails: {
        requestPackageName: packageName,
        requestHash,
        timestampMillis: now,
        ...(overrides.requestDetails ?? {}),
      },
      appIntegrity: {
        appRecognitionVerdict: "PLAY_RECOGNIZED",
        packageName,
        ...(overrides.appIntegrity ?? {}),
      },
      deviceIntegrity: {
        deviceRecognitionVerdict: ["MEETS_DEVICE_INTEGRITY"],
        ...(overrides.deviceIntegrity ?? {}),
      },
      accountDetails: {
        appLicensingVerdict: "LICENSED",
        ...(overrides.accountDetails ?? {}),
      },
      environmentDetails: {
        appAccessRiskVerdict: { appsDetected: ["KNOWN_INSTALLED"] },
        playProtectVerdict: "NO_ISSUES",
        ...(overrides.environmentDetails ?? {}),
      },
    },
  };
}

test("allows a fresh, recognized, licensed and integral Play install", () => {
  const result = evaluateStartupPlayIntegrityPayload(
    payload(),
    requestHash,
    packageName,
    now,
  );
  assert.deepEqual(result, { allowed: true, reason: "ok" });
});

test("rejects an unlicensed install", () => {
  const result = evaluateStartupPlayIntegrityPayload(
    payload({ accountDetails: { appLicensingVerdict: "UNLICENSED" } }),
    requestHash,
    packageName,
    now,
  );
  assert.equal(result.allowed, false);
  assert.equal(result.reason, "app_unlicensed");
});

test("rejects a device that does not meet device integrity", () => {
  const result = evaluateStartupPlayIntegrityPayload(
    payload({ deviceIntegrity: { deviceRecognitionVerdict: [] } }),
    requestHash,
    packageName,
    now,
  );
  assert.equal(result.allowed, false);
  assert.equal(result.reason, "device_integrity");
});

test("rejects medium and high Play Protect risk", () => {
  for (const playProtectVerdict of ["MEDIUM_RISK", "HIGH_RISK"]) {
    const result = evaluateStartupPlayIntegrityPayload(
      payload({ environmentDetails: { playProtectVerdict } }),
      requestHash,
      packageName,
      now,
    );
    assert.equal(result.allowed, false);
    assert.equal(result.reason, "play_protect_risk");
  }
});

test("rejects capture, remote control and overlay access risks", () => {
  const cases = [
    ["UNKNOWN_CAPTURING", "capturing_app"],
    ["KNOWN_CONTROLLING", "controlling_app"],
    ["UNKNOWN_OVERLAYS", "overlay_app"],
  ] as const;

  for (const [risk, reason] of cases) {
    const result = evaluateStartupPlayIntegrityPayload(
      payload({
        environmentDetails: {
          appAccessRiskVerdict: { appsDetected: ["KNOWN_INSTALLED", risk] },
        },
      }),
      requestHash,
      packageName,
      now,
    );
    assert.equal(result.allowed, false);
    assert.equal(result.reason, reason);
  }
});

test("does not invent an optional app-access risk when Google leaves it unevaluated", () => {
  const result = evaluateStartupPlayIntegrityPayload(
    payload({ environmentDetails: { appAccessRiskVerdict: {} } }),
    requestHash,
    packageName,
    now,
  );
  assert.deepEqual(result, { allowed: true, reason: "ok" });
});

test("rejects stale or mismatched requests", () => {
  const stale = evaluateStartupPlayIntegrityPayload(
    payload({ requestDetails: { timestampMillis: now - 180_000 } }),
    requestHash,
    packageName,
    now,
  );
  assert.equal(stale.allowed, false);
  assert.equal(stale.reason, "stale_or_mismatched_request");

  const mismatch = evaluateStartupPlayIntegrityPayload(
    payload({ requestDetails: { requestHash: "wrong" } }),
    requestHash,
    packageName,
    now,
  );
  assert.equal(mismatch.allowed, false);
  assert.equal(mismatch.reason, "stale_or_mismatched_request");
});
