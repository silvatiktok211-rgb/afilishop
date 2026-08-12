import test from "node:test";
import assert from "node:assert/strict";
import { buildPlanComparisonRows } from "../src/lib/entitlements.ts";
import { verifyGooglePlaySubscription } from "../src/lib/srv/google-play.server.ts";

test("a comparação de planos deriva slots, acesso e limites do catálogo persistido", () => {
  const rows = buildPlanComparisonRows(
    [
      { tier: 0, slots: 1 },
      { tier: 1, slots: 15 },
      { tier: 2, slots: 40 },
      { tier: 3, slots: 100 },
    ],
    [
      { key: "ai_basic", name: "IA básica", min_tier: 0, limit_value: 5, limit_period: "day" },
      { key: "boost_auto", name: "Boost automático", min_tier: 2, limit_value: 3, limit_period: "day" },
      { key: "weekly_promotion", name: "Promoção semanal", min_tier: 3, limit_value: 1, limit_period: "week" },
    ],
  );

  assert.deepEqual(rows[0], { label: "Produtos ativos", values: ["1", "15", "40", "100"] });
  assert.deepEqual(rows.find((row) => row.label === "IA básica")?.values, ["5/dia", "5/dia", "5/dia", "5/dia"]);
  assert.deepEqual(rows.find((row) => row.label === "Boost automático")?.values, ["—", "—", "3/dia", "3/dia"]);
  assert.deepEqual(rows.find((row) => row.label === "Promoção semanal")?.values, ["—", "—", "—", "1/sem."]);
});

test("uma compra Google Play não pode ativar plano sem credencial server-side", async () => {
  const priorService = process.env.GOOGLE_PLAY_SERVICE_ACCOUNT;
  const priorPackage = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  delete process.env.GOOGLE_PLAY_SERVICE_ACCOUNT;
  delete process.env.GOOGLE_PLAY_PACKAGE_NAME;
  try {
    await assert.rejects(
      () => verifyGooglePlaySubscription("untrusted-token", "empreendedor_monthly"),
      /Nome do pacote Google Play não configurado no servidor/,
    );
  } finally {
    if (priorService === undefined) delete process.env.GOOGLE_PLAY_SERVICE_ACCOUNT;
    else process.env.GOOGLE_PLAY_SERVICE_ACCOUNT = priorService;
    if (priorPackage === undefined) delete process.env.GOOGLE_PLAY_PACKAGE_NAME;
    else process.env.GOOGLE_PLAY_PACKAGE_NAME = priorPackage;
  }
});

import { getFeaturesForTier } from "../src/lib/entitlements.ts";

test("tiers acumulam apenas recursos configurados no catálogo central", () => {
  const features = [
    { key: "products_basic", name: "Criar produtos", min_tier: 0, limit_value: null, limit_period: null },
    { key: "verified_badge", name: "Selo verificado", min_tier: 1, limit_value: null, limit_period: null },
    { key: "boost_auto", name: "Boost automático", min_tier: 2, limit_value: 3, limit_period: "day" },
    { key: "weekly_promotion", name: "Promoção semanal", min_tier: 3, limit_value: 1, limit_period: "week" },
  ];
  assert.deepEqual(getFeaturesForTier(0, features).map((feature) => feature.key), ["products_basic"]);
  assert.deepEqual(getFeaturesForTier(1, features).map((feature) => feature.key), ["products_basic", "verified_badge"]);
  assert.deepEqual(getFeaturesForTier(2, features).map((feature) => feature.key), ["products_basic", "verified_badge", "boost_auto"]);
  assert.deepEqual(getFeaturesForTier(3, features).map((feature) => feature.key), ["products_basic", "verified_badge", "boost_auto", "weekly_promotion"]);
});
