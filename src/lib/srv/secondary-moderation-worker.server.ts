// Secondary review orchestration: server-only. No direct access from Android.
// The production worker must supply a trusted extractor and durable database adapter.
import { inspectFrame, planSecondaryReview, proposeDecision, POLICY_VERSION } from "./cloudflare-secondary-moderation.server.ts";
type Signals = Parameters<typeof planSecondaryReview>[0];
type Job = {
  videoId: string;
  // Trusted immutable asset SHA-256, never supplied by a player or uploader.
  assetSha256: string;
  signals: Signals;
};
type Candidate = ReturnType<typeof proposeDecision>;
type IO = {
  // Frames must be extracted from the verified stored bytes, distributed over duration.
  extractVerifiedFrames(job: Job, count: 3 | 5): Promise<Uint8Array[]>;
  // The adapter must atomically reserve and deduplicate across workers.
  reserve(estimatedNeurons: number, utcDay: string, requestKey: string): Promise<boolean>;
  // Verified content provenance bound to this same hash, not model guesses.
  verifiedSyntheticOrigin(job: Job): Promise<boolean>;
  // Persist advisory result for review, with no automatic enforcement or creator push.
  saveCandidate(job: Job, policy: string, decision: Candidate): Promise<void>;
};
export async function runSecondaryReview(job: Job, io: IO) {
  if (!/^[a-f0-9]{64}$/i.test(job.assetSha256) ||
      !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(job.videoId)) throw new Error("invalid_job");
  const plan = planSecondaryReview(job.signals);
  if (!plan.frames) return { status: "skipped" as const, reason: plan.reason };
  const frames = await io.extractVerifiedFrames(job, plan.frames);
  if (frames.length !== plan.frames) return { status: "retry" as const, reason: "missing_verified_frames" };
  const results: Awaited<ReturnType<typeof inspectFrame>>[] = [];
  for (let i=0; i<frames.length; i++) {
    const result = await inspectFrame(frames[i], [POLICY_VERSION,job.videoId,job.assetSha256,i,frames.length].join(":"), io.reserve);
    results.push(result);
    if (result.status === "unavailable") break; // don't burn quota after a failure
    if (result.finding.category === "prohibited") break;
  }
  const verified = await io.verifiedSyntheticOrigin(job);
  const candidate = proposeDecision(results, verified);
  if (results.length < frames.length) candidate.needsReview = true;
  await io.saveCandidate(job, POLICY_VERSION, candidate);
  return { status: "candidate" as const, candidate };
}
const notices = {
  ai_generated: { type:"video_safety_ai", title:"Seu vídeo recebeu um aviso de IA", body:"A origem artificial do conteúdo foi confirmada. Um aviso foi incluído abaixo da legenda." },
  sensitive_conflict: { type:"video_safety_sensitive", title:"Aviso de conteúdo sensível", body:"Seu vídeo recebeu um aviso para informar quem assiste." },
  dangerous_activity: { type:"video_safety_danger", title:"Aviso de atividade perigosa", body:"Seu vídeo recebeu um aviso de segurança." },
  age_18: { type:"video_safety_age", title:"Restrição de idade aplicada", body:"A publicação está disponível somente para pessoas autorizadas com 18 anos ou mais." },
  under_review: { type:"video_safety_review", title:"Sua publicação está em revisão", body:"A publicação foi encaminhada para revisão de segurança." },
} as const;
type NoticeCode = keyof typeof notices;
/** Called only after a server-side reviewed decision has been committed.
 * age_18 may only be emitted after ALL access paths enforce age eligibility.
 * The delivery adapter must use the idempotency key in the same DB transaction
 * as the notification insert. Link opens exact video, or the notification inbox
 * when the video is not available for viewing.
 */
export function confirmedSafetyEvent(videoId: string, ownerId: string, revisionId: string, code: NoticeCode, ageGateEnforced: boolean) {
  const uuid = /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i;
  if (![videoId,ownerId,revisionId].every(x=>uuid.test(x))) throw new Error("invalid_event_identity");
  if (code === "age_18" && !ageGateEnforced) throw new Error("age_enforcement_required");
  return {
    user_id: ownerId, ...notices[code],
    link: code === "under_review" ? "/notifications" : "/videos?v="+videoId,
    is_system_protected: true,
    idempotencyKey: [videoId,revisionId,code].join(":"),
  };
}
