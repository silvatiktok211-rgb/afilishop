import assert from "node:assert/strict";
import test from "node:test";
import { isSafePublicHttpUrl } from "../src/lib/public-url-safety.ts";

test("allows ordinary public http(s) URLs", () => {
  assert.equal(isSafePublicHttpUrl("https://www.mercadolivre.com.br/item"), true);
  assert.equal(isSafePublicHttpUrl("https://example.com/product?id=1"), true);
});

test("rejects non-http schemes and embedded credentials", () => {
  assert.equal(isSafePublicHttpUrl("file:///etc/passwd"), false);
  assert.equal(isSafePublicHttpUrl("ftp://example.com/file"), false);
  assert.equal(isSafePublicHttpUrl("https://user:pass@example.com/"), false);
});

test("rejects loopback, private, link-local and metadata targets", () => {
  for (const url of [
    "http://localhost/admin",
    "http://127.0.0.1/",
    "http://10.0.0.1/",
    "http://172.16.0.1/",
    "http://192.168.1.1/",
    "http://169.254.169.254/latest/meta-data/",
    "http://[::1]/",
    "http://[fd00::1]/",
    "http://metadata.google.internal/",
    "http://service.internal/",
  ]) {
    assert.equal(isSafePublicHttpUrl(url), false, url);
  }
});
