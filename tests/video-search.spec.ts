import assert from "node:assert/strict";
import test from "node:test";
import {
  buildVideoSearchDocument,
  escapeVideoTextQuery,
  filterRelevantVideoMatches,
  mergeVideoSearchResults,
  rankVideoCreators,
  videoSearchTerms,
  type VideoSearchSource,
} from "../src/lib/video-search.ts";

function video(id: string, userId = "creator-1"): VideoSearchSource {
  return { id, user_id: userId, description: `descrição ${id}` };
}

test("o índice usa a descrição e o produto vinculado ao vídeo", () => {
  const document = buildVideoSearchDocument({
    id: "video-1",
    user_id: "creator-1",
    description: "Gol de cobertura no último minuto #brasileirão",
    product_title: "Chuteira profissional",
  });
  assert.equal(document, "Gol de cobertura no último minuto #brasileirão\nChuteira profissional");
});

test("a busca por significado vem primeiro e o texto complementa sem duplicar", () => {
  const semantic = video("semantic");
  const textOnly = video("text");
  const result = mergeVideoSearchResults(
    [{ video_id: "semantic", similarity: 0.82 }],
    [semantic],
    [semantic, textOnly],
  );
  assert.deepEqual(result.map((item) => item.id), ["semantic", "text"]);
});

test("criadores são ordenados pela quantidade de vídeos encontrados no assunto", () => {
  const result = rankVideoCreators([
    video("1", "creator-b"),
    video("2", "creator-a"),
    video("3", "creator-a"),
  ]);
  assert.deepEqual(result.map((creator) => creator.id), ["creator-a", "creator-b"]);
  assert.equal(result[0]?.videoCount, 2);
});

test("caracteres de filtro não viram comandos na busca textual de reserva", () => {
  assert.equal(escapeVideoTextQuery('futebol%,_()," brasileiro'), "futebol brasileiro");
});

test("resultados distantes do assunto principal não entram no feed filtrado", () => {
  const matches = [
    { video_id: "moda", similarity: 0.844 },
    { video_id: "vestido", similarity: 0.708 },
    { video_id: "promocao-generica", similarity: 0.702 },
    { video_id: "musica", similarity: 0.49 },
  ];
  assert.deepEqual(
    filterRelevantVideoMatches(matches).map((match) => match.video_id),
    ["moda", "vestido"],
  );
});

test("assunto sem vídeos relacionados não retorna aproximações fracas", () => {
  const matches = [
    { video_id: "emoji", similarity: 0.668 },
    { video_id: "moda", similarity: 0.626 },
  ];
  assert.deepEqual(filterRelevantVideoMatches(matches), []);
});

test("pesquisa textual aceita hashtags, espaços e palavras em outra ordem", () => {
  assert.deepEqual(videoSearchTerms("  #edit   de vídeo "), ["edit", "vídeo"]);
  assert.deepEqual(videoSearchTerms("@castiel"), ["castiel"]);
  assert.deepEqual(videoSearchTerms('moda%,_()," verão'), ["moda", "verão"]);
  assert.deepEqual(videoSearchTerms("##"), []);
});

test("AI topics are part of the search document so uncaptioned videos are findable", () => {
  const doc = buildVideoSearchDocument({ id: "v", user_id: "u", description: "Incrível 🔥", ai_topics: ["futebol", "gol"] });
  assert.match(doc, /futebol, gol/);
});
