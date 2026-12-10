// Isolated worker adapter. No scheduler, public endpoint or production activation.
import { inspectFrame, proposeDecision, POLICY_VERSION } from "./cloudflare-secondary-moderation.server.ts";

export type LeasedReviewJob = {
  id: string; video_id: string; asset_sha256: string; policy_version: string;
  evidence_revision: string; frame_count: 3 | 5; lease_id: string;
};
type Reservation = "reserved" | "quota" | "duplicate" | "stale" | "invalid";
type Outcome = "candidate" | "manual_review" | "retry_before_inference" | "defer_budget";
type Candidate = ReturnType<typeof proposeDecision>;
type Finding = Awaited<ReturnType<typeof inspectFrame>>;
export type QueueIO = {
  claim(): Promise<LeasedReviewJob | null>;
  reserve(job: LeasedReviewJob, index: number): Promise<Reservation>;
  finish(job: LeasedReviewJob, outcome: Outcome, candidate?: Candidate): Promise<boolean>;
  extractVerifiedFrames(job: LeasedReviewJob): Promise<Uint8Array[] | { frames: Uint8Array[]; photoCount: number }>;
  verifiedSyntheticOrigin(job: LeasedReviewJob): Promise<boolean>;
  inspect?: typeof inspectFrame;
};
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
function validJob(j: LeasedReviewJob) {
  return [j.id,j.video_id,j.lease_id,j.evidence_revision].every(x=>typeof x==="string" && uuid.test(x)) &&
    /^[a-f0-9]{64}$/.test(j.asset_sha256) && j.policy_version===POLICY_VERSION &&
    (j.frame_count===3 || j.frame_count===5);
}
export async function runOneSecondaryJob(io: QueueIO) {
  const job = await io.claim();
  if (!job) return "idle";
  const finish = async (outcome: Outcome, candidate?: Candidate) =>
    await io.finish(job,outcome,candidate) ? outcome : "stale";
  if (!validJob(job)) return finish("manual_review");
  let frames: Uint8Array[];
  let proven: boolean;
  let expected = job.frame_count as number;
  try {
    const batch = await io.extractVerifiedFrames(job);
    if (Array.isArray(batch)) frames = batch;
    else {
      if (!Number.isInteger(batch.photoCount) || batch.photoCount < 1 || batch.photoCount > 35) throw Error("invalid_photo_count");
      expected = Math.min(job.frame_count, batch.photoCount);
      frames = batch.frames;
    }
    proven = await io.verifiedSyntheticOrigin(job);
  } catch { return finish("retry_before_inference"); }
  if (frames.length!==expected || frames.some(f=>!(f instanceof Uint8Array) ||
      f.length<4 || f.length>512000 || f[0]!==255 || f[1]!==216 ||
      f[f.length-2]!==255 || f[f.length-1]!==217)) return finish("retry_before_inference");
  const results: Finding[] = [];
  let started=false;
  for (let i=0;i<frames.length;i++) {
    let reservation: Reservation | undefined;
    let reservationCalled=false;
    let ambiguous=false;
    let result: Finding;
    const key=[job.policy_version,job.video_id,job.asset_sha256,job.evidence_revision,i,job.frame_count].join(":");
    try {
      result=await (io.inspect ?? inspectFrame)(frames[i],key,async()=>{
        if (reservationCalled) { ambiguous=true; return false; }
        reservationCalled=true;
        try {
          reservation=await io.reserve(job,i);
        } catch { ambiguous=true; return false; }
        if (reservation==="reserved") started=true;
        return reservation==="reserved";
      });
    } catch { return finish("manual_review"); }
    if (ambiguous) return finish("manual_review");
    if (reservation==="stale") return "stale";
    if (reservation==="quota" && !started) return finish("defer_budget");
    if (reservation!=="reserved" || result.status!=="ok") {
      // A failed/partial inference is never replayed automatically.
      return finish("manual_review");
    }
    results.push(result);
    if (result.finding.category==="prohibited") break;
  }
  const candidate=proposeDecision(results,proven===true);
  if (results.length<frames.length) candidate.needsReview=true;
  return finish("candidate",candidate);
}

type DBConfig = { url: string; serviceKey: string };
/** Call only from a private trusted runtime. The caller selects the original Lovable
 * database, not the R2 bridge database. No credentials go to an app or model. */
export function createSecondaryQueueDB(config: DBConfig, fetcher: typeof fetch=fetch) {
  const url=new URL(config.url);
  if (url.protocol!=="https:" || url.username || url.password || url.pathname!=="/" ||
      url.search || url.hash || !config.serviceKey) throw Error("invalid_db_config");
  async function rpc(name: string, args: Record<string,unknown>) {
    const response=await fetcher(url.origin+"/rest/v1/rpc/"+name,{
      method:"POST",redirect:"error",signal:AbortSignal.timeout(10000),
      headers:{apikey:config.serviceKey,Authorization:"Bearer "+config.serviceKey,"Content-Type":"application/json"},
      body:JSON.stringify(args),
    });
    if(!response.ok) throw Error("secondary_db_unavailable");
    return await response.json();
  }
  return {
    async claim(): Promise<LeasedReviewJob|null> {
      const rows=await rpc("claim_secondary_ai_review_job",{});
      if(!Array.isArray(rows)||rows.length>1) throw Error("invalid_claim");
      return rows[0]??null;
    },
    async reserve(job: LeasedReviewJob,index: number): Promise<Reservation> {
      const result=await rpc("reserve_secondary_ai_job_frame",{p_id:job.id,p_lease:job.lease_id,p_index:index});
      if(!["reserved","quota","duplicate","stale","invalid"].includes(result)) throw Error("invalid_reservation");
      return result;
    },
    async finish(job: LeasedReviewJob,outcome: Outcome,candidate?: Candidate): Promise<boolean> {
      const result=await rpc("finish_secondary_ai_review_job",{p_id:job.id,p_lease:job.lease_id,p_outcome:outcome,p_candidate:candidate??null});
      if(typeof result!=="boolean") throw Error("invalid_finish");
      return result;
    },
  };
}
