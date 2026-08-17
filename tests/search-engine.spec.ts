import assert from "node:assert/strict";
import test from "node:test";
import {
  evaluateCandidate,
  runRelevanceEngine,
  selectBroadCategoryCandidates,
  type EngineCandidate,
  type UniversalIntent,
} from "../src/lib/srv/search-engine.server.ts";

const productIntent: UniversalIntent = {
  productHead: "televisao",
  headSynonyms: ["tv"],
  intentType: "product",
  brand: null,
  model: null,
  attributes: [],
  optimizedQuery: "televisao",
  alternatives: [],
  excludeHints: [],
  priceMin: null,
  priceMax: null,
};

function candidate(id: string, title: string): EngineCandidate {
  return {
    id,
    title,
    price: 1999,
    thumbnail: "https://example.test/image.jpg",
    category_id: "MLB1002",
    domain_id: "MLB-TELEVISIONS",
  };
}

test("rejeita acessório cujo núcleo aponta para outro produto", () => {
  const result = evaluateCandidate(
    candidate("MLB1", "Controle remoto universal para televisão smart"),
    productIntent,
    "strict",
  );
  assert.equal(result.accept, false);
  assert.equal(result.reason, "acessorio");
});

test("aceita o acessório quando ele é o produto solicitado", () => {
  const chargerIntent: UniversalIntent = {
    ...productIntent,
    productHead: "carregador",
    headSynonyms: [],
    optimizedQuery: "carregador iphone",
  };
  const result = evaluateCandidate(
    candidate("MLB2", "Carregador rápido compatível com iPhone"),
    chargerIntent,
    "strict",
  );
  assert.equal(result.accept, true);
});

test("mantém somente o produto principal no ranking estrito", () => {
  const result = runRelevanceEngine(
    [
      candidate("MLB3", "Smart TV 55 polegadas 4K"),
      candidate("MLB4", "Suporte articulado para TV 55 polegadas"),
      candidate("MLB5", "Cabo HDMI para televisão 4K"),
    ],
    productIntent,
    "strict",
  );
  assert.deepEqual(result.accepted.map((item) => item.id), ["MLB3"]);
  assert.equal(result.stats.acessorio, 2);
});

const productCases = [
  { query: "TV", head: "televisao", synonyms: ["tv"], allowed: "Smart TV 55 polegadas 4K", forbidden: "Suporte articulado para TV 55 polegadas" },
  { query: "TV Samsung", head: "televisao", synonyms: ["tv"], brand: "samsung", allowed: "Smart TV Samsung 55 polegadas 4K", forbidden: "Controle remoto Samsung para TV" },
  { query: "TV Samsung 55 polegadas", head: "televisao", synonyms: ["tv"], brand: "samsung", attributes: ["55"], allowed: "Smart TV Samsung 55 polegadas 4K", forbidden: "Painel Samsung para TV 55 polegadas" },
  { query: "perfume", head: "perfume", synonyms: [], allowed: "Perfume masculino importado 100 ml", forbidden: "Hidratante perfumado para corpo" },
  { query: "perfume masculino", head: "perfume", synonyms: [], attributes: ["masculino"], allowed: "Perfume masculino 100 ml", forbidden: "Desodorante masculino perfumado" },
  { query: "iPhone 15", head: "iphone", synonyms: [], attributes: ["15"], allowed: "Apple iPhone 15 128GB novo", forbidden: "Capa reforçada para iPhone 15" },
  { query: "notebook gamer", head: "notebook", synonyms: [], attributes: ["gamer"], allowed: "Notebook gamer RTX 4060", forbidden: "Suporte refrigerado para notebook gamer" },
  { query: "geladeira", head: "geladeira", synonyms: [], allowed: "Geladeira frost free 400 litros", forbidden: "Filtro de água para geladeira" },
  { query: "furadeira", head: "furadeira", synonyms: [], allowed: "Furadeira de impacto 650W", forbidden: "Broca de aço para furadeira" },
  { query: "tênis Nike", head: "tenis", synonyms: [], brand: "nike", allowed: "Tênis Nike Air masculino", forbidden: "Cadarço Nike para tênis" },
  { query: "microondas", head: "microondas", synonyms: ["micro ondas"], allowed: "Microondas inox 30 litros", forbidden: "Prato giratório para microondas" },
  { query: "cadeira gamer", head: "cadeira", synonyms: [], attributes: ["gamer"], allowed: "Cadeira gamer reclinável", forbidden: "Almofada para cadeira gamer" },
  { query: "máquina de lavar", head: "maquina de lavar", synonyms: ["lavadora"], allowed: "Máquina de lavar 12kg", forbidden: "Mangueira para máquina de lavar" },
  { query: "ar condicionado", head: "ar condicionado", synonyms: [], allowed: "Ar condicionado split 12000 BTUs", forbidden: "Controle remoto para ar condicionado" },
  { query: "fone Bluetooth", head: "fone", synonyms: ["fone de ouvido"], attributes: ["bluetooth"], allowed: "Fone bluetooth sem fio", forbidden: "Capa protetora para fone bluetooth" },
] as const;

test("mantém somente produtos principais nas consultas representativas da engine", () => {
  for (const sample of productCases) {
    const intent: UniversalIntent = {
      productHead: sample.head,
      headSynonyms: [...sample.synonyms],
      intentType: "product",
      brand: sample.brand ?? null,
      model: null,
      attributes: (sample.attributes ?? []).map((value) => ({ key: value, value })),
      optimizedQuery: sample.query,
      alternatives: [],
      excludeHints: [],
      priceMin: null,
      priceMax: null,
    };
    const result = runRelevanceEngine(
      [candidate(`${sample.query}-ok`, sample.allowed), candidate(`${sample.query}-blocked`, sample.forbidden)],
      intent,
      "strict",
    );
    assert.deepEqual(
      result.accepted.map((item) => item.title),
      [sample.allowed],
      `A consulta ${sample.query} não pode aceitar ${sample.forbidden}`,
    );
  }
});

test("recupera produtos em categoria oficial para consulta ampla sem aceitar acessórios", () => {
  const broadCellphoneIntent: UniversalIntent = {
    productHead: "celular",
    headSynonyms: [],
    intentType: "product",
    brand: null,
    model: null,
    attributes: [],
    optimizedQuery: "Celular",
    alternatives: [],
    excludeHints: [],
    priceMin: null,
    priceMax: null,
  };
  const phone = { ...candidate("MLB-PHONE", "Smartphone Samsung Galaxy 128GB"), domain_id: "MLB-CELLPHONES", category_id: "MLB1055" };
  const iphone = { ...candidate("MLB-IPHONE", "Apple iPhone 15 128GB"), domain_id: "MLB-CELLPHONES", category_id: "MLB1055" };
  const caseAccessory = { ...candidate("MLB-CASE", "Capa transparente para celular"), domain_id: "MLB-CELLPHONES", category_id: "MLB1055" };
  const standAccessory = { ...candidate("MLB-STAND", "Suporte de mesa para celular"), domain_id: "MLB-CELLPHONES", category_id: "MLB1055" };

  const result = selectBroadCategoryCandidates(
    [phone, iphone, caseAccessory, standAccessory],
    broadCellphoneIntent,
    new Set(["MLB-CELLPHONES"]),
    new Set(["MLB1055"]),
  );

  assert.deepEqual(result.map((item) => item.id), ["MLB-PHONE", "MLB-IPHONE"]);
});

test("fallback de categoria ampla mantém atributo explícito obrigatório", () => {
  const mensClothingIntent: UniversalIntent = {
    productHead: "roupa",
    headSynonyms: [],
    intentType: "product",
    brand: null,
    model: null,
    attributes: [{ key: "genero", value: "masculino" }],
    optimizedQuery: "roupa masculina",
    alternatives: [],
    excludeHints: [],
    priceMin: null,
    priceMax: null,
  };
  const mensShirt = { ...candidate("MLB-MENS-SHIRT", "Camiseta masculina algodão"), domain_id: "MLB-CLOTHING", category_id: "MLB1430" };
  const womensShirt = { ...candidate("MLB-WOMENS-SHIRT", "Camiseta feminina algodão"), domain_id: "MLB-CLOTHING", category_id: "MLB1430" };

  const result = selectBroadCategoryCandidates(
    [mensShirt, womensShirt],
    mensClothingIntent,
    new Set(["MLB-CLOTHING"]),
    new Set(["MLB1430"]),
  );

  assert.deepEqual(result.map((item) => item.id), ["MLB-MENS-SHIRT"]);
});

test("diversidade usa marca oficial, sem inferir a primeira palavra do título", () => {
  const samsung: EngineCandidate = {
    ...candidate("MLB-SAMSUNG", "Smart TV 55 polegadas 4K"),
    attributes: [{ id: "BRAND", name: "Marca", value_name: "Samsung" }],
  };
  const intent: UniversalIntent = { ...productIntent, attributes: [], brand: null };
  const result = runRelevanceEngine([samsung], intent, "strict");
  assert.equal(result.accepted[0]?.id, "MLB-SAMSUNG");
});

test("aceita resumo leve do catálogo quando a busca não declarou preço", () => {
  const lightweight = {
    ...candidate("MLB-LIGHT", "Smart TV 55 polegadas 4K"),
    price: 0,
  };
  const result = evaluateCandidate(lightweight, productIntent, "strict");
  assert.equal(result.accept, true);
});

test("mantém resumo sem preço para confirmação após a escolha", () => {
  const lightweight = {
    ...candidate("MLB-NO-PRICE", "Smart TV 55 polegadas 4K"),
    price: 0,
  };
  const budgetIntent: UniversalIntent = { ...productIntent, priceMax: 3000 };
  const result = evaluateCandidate(lightweight, budgetIntent, "strict");
  assert.equal(result.accept, true);
});
