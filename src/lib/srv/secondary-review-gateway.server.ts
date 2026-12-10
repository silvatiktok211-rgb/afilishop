// Server-only narrow gateway. No public database credentials, arbitrary RPCs or enforcement.
import { timingSafeEqual, createHash } from "node:crypto";
const DB = "https://mdfmqslxlpwjczleyfjn.supabase.co";
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const SECRET = /^[a-f0-9]{64}$/;
type Env = { SECONDARY_AI_RUNNER_SECRET?: string; SECONDARY_AI_GATEWAY_ENABLED?: string; SUPABASE_URL?: string; SUPABASE_SERVICE_ROLE_KEY?: string };
type Obj = Record<string, unknown>;
type DbResult = { data: unknown; error: { code?: string; message?: string } | null; status: number };
type DbQuery = PromiseLike<DbResult> & {
  eq(column: string, value: string | boolean): DbQuery;
  gt(column: string, value: string): DbQuery;
  in(column: string, values: string[]): DbQuery;
  order(column: string, options: { ascending: boolean }): DbQuery;
  range(from: number, to: number): DbQuery;
  limit(count: number): DbQuery;
  abortSignal(signal: AbortSignal): DbQuery;
};
export type GatewayDbClient = {
  from(table: "secondary_ai_review_jobs" | "social_videos" | "site_settings"): { select(columns: string): DbQuery; upsert?(row: Obj, options: {onConflict: string; ignoreDuplicates: boolean}): {abortSignal(signal: AbortSignal): PromiseLike<DbResult>} };
  rpc(name: "claim_secondary_ai_review_job" | "reserve_secondary_ai_job_frame" | "finish_secondary_ai_review_job", args: Obj): { abortSignal(signal: AbortSignal): PromiseLike<DbResult> };
};
export type GatewayDbFactory = (url: string, key: string) => GatewayDbClient;

// The official SDK is used by the route. Restrict its transport to the original
// database and never forward credentials through a redirect. Opaque secret keys
// belong in apikey, not in a bearer JWT header.
const TRANSPORT_CODES = new Set(["transport_destination","transport_redirect","transport_timeout","transport_invocation","transport_request_context","transport_dns","transport_tls","transport_network","transport_unknown"]);
function classifyTransport(error:unknown):string {
  const e=error instanceof Error?error:null;
  const message=e?.message??"";
  if(e?.name==="AbortError"||e?.name==="TimeoutError"||/\b(?:timeout|timed out|aborted)\b/i.test(message))return "transport_timeout";
  if(/illegal invocation|incorrect this reference/i.test(message))return "transport_invocation";
  if(/different request|outside a request|global scope/i.test(message))return "transport_request_context";
  if(/\b(?:DNS|ENOTFOUND|EAI_AGAIN)\b/i.test(message))return "transport_dns";
  if(/\b(?:TLS|SSL|certificate)\b/i.test(message))return "transport_tls";
  if(/\b(?:network|fetch failed|ECONNRESET|ECONNREFUSED|connection refused)\b/i.test(message))return "transport_network";
  return "transport_unknown";
}
const transportFailure=(code:string)=>Response.json({code,message:"Database transport failure"},{status:502,headers:{"Cache-Control":"no-store"}});
export function createGatewayFetch(url: string, key: string, fetcher: typeof fetch = (input,init)=>globalThis.fetch(input,init)): typeof fetch {
  if (url !== DB) throw Error("invalid_database_origin");
  return async (input, init) => {
    // Cloudflare runtime methods must retain their global invocation context.
    // Normalize URL objects to strings, and never follow a credentialed redirect.
    try {
      const target = new URL(typeof input === "string" ? input : input instanceof URL ? input.href : input.url);
      if (target.origin !== DB || target.username || target.password || target.hash ||
          !target.pathname.startsWith("/rest/v1/")) return transportFailure("transport_destination");
      const headers = new Headers(input instanceof Request ? input.headers : undefined);
      new Headers(init?.headers).forEach((v,k) => headers.set(k,v));
      headers.set("apikey",key);
      if (key.startsWith("sb_secret_")) headers.delete("authorization");
      else headers.set("authorization","Bearer "+key);
      const r=await fetcher(input instanceof Request?input:target.href,{...init,headers,redirect:"manual",signal:init?.signal ?? AbortSignal.timeout(10000)});
      if(r.status>=300&&r.status<400){
        await r.body?.cancel().catch(()=>{});
        return transportFailure("transport_redirect");
      }
      return r;
    }catch(error){return transportFailure(classifyTransport(error));}
  };
}

const SAFE_DB_CODES = new Set(["42501","42P01","42703","28P01","57014","PGRST000","PGRST001","PGRST002","PGRST003","PGRST103","PGRST106","PGRST116","PGRST125","PGRST200","PGRST202","PGRST204","PGRST205","PGRST301","PGRST302","PGRST303","PGRST304"]);
class DbFailure extends Error {
  readonly status: number;
  readonly code: string;
  constructor(result: DbResult) {
    super("db_unavailable");
    const code=result.error?.code??"";
    const isTransport=TRANSPORT_CODES.has(code)||result.status===0;
    this.status=!isTransport&&Number.isInteger(result.status)&&result.status>=100&&result.status<=599?result.status:0;
    this.code=TRANSPORT_CODES.has(code)?code:result.status===0?classifyTransport(new Error(result.error?.message??"")):SAFE_DB_CODES.has(code)?code:"unclassified";
  }
}
async function readResult(query: PromiseLike<DbResult>): Promise<unknown> {
  const result=await query;
  if(result.error||result.status<200||result.status>=300)throw new DbFailure(result);
  return result.data;
}
const obj = (v:unknown):v is Obj => !!v && typeof v==="object" && !Array.isArray(v);
const id = (v:unknown):v is string => typeof v==="string" && UUID.test(v);
const exact = (v:Obj, keys:string[]) => Object.keys(v).length===keys.length && keys.every(k=>Object.hasOwn(v,k));
const response = (status:number, data:unknown) => Response.json(data,{status,headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
const digest = (v:string) => createHash("sha256").update(v).digest();
function validCandidate(v:unknown) {
  if(!obj(v)||!exact(v,["labels","needsReview","suggestTemporaryHide","notifyCreatorAfterConfirmation"])||
    !Array.isArray(v.labels)||v.labels.length>3||new Set(v.labels).size!==v.labels.length||
    !v.labels.every(x=>["sensitive_conflict","dangerous_activity","age_18"].includes(x))||
    typeof v.needsReview!=="boolean"||typeof v.suggestTemporaryHide!=="boolean"||
    typeof v.notifyCreatorAfterConfirmation!=="boolean") return false;
  const flagged=v.labels.length>0||v.suggestTemporaryHide;
  return v.notifyCreatorAfterConfirmation===flagged && (!flagged||v.needsReview);
}
async function body(request:Request):Promise<unknown>{
  if(!request.headers.get("content-type")?.toLowerCase().startsWith("application/json")||!request.body)throw Error("bad_body");
  if(Number(request.headers.get("content-length"))>4096)throw Error("too_large");
  const reader=request.body.getReader(); const chunks:Uint8Array[]=[]; let size=0;
  try { for(;;){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>4096)throw Error("too_large");chunks.push(value);} }
  finally {await reader.cancel().catch(()=>{});}
  return JSON.parse(Buffer.concat(chunks,size).toString("utf8"));
}
export async function handleSecondaryReview(request:Request,env:Env,makeDb:GatewayDbFactory,useDatabaseControl=false):Promise<Response>{
  if(request.method!=="POST")return response(405,{error:"method"});
  const secret=env.SECONDARY_AI_RUNNER_SECRET;
  if(!secret||!SECRET.test(secret))return response(503,{error:"not_configured"});
  const supplied=request.headers.get("x-secondary-review-secret")??"";
  if(!SECRET.test(supplied)||!timingSafeEqual(digest(supplied),digest(secret)))return response(401,{error:"unauthorized"});
  let p:unknown; try{p=await body(request);}catch{return response(400,{error:"invalid_body"});}
  if(!obj(p))return response(400,{error:"invalid_payload"});
  if(env.SUPABASE_URL?.replace(/\/$/,"")!==DB||!env.SUPABASE_SERVICE_ROLE_KEY)return response(503,{error:"not_configured"});
  const key=env.SUPABASE_SERVICE_ROLE_KEY;
  let enabled=env.SECONDARY_AI_GATEWAY_ENABLED==="true";
  let db: GatewayDbClient | undefined;
  const client=()=>db??=makeDb(DB,key);
  const timeout=()=>AbortSignal.timeout(10000);
  const rpc=(name: Parameters<GatewayDbClient["rpc"]>[0],args:Obj)=>
    readResult(client().rpc(name,args).abortSignal(timeout()));
  const isCheck=p.op==="check"&&exact(p,["op"]);
  try {
    // The admin-only site_settings key provides a reversible control without editing secrets.
    // Absent or invalid control fails closed for the production route.
    let pilot: {videoId:string; ownerId:string}|null=null;
    let allMode=false;
    if(useDatabaseControl){
      const rows=await readResult(client().from("site_settings").select("value").eq("key","secondary_visual_review_control").limit(1).abortSignal(timeout()));
      if(!Array.isArray(rows)||rows.length>1)throw Error("invalid_control");
      const cfg=rows[0]?.value;
      // Legacy pilot is deliberately the default: global mode requires an explicit
      // server-side change and cannot be enabled by an app user.
      const scope=obj(cfg)?cfg.scope:undefined;
      allMode=obj(cfg)&&cfg.enabled===true&&scope==="all";
      const pilotMode=obj(cfg)&&cfg.enabled===true&&(scope===undefined||scope==="pilot")&&id(cfg.pilot_video_id)&&id(cfg.pilot_owner_id);
      enabled=allMode||pilotMode;
      if(pilotMode&&obj(cfg))pilot={videoId:cfg.pilot_video_id as string,ownerId:cfg.pilot_owner_id as string};
    }
    // Authenticated read-only connectivity probe; never claims a job.
    if(isCheck){
      // Read at most one ID, discard it, and never claim or modify any job.
      const rows=await readResult(client().from("secondary_ai_review_jobs").select("id").limit(1).abortSignal(timeout()));
      if(!Array.isArray(rows))throw Error("invalid_check_response");
      return response(200,{ok:true,enabled,scope:enabled?(allMode?"all":"pilot"):"disabled"});
    }
    if(!enabled)return response(503,{error:"gateway_disabled"});
    // Only the explicitly selected pilot publication is exposed, not arbitrary IDs.
    const pilotRow=async()=>{
      if(!pilot)return null;
      const rows=await readResult(client().from("social_videos").select("id,user_id,video_url,is_active,moderation_disabled").eq("id",pilot.videoId).eq("user_id",pilot.ownerId).eq("is_active",true).eq("moderation_disabled",false).limit(1).abortSignal(timeout()));
      if(!Array.isArray(rows)||rows.length!==1)return null;
      const r=rows[0];
      if(!obj(r)||r.id!==pilot.videoId||r.user_id!==pilot.ownerId||typeof r.video_url!=="string"||r.video_url.length>4096||r.is_active!==true||r.moderation_disabled!==false)return null;
      return {id:r.id,user_id:r.user_id,video_url:r.video_url,is_active:true,moderation_disabled:false};
    };
    if(p.op==="pilot_source"&&exact(p,["op"])){
      if(!pilot)return response(200,null);
      const existing=await readResult(client().from("secondary_ai_review_jobs").select("id").eq("video_id",pilot.videoId).eq("evidence_revision",pilot.videoId).eq("policy_version","secondary-v1").limit(1).abortSignal(timeout()));
      if(!Array.isArray(existing))throw Error("invalid_pilot_state");
      return response(200,existing.length?null:await pilotRow());
    }
    if(p.op==="pilot_enqueue"&&exact(p,["op","video_id","asset_sha256"])&&pilot&&p.video_id===pilot.videoId&&typeof p.asset_sha256==="string"&&/^[a-f0-9]{64}$/.test(p.asset_sha256)){
      if(!await pilotRow())return response(409,{error:"stale"});
      const existing=await readResult(client().from("secondary_ai_review_jobs").select("id").eq("video_id",pilot.videoId).eq("evidence_revision",pilot.videoId).eq("policy_version","secondary-v1").limit(1).abortSignal(timeout()));
      if(!Array.isArray(existing))throw Error("invalid_pilot_state");
      if(existing.length)return response(200,true);
      const table=client().from("secondary_ai_review_jobs");
      if(!table.upsert)throw Error("missing_pilot_writer");
      await readResult(table.upsert({video_id:pilot.videoId,asset_sha256:p.asset_sha256,policy_version:"secondary-v1",evidence_revision:pilot.videoId,priority:1,frame_count:3},{onConflict:"video_id,asset_sha256,policy_version,evidence_revision",ignoreDuplicates:true}).abortSignal(timeout()));
      return response(200,true);
    }
    // Only a private, authenticated runner can discover or enqueue media.
    // This endpoint never accepts an arbitrary media URL as a source.
    if(p.op==="all_source"&&exact(p,["op","page"])&&
      typeof p.page==="number"&&Number.isInteger(p.page)&&p.page>=0&&p.page<200) {
      if(!allMode)return response(200,{sources:[],has_more:false});
      const pageSize=25;
      const rows=await readResult(client().from("social_videos")
        .select("id,user_id,video_url,is_active,moderation_disabled")
        .eq("is_active",true).eq("moderation_disabled",false)
        .order("created_at",{ascending:false}).range(p.page*pageSize,p.page*pageSize+pageSize-1)
        .abortSignal(timeout()));
      if(!Array.isArray(rows)||rows.length>pageSize)throw Error("invalid_sources");
      const sources=rows.map(r=>{
        if(!obj(r)||!id(r.id)||!id(r.user_id)||typeof r.video_url!=="string"||
          r.video_url.length>4096||r.is_active!==true||r.moderation_disabled!==false)throw Error("invalid_source");
        return {id:r.id,user_id:r.user_id,video_url:r.video_url,is_active:true,moderation_disabled:false};
      });
      if(!sources.length)return response(200,{sources:[],has_more:false});
      const jobs=await readResult(client().from("secondary_ai_review_jobs")
        .select("video_id").eq("policy_version","secondary-v1")
        .in("video_id",sources.map(r=>r.id)).limit(1000).abortSignal(timeout()));
      if(!Array.isArray(jobs)||jobs.length>1000)throw Error("invalid_jobs");
      const reviewed=new Set(jobs.map(j=>obj(j)&&id(j.video_id)?j.video_id:null));
      return response(200,{sources:sources.filter(r=>!reviewed.has(r.id)),has_more:rows.length===pageSize});
    }
    if(p.op==="all_enqueue"&&exact(p,["op","video_id","video_url","asset_sha256"])&&allMode&&
      id(p.video_id)&&typeof p.video_url==="string"&&p.video_url.length<=4096&&
      typeof p.asset_sha256==="string"&&/^[a-f0-9]{64}$/.test(p.asset_sha256)){
      // Re-read current authoritative media metadata to prevent queuing bytes
      // from a video that changed after the runner downloaded them.
      const rows=await readResult(client().from("social_videos")
        .select("id,user_id,video_url,is_active,moderation_disabled")
        .eq("id",p.video_id).eq("is_active",true).eq("moderation_disabled",false)
        .limit(1).abortSignal(timeout()));
      if(!Array.isArray(rows)||rows.length!==1||!obj(rows[0])||
        rows[0].video_url!==p.video_url||!id(rows[0].user_id))return response(409,{error:"stale"});
      const table=client().from("secondary_ai_review_jobs");
      if(!table.upsert)throw Error("missing_writer");
      await readResult(table.upsert({
        video_id:p.video_id,asset_sha256:p.asset_sha256,
        policy_version:"secondary-v1",evidence_revision:p.video_id,
        priority:1,frame_count:3
      },{onConflict:"video_id,asset_sha256,policy_version,evidence_revision",ignoreDuplicates:true}).abortSignal(timeout()));
      return response(200,true);
    }
    if(p.op==="claim"&&exact(p,["op"])){
      // While in the one-publication pilot, do not start another queued publication.
      // The dedicated worker is serialized by its workflow concurrency group.
      if(pilot){
        const pending=await readResult(client().from("secondary_ai_review_jobs").select("video_id,evidence_revision").eq("status","pending").limit(2).abortSignal(timeout()));
        if(!Array.isArray(pending)||pending.length!==1||pending[0]?.video_id!==pilot.videoId||pending[0]?.evidence_revision!==pilot.videoId)return response(200,null);
      }
      const rows=await rpc("claim_secondary_ai_review_job",{});
      if(!Array.isArray(rows)||rows.length>1)throw Error("invalid_claim");
      if(!rows.length)return response(200,null);
      const j=rows[0];
      if(!obj(j)||![j.id,j.video_id,j.evidence_revision,j.lease_id].every(id)||
        typeof j.asset_sha256!=="string"||!/^[a-f0-9]{64}$/.test(j.asset_sha256)||
        j.policy_version!=="secondary-v1"||![3,5].includes(j.frame_count as number))throw Error("invalid_claim");
      return response(200,{id:j.id,video_id:j.video_id,asset_sha256:j.asset_sha256,policy_version:j.policy_version,
        evidence_revision:j.evidence_revision,frame_count:j.frame_count,lease_id:j.lease_id});
    }
    if(!id(p.job_id)||!id(p.lease_id))return response(400,{error:"invalid_lease"});
    const args={p_id:p.job_id,p_lease:p.lease_id};
    if(p.op==="reserve"&&exact(p,["op","job_id","lease_id","index"])&&
      typeof p.index==="number"&&Number.isInteger(p.index)&&p.index>=0&&p.index<5){
      const r=await rpc("reserve_secondary_ai_job_frame",{...args,p_index:p.index});
      if(!["reserved","quota","duplicate","stale","invalid"].includes(r as string))throw Error("invalid_reservation");
      return response(200,r);
    }
    if(p.op==="finish"&&exact(p,["op","job_id","lease_id","outcome","candidate"])&&
      ["candidate","manual_review","retry_before_inference","defer_budget"].includes(p.outcome as string)&&
      (p.outcome==="candidate"?validCandidate(p.candidate):p.candidate===null)){
      const r=await rpc("finish_secondary_ai_review_job",{...args,p_outcome:p.outcome,p_candidate:p.candidate});
      if(typeof r!=="boolean")throw Error("invalid_finish");
      return response(200,r);
    }
    if(p.op==="get_video"&&exact(p,["op","job_id","lease_id"])){
      // No caller-supplied video ID. Only the active, unexpired, matching lease may read its video.
      const jobs=await readResult(client().from("secondary_ai_review_jobs").select("video_id")
        .eq("id",p.job_id).eq("lease_id",p.lease_id).eq("status","processing")
        .eq("policy_version","secondary-v1").gt("lease_until",new Date().toISOString()).limit(1).abortSignal(timeout()));
      if(!Array.isArray(jobs)||jobs.length!==1||!id(jobs[0]?.video_id))return response(409,{error:"stale"});
      const rows=await readResult(client().from("social_videos").select("id,user_id,video_url,is_active,moderation_disabled")
        .eq("id",jobs[0].video_id).eq("is_active",true).eq("moderation_disabled",false).limit(1).abortSignal(timeout()));
      if(!Array.isArray(rows)||rows.length!==1)return response(404,{error:"unavailable"});
      const r=rows[0];
      if(!obj(r)||r.id!==jobs[0].video_id||!id(r.user_id)||typeof r.video_url!=="string"||
        r.video_url.length>4096||r.is_active!==true||r.moderation_disabled!==false)return response(404,{error:"unavailable"});
      return response(200,{id:r.id,user_id:r.user_id,video_url:r.video_url,is_active:true,moderation_disabled:false});
    }
    return response(400,{error:"invalid_operation"});
  }catch(error){
    // Only an authenticated read-only probe receives safe, enumerated diagnostics.
    // Never expose upstream message, hint, details, URL, header, or payload.
    if(isCheck)return response(503,{error:"gateway_unavailable",db_status:error instanceof DbFailure?error.status:0,db_code:error instanceof DbFailure?error.code:"network_or_client"});
    return response(503,{error:"gateway_unavailable"});
  }
}
