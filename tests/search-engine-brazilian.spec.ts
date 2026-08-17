import assert from "node:assert/strict";
import test from "node:test";
import {
  heuristicIntent,
  normalizeBrazilianQuery,
  buildUniversalQueries,
  evaluateCandidate,
  type EngineCandidate,
  type UniversalIntent,
} from "../src/lib/srv/search-engine.server.ts";

function candidate(id: string, title: string, price = 999): EngineCandidate {
  return {
    id,
    title,
    price,
    thumbnail: "https://example.test/image.jpg",
    category_id: "MLB-TEST",
    domain_id: "MLB-TEST-DOMAIN",
    rating: 4.8,
    rating_count: 120,
  };
}

test("normaliza abreviações e unidades usadas por brasileiros", () => {
  assert.equal(normalizeBrazilianQuery("quero um cel com 128 giga"), "celular com 128gb");
  assert.equal(normalizeBrazilianQuery("me vê uma tv de 55 polegadas"), "televisao de 55 polegadas");
  assert.equal(normalizeBrazilianQuery("airfryer 5 litros"), "air fryer 5l");
});

test("extrai produto sem confundir conversa com o nome do item", () => {
  const intent = heuristicIntent("quero um cel bom e barato pra minha mãe");
  assert.equal(intent.productHead, "celular");
  assert.equal(intent.pricePreference, "value");
});

test("trata finalidade de uso como produto, não como acessório", () => {
  const phone = heuristicIntent("fone sem fio pra academia");
  assert.equal(phone.intentType, "product");
  assert.equal(phone.productHead, "fone de ouvido");

  const accessory = heuristicIntent("capa para iPhone 15");
  assert.equal(accessory.intentType, "accessory");
});

test("converte modelo escrito por extenso e mantém a intenção", () => {
  const intent = heuristicIntent("iphone quinze 128 giga");
  assert.equal(intent.productHead, "iphone");
  assert.equal(intent.optimizedQuery, "iphone 15 128gb");
  assert.equal(intent.attributes[0]?.value, "128gb");
});

test("expande qualquer categoria com sinônimos dinâmicos sem dicionário fixo", () => {
  const queries = buildUniversalQueries("quero uma maquina de bordar industrial", {
    productHead: "maquina de bordar industrial",
    headSynonyms: ["bordadeira industrial", "maquina de bordado"],
    optimizedQuery: "maquina de bordar industrial para atelie",
    alternatives: ["bordadeira industrial para atelie"],
  });
  assert.deepEqual(queries, [
    "maquina de bordar industrial para atelie",
    "bordadeira industrial para atelie",
    "maquina de bordado para atelie",
  ]);

  const uncommon = buildUniversalQueries("quero um suporte de plantas suspenso", {
    productHead: "suporte de plantas suspenso",
    headSynonyms: ["cachepot suspenso"],
    optimizedQuery: "suporte de plantas suspenso",
    alternatives: [],
  });
  assert.deepEqual(uncommon, ["suporte de plantas suspenso", "cachepot suspenso"]);
});

test("não elimina produto correto por preferência subjetiva ausente no título", () => {
  const intent: UniversalIntent = {
    productHead: "celular",
    headSynonyms: ["smartphone"],
    intentType: "product",
    brand: null,
    model: null,
    attributes: [],
    optimizedQuery: "celular bom e barato",
    alternatives: [],
    excludeHints: [],
    priceMin: null,
    priceMax: null,
    preferences: ["bom", "barato"],
    pricePreference: "value",
  };
  const result = evaluateCandidate(candidate("MLB-CELL", "Smartphone Samsung 128GB"), intent, "strict");
  assert.equal(result.accept, true);
});
