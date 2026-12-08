import { generateEmbeddings } from "@lovable.dev/ai-gateway";
import {
  buildVideoSearchDocument,
  filterRelevantVideoMatches,
  mergeVideoSearchResults,
  rankVideoCreators,
  type VideoSearchSource,
} from "@/lib/video-search";

const EMBEDDING_MODEL = "google/gemini-embedding-2" as const;
const EMBEDDING_SIZE = 3072;

function vectorLiteral(vector: number[]) {
  if (vector.length !== EMBEDDING_SIZE || vector.some((value) => !Number.isFinite(value))) {
    throw new Error("A IA retornou um índice de vídeo inválido.");
  }
  return `[${vector.join(",")}]`;
}

async function embed(input: string | string[]) {
  const response = await generateEmbeddings({ model: EMBEDDING_MODEL, input });
  return response.data
    .sort((a, b) => a.index - b.index)
    .map((item) => {
      if (!Array.isArray(item.embedding)) throw new Error("Formato de índice semântico inválido.");
      return item.embedding;
    });
}

export async function indexVideos(db: any, videos: VideoSearchSource[]) {
  const documents = videos.map(buildVideoSearchDocument);
  const withText = videos.filter((_, index) => documents[index]);
  if (!withText.length) return 0;

  const vectors = await embed(withText.map(buildVideoSearchDocument));
  if (vectors.length !== withText.length) throw new Error("A indexação de vídeos ficou incompleta.");
  const now = new Date().toISOString();

  for (const [index, video] of withText.entries()) {
    const vector = vectors[index];
    if (!vector) continue;
    const { error } = await db
      .from("social_videos")
      .update({ search_embedding: vectorLiteral(vector), search_indexed_at: now })
      .eq("id", video.id);
    if (error) throw error;
  }
  return withText.length;
}

export async function indexPendingVideos(db: any, limit = 24) {
  const { data, error } = await db
    .from("social_videos")
    .select("id,user_id,description,product_title")
    .eq("is_active", true)
    .eq("moderation_disabled", false)
    .is("search_embedding", null)
    .order("created_at", { ascending: false })
    .limit(limit);
  if (error) throw error;
  return indexVideos(db, (data ?? []) as VideoSearchSource[]);
}

export async function searchVideosByMeaning(db: any, userDb: any, query: string) {
  let semanticAvailable = true;
  let indexed = 0;
  try {
    indexed = await indexPendingVideos(db);
  } catch {
    // A pesquisa continua com os vídeos já indexados e com a busca textual.
  }

  let semanticMatches: { video_id: string; similarity: number }[] = [];
  try {
    const [queryVector] = await embed(query);
    if (!queryVector) throw new Error("Consulta semântica vazia.");
    const { data, error } = await db.rpc("search_social_videos", {
      query_embedding: vectorLiteral(queryVector),
      match_count: 30,
    });
    if (error) throw error;
    semanticMatches = filterRelevantVideoMatches(
      (data ?? []) as { video_id: string; similarity: number }[],
    );
  } catch {
    semanticAvailable = false;
  }

  const ids = semanticMatches.map((match) => match.video_id);
  const { data: semanticVideos, error: semanticError } = ids.length
    ? await userDb.from("social_videos").select("*").in("id", ids)
    : { data: [], error: null };
  if (semanticError) throw semanticError;

  const { data: textVideos, error: textError } = await userDb
    .from("social_videos")
    .select("*")
    .eq("is_active", true)
    .eq("moderation_disabled", false)
    .or(`description.ilike.%${query}%,product_title.ilike.%${query}%`)
    .order("created_at", { ascending: false })
    .limit(30);
  if (textError) throw textError;

  const videos = mergeVideoSearchResults(
    semanticMatches,
    (semanticVideos ?? []) as VideoSearchSource[],
    (textVideos ?? []) as VideoSearchSource[],
  );
  const userIds = [...new Set(videos.map((video) => video.user_id))];
  const { data: profiles } = userIds.length
    ? await userDb.from("profiles_public").select("id,display_name,avatar_url").in("id", userIds)
    : { data: [] };
  const profileMap = new Map<
    string,
    { display_name: string | null; avatar_url: string | null }
  >(
    (profiles ?? []).map((profile: { id: string; display_name: string | null; avatar_url: string | null }) => [
      profile.id,
      { display_name: profile.display_name, avatar_url: profile.avatar_url },
    ]),
  );
  const withProfiles = videos.map((video) => ({
    ...video,
    profile: profileMap.get(video.user_id) ?? null,
  }));

  return {
    videos: withProfiles,
    creators: rankVideoCreators(withProfiles),
    semantic: semanticAvailable,
    indexed,
  };
}
