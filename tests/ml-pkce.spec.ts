import assert from "node:assert/strict";
import test from "node:test";

class MemoryStorage {
  #items = new Map<string, string>();

  getItem(key: string) {
    return this.#items.get(key) ?? null;
  }

  setItem(key: string, value: string) {
    this.#items.set(key, value);
  }

  removeItem(key: string) {
    this.#items.delete(key);
  }
}

Object.defineProperty(globalThis, "sessionStorage", {
  value: new MemoryStorage(),
  configurable: true,
});

const { buildMLAuthUrl, takeOAuthState, takeVerifier } = await import("../src/lib/ml-pkce.ts");

test("gera state e verifier temporários ao iniciar OAuth PKCE", async () => {
  const authUrl = new URL(await buildMLAuthUrl("123", "https://app.example.test/oauth"));
  const returnedState = authUrl.searchParams.get("state");

  assert.equal(authUrl.origin, "https://auth.mercadolivre.com.br");
  assert.equal(authUrl.searchParams.get("code_challenge_method"), "S256");
  assert.ok(returnedState);
  assert.equal(takeOAuthState(), returnedState);
  assert.ok(takeVerifier());
  assert.equal(takeOAuthState(), null);
  assert.equal(takeVerifier(), null);
});
