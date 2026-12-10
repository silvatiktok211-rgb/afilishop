// Dedicated gateway client. Never forwards its secret to media or inference hosts.
import type { LeasedReviewJob, QueueIO } from "./secondary-review-queue.server.ts";
export const RUNNER_ENDPOINT = "https://afilishop.lovable.app/api/public/secondary-review";
export function createSecondaryGateway(endpoint:string,secret:string,fetcher:typeof fetch=fetch){
  if(endpoint!==RUNNER_ENDPOINT||!/^[a-f0-9]{64}$/.test(secret))throw Error("invalid_gateway_config");
  async function call(payload:Record<string,unknown>){
    const r=await fetcher(endpoint,{method:"POST",redirect:"error",signal:AbortSignal.timeout(15000),
      headers:{"Content-Type":"application/json","x-secondary-review-secret":secret},body:JSON.stringify(payload)});
    if(!r.ok)throw Error("gateway_request_failed");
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
    async getVideo(j:LeasedReviewJob){
      const r=await call({op:"get_video",...lease(j)});
      if(!r||r.id!==j.video_id)throw Error("invalid_video");
      return r;
    },
    async check(){
      const r=await call({op:"check"});
      if(r?.ok!==true||typeof r.enabled!=="boolean")throw Error("invalid_check");
      return {enabled:r.enabled as boolean};
    }
  };
}
