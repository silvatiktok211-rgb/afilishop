// Dedicated gateway client. Never forwards its secret to media or inference hosts.
import type { LeasedReviewJob, QueueIO } from "./secondary-review-queue.server.ts";
export const RUNNER_ENDPOINT = "https://afilishop.lovable.app/api/public/secondary-review";
const SAFE_CODES=new Set(["42501","42P01","42703","28P01","57014","PGRST000","PGRST001","PGRST002","PGRST003","PGRST103","PGRST106","PGRST116","PGRST125","PGRST200","PGRST202","PGRST204","PGRST205","PGRST301","PGRST302","PGRST303","PGRST304","unclassified","network_or_client","transport_destination","transport_redirect","transport_timeout","transport_invocation","transport_request_context","transport_dns","transport_tls","transport_network","transport_unknown"]);
const SAFE_ERRORS=new Set(["not_configured","unauthorized","invalid_body","invalid_payload","gateway_unavailable","gateway_disabled","method"]);
export class GatewayCheckFailure extends Error {
  constructor(status:number,detail:unknown=null){
    const d=detail&&typeof detail==="object"?detail as Record<string,unknown>:{};
    const validStatus=(n:unknown)=>typeof n==="number"&&Number.isInteger(n)&&n>=100&&n<=599?n:0;
    const reason=typeof d.error==="string"&&SAFE_ERRORS.has(d.error)?d.error:"unclassified";
    const dbCode=typeof d.db_code==="string"&&SAFE_CODES.has(d.db_code)?d.db_code:"unclassified";
    super("Gateway check failed: HTTP "+validStatus(status)+"; reason="+reason+"; database HTTP="+validStatus(d.db_status)+"; database code="+dbCode);
  }
}
async function diagnosticBody(r:Response):Promise<unknown>{
  const reader=r.body?.getReader();
  if(!reader)return null;
  let size=0;
  const chunks:Uint8Array[]=[];
  try{
    for(;;){
      const {done,value}=await reader.read();if(done)break;
      size+=value.length;if(size>4096)return null;chunks.push(value);
    }
    return JSON.parse(Buffer.concat(chunks,size).toString("utf8"));
  }catch{return null;}finally{await reader.cancel().catch(()=>{});}
}
export function createSecondaryGateway(endpoint:string,secret:string,fetcher:typeof fetch=fetch){
  if(endpoint!==RUNNER_ENDPOINT||!/^[a-f0-9]{64}$/.test(secret))throw Error("invalid_gateway_config");
  async function call(payload:Record<string,unknown>){
    const r=await fetcher(endpoint,{method:"POST",redirect:"error",signal:AbortSignal.timeout(15000),
      headers:{"Content-Type":"application/json","x-secondary-review-secret":secret},body:JSON.stringify(payload)});
    if(!r.ok){
      if(payload.op==="check")throw new GatewayCheckFailure(r.status,await diagnosticBody(r));
      throw Error("gateway_request_failed");
    }
    return r.json();
  }
  const lease=(j:LeasedReviewJob)=>({job_id:j.id,lease_id:j.lease_id});
  const claim:QueueIO["claim"]=async()=>{
    const r=await call({op:"claim"});
    if(r!==null&&(!r||typeof r!=="object"||Array.isArray(r)))throw Error("invalid_claim");
    return r;
  };
  const reserve:QueueIO["reserve"]=async(j,index)=>{
    const r=await call({op:"reserve",...lease(j),index});
    if(!["reserved","quota","duplicate","stale","invalid"].includes(r))throw Error("invalid_reservation");
    return r;
  };
  const finish:QueueIO["finish"]=async(j,outcome,candidate)=>{
    const r=await call({op:"finish",...lease(j),outcome,candidate:candidate??null});
    if(typeof r!=="boolean")throw Error("invalid_finish");
    return r;
  };
  return {claim,reserve,finish,
    async pilotSource(){const r=await call({op:"pilot_source"});if(r!==null&&(!r||typeof r!=="object"||Array.isArray(r)))throw Error("invalid_pilot_source");return r;},
    async pilotEnqueue(id:string,digest:string){const r=await call({op:"pilot_enqueue",video_id:id,asset_sha256:digest});if(r!==true)throw Error("pilot_enqueue_failed");},
    async allSource(page:number){
      const r=await call({op:"all_source",page});
      if(!r||!Array.isArray(r.sources)||r.sources.length>25||typeof r.has_more!=="boolean")throw Error("invalid_global_source");
      return r as {sources:Array<{id:string;user_id:string;video_url:string;is_active:boolean;moderation_disabled:boolean}>;has_more:boolean};
    },
    async allEnqueue(row:{id:string;video_url:string},assetSha256:string){
      const r=await call({op:"all_enqueue",video_id:row.id,video_url:row.video_url,asset_sha256:assetSha256});
      if(r!==true)throw Error("all_enqueue_failed");
    },
    async getVideo(j:LeasedReviewJob){
      const r=await call({op:"get_video",...lease(j)});
      if(!r||r.id!==j.video_id)throw Error("invalid_video");
      return r;
    },
    async check(){
      try{
        const r=await call({op:"check"});
        if(r?.ok!==true||typeof r.enabled!=="boolean"||
          !["all","pilot","disabled"].includes(r.scope)||
          (r.enabled===false)!==(r.scope==="disabled"))throw new GatewayCheckFailure(200);
        return {enabled:r.enabled as boolean,scope:r.scope as "all"|"pilot"|"disabled"};
      }catch(error){
        if(error instanceof GatewayCheckFailure)throw error;
        throw new GatewayCheckFailure(0,{db_code:"network_or_client"});
      }
    }
  };
}
