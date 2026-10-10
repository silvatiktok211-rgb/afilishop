import test from "node:test";
import assert from "node:assert/strict";
import { registerDiditSession, validateDiditSession } from "../src/lib/srv/didit-session.server.ts";

const user = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
const workflow = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
const sessionId = "11111111-2222-3333-4444-555555555555";
// Shape of the official Create Session KYC example (session_kind omitted).
const session = {
  session_id: sessionId, session_token: "test-session-token",
  vendor_data: user, workflow_id: workflow, status: "Not Started",
};
const row = {
  session_id: sessionId, user_id: user, workflow_id: workflow,
  status: "Not Started", environment: null, updated_at: "2026-10-09T00:00:00Z",
};

test("accepts documented KYC sessions with and without session_kind", () => {
  assert.equal(validateDiditSession(session, user, workflow)?.sessionToken, session.session_token);
  assert.ok(validateDiditSession({ ...session, session_kind: "user" }, user, workflow));
});

test("rejects malformed responses, business sessions, and mismatched accounts/workflows", () => {
  for (const value of [
    null, [], "invalid", {},
    { ...session, session_id: "bs-business" },
    { ...session, session_token: "  " },
    { ...session, session_kind: "business" },
    { ...session, session_kind: null },
    { ...session, vendor_data: workflow },
    { ...session, workflow_id: user },
    { ...session, vendor_data: 42 },
  ]) assert.equal(validateDiditSession(value, user, workflow), null);
});

function fakeTable(insertError: { code: string } | null, existingUser = user, existingWorkflow = workflow) {
  const calls: string[] = [];
  let lookupError: { code: string } | null = null;
  let missing = false;
  return {
    calls,
    setLookupError(error: { code: string }) { lookupError = error; },
    setMissing() { missing = true; },
    insert: async (value: typeof row) => {
      calls.push("insert"); assert.equal(value, row);
      assert.equal("session_token" in value, false);
      return { error: insertError };
    },
    select: (columns: string) => {
      calls.push("lookup"); assert.equal(columns, "user_id,workflow_id");
      return {
        eq: (column: string, value: string) => {
          assert.equal(column, "session_id"); assert.equal(value, sessionId);
          return { maybeSingle: async () => ({
            data: missing ? null : { user_id: existingUser, workflow_id: existingWorkflow },
            error: lookupError,
          }) };
        },
      };
    },
  };
}

test("stores a new mapping once, without storing the SDK token", async () => {
  const table = fakeTable(null);
  assert.equal(await registerDiditSession(table, row), null);
  assert.deepEqual(table.calls, ["insert"]);
});

test("reopening the same session succeeds without updating owner or webhook status", async () => {
  const table = fakeTable({ code: "23505" });
  assert.equal(await registerDiditSession(table, row), null);
  assert.deepEqual(table.calls, ["insert", "lookup"]);
});

test("a duplicate session cannot be rebound to another account or workflow", async () => {
  for (const table of [
    fakeTable({ code: "23505" }, workflow),
    fakeTable({ code: "23505" }, user, user),
  ]) assert.equal((await registerDiditSession(table, row))?.code, "session_mapping_mismatch");
});

test("database, lookup and missing-mapping errors remain failures", async () => {
  const unavailable = fakeTable({ code: "PGRST205" });
  assert.equal((await registerDiditSession(unavailable, row))?.code, "PGRST205");
  assert.deepEqual(unavailable.calls, ["insert"]);
  const lookup = fakeTable({ code: "23505" });
  lookup.setLookupError({ code: "42501" });
  assert.equal((await registerDiditSession(lookup, row))?.code, "42501");
  const missing = fakeTable({ code: "23505" });
  missing.setMissing();
  assert.equal((await registerDiditSession(missing, row))?.code, "session_mapping_mismatch");
});

