// Only the backend calls this provider. Never accept a URL supplied by the client.
export type Decision = {
  status: "approved" | "rejected" | "pending";
  reason: string;
  result: Record<string, unknown>;
};

export function decide(payload: unknown): Decision {
  const pending = (reason: string): Decision => ({status: "pending", reason, result: {reason}});
  if (!payload || typeof payload !== "object") return pending("invalid_response");
  const response = payload as Record<string, unknown>;
  if (response.status === "NOQUOTA") return pending("quota_exhausted");
  if (response.status !== "OK") return pending("provider_error");
  const data = response.data as Record<string, unknown> | undefined;
  if (!data || typeof data !== "object") return pending("invalid_response");
  const classification = typeof data.classification === "string" ? data.classification.toLowerCase() : "";
  // Explicit positive flags always win, even if the label says neutral.
  const unsafe = data.nsfw === true || data.porn === true || ["nsfw", "porn"].includes(classification);
  if (!unsafe && (classification !== "neutral" || data.nsfw !== false || data.porn !== false)) {
    return pending("unknown_classification");
  }
  // Persist only useful classification data, not arbitrary provider output.
  const result = {classification, nsfw: unsafe, porn: data.porn === true,
    confidence: typeof data.confidence === "number" && Number.isFinite(data.confidence) ? data.confidence : null};
  return {status: unsafe ? "rejected" : "approved", reason: unsafe ? "nsfw_content" : "clean", result};
}

export async function categorize(file: Blob, name: string, fetcher: typeof fetch = fetch): Promise<Decision> {
  const form = new FormData();
  form.append("image", file, name); // Provider accepts images and entire videos here.
  try {
    const response = await fetcher("https://nsfw-categorize.it/api/upload", {
      method: "POST", body: form, signal: AbortSignal.timeout(25_000),
    });
    // Let FormData set the boundary. Never set Content-Type manually.
    if (!response.ok) return {status: "pending", reason: "provider_http_error", result: {http_status: response.status}};
    return decide(await response.json());
  } catch {
    return {status: "pending", reason: "provider_unavailable", result: {reason: "provider_unavailable"}};
  }
}
