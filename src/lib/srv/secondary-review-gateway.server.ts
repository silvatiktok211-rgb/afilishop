// Server-only narrow gateway. No public database credentials, arbitrary RPCs or enforcement.
import { timingSafeEqual, createHash } from "node:crypto";
const DB = "https://mdfmqslxlpwjczleyfjn.supabase.co";
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const SECRET = /^[a-f0-9]{64}$/;
type Env = { SECONDARY_AI_RUNNER_SECRET?: string; SECONDARY_AI_GATEWAY_ENABLED?: string; SUPABASE_URL?: string; SUPABASE_SERVICE_ROLE_KEY?: string };
type Obj = Record<string, unknown>;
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
export async function handleSecondaryReview(request:Request,env:Env=process.env,fetcher:typeof fetch=fetch):Promise<Response>{
  if(request.method!=="POST")return response(405,{error:"method"});
  const secret=env.SECONDARY_AI_RUNNER_SECRET;
  if(!secret||!SECRET.test(secret))return response(503,{error:"not_configured"});
  const supplied=request.headers.get("x-secondary-review-secret")??"";
  if(!SECRET.test(supplied)||!timingSafeEqual(digest(supplied),digest(secret)))return response(401,{error:"unauthorized"});
  let p:unknown; try{p=await body(request);}catch{return response(400,{error:"invalid_body"});}
  if(!obj(p))return response(400,{error:"invalid_payload"});
  if(env.SUPABASE_URL?.replace(/\/$/,"")!==DB||!env.SUPABASE_SERVICE_ROLE_KEY)return response(503,{error:"not_configured"});
  const key=env.SUPABASE_SERVICE_ROLE_KEY;
  const enabled=env.SECONDARY_AI_GATEWAY_ENABLED==="true";
  async function rest(path:string,args?:Obj):Promise<unknown>{
    const r=await fetcher(DB+"/rest/v1/"+path,{method:args?"POST":"GET",redirect:"error",signal:AbortSignal.timeout(10000),
      headers:{apikey:key!,Authorization:"Bearer "+key,"Content-Type":"application/json"},...(args?{body:JSON.stringify(args)}:{})});
    if(!r.ok)throw Error("db_unavailable");
    return r.json();
  }
  try {
    // Authenticated read-only connectivity probe; never claims a job.
    if(p.op==="check"&&exact(p,["op"])){
      await rest("secondary_ai_review_jobs?select=id&limit=0");
      return response(200,{ok:true,enabled});
    }
    if(!enabled)return response(503,{error:"gateway_disabled"});
    if(p.op==="claim"&&exact(p,["op"])){
      const rows=await rest("rpc/claim_secondary_ai_review_job",{});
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
      const r=await rest("rpc/reserve_secondary_ai_job_frame",{...args,p_index:p.index});
      if(!["reserved","quota","duplicate","stale","invalid"].includes(r as string))throw Error("invalid_reservation");
      return response(200,r);
    }
    if(p.op==="finish"&&exact(p,["op","job_id","lease_id","outcome","candidate"])&&
      ["candidate","manual_review","retry_before_inference","defer_budget"].includes(p.outcome as string)&&
      (p.outcome==="candidate"?validCandidate(p.candidate):p.candidate===null)){
      const r=await rest("rpc/finish_secondary_ai_review_job",{...args,p_outcome:p.outcome,p_candidate:p.candidate});
      if(typeof r!=="boolean")throw Error("invalid_finish");
      return response(200,r);
    }
    if(p.op==="get_video"&&exact(p,["op","job_id","lease_id"])){
      // No caller-supplied video ID. Only the active, unexpired, matching lease may read its video.
      const q=new URLSearchParams({select:"video_id",id:"eq."+p.job_id,lease_id:"eq."+p.lease_id,status:"eq.processing",
        policy_version:"eq.secondary-v1",lease_until:"gt."+new Date().toISOString(),limit:"1"});
      const jobs=await rest("secondary_ai_review_jobs?"+q);
      if(!Array.isArray(jobs)||jobs.length!==1||!id(jobs[0]?.video_id))return response(409,{error:"stale"});
      const v=new URLSearchParams({select:"id,user_id,video_url,is_active,moderation_disabled",id:"eq."+jobs[0].video_id,
        is_active:"eq.true",moderation_disabled:"eq.false",limit:"1"});
      const rows=await rest("social_videos?"+v);
      if(!Array.isArray(rows)||rows.length!==1)return response(404,{error:"unavailable"});
      const r=rows[0];
      if(!obj(r)||r.id!==jobs[0].video_id||!id(r.user_id)||typeof r.video_url!=="string"||
        r.video_url.length>4096||r.is_active!==true||r.moderation_disabled!==false)return response(404,{error:"unavailable"});
      return response(200,{id:r.id,user_id:r.user_id,video_url:r.video_url,is_active:true,moderation_disabled:false});
    }
    return response(400,{error:"invalid_operation"});
  }catch{return response(503,{error:"gateway_unavailable"});}
}
