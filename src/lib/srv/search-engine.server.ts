/**
 * ENGINE UNIVERSAL DE RELEVÂNCIA DE PRODUTOS — AfiliShop x Mercado Livre
 *
 * Server-only. Nenhuma regra específica de categoria (TV, celular, notebook...).
 * A engine:
 *   1. interpreta a intenção da busca (LLM + fallback heurístico determinístico)
 *   2. valida CADA candidato retornado pela API do Mercado Livre
 *   3. elimina acessórios/peças quando o usuário quer o produto principal
 *   4. valida marca, modelo e atributos dinâmicos
 *   5. valida coerência de categoria/domínio usando os dados do próprio ML
 *   6. deduplica
 *   7. ranqueia: RELEVÂNCIA primeiro, QUALIDADE depois
 *
 * Nunca inventa produtos: só pontua e filtra o que a API devolveu.
 */

export type UniversalIntent = {
  /** Objeto principal que o usuário quer comprar, no singular. Ex: "furadeira". */
  productHead: string;
  /** Sinônimos aceitáveis do objeto principal. Ex: ["parafusadeira"] */
  headSynonyms: string[];
  /** product = quer o item principal; accessory/part/kit = quer o acessório/peça/kit. */
  intentType: "product" | "accessory" | "part" | "kit";
  brand: string | null;
  model: string | null;
  /** Atributos dinâmicos extraídos da frase (voltagem, cor, tamanho, capacidade...). */
  attributes: Array<{ key: string; value: string }>;
  optimizedQuery: string;
  alternatives: string[];
  /** Dicas de ruído — usadas só no núcleo do título, nunca como blacklist cega. */
  excludeHints: string[];
  /** Faixa de preço pedida pelo usuário (BRL). null = sem restrição. */
  priceMin: number | null;
  priceMax: number | null;
  /** Contexto de uso, nunca filtro rígido: "academia", "sala", "trabalho". */
  useCases?: string[];
  /** Preferências expressas pelo usuário, como "bom", "durável" ou "sem fio". */
  preferences?: string[];
  /** Intenção comercial implícita na fala brasileira. */
  pricePreference?: "lowest_price" | "value" | "premium" | null;
};


export type EngineCandidate = {
  id: string;
  title: string;
  price: number;
  thumbnail: string;
  sold_quantity?: number;
  rating?: number | null;
  rating_count?: number | null;
  seller?: string | null;
  category_id?: string | null;
  domain_id?: string | null;
  catalog_product_id?: string | null;
  attributes?: Array<{ id?: string; name?: string; value_name?: string | null }>;
  [k: string]: unknown;
};

/* ------------------------------------------------------------------ */
/* Texto                                                               */
/* ------------------------------------------------------------------ */

export function norm(s: unknown): string {
  return String(s ?? "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9+/.\s-]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

/** Junta número+unidade ("16 gb" -> "16gb") para comparação tolerante. */
function compact(s: string): string {
  return norm(s).replace(/(\d)\s+(?=[a-z])/g, "$1").replace(/\s+/g, " ");
}

function tokens(s: string): string[] {
  return norm(s).split(" ").filter(Boolean);
}

/**
 * Normaliza formas comuns da escrita brasileira sem apagar a consulta original.
 * O mapa é deliberadamente pequeno e de alta confiança; expansões ambíguas
 * continuam sob responsabilidade do LLM e do domínio oficial do Mercado Livre.
 */
const BRAZILIAN_QUERY_ALIASES: Record<string, string> = {
  cel: "celular",
  celu: "celular",
  note: "notebook",
  not: "notebook",
  pc: "computador",
  comp: "computador",
  tv: "televisao",
  telao: "televisao",
  bike: "bicicleta",
  motoca: "motocicleta",
  airfryer: "air fryer",
  airfry: "air fryer",
  fone: "fone de ouvido",
  headset: "fone de ouvido",
  geladeirao: "geladeira",
  refri: "geladeira",
  micro: "microondas",
  maq: "maquina",
  lavadora: "maquina de lavar",
  "sem fio": "wireless",
  "bluetooth": "bluetooth",
  "s/ fio": "sem fio",
};

const BRAZILIAN_NUMBER_WORDS: Record<string, string> = {
  zero: "0", um: "1", uma: "1", dois: "2", duas: "2", tres: "3", quatro: "4",
  cinco: "5", seis: "6", sete: "7", oito: "8", nove: "9", dez: "10",
  onze: "11", doze: "12", quinze: "15", vinte: "20", trinta: "30",
  quarenta: "40", cinquenta: "50", cem: "100", duzentos: "200", duzentas: "200",
};

export function normalizeBrazilianQuery(rawQuery: string): string {
  let value = norm(rawQuery)
    .replace(/\bmilhao(?:es)?\b/g, "milhoes")
    .replace(/\b([0-9]+)\s*(?:giga|gigabytes?|gb)\b/g, "$1gb")
    .replace(/\b([0-9]+)\s*(?:tera|terabytes?|tb)\b/g, "$1tb")
    .replace(/\b([0-9]+)\s*(?:polegadas?|pol)\b/g, "$1 polegadas")
    .replace(/\b([0-9]+)\s*(?:volts?|voltagem)\b/g, "$1v")
    .replace(/\b([0-9]+)\s*(?:watts?|w)\b/g, "$1w")
    .replace(/\b([0-9]+)\s*(?:litros?|l)\b/g, "$1l");

  for (const [from, to] of Object.entries(BRAZILIAN_QUERY_ALIASES)) {
    value = value.replace(new RegExp(`\\b${from.replace(/[.*+?^${}()|[\\]\\\\]/g, "\\\\$&")}\\b`, "g"), to);
  }
  for (const [from, to] of Object.entries(BRAZILIAN_NUMBER_WORDS)) {
    value = value.replace(new RegExp(`\\b${from}\\b`, "g"), to);
  }
  return value.replace(/\b(?:me ve 1|me ve|quero 1|quero um|quero uma|preciso 1|preciso de|to procurando|estou procurando|me arruma|me mostra)\b/g, " ").replace(/\s+/g, " ").trim();
}

/**
 * Monta um conjunto pequeno de consultas para aumentar recall sem dicionário
 * fechado. O LLM pode descobrir sinônimos de qualquer categoria; a consulta
 * original permanece como proteção contra uma interpretação incompleta.
 */
export function buildUniversalQueries(
  rawQuery: string,
  intent: Pick<UniversalIntent, "optimizedQuery" | "alternatives" | "headSynonyms" | "productHead">,
): string[] {
  const queries: string[] = [];
  const seen = new Set<string>();
  const add = (value: unknown) => {
    const query = String(value ?? "").trim();
    const key = query.toLocaleLowerCase("pt-BR");
    if (query.length >= 2 && !seen.has(key)) {
      seen.add(key);
      queries.push(query);
    }
  };

  add(intent.optimizedQuery);
  const head = String(intent.productHead ?? "").trim();
  const optimized = String(intent.optimizedQuery ?? "").trim();
  if (head && optimized) {
    const escapedHead = head.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    for (const synonym of intent.headSynonyms ?? []) {
      const replacement = String(synonym ?? "").trim();
      if (!replacement || replacement.toLocaleLowerCase("pt-BR") === head.toLocaleLowerCase("pt-BR")) continue;
      add(optimized.replace(new RegExp(`\\b${escapedHead}\\b`, "i"), replacement));
    }
  }
  add(normalizeBrazilianQuery(rawQuery) || rawQuery);
  for (const alternative of intent.alternatives ?? []) add(alternative);
  return queries.slice(0, 3);
}

function inferBrazilianPricePreference(rawQuery: string): UniversalIntent["pricePreference"] {
  const n = norm(rawQuery);
  if (/\b(?:bom e barato|custo beneficio|custo-beneficio|custo x beneficio|que valha a pena)\b/.test(n)) return "value";
  if (/\b(?:mais barato|barato|barata|baratao|baratinho|mais em conta|em conta|economico|menor preco)\b/.test(n)) return "lowest_price";
  if (/\b(?:premium|top|melhor|profissional|de qualidade|duravel)\b/.test(n)) return "premium";
  return null;
}

/** Palavras que indicam que o que vem DEPOIS é o produto-alvo, não o anunciado. */
const RELATION_MARKERS =
  /\b(para|pra|p\/|compativel|compativeis|compatibilidade|com suporte para|serve em|serve para)\b/;

/**
 * Sinais de que o núcleo do anúncio é um acessório, componente ou reposição.
 * Esta lista não é uma blacklist global: só é aplicada quando o usuário pediu
 * explicitamente um produto principal diferente. Assim, "carregador iPhone"
 * continua sendo aceito quando o produtoHead é "carregador".
 */
const ACCESSORY_HEAD_TERMS = new Set([
  "acessorio", "adaptador", "antena", "bolsa", "cabo", "capa", "capinha",
  "carregador", "case", "controle", "conversor", "extensao", "filtro", "fonte",
  "kit", "pelicula", "peca", "refil", "reparo", "reposicao", "suporte", "tampa",
  "alca", "base", "bateria", "brinde", "chicote", "correia", "engate", "estojo",
  "fio", "gancho", "guia", "haste", "lente", "modulo", "organizador", "painel",
  "parafuso", "pino", "placa", "plug", "protetor", "resistencia", "rolamento",
  "selo", "sensor", "tela", "tubo", "valvula", "vidro",
]);

function isAccessoryInsteadOfTarget(head: string, intent: UniversalIntent): boolean {
  if (intent.intentType !== "product") return false;
  const targetTokens = new Set(tokens(`${intent.productHead} ${intent.headSynonyms.join(" ")}`));
  const headTokens = tokens(head);
  const accessoryToken = headTokens.find((token) => ACCESSORY_HEAD_TERMS.has(token));
  if (!accessoryToken) return false;
  // O termo de acessório é o próprio objeto buscado, portanto é válido.
  if (targetTokens.has(accessoryToken)) return false;
  // O anúncio deve começar por esse objeto para que o sinal seja estrutural.
  // Ignoramos palavras comuns de marketing no início.
  const marketingFluff = new Set(["novo", "original", "promocao", "oferta", "queima", "estoque", "exclusivo", "melhor", "barato"]);
  const coreTokens = headTokens.filter(t => !marketingFluff.has(t)).slice(0, 2);
  return coreTokens.includes(accessoryToken);
}

/**
 * Núcleo do anúncio = trecho antes do primeiro marcador de relação.
 * "Suporte para TV 55" -> "suporte"
 * "Smart TV 55 com suporte" -> "smart tv 55 com suporte" (sem marcador antes do objeto)
 */
export function headSegment(title: string): string {
  const n = norm(title);
  const m = n.match(RELATION_MARKERS);
  if (m && m.index !== undefined && m.index > 2) return n.slice(0, m.index).trim();
  return n;
}

function containsPhrase(haystack: string, phrase: string): boolean {
  const p = norm(phrase);
  if (!p) return false;
  const parts = p.split(" ").filter((t) => t.length > 1);
  if (!parts.length) return false;
  const hc = compact(haystack);
  const haystackTokens = tokens(haystack);
  const genderStem = (token: string) =>
    token.length >= 5 && /[oa]$/.test(token) ? token.slice(0, -1) : null;

  return parts.every((part) => {
    if (hc.includes(compact(part))) return true;
    // Flexão nominal simples em português: “masculino” corresponde a
    // “masculina”, assim como “preto” a “preta”. Só aplica a palavras longas
    // com a mesma raiz, nunca como correspondência parcial genérica.
    const stem = genderStem(part);
    return Boolean(stem && haystackTokens.some((token) => genderStem(token) === stem));
  });
}

/* ------------------------------------------------------------------ */
/* 1. Interpretação universal da intenção                              */
/* ------------------------------------------------------------------ */

type LLMCall = (system: string, user: string) => Promise<string | null>;

const INTENT_SYSTEM =
  "Você é o Especialista em Mercado Livre do AfiliShop. Sua missão é interpretar a intenção de compra para encontrar o produto exato no catálogo do ML. " +
  "Você conhece os padrões de títulos dos vendedores brasileiros e sabe diferenciar o produto principal de seus acessórios. " +
  "Responda SOMENTE JSON válido no formato: " +
  '{"productHead":"...","headSynonyms":["..."],"intentType":"product|accessory|part|kit",' +
  '"brand":null,"model":null,"attributes":[{"key":"...","value":"..."}],"useCases":[],"preferences":[],' +
  '"pricePreference":null,"optimizedQuery":"...","alternatives":["..."],"excludeHints":["..."],"priceMin":null,"priceMax":null}. ' +
  "REGRAS: " +
  "1) productHead = o OBJETO PRINCIPAL que o usuário quer comprar, no singular, em pt-BR (ex: 'furadeira', 'vestido', 'memoria ram', 'racao'). Ignore saudações e verbos como 'quero', 'me vê', 'preciso de', 'tô procurando'. " +
  "2) intentType = 'accessory' somente quando o produto anunciado é explicitamente para outro produto (ex: 'capa para iPhone', 'carregador para celular'). Não use accessory para finalidade de uso: 'fone pra academia', 'notebook para trabalhar', 'TV para sala' continuam sendo produtos. 'part' é peça/reposição; 'kit' é conjunto; caso contrário 'product'. " +
  "3) brand/model só quando explicitamente informados; senão null. " +
  "4) attributes = pares dinâmicos descobertos na frase (voltagem, cor, tamanho, capacidade, geração, gênero, peso, potência, material, fase...). Converta '128 giga' para '128gb', 'duzentos e vinte volts' para '220v' quando houver alta confiança. NÃO inclua valores de preço aqui. " +
  "5) useCases = finalidade e contexto (academia, jogar, trabalho, sala, presente); nunca use isso como filtro rígido. preferences = características subjetivas ou comerciais (bom, durável, barato, premium, custo-benefício). pricePreference = lowest_price para 'mais barato/em conta', value para 'bom e barato/custo-benefício', premium para 'top/profissional'; senão null. " +
  "6) optimizedQuery = consulta curta e natural em pt-BR, com objeto, marca/modelo e atributos verificáveis. Inclua no máximo um contexto útil de uso (ex: academia, sala, gamer) quando ele ajudar a diferenciar a oferta; remova só o ruído conversacional e não invente dados. " +
  "7) alternatives = até 2 reformulações fiéis à MESMA intenção usando aliases reais do comércio brasileiro (ex: celular/smartphone, televisão/TV), sem trocar o produto. " +
  "8) excludeHints = termos que, se forem o objeto principal do anúncio, indicam item errado para esta busca (ex: para 'perfume' -> ['creme','hidratante','sabonete','desodorante']). " +
  "9) priceMin/priceMax = faixa de preço em reais SOMENTE quando o usuário informar (ex: 'até 300' -> priceMax=300); senão null. " +
  "IMPORTANTE: Preserve o sentido da frase brasileira, inclusive abreviações e erros prováveis, mas não transforme preferência em produto. A categoria pedida é restrição absoluta.";


export async function interpretUniversalIntent(
  rawQuery: string,
  llm: LLMCall | null,
): Promise<UniversalIntent> {
  const fb = heuristicIntent(rawQuery);
  if (!llm) return fb;
  try {
    const content = await llm(INTENT_SYSTEM, `Busca do usuário: "${rawQuery}"`);
    if (!content) return fb;
    const p = JSON.parse(content.replace(/^```(json)?|```$/g, "").trim());
    const intentType = ["product", "accessory", "part", "kit"].includes(p.intentType)
      ? p.intentType
      : fb.intentType;
    const attributes = Array.isArray(p.attributes)
      ? p.attributes
          .map((a: any) => ({ key: String(a?.key ?? ""), value: String(a?.value ?? "") }))
          .filter((a: any) => a.value)
      : fb.attributes;
    return {
      productHead: normalizeBrazilianQuery(String(p.productHead || fb.productHead).trim() || fb.productHead),
      headSynonyms: Array.from(new Set([
        ...(Array.isArray(p.headSynonyms) ? p.headSynonyms.map((s: any) => normalizeBrazilianQuery(String(s))).filter(Boolean) : []),
        ...(fb.headSynonyms ?? []),
      ])).slice(0, 8),
      intentType,
      brand: p.brand ? String(p.brand) : fb.brand,
      model: p.model ? String(p.model) : fb.model,
      attributes: dedupeAttributes([...attributes, ...fb.attributes]),
      optimizedQuery: normalizeBrazilianQuery(String(p.optimizedQuery || fb.optimizedQuery).trim() || fb.optimizedQuery),
      alternatives: Array.from(new Set([
        ...(Array.isArray(p.alternatives) ? p.alternatives.map((s: any) => normalizeBrazilianQuery(String(s))).filter(Boolean) : []),
        ...(fb.alternatives ?? []),
      ])).slice(0, 3),
      excludeHints: Array.isArray(p.excludeHints)
        ? p.excludeHints.map((s: any) => String(s)).filter(Boolean).slice(0, 25)
        : fb.excludeHints,
      priceMin: Number.isFinite(Number(p.priceMin)) && Number(p.priceMin) > 0 ? Number(p.priceMin) : fb.priceMin,
      priceMax: Number.isFinite(Number(p.priceMax)) && Number(p.priceMax) > 0 ? Number(p.priceMax) : fb.priceMax,
      useCases: Array.from(new Set([
        ...(Array.isArray(p.useCases) ? p.useCases.map((s: any) => normalizeBrazilianQuery(String(s))).filter(Boolean) : []),
        ...(fb.useCases ?? []),
      ])).slice(0, 5),
      preferences: Array.from(new Set([
        ...(Array.isArray(p.preferences) ? p.preferences.map((s: any) => normalizeBrazilianQuery(String(s))).filter(Boolean) : []),
        ...(fb.preferences ?? []),
      ])).slice(0, 8),
      pricePreference: ["lowest_price", "value", "premium"].includes(p.pricePreference)
        ? p.pricePreference
        : fb.pricePreference,
    };

  } catch {
    return fb;
  }
}

function dedupeAttributes(list: Array<{ key: string; value: string }>) {
  const seen = new Set<string>();
  const out: Array<{ key: string; value: string }> = [];
  for (const a of list) {
    const value = normalizeBrazilianQuery(a.value);
    const k = compact(value);
    if (!k || seen.has(k)) continue;
    seen.add(k);
    out.push({ ...a, value });
  }
  return out.slice(0, 8);
}

/** Extrai faixa de preço da frase, de forma universal (pt-BR). */
export function parsePriceRange(rawQuery: string): { priceMin: number | null; priceMax: number | null } {
  const n = norm(rawQuery).replace(/r\$\s*/g, "");
  const num = (s: string) => {
    const v = Number(s.replace(/\./g, "").replace(",", "."));
    return Number.isFinite(v) && v > 0 ? v : null;
  };
  const between = n.match(/\b(?:entre|de)\s+([\d.,]+)\s*(?:a|e|ate|-)\s*([\d.,]+)/);
  if (between) return { priceMin: num(between[1]), priceMax: num(between[2]) };
  const max = n.match(/\b(?:ate|abaixo de|menos de|no maximo|max|maximo|por ate)\s+([\d.,]+)/);
  if (max) return { priceMin: null, priceMax: num(max[1]) };
  const min = n.match(/\b(?:acima de|a partir de|mais de|no minimo|minimo)\s+([\d.,]+)/);
  if (min) return { priceMin: num(min[1]), priceMax: null };
  return { priceMin: null, priceMax: null };
}

/** Fallback 100% determinístico — sem listas de categorias. */
export function heuristicIntent(rawQuery: string): UniversalIntent {
  const n = normalizeBrazilianQuery(rawQuery);
  const marker = n.match(RELATION_MARKERS);
  const relationText = marker && marker.index ? n.slice(marker.index) : "";
  const relationMarker = marker?.[0] || "";
  const useContext = /\b(?:academia|trabalho|jogar|sala|presente|viagem|corrida|treino|cozinha|casa|escola|faculdade|estudo|camping|praia|beb[êe])\b/.test(relationText);
  const compatibilityRelation = /\b(?:compativel|compativeis|compatibilidade|serve em|serve para)\b/.test(relationMarker);
  const relationTarget = /\b(?:iphone|celular|notebook|computador|tv|televisao|carro|moto|camera|tablet|console|xbox|playstation|ps[45]|samsung)\b/.test(relationText);
  const useAsAccessory = Boolean(relationText && !useContext && (compatibilityRelation || (relationMarker && relationTarget && /\b(?:capa|case|pelicula|carregador|suporte|cabo|adaptador|mochila|bolsa|bateria|peca|tela)\b/.test(n))));
  const headPart = marker && marker.index && useAsAccessory ? n.slice(0, marker.index).trim() : n;
  const beforeUse = headPart.split(/\b(?:com|com uma|com um|pra jogar|para jogar|pra trabalhar|para trabalhar|pra academia|para academia|pra sala|para sala|pra presente|para presente|mais barato|mais em conta|em conta|barato|barata|bom e barato|custo beneficio|custo-beneficio|ate|abaixo de|menos de|no maximo|por ate)\b/)[0].trim();
  const words = beforeUse.split(" ").filter(Boolean);
  const price = parsePriceRange(rawQuery);
  const priceTokens = new Set(
    [price.priceMin, price.priceMax].filter(Boolean).map((v) => String(v)),
  );
  // Atributos: só tokens com unidade real (16gb, 55", 220v...). Números soltos
  // não viram exigência — era isso que zerava as buscas.
  const attrs = n
    .split(" ")
    .filter(
      (t) =>
        /^\d+[a-z"]{1,4}$/.test(t) &&
        !priceTokens.has(t.replace(/\./g, "").replace(",", ".")),
    )
    .slice(0, 3)
    .map((value) => ({ key: "spec", value }));

  const filler = new Set(["quero", "preciso", "procuro", "procurando", "me", "ve", "um", "uma", "o", "a", "os", "as", "mais", "bom", "boa", "melhor", "barato", "barata"]);
  const qualifier = new Set(["gamer", "top", "wireless", "bluetooth", "sem", "fio", "feminino", "feminina", "masculino", "masculina", "novo", "nova", "usado", "usada", "original", "4k", "fullhd", "hd", "pro", "plus", "max", "mini", "rgb", "bivolt"]);
  const head = words.filter((w) => !/\d/.test(w) && !filler.has(w) && !qualifier.has(w)).slice(0, 3).join(" ") || words[0] || n;
  const canonicalHead = Object.entries(BRAZILIAN_QUERY_ALIASES).find(([, to]) => to === head)?.[1] || head;
  return {
    productHead: canonicalHead,
    headSynonyms: head !== canonicalHead ? [head] : [],
    intentType: useAsAccessory ? "accessory" : /\bkit\b/.test(n) ? "kit" : "product",
    brand: null,
    model: null,
    attributes: dedupeAttributes(attrs),
    optimizedQuery: normalizeBrazilianQuery(rawQuery) || rawQuery.trim(),
    alternatives: [rawQuery.trim()].filter((q) => q !== normalizeBrazilianQuery(rawQuery)),
    excludeHints: [],
    priceMin: price.priceMin,
    priceMax: price.priceMax,
    useCases: (rawQuery.match(/\b(?:academia|trabalho|jogar|sala|presente|viagem|corrida|treino|cozinha|casa|escola|faculdade|estudo|camping|praia)\b/g) || []),
    preferences: (rawQuery.match(/\b(?:bom|boa|barato|barata|duravel|resistente|premium|top|profissional|economico|em conta)\b/g) || []),
    pricePreference: inferBrazilianPricePreference(rawQuery),
  };
}


/* ------------------------------------------------------------------ */
/* 2. Validação candidato a candidato                                  */
/* ------------------------------------------------------------------ */

function attributeText(c: EngineCandidate): string {
  const attrs = Array.isArray(c.attributes) ? c.attributes : [];
  return attrs.map((a) => `${a?.name ?? ""} ${a?.value_name ?? ""}`).join(" ");
}

export type Evaluation = { accept: boolean; score: number; reason: string };

/** Modo de avaliação. strict = tudo obrigatório; loose = quase tudo vira pontuação. */
export type EvalMode = "strict" | "loose";

/** Overlap lexical entre a consulta e o título (0..1) — usado no modo tolerante. */
export function lexicalOverlap(title: string, query: string): number {
  const q = tokens(query).filter((t) => t.length > 2);
  if (!q.length) return 0;
  const t = compact(title);
  const hits = q.filter((w) => t.includes(compact(w))).length;
  return hits / q.length;
}

/**
 * Busca ampla (por exemplo, “celular” ou “roupa masculina”) não traz marca,
 * modelo ou preço. Nesse caso, a categoria devolvida pelo próprio Mercado
 * Livre é a âncora de relevância; nunca se usa esse caminho sem uma âncora
 * oficial. Atributos explícitos continuam obrigatórios no candidato.
 */
export function isBroadCategoryIntent(intent: UniversalIntent): boolean {
  return (
    intent.intentType === "product" &&
    tokens(intent.productHead).length <= 2 &&
    !intent.brand &&
    !intent.model &&
    !intent.priceMin &&
    !intent.priceMax
  );
}

export function selectBroadCategoryCandidates<T extends EngineCandidate>(
  candidates: T[],
  intent: UniversalIntent,
  expectedDomains: Set<string>,
  expectedCategories: Set<string>,
): Array<T & { _score: number }> {
  if (!isBroadCategoryIntent(intent) || (!expectedDomains.size && !expectedCategories.size)) return [];

  return candidates
    .filter((candidate) => {
      // A busca trabalha com o resumo do catálogo. Preço e descrição completa
      // só são exigidos quando o item escolhido for publicado, mas a opção
      // precisa ter identidade e imagem suficientes para uma escolha segura.
      if (!candidate.id || !candidate.title || !candidate.thumbnail) return false;
      const domainOk = Boolean(candidate.domain_id && expectedDomains.has(candidate.domain_id));
      const categoryOk = Boolean(candidate.category_id && expectedCategories.has(candidate.category_id));
      if (!domainOk && !categoryOk) return false;
      const head = headSegment(String(candidate.title || ""));
      if (isAccessoryInsteadOfTarget(head, intent)) return false;
      const lead = tokens(head).slice(0, 2);
      if (lead.some((token) => ACCESSORY_HEAD_TERMS.has(token))) return false;
      const full = `${candidate.title || ""} ${attributeText(candidate)}`;
      return intent.attributes.every((attribute) => containsPhrase(full, attribute.value));
    })
    .map((candidate) => ({
      ...candidate,
      _score:
        4000 +
        Math.min(300, Math.log10(Math.max(1, Number(candidate.sold_quantity) || 0)) * 90) +
        Math.min(220, Math.log10(Math.max(1, Number(candidate.rating_count) || 0)) * 70),
    }));
}

export function evaluateCandidate(
  c: EngineCandidate,
  intent: UniversalIntent,
  mode: EvalMode = "strict",
): Evaluation {
  const title = String(c.title || "");
  if (!c.id || !title || !c.thumbnail) {
    return { accept: false, score: 0, reason: "incompleto" };
  }
  const hasPrice = Number(c.price) > 0;

  const head = headSegment(title);
  const full = `${title} ${attributeText(c)}`;
  const heads = [intent.productHead, ...intent.headSynonyms].filter(Boolean);
  const strict = mode === "strict";

  // (a) O objeto principal precisa estar no NÚCLEO do anúncio.
  // Quando o núcleo anuncia um acessório e o usuário buscou o produto principal,
  // rejeitamos antes de qualquer pontuação lexical ou comercial.
  if (strict && isAccessoryInsteadOfTarget(head, intent)) {
    return { accept: false, score: 0, reason: "acessorio" };
  }
  const headInCore = heads.some((h) => containsPhrase(head, h));
  const headAnywhere = heads.some((h) => containsPhrase(title, h));
  const overlap = lexicalOverlap(full, `${intent.productHead} ${intent.optimizedQuery}`);

  if (!headInCore && !headAnywhere) {
    // No modo tolerante aceitamos por similaridade lexical forte.
    if (strict || overlap < 0.5) {
      return { accept: false, score: 0, reason: "fora_da_intencao" };
    }
  }
  if (strict && intent.intentType === "product" && !headInCore) {
    return { accept: false, score: 0, reason: "acessorio" };
  }
  if (strict && intent.intentType === "product") {
    for (const hint of intent.excludeHints) {
      const h = norm(hint);
      if (!h) continue;
      if (heads.some((x) => norm(x).includes(h) || h.includes(norm(x)))) continue;
      if (head.startsWith(h) || new RegExp(`^(\\w+\\s){0,2}${h}\\b`).test(head)) {
        return { accept: false, score: 0, reason: `ruido:${h}` };
      }
    }
  }

  // (b) Marca: obrigatória no modo estrito, forte bônus no tolerante.
  const brandOk = !intent.brand || containsPhrase(full, intent.brand);
  if (strict && !brandOk) return { accept: false, score: 0, reason: "marca_incompativel" };

  // (c) Modelo: obrigatório no modo estrito, bônus no tolerante.
  const modelOk = !intent.model || containsPhrase(full, intent.model);
  if (strict && !modelOk) return { accept: false, score: 0, reason: "modelo_incompativel" };

  // (d) Atributos: pontuam alto se presentes. No modo estrito, só rejeitamos se 
  // MAIS DA METADE dos atributos pedidos estiverem ausentes (tolerância a dados incompletos do ML).
  let attrHits = 0;
  for (const a of intent.attributes) {
    if (containsPhrase(full, a.value)) attrHits++;
  }
  if (strict && intent.attributes.length > 0 && attrHits === 0) {
    return { accept: false, score: 0, reason: "atributos_ausentes" };
  }

  // (e) Quando o resumo já traz preço, a faixa é rígida. O catálogo também
  // pode omitir esse campo; nesse caso o candidato continua elegível e o preço
  // é confirmado após a escolha, sem enriquecer dezenas de resultados.
  if (hasPrice && intent.priceMax && c.price > intent.priceMax) {
    return { accept: false, score: 0, reason: "acima_do_preco" };
  }
  if (hasPrice && intent.priceMin && c.price < intent.priceMin) {
    return { accept: false, score: 0, reason: "abaixo_do_preco" };
  }

  /* --------- Pontuação: RELEVÂNCIA primeiro, QUALIDADE depois -------- */
  let score = 0;
  if (headInCore) score += 10000;
  else if (headAnywhere) score += 6000;
  else score += Math.round(overlap * 5000);
  if (norm(head).startsWith(norm(intent.productHead))) score += 2500;
  if (intent.brand && brandOk) score += 1500;
  if (intent.model && modelOk) score += 1500;
  score += attrHits * 800;
  score += Math.round(overlap * 900);

  // Contexto e preferências são sinais suaves: ajudam a ordenar, mas nunca
  // eliminam um produto correto por ausência de palavras subjetivas no anúncio.
  for (const useCase of intent.useCases ?? []) {
    if (containsPhrase(full, useCase)) score += 140;
  }
  for (const preference of intent.preferences ?? []) {
    if (containsPhrase(full, preference)) score += 100;
  }
  if (intent.pricePreference === "lowest_price" && hasPrice) {
    score += Math.min(450, Math.round(50000 / Math.max(100, c.price)));
  }
  if (intent.pricePreference === "premium") {
    if (c.rating && Number(c.rating) >= 4.5) score += 180;
    if ((Number(c.rating_count) || 0) >= 50) score += 120;
  }

  // Qualidade (sempre inferior a qualquer ganho de relevância)
  score += Math.min(300, Math.log10(Math.max(1, Number(c.sold_quantity) || 0)) * 90);
  if (c.rating) score += Math.round(Number(c.rating) * 45);
  if (c.rating_count) score += Math.min(220, Math.log10(Number(c.rating_count)) * 70);
  if ((Number(c.rating_count) || 0) === 0) score -= 80;
  if (!hasPrice) score -= 120;
  if (title.length > 25) score += 40;

  return { accept: true, score, reason: "ok" };
}


/* ------------------------------------------------------------------ */
/* 3. Coerência de categoria (dinâmica, vinda do próprio ML)           */
/* ------------------------------------------------------------------ */

function dominant(values: Array<string | null | undefined>): { key: string | null; ratio: number } {
  const counts = new Map<string, number>();
  let total = 0;
  for (const v of values) {
    if (!v) continue;
    total++;
    counts.set(v, (counts.get(v) ?? 0) + 1);
  }
  if (!total) return { key: null, ratio: 0 };
  let best: string | null = null;
  let bestC = 0;
  for (const [k, cnt] of counts) if (cnt > bestC) ((best = k), (bestC = cnt));
  return { key: best, ratio: bestC / total };
}

/* ------------------------------------------------------------------ */
/* 4. Deduplicação                                                     */
/* ------------------------------------------------------------------ */

function dedupeKey(c: EngineCandidate, intent: UniversalIntent): string {
  if (c.catalog_product_id) return `cat:${c.catalog_product_id}`;
  const t = norm(c.title).split(" ").filter((w) => w.length > 2).slice(0, 6).join(" ");
  return `t:${t}|${norm(intent.brand ?? "")}|${norm(intent.model ?? "")}`;
}

/* ------------------------------------------------------------------ */
/* 5. Pipeline                                                          */
/* ------------------------------------------------------------------ */

export type EngineResult<T> = {
  accepted: Array<T & { _score: number }>;
  rejected: number;
  stats: Record<string, number>;
  domain: string | null;
};

export function runRelevanceEngine<T extends EngineCandidate>(
  candidates: T[],
  intent: UniversalIntent,
  mode: EvalMode = "strict",
): EngineResult<T> {
  const stats: Record<string, number> = {};
  const passed: Array<T & { _score: number }> = [];

  for (const c of candidates) {
    const ev = evaluateCandidate(c, intent, mode);
    stats[ev.reason] = (stats[ev.reason] ?? 0) + 1;
    if (ev.accept) passed.push({ ...c, _score: ev.score });
  }


  // Coerência de categoria: domínio dominante entre os aprovados.
  const dom = dominant(passed.map((p) => (p.domain_id as string) || (p.category_id as string)));
  let coherent = passed;
  if (dom.key && dom.ratio >= 0.35 && passed.length >= 4) {
    const filtered = passed.filter((p) => {
      const k = (p.domain_id as string) || (p.category_id as string) || null;
      return !k || k === dom.key;
    });
    if (filtered.length >= 3) coherent = filtered;
    stats["categoria_divergente"] = passed.length - coherent.length;
  }

  // Deduplicação
  const seen = new Set<string>();
  const unique: Array<T & { _score: number }> = [];
  for (const p of coherent.sort((a, b) => b._score - a._score)) {
    const k = dedupeKey(p, intent);
    if (seen.has(k)) {
      stats["duplicado"] = (stats["duplicado"] ?? 0) + 1;
      continue;
    }
    seen.add(k);
    unique.push(p);
  }

  return {
    accepted: unique,
    rejected: candidates.length - unique.length,
    stats,
    domain: dom.key,
  };
}

/** Relaxa critérios de forma controlada — SOMENTE quando o usuário autoriza. */
export function relaxIntent(intent: UniversalIntent): UniversalIntent {
  return {
    ...intent,
    model: null,
    attributes: intent.attributes.slice(0, 1),
  };
}

/**
 * Relaxamento GRADUAL (nunca pula de "iPhone 15 Pro Max 256GB azul" para "celular").
 * Nível 0 = intenção original. Cada nível seguinte remove o critério menos essencial.
 * Preço e productHead nunca são removidos automaticamente.
 */
export function relaxationLadder(intent: UniversalIntent): UniversalIntent[] {
  const ladder: UniversalIntent[] = [intent];
  // N1: mantém modelo e marca, remove o atributo menos específico (o último).
  if (intent.attributes.length > 1) {
    ladder.push({ ...intent, attributes: intent.attributes.slice(0, -1) });
  }
  // N2: mantém modelo e marca, sem atributos.
  if (intent.attributes.length) {
    ladder.push({ ...intent, attributes: [] });
  }
  // N3: mantém marca, sem modelo (família do produto).
  if (intent.model) {
    ladder.push({ ...intent, attributes: [], model: null });
  }
  return ladder;
}
