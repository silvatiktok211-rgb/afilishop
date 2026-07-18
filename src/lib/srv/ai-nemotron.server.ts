/**
 * ai-nemotron.server.ts
 *
 * Skeleton client for NVIDIA Nemotron. Not yet wired to any UI.
 * Reads NVIDIA_API_KEY from process.env when the secret is provisioned.
 *
 * The pattern is always: NVIDIA suggests → backend decides → FCM dispatches.
 * The AI never sends notifications directly.
 */

const NEMOTRON_BASE = "https://integrate.api.nvidia.com/v1";
const DEFAULT_MODEL = "nvidia/llama-3.1-nemotron-70b-instruct";

function getKey(): string | null {
  return process.env.NVIDIA_API_KEY?.trim() || null;
}

export async function nemotronCall(
  messages: { role: "system" | "user" | "assistant"; content: string }[],
  opts?: { model?: string; maxTokens?: number; temperature?: number },
): Promise<{ ok: true; content: string } | { ok: false; error: string }> {
  const key = getKey();
  if (!key) return { ok: false, error: "NVIDIA_API_KEY not configured" };
  try {
    const res = await fetch(`${NEMOTRON_BASE}/chat/completions`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${key}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: opts?.model ?? DEFAULT_MODEL,
        messages,
        max_tokens: opts?.maxTokens ?? 512,
        temperature: opts?.temperature ?? 0.4,
      }),
      signal: AbortSignal.timeout(20000),
    });
    if (!res.ok) return { ok: false, error: `HTTP ${res.status}` };
    const json: any = await res.json();
    const content = json.choices?.[0]?.message?.content?.trim() ?? "";
    return { ok: true, content };
  } catch (e: any) {
    return { ok: false, error: e?.message ?? "network error" };
  }
}

/** Placeholder: recommend a ranking of items for the user's home feed. */
export async function nemotronRecommendHome(_userId: string, features: unknown) {
  return nemotronCall([
    { role: "system", content: "You are a recommender for an affiliate shopping app. Return concise JSON." },
    { role: "user", content: `User features: ${JSON.stringify(features)}. Return {"ranking":[...]} of item ids in order.` },
  ]);
}

/** Placeholder: propose a smart notification payload. Backend decides whether to send. */
export async function nemotronRecommendNotification(_userId: string, features: unknown) {
  return nemotronCall([
    { role: "system", content: "You craft short push notifications. Return concise JSON." },
    { role: "user", content: `User features: ${JSON.stringify(features)}. Return {"title":"..","body":"..","priority":"low|normal|high","reason":".."}` },
  ]);
}
