import assert from "node:assert/strict";
import test from "node:test";
import {
  chatEnforcement,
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

test("saudações e falsos positivos de repetição nunca geram suspensão", () => {
  assert.equal(chatEnforcement({risk_level:"low",categories:["nenhum"],confidence:0.99}),"allow");
  assert.equal(chatEnforcement({risk_level:"medium",categories:["nenhum","spam_repetido"],confidence:0.96}),"allow");
  assert.equal(chatEnforcement({risk_level:"medium",categories:["nenhum"],confidence:0.99}),"allow");
});
test("ofensa, discussão e suspeita moderada bloqueiam só a mensagem", () => {
  for (const category of ["ofensa","spam","conteudo_sexual","golpe","assedio"]) {
    assert.equal(chatEnforcement({risk_level:"medium",categories:[category],confidence:0.99}),"block_message");
  }
});
test("gravidade alta incerta não suspende o usuário", () => {
  assert.equal(chatEnforcement({risk_level:"high",categories:["golpe"],confidence:0.89}),"block_message");
  assert.equal(chatEnforcement({risk_level:"high",categories:["suspeito"],confidence:0.99}),"block_message");
  assert.equal(chatEnforcement({risk_level:"critical",categories:["ameaca"],confidence:0.5}),"block_message");
});
test("infrações graves com evidência mantêm proteção", () => {
  for (const category of ["golpe","phishing","ameaca","assedio","discurso_de_odio","conteudo_sexual"]) {
    assert.equal(chatEnforcement({risk_level:"high",categories:[category],confidence:0.98}),"restrict_sender");
    assert.equal(chatEnforcement({risk_level:"critical",categories:[category],confidence:0.98}),"restrict_sender");
  }
});
