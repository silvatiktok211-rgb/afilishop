/** Public playback/search fields only. The large embedding stays in PostgreSQL. */
export const SOCIAL_VIDEO_FEED_COLUMNS = "id,user_id,video_url,thumbnail_url,description,product_id,product_external_url,product_title,product_image,product_price,views_count,likes_count,comments_count,shares_count,saves_count,is_active,is_featured,made_for_kids,created_at,ai_topics" as const;

export type VideoSearchSource = {
  id: string;
  user_id: string;
  description?: string | null;
  ai_topics?: string[] | null;
  product_title?: string | null;
  likes_count?: number | null;
  views_count?: number | null;
  created_at?: string;
  profile?: {
    display_name: string | null;
    avatar_url: string | null;
  } | null;
};

export type VideoCreatorResult = {
  id: string;
  display_name: string | null;
  avatar_url: string | null;
  videoCount: number;
};

export function normalizeVideoQuery(value: string) {
  return value.trim().replace(/\s+/g, " ").slice(0, 120);
}

export function buildVideoSearchDocument(video: VideoSearchSource) {
  return [video.description, video.product_title, video.ai_topics?.length ? `Assuntos: ${video.ai_topics.join(", ")}` : null]
    .filter((value): value is string => Boolean(value?.trim()))
    .join("\n")
    .trim()
    .slice(0, 6000);
}

export function escapeVideoTextQuery(value: string) {
  return normalizeVideoQuery(value)
    .replace(/[\\%_(),"]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function filterRelevantVideoMatches(
  matches: { video_id: string; similarity: number }[],
) {
  const best = Math.max(0, ...matches.map((match) => match.similarity));
  const relativeCutoff = best - 0.14;
  return matches.filter(
    (match) => match.similarity >= 0.68 && match.similarity >= relativeCutoff,
  );
}

export function mergeVideoSearchResults<T extends VideoSearchSource>(
  semanticMatches: { video_id: string; similarity: number }[],
  semanticVideos: T[],
  textVideos: T[],
) {
  const byId = new Map(semanticVideos.map((video) => [video.id, video]));
  const merged: T[] = [];
  const included = new Set<string>();

  for (const match of semanticMatches) {
    const video = byId.get(match.video_id);
    if (!video || included.has(video.id)) continue;
    included.add(video.id);
    merged.push(video);
  }

  for (const video of textVideos) {
    if (included.has(video.id)) continue;
    included.add(video.id);
    merged.push(video);
  }

  return merged;
}

export function rankVideoCreators<T extends VideoSearchSource>(videos: T[]): VideoCreatorResult[] {
  const creators = new Map<string, VideoCreatorResult & { bestSimilarity: number }>();

  for (const video of videos) {
    const current = creators.get(video.user_id) ?? {
      id: video.user_id,
      display_name: video.profile?.display_name ?? null,
      avatar_url: video.profile?.avatar_url ?? null,
      videoCount: 0,
      bestSimilarity: 0,
    };
    current.videoCount += 1;
    creators.set(video.user_id, current);
  }

  return [...creators.values()]
    .sort((a, b) => b.videoCount - a.videoCount || a.id.localeCompare(b.id))
    .slice(0, 8)
    .map(({ bestSimilarity: _bestSimilarity, ...creator }) => creator);
}

/** Search hashtags, punctuation and separate words without allowing raw filter syntax. */
export function videoSearchTerms(value: string): string[] {
  const normalized = escapeVideoTextQuery(value).replace(/[^\p{L}\p{N}\s'-]/gu, " ").trim();
  const words = normalized.split(/\s+/).map(word => word.replace(/^['-]+|['-]+$/g, ""))
    .filter(word => word.length >= 2);
  const stop = new Set(["de", "da", "do", "das", "dos", "em", "um", "uma", "com", "para"]);
  const meaningful = words.filter(word => !stop.has(word.toLowerCase()));
  return [...new Set(meaningful.length ? meaningful : words)].slice(0, 6);
}
