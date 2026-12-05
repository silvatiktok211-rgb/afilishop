export const CHAT_COOLDOWN_SECONDS = [30, 120, 900] as const;
export const MUTUAL_CHAT_PAUSE_SECONDS = 180;

export const BILATERAL_OFFENSE_CATEGORIES = [
  "ofensa",
  "ameaca",
  "assedio",
  "discurso_de_odio",
] as const;

export function cooldownSecondsForOffense(offenseCount: number): number {
  if (offenseCount <= 1) return CHAT_COOLDOWN_SECONDS[0];
  if (offenseCount === 2) return CHAT_COOLDOWN_SECONDS[1];
  return CHAT_COOLDOWN_SECONDS[2];
}

export function shouldBlockBeforeDelivery(riskLevel: string): boolean {
  return riskLevel === "medium" || riskLevel === "high" || riskLevel === "critical";
}

export function shouldWarnRecipient(riskLevel: string, categories: string[]): boolean {
  // A low-confidence suspicion may be delivered with a warning; higher risks are never delivered.
  return riskLevel === "low" && categories.some((category) =>
    ["suspeito", "golpe", "phishing", "link_malicioso", "spam", "spam_repetido"].includes(category),
  );
}

export function canCauseMutualPause(categories: string[]): boolean {
  return categories.some((category) =>
    (BILATERAL_OFFENSE_CATEGORIES as readonly string[]).includes(category),
  );
}

