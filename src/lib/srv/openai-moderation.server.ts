import { createClient } from "@supabase/supabase-js";

export type CommunitySurface = "comment" | "direct_message";
export type ModerationDecision = "allow" | "review" | "block";

export type CommunityModerationResult = {
  enabled: boolean;
  decision: ModerationDecision;
  flagged: boolean;
  categories: string[];
  scores: Record<string, number>;
  model: string | null;
  error?: "not_configured" | "provider_unavailable" | "invalid_response";
};

type OpenAIModerationResponse = {
  model?: string;
  results?: Array<{
    flagged?: boolean;
    categories?: Record<string, boolean>;
    category_scores?: Record<string, number>;
  }>;
};

const BLOCK_CATEGORIES = [
  "harassment",
  "harassment/threatening",
  "hate",
  "hate/threatening",
  "sexual",
  "sexual/minors",
  "illicit/violent",
  "violence/graphic",
] as const;

const REVIEW_CATEGORIES = [
  "self-harm",
  "self-harm/intent",
  "self-harm/instructions",
  "violence",
  "illicit",
] as const;

function enabled(): boolean {
  return process.env.OPENAI_MODERATION_ENABLED === "true";
}

function getAdmin() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) return null;
  return createClient(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

/**
 * Classifies user-generated text with OpenAI's Moderation API.
 * The API key is read only on the server and is never returned to clients.
 */
export async function moderateCommunityText(input: {
  text: string;
  surface: CommunitySurface;
  userId?: string;
  contentId?: string;
}): Promise<CommunityModerationResult> {
  if (!enabled()) {
    return {
      enabled: false,
      decision: "allow",
      flagged: false,
      categories: [],
      scores: {},
      model: null,
      error: "not_configured",
    };
  }

  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) {
    return {
      enabled: true,
      decision: "review",
      flagged: true,
      categories: ["moderation_not_configured"],
      scores: {},
      model: null,
      error: "not_configured",
    };
  }

  const text = input.text.trim();
  if (!text) {
    return { enabled: true, decision: "allow", flagged: false, categories: [], scores: {}, model: "omni-moderation-latest" };
  }

  let payload: OpenAIModerationResponse;
  try {
    const response = await fetch("https://api.openai.com/v1/moderations", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ model: "omni-moderation-latest", input: text.slice(0, 10000) }),
      signal: AbortSignal.timeout(8000),
    });
    if (!response.ok) {
      console.error("[openai-moderation] provider status", response.status);
      return {
        enabled: true,
        decision: "review",
        flagged: true,
        categories: ["provider_unavailable"],
        scores: {},
        model: "omni-moderation-latest",
        error: "provider_unavailable",
      };
    }
    payload = (await response.json()) as OpenAIModerationResponse;
  } catch (error) {
    console.error("[openai-moderation] request failed", error instanceof Error ? error.name : "unknown");
    return {
      enabled: true,
      decision: "review",
      flagged: true,
      categories: ["provider_unavailable"],
      scores: {},
      model: "omni-moderation-latest",
      error: "provider_unavailable",
    };
  }

  const result = payload.results?.[0];
  if (!result || !result.categories || !result.category_scores) {
    return {
      enabled: true,
      decision: "review",
      flagged: true,
      categories: ["invalid_provider_response"],
      scores: {},
      model: payload.model ?? "omni-moderation-latest",
      error: "invalid_response",
    };
  }

  const categories = Object.entries(result.categories)
    .filter(([, flagged]) => flagged)
    .map(([category]) => category);
  const hasBlockCategory = BLOCK_CATEGORIES.some((category) => result.categories?.[category] === true);
  const hasReviewCategory = REVIEW_CATEGORIES.some((category) => result.categories?.[category] === true);
  const decision: ModerationDecision = hasBlockCategory
    ? "block"
    : hasReviewCategory || (Boolean(result.flagged) && categories.length > 0)
      ? "review"
      : "allow";

  const scores = Object.fromEntries(
    Object.entries(result.category_scores).map(([category, score]) => [category, Number(score) || 0]),
  );

  const output: CommunityModerationResult = {
    enabled: true,
    decision,
    flagged: Boolean(result.flagged),
    categories,
    scores,
    model: payload.model ?? "omni-moderation-latest",
  };

  // Store only moderation metadata, never the private message/comment text.
  const admin = getAdmin();
  if (admin && input.userId && (decision !== "allow" || result.flagged)) {
    const { error } = await admin.from("content_moderation_events" as any).insert({
      user_id: input.userId,
      content_id: input.contentId ?? null,
      surface: input.surface,
      decision,
      categories,
      category_scores: scores,
      model: output.model,
    } as any);
    if (error) console.error("[openai-moderation] audit insert failed", error.code);
  }

  return output;
}
