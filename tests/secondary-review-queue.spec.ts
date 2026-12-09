import assert from "node:assert/strict";
import test from "node:test";
import { runOneSecondaryJob, createSecondaryQueueDB, type QueueIO, type LeasedReviewJob } from "../src/lib/srv/secondary-review-queue.server.ts";
const id="11111111-1111-1111-1111-111111111111";
const job: LeasedReviewJob={id,video_id:id,asset_sha256:"a".repeat(64),policy_version:"secondary-v1",evidence_revision:id,frame_count:3,lease_id:id};
const frame=new Uint8Array([255,216,255,217]);
function setup(overrides: Partial<QueueIO>={}) {
  const events: unknown[][]=[];
  const io: QueueIO={
    claim:async()=>job,
    reserve:async(_,i)=>{events.push(["reserve",i]);return "reserved";},
    finish:async(_,outcome,candidate)=>{events.push(["finish",outcome,candidate]);return true;},
    extractVerifiedFrames:async()=>[frame,frame,frame],
    verifiedSyntheticOrigin:async()=>false,
    inspect:async(_,key,reserve)=>{
      if(!await reserve(25,"2026-12-09",key)) return {status:"unavailable",reason:"budget_or_duplicate"};
      events.push(["inference"]);
      return {status:"ok",finding:{category:"none",synthetic_suspicion:false}};
    },
    ...overrides,
  };
  return {io,events};
}
test("idle queue does not extract or reserve",async()=>{
  const {io,events}=setup({claim:async()=>null});
  assert.equal(await runOneSecondaryJob(io),"idle");assert.deepEqual(events,[]);
});
test("successful leased job reserves each frame and saves advisory candidate only",async()=>{
  const {io,events}=setup();
  assert.equal(await runOneSecondaryJob(io),"candidate");
  assert.equal(events.filter(e=>e[0]==="inference").length,3);
  assert.deepEqual(events.at(-1),["finish","candidate",{labels:[],needsReview:false,suggestTemporaryHide:false,notifyCreatorAfterConfirmation:false}]);
});
test("quota before first reservation defers without inference",async()=>{
  const {io,events}=setup({reserve:async()=>"quota"});
  assert.equal(await runOneSecondaryJob(io),"defer_budget");
  assert.equal(events.filter(e=>e[0]==="inference").length,0);
});
test("quota after first inference moves to manual review without replay",async()=>{
  const {io,events}=setup({reserve:async(_,i)=>i===0?"reserved":"quota"});
  assert.equal(await runOneSecondaryJob(io),"manual_review");
  assert.equal(events.filter(e=>e[0]==="inference").length,1);
});
test("expired lease stops without stale completion",async()=>{
  const {io,events}=setup({reserve:async()=>"stale"});
  assert.equal(await runOneSecondaryJob(io),"stale");assert.deepEqual(events,[]);
});
test("duplicate or unknown reservation is never automatically retried",async()=>{
  for(const reserve of [async()=>("duplicate" as const),async()=>{throw Error("uncertain transaction");}]){
    const {io,events}=setup({reserve});
    assert.equal(await runOneSecondaryJob(io),"manual_review");
    assert.equal(events.filter(e=>e[0]==="inference").length,0);
  }
});
test("invalid decoded frame retries before inference only",async()=>{
  const {io,events}=setup({extractVerifiedFrames:async()=>[frame,frame,new Uint8Array([1])]});
  assert.equal(await runOneSecondaryJob(io),"retry_before_inference");
  assert.equal(events.filter(e=>e[0]==="reserve").length,0);
});
test("failed inference does not retry automatically",async()=>{
  const {io,events}=setup({inspect:async(_,key,reserve)=>{
    await reserve(25,"2026-12-09",key);
    return {status:"unavailable",reason:"http_429"};
  }});
  assert.equal(await runOneSecondaryJob(io),"manual_review");
  assert.equal(events.filter(e=>e[0]==="reserve").length,1);
});
test("database adapter binds reserve and finish to lease; no public request",async()=>{
  const calls: {url:string;body:unknown}[]=[];
  const db=createSecondaryQueueDB({url:"https://example.test",serviceKey:"mock"},async(url,init)=>{
    const u=String(url);assert.equal(init?.redirect,"error");
    assert.equal(new Headers(init?.headers).get("authorization"),"Bearer mock");
    calls.push({url:u,body:JSON.parse(String(init?.body))});
    return Response.json(u.endsWith("/claim_secondary_ai_review_job")?[job]:u.endsWith("/reserve_secondary_ai_job_frame")?"reserved":true);
  });
  assert.deepEqual(await db.claim(),job);assert.equal(await db.reserve(job,1),"reserved");assert.equal(await db.finish(job,"manual_review"),true);
  assert.deepEqual(calls[1].body,{p_id:job.id,p_lease:job.lease_id,p_index:1});
  assert.deepEqual(calls[2].body,{p_id:job.id,p_lease:job.lease_id,p_outcome:"manual_review",p_candidate:null});
});
