import test from "node:test";
import assert from "node:assert/strict";
import { handleSecondaryReview } from "../src/lib/srv/secondary-review-gateway.server.ts";
import { createSecondaryGateway, RUNNER_ENDPOINT } from "../src/lib/srv/secondary-review-gateway-client.server.ts";
import { createWorker, assetDigest } from "../scripts/secondary-ai-worker.ts";
import { execFileSync } from "node:child_process";
const secret="a".repeat(64), jobId="11111111-1111-1111-1111-111111111111", lease="22222222-2222-2222-2222-222222222222";
const vid="33333333-3333-3333-3333-333333333333", owner="44444444-4444-4444-4444-444444444444";
const db="https://mdfmqslxlpwjczleyfjn.supabase.co";
const env={SECONDARY_AI_RUNNER_SECRET:secret,SECONDARY_AI_GATEWAY_ENABLED:"true",SUPABASE_URL:db,SUPABASE_SERVICE_ROLE_KEY:"fake-db"};
const request=(p:unknown,s=secret)=>new Request(RUNNER_ENDPOINT,{method:"POST",headers:{"Content-Type":"application/json","x-secondary-review-secret":s},body:JSON.stringify(p)});
const never:typeof fetch=async()=>{throw Error("unexpected_database_access")};
const row={id:vid,user_id:owner,video_url:"https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos/"+owner+"/p.jpg",is_active:true,moderation_disabled:false};
test("missing config, invalid secret and disabled gateway deny processing",async()=>{
  assert.equal((await handleSecondaryReview(request({op:"claim"}),{},never)).status,503);
  assert.equal((await handleSecondaryReview(request({op:"claim"},"b".repeat(64)),env,never)).status,401);
  assert.equal((await handleSecondaryReview(request({op:"claim"}),{...env,SECONDARY_AI_GATEWAY_ENABLED:"false"},never)).status,503);
  assert.equal((await handleSecondaryReview(request({op:"claim"}),{...env,SUPABASE_URL:"https://example.org"},never)).status,503);
});
test("strict allowlist, bounded payload, rejects arbitrary video IDs and forged provenance",async()=>{
  const bad=[{op:"sql",job_id:jobId,lease_id:lease},{op:"get_video",job_id:jobId,lease_id:lease,video_id:vid},
    {op:"reserve",job_id:jobId,lease_id:lease,index:5},{op:"claim",extra:1},
    {op:"finish",job_id:jobId,lease_id:lease,outcome:"candidate",candidate:{labels:["ai_generated"],needsReview:true,suggestTemporaryHide:false,notifyCreatorAfterConfirmation:true}},
    {op:"finish",job_id:jobId,lease_id:lease,outcome:"manual_review",candidate:{}},{op:"claim",x:"a".repeat(5000)}];
  for(const p of bad)assert.equal((await handleSecondaryReview(request(p),env,never)).status,400);
});
test("read-only check works while disabled, no claim",async()=>{
  const r=await handleSecondaryReview(request({op:"check"}),{...env,SECONDARY_AI_GATEWAY_ENABLED:"false"},async(url,init)=>{
    assert.equal(String(url),db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=0");
    assert.equal(init?.method,"GET");return Response.json([]);
  });
  assert.deepEqual(await r.json(),{ok:true,enabled:false});
  assert.equal(r.headers.get("cache-control"),"no-store");
});
test("get_video is bound to active lease and strips extra fields",async()=>{
  let n=0;
  const fetcher:typeof fetch=async(url)=>{
    const u=new URL(String(url));n++;
    if(n===1){assert.equal(u.searchParams.get("id"),"eq."+jobId);assert.equal(u.searchParams.get("lease_id"),"eq."+lease);assert.equal(u.searchParams.get("status"),"eq.processing");assert.ok(u.searchParams.get("lease_until")?.startsWith("gt."));return Response.json([{video_id:vid}]);}
    assert.equal(u.searchParams.get("id"),"eq."+vid);return Response.json([{...row,private:"never"}]);
  };
  const r=await handleSecondaryReview(request({op:"get_video",job_id:jobId,lease_id:lease}),env,fetcher);
  assert.deepEqual(await r.json(),row);assert.equal(n,2);
  n=0;const stale=await handleSecondaryReview(request({op:"get_video",job_id:jobId,lease_id:lease}),env,async()=>{n++;return Response.json([]);});
  assert.equal(stale.status,409);assert.equal(n,1);
});
test("gateway client pins destination and rejects redirects",async()=>{
  assert.throws(()=>createSecondaryGateway("https://example.org",secret));
  const c=createSecondaryGateway(RUNNER_ENDPOINT,secret,async(url,init)=>{
    assert.equal(url,RUNNER_ENDPOINT);assert.equal(init?.redirect,"error");
    assert.equal(new Headers(init?.headers).get("x-secondary-review-secret"),secret);return new Response(null,{status:302});
  });await assert.rejects(c.claim());
});
test("worker via gateway decodes actual JPEG, reserves and saves advisory result without DB key",async()=>{
  const jpeg=execFileSync("ffmpeg",["-v","error","-f","lavfi","-i","color=c=blue:s=32x32","-frames:v","1","-c:v","mjpeg","-threads","1","-f","image2pipe","pipe:1"]);
  const job={id:jobId,video_id:vid,lease_id:lease,evidence_revision:owner,asset_sha256:assetDigest([jpeg]),policy_version:"secondary-v1",frame_count:3};
  const calls:string[]=[];
  const worker=createWorker({runnerSecret:secret,runnerEndpoint:RUNNER_ENDPOINT,storageOrigin:"https://"+"b".repeat(32)+".r2.cloudflarestorage.com",aiAccount:"a".repeat(32),aiToken:"fake-ai"},async(url,init)=>{
    const headers=new Headers(init?.headers);
    if(String(url)===RUNNER_ENDPOINT){
      assert.equal(headers.get("x-secondary-review-secret"),secret);
      const p=JSON.parse(String(init?.body));calls.push(p.op);
      if(p.op==="claim")return Response.json(job);
      assert.equal(p.job_id,jobId);assert.equal(p.lease_id,lease);
      if(p.op==="get_video")return Response.json(row);
      if(p.op==="reserve")return Response.json("reserved");
      if(p.op==="finish"){assert.equal(p.outcome,"candidate");assert.deepEqual(p.candidate.labels,[]);return Response.json(true);}
    }
    assert.equal(headers.get("x-secondary-review-secret"),null);assert.equal(headers.get("apikey"),null);
    if(String(url)===row.video_url)return new Response(jpeg);
    if(String(url).startsWith("https://api.cloudflare.com/"))return Response.json({success:true,result:{response:"Category: none\nSynthetic Suspicion: False"}});
    throw Error("unexpected_url");
  });
  await assert.rejects(worker.enqueue(vid,owner,1));
  assert.equal(await worker.run(),"candidate");assert.deepEqual(calls,["claim","get_video","get_video","reserve","finish"]);
});
