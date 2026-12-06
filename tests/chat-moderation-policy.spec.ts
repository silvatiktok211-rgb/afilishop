import assert from "node:assert/strict";
import test from "node:test";
import {
  CHAT_COOLDOWN_SECONDS,
  MUTUAL_CHAT_PAUSE_SECONDS,
  canCauseMutualPause,
  cooldownSecondsForOffense,
  shouldBlockBeforeDelivery,
} from "../src/lib/moderation-policy.ts";

test("primeira ofensa gera pausa de exatamente 30 segundos", () => {
  assert.equal(cooldownSecondsForOffense(1), 30);
});

test("segunda ofensa em 24 horas gera pausa de exatamente 2 minutos", () => {
  assert.equal(cooldownSecondsForOffense(2), 120);
});

test("terceira ofensa e seguintes geram pausa de exatamente 15 minutos", () => {
  assert.equal(cooldownSecondsForOffense(3), 900);
  assert.equal(cooldownSecondsForOffense(8), 900);
  assert.deepEqual(CHAT_COOLDOWN_SECONDS, [30, 120, 900]);
});

test("conflito bilateral pausa ambos por exatamente 3 minutos", () => {
  assert.equal(MUTUAL_CHAT_PAUSE_SECONDS, 180);
  assert.equal(canCauseMutualPause(["ofensa"]), true);
  assert.equal(canCauseMutualPause(["golpe"]), false);
});

test("conversa saudável é entregue e riscos médio, alto e crítico não são entregues", () => {
  assert.equal(shouldBlockBeforeDelivery("low"), false);
  assert.equal(shouldBlockBeforeDelivery("medium"), true);
  assert.equal(shouldBlockBeforeDelivery("high"), true);
  assert.equal(shouldBlockBeforeDelivery("critical"), true);
});
