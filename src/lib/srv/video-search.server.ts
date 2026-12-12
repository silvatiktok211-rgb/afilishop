import { generateEmbeddings } from "@lovable.dev/ai-gateway";
import {
  SOCIAL_VIDEO_FEED_COLUMNS,
  buildVideoSearchDocument,
  filterRelevantVideoMatches,
  mergeVideoSearchResults,
  rankVideoCreators,
  videoSearchTerms,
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
    .select("id,user_id,description,product_title,ai_topics")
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
  // Indexing is separate from the user-facing request. Search also includes
  // unindexed videos via the permission-scoped textual path.
  const indexed = 0;
  const terms = videoSearchTerms(query);
  if (!terms.length) return { videos: [], creators: [], semantic: false, indexed };

  // Require every meaningful term, but allow it to appear in different fields.
  // This matches hashtags and multiword queries regardless of word order.
  const filters = terms.map(term => `or(description.ilike.%${term}%,product_title.ilike.%${term}%)`);
  const textQuery = userDb.from("social_videos").select(SOCIAL_VIDEO_FEED_COLUMNS)
    .eq("is_active", true).eq("moderation_disabled", false)
    .or(filters.length === 1 ? filters[0] : `and(${filters.join(",")})`)
    .order("created_at", { ascending: false }).limit(30);
  const { data: textVideos, error: textError } = await textQuery;
  if (textError) throw textError;

  // Prefix search includes metadata and hashtags when the manual SQL rollout
  // is available. Older databases keep the ordinary text lookup.
  let lexicalVideos = (textVideos ?? []) as VideoSearchSource[];
  try {
    const { data: prefixRows, error: prefixError } = await userDb.rpc("search_video_topic_prefix", {
      _query: query, _limit: 30,
    });
    if (!prefixError && Array.isArray(prefixRows)) {
      const prefixIds = prefixRows.map((row: { video_id: string }) => row.video_id);
      if (prefixIds.length) {
        const { data: rows, error: readError } = await userDb.from("social_videos").select(SOCIAL_VIDEO_FEED_COLUMNS)
          .in("id", prefixIds).eq("is_active", true).eq("moderation_disabled", false);
        if (!readError) {
          const byId = new Map<string, VideoSearchSource>((rows ?? []).map((row: VideoSearchSource) => [row.id, row]));
          lexicalVideos = mergeVideoSearchResults(prefixIds.map((id: string) => ({ video_id: id, similarity: 1 })),
            [...byId.values()], lexicalVideos);
        }
      }
    }
  } catch { /* Optional rollout; ordinary text lookup remains available. */ }

  let semanticMatches: { video_id: string; similarity: number }[] = [];
  if (lexicalVideos.length >= 6) semanticAvailable = false;
  else try {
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
    ? await userDb.from("social_videos").select(SOCIAL_VIDEO_FEED_COLUMNS).in("id", ids).eq("is_active", true).eq("moderation_disabled", false)
    : { data: [], error: null };
  if (semanticError) throw semanticError;


  // Search names through the existing public-profile RLS projection.
  // Creator results are independent of whether a video matches the query.
  const profileFilters = terms.map(term => `display_name.ilike.%${term}%`);
  const { data: namedProfiles, error: namedProfilesError } = await userDb
    .from("profiles_public").select("id,display_name,avatar_url")
    .or(profileFilters.length === 1 ? profileFilters[0] : `and(${profileFilters.join(",")})`)
    .limit(8);
  if (namedProfilesError) throw namedProfilesError;

  const videos = mergeVideoSearchResults(
    semanticMatches,
    (semanticVideos ?? []) as VideoSearchSource[],
    lexicalVideos,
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
    creators: [
      ...(namedProfiles ?? []).map((profile: { id: string; display_name: string | null; avatar_url: string | null }) =>
        rankVideoCreators(withProfiles).find(creator => creator.id === profile.id) ??
        { ...profile, videoCount: 0 }),
      ...rankVideoCreators(withProfiles).filter(creator => !(namedProfiles ?? []).some((p: { id: string }) => p.id === creator.id)),
    ].slice(0, 8),
    semantic: semanticAvailable,
    indexed,
  };
}
