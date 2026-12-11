// Short automatic safety pauses only for high-confidence serious abuse.
export const CHAT_COOLDOWN_SECONDS = [15, 30, 30] as const;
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

export function canCauseMutualPause(categories: string[]): boolean {
  return categories.some((category) =>
    (BILATERAL_OFFENSE_CATEGORIES as readonly string[]).includes(category),
  );
}

export type ChatVerdict = { risk_level: string; categories: readonly string[]; confidence: number };

export type ChatEnforcement = "allow" | "block_message" | "restrict_sender";

const SERIOUS_CHAT_CATEGORIES = new Set([
  "golpe", "phishing", "link_malicioso", "ameaca", "assedio", "discurso_de_odio",
  "conteudo_sexual",
]);

/** Content rejection and a restriction on the sender are different decisions. */
export function chatEnforcement(verdict: ChatVerdict): ChatEnforcement {
  if (verdict.risk_level === "low") return "allow";
  const categories = verdict.categories.filter(category => category !== "nenhum");
  // A medium-risk verdict with no identified violation is not evidence of abuse.
  // The legacy repetition rule could append spam_repetido even to a safe greeting.
  if (verdict.risk_level === "medium" &&
      (categories.length === 0 ||
       (verdict.categories.includes("nenhum") && categories.every(category => category === "spam_repetido")))) {
    return "allow";
  }
  // An insult alone must not disable the composer, even if the model labels it high.
  // Genuine threats, fraud, harassment, hate and sexual safety risks stay protected.
  if ((verdict.risk_level === "high" || verdict.risk_level === "critical") &&
      Number.isFinite(verdict.confidence) && verdict.confidence >= 0.90 &&
      categories.some(category => SERIOUS_CHAT_CATEGORIES.has(category))) {
    return "restrict_sender";
  }
  // A concerning or uncertain message can be rejected without disabling the composer.
  return "block_message";
}
