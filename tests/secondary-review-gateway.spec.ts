import test from "node:test";
import assert from "node:assert/strict";
import { handleSecondaryReview as handleGateway, createGatewayFetch } from "../src/lib/srv/secondary-review-gateway.server.ts";
import type { GatewayDbFactory, GatewayDbClient } from "../src/lib/srv/secondary-review-gateway.server.ts";
import { createSecondaryGateway, RUNNER_ENDPOINT } from "../src/lib/srv/secondary-review-gateway-client.server.ts";
import { createWorker, assetDigest } from "../scripts/secondary-ai-worker.ts";
import { execFileSync } from "node:child_process";
const secret="a".repeat(64), jobId="11111111-1111-1111-1111-111111111111", lease="22222222-2222-2222-2222-222222222222";
const vid="33333333-3333-3333-3333-333333333333", owner="44444444-4444-4444-4444-444444444444";
const db="https://mdfmqslxlpwjczleyfjn.supabase.co";
const env={SECONDARY_AI_RUNNER_SECRET:secret,SECONDARY_AI_GATEWAY_ENABLED:"true",SUPABASE_URL:db,SUPABASE_SERVICE_ROLE_KEY:"fake-db"};
const request=(p:unknown,s=secret)=>new Request(RUNNER_ENDPOINT,{method:"POST",headers:{"Content-Type":"application/json","x-secondary-review-secret":s},body:JSON.stringify(p)});
const never:typeof fetch=async()=>{throw Error("unexpected_database_access")};
// Simulate the SDK's query builder without installing frontend dependencies in
// the isolated Node/FFmpeg workflow. The production route uses supabase-js.
const mockDb=(fetcher:typeof fetch):GatewayDbFactory=>(url,key)=>{
  function query(path:string,args?:Record<string,unknown>){
    const params=new URLSearchParams();
    let signal:AbortSignal|undefined;
    const q={
      select(column:string){params.set("select",column);return q;},
      eq(column:string,value:string|boolean){params.set(column,"eq."+value);return q;},
      gt(column:string,value:string){params.set(column,"gt."+value);return q;},
      in(column:string,values:string[]){params.set(column,"in.("+values.join(",")+")");return q;},
      order(column:string,opts:{ascending:boolean}){params.set("order",column+(opts.ascending?".asc":".desc"));return q;},
      range(start:number,end:number){params.set("offset",String(start));params.set("limit",String(end-start+1));return q;},
      limit(n:number){params.set("limit",String(n));return q;},
      abortSignal(s:AbortSignal){signal=s;return q;},
      then(resolve:(value:unknown)=>unknown,reject:(reason:unknown)=>unknown){
        return (async()=>{
          const r=await fetcher(url+"/rest/v1/"+path+(params.size?"?"+params:""),{
            method:args?"POST":"GET",signal,headers:{apikey:key},...(args?{body:JSON.stringify(args)}:{})
          });
          const value=await r.json();
          return {status:r.status,data:r.ok?value:null,error:r.ok?null:value};
        })().then(resolve,reject);
      }
    };return q;
  }
  return {from:(table:string)=>({
    select:(cols:string)=>query(table).select(cols),
    upsert:(row:Record<string,unknown>,_options:unknown)=>({
      abortSignal:async(signal:AbortSignal)=>{
        const r=await fetcher(url+"/rest/v1/"+table+"?on_conflict=video_id,asset_sha256,policy_version,evidence_revision",{
          method:"POST",signal,headers:{apikey:key,Prefer:"resolution=ignore-duplicates"},body:JSON.stringify(row)
        });
        const value=await r.json();return {status:r.status,data:r.ok?value:null,error:r.ok?null:value};
      }
    })
  }),rpc:(name:string,args:Record<string,unknown>)=>query("rpc/"+name,args)} as unknown as GatewayDbClient;
};
const handleSecondaryReview=(r:Request,e:typeof env|Partial<typeof env>,f:typeof fetch)=>handleGateway(r,e,mockDb(f));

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
    assert.equal(String(url),db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=1");
    assert.equal(init?.method,"GET");return Response.json([]);
  });
  assert.deepEqual(await r.json(),{ok:true,enabled:false,scope:"disabled"});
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
    if(String(url).startsWith("https://api.cloudflare.com/")){
      assert.ok(String(url).endsWith("/@cf/cloudflare/clef-omni"));
      assert.equal(headers.get("authorization"),"Bearer fake-ai");
      const payload=JSON.parse(String(init?.body));
      assert.equal(payload.images.length,1);
      assert.equal(payload.audio,undefined);
      assert.equal(payload.videos,undefined);
      return Response.json({success:true,result:{answers:{
        category:{type:"choice",choice:"none",confidence:0.8,probabilities:{none:0.9,sensitive_conflict:0.01,dangerous_activity:0.01,mature_theme:0.01,prohibited:0.01,uncertain:0.06}},
        exposure:{type:"noul",noul:0.01},protection:{type:"noul",noul:0.01},synthetic:{type:"noul",noul:0.05}
      },usage:{input_tokens:850}}});
    }
    throw Error("unexpected_url");
  });
  await assert.rejects(worker.enqueue(vid,owner,1));
  assert.equal(await worker.run(),"candidate");assert.deepEqual(calls,["claim","get_video","get_video","reserve","finish"]);
});

test("SDK transport keeps opaque keys out of bearer JWT header and rejects other hosts",async()=>{
  const opaque="sb_secret_test_only",legacy="test.legacy.jwt";
  let calls=0;
  const mock:typeof fetch=async(url,init)=>{
    calls++;
    assert.equal(String(url),db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=1");
    assert.equal(init?.redirect,"manual");
    assert.ok(init?.signal);
    const h=new Headers(init?.headers);
    assert.equal(h.get("apikey"),calls===1?opaque:legacy);
    assert.equal(h.get("authorization"),calls===1?null:"Bearer "+legacy);
    return Response.json([]);
  };
  const endpoint=db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=1";
  const modern=createGatewayFetch(db,opaque,mock);
  await modern(endpoint,{headers:{authorization:"Bearer "+opaque}});
  await createGatewayFetch(db,legacy,mock)(endpoint);
  assert.equal((await (await modern("https://example.org/rest/v1/secondary_ai_review_jobs")).json()).code,"transport_destination");
  assert.equal((await (await modern(db+"/auth/v1/token")).json()).code,"transport_destination");
  assert.equal(calls,2);
});
test("authenticated check reports only allowlisted diagnostic codes and never leaks rows",async()=>{
  const disabled={...env,SECONDARY_AI_GATEWAY_ENABLED:"false"};
  const a=await handleSecondaryReview(request({op:"check"}),disabled,async()=>Response.json([{id:jobId}]));
  assert.deepEqual(await a.json(),{ok:true,enabled:false,scope:"disabled"});
  const b=await handleSecondaryReview(request({op:"check"}),disabled,async()=>Response.json({code:"PGRST301",message:"sensitive upstream message",details:"private"},{status:401}));
  assert.equal(b.status,503);
  assert.deepEqual(await b.json(),{error:"gateway_unavailable",db_status:401,db_code:"PGRST301"});
  const c=await handleSecondaryReview(request({op:"check"}),disabled,async()=>Response.json({code:"secret-not-allowed",message:"private"},{status:500}));
  assert.deepEqual(await c.json(),{error:"gateway_unavailable",db_status:500,db_code:"unclassified"});
  const d=await handleSecondaryReview(request({op:"check"}),disabled,async()=>{throw Error("private failure")});
  assert.deepEqual(await d.json(),{error:"gateway_unavailable",db_status:0,db_code:"network_or_client"});
  const unauthorized=await handleSecondaryReview(request({op:"check"},"b".repeat(64)),disabled,never);
  assert.equal(unauthorized.status,401);
  assert.deepEqual(await unauthorized.json(),{error:"unauthorized"});
  const other=await handleSecondaryReview(request({op:"claim"}),env,async()=>Response.json({code:"42501"},{status:403}));
  assert.deepEqual(await other.json(),{error:"gateway_unavailable"});
});

test("runner check logs only safe status and error codes",async()=>{
  const c=createSecondaryGateway(RUNNER_ENDPOINT,secret,async()=>Response.json({
    error:"gateway_unavailable",db_status:401,db_code:"PGRST301",message:"private secret material"
  },{status:503}));
  await assert.rejects(c.check(),{message:"Gateway check failed: HTTP 503; reason=gateway_unavailable; database HTTP=401; database code=PGRST301"});
  const bad=createSecondaryGateway(RUNNER_ENDPOINT,secret,async()=>Response.json({
    error:"private",db_status:"private",db_code:"private"
  },{status:503}));
  await assert.rejects(bad.check(),{message:"Gateway check failed: HTTP 503; reason=unclassified; database HTTP=0; database code=unclassified"});
  const net=createSecondaryGateway(RUNNER_ENDPOINT,secret,async()=>{throw Error("private network details");});
  await assert.rejects(net.check(),{message:"Gateway check failed: HTTP 0; reason=unclassified; database HTTP=0; database code=network_or_client"});
});

test("Workers transport blocks redirects and classifies exceptions without exposing upstream text",async()=>{
  const url=db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=1";
  let calls=0;
  const redirect=createGatewayFetch(db,"fake",async(_url,init)=>{
    calls++;assert.equal(init?.redirect,"manual");
    return new Response(null,{status:302,headers:{location:"https://example.org/secret"}});
  });
  assert.deepEqual(await (await redirect(url)).json(),{code:"transport_redirect",message:"Database transport failure"});
  assert.equal(calls,1);
  const invalid=createGatewayFetch(db,"fake",async()=>{throw new TypeError("Illegal invocation: private context");});
  assert.deepEqual(await (await invalid(url)).json(),{code:"transport_invocation",message:"Database transport failure"});
  const timeout=createGatewayFetch(db,"fake",async()=>{throw new DOMException("private details","TimeoutError");});
  assert.equal((await (await timeout(url)).json()).code,"transport_timeout");
  const r=await handleSecondaryReview(request({op:"check"}),env,async()=>Response.json({code:"transport_invocation"},{status:502}));
  assert.deepEqual(await r.json(),{error:"gateway_unavailable",db_status:0,db_code:"transport_invocation"});
  const c=createSecondaryGateway(RUNNER_ENDPOINT,secret,async()=>Response.json({error:"gateway_unavailable",db_status:0,db_code:"transport_invocation"},{status:503}));
  await assert.rejects(c.check(),{message:"Gateway check failed: HTTP 503; reason=gateway_unavailable; database HTTP=0; database code=transport_invocation"});
});

test("database activation is authenticated, fail-closed, and limits producer to configured source",async()=>{
  const configured={enabled:true,pilot_video_id:vid,pilot_owner_id:owner};
  const invoke=(p:unknown,value:unknown,secretValue=secret)=>handleGateway(request(p,secretValue),env,mockDb(async url=>{
    const u=new URL(String(url));
    if(u.pathname.endsWith("/site_settings")){assert.equal(u.searchParams.get("key"),"eq.secondary_visual_review_control");return Response.json([{value}]);}
    if(u.pathname.endsWith("/secondary_ai_review_jobs"))return Response.json([]);
    if(u.pathname.endsWith("/social_videos")){assert.equal(u.searchParams.get("id"),"eq."+vid);assert.equal(u.searchParams.get("user_id"),"eq."+owner);return Response.json([row]);}
    throw Error("unexpected_database_call");
  }),true);
  assert.equal((await invoke({op:"pilot_source"},configured,"b".repeat(64))).status,401);
  assert.equal((await invoke({op:"pilot_source"},{...configured,enabled:false})).status,503);
  assert.deepEqual(await (await invoke({op:"pilot_source"},configured)).json(),row);
  assert.equal((await invoke({op:"pilot_enqueue",video_id:jobId,asset_sha256:"a".repeat(64)},configured)).status,400);
});
test("trusted pilot downloads exact stored bytes and enqueues only once",async()=>{
  const jpeg=execFileSync("ffmpeg",["-v","error","-f","lavfi","-i","color=c=blue:s=32x32","-frames:v","1","-c:v","mjpeg","-threads","1","-f","image2pipe","pipe:1"]);
  let writes=0;
  const w=createWorker({runnerSecret:secret,runnerEndpoint:RUNNER_ENDPOINT,storageOrigin:"https://"+"b".repeat(32)+".r2.cloudflarestorage.com",aiAccount:"a".repeat(32),aiToken:"fake"},async(url,init)=>{
    if(String(url)===row.video_url){assert.equal(new Headers(init?.headers).get("x-secondary-review-secret"),null);return new Response(jpeg);}
    assert.equal(url,RUNNER_ENDPOINT);
    const p=JSON.parse(String(init?.body));
    if(p.op==="check")return Response.json({ok:true,enabled:true,scope:"pilot"});
    if(p.op==="pilot_source")return Response.json(writes?null:row);
    if(p.op==="pilot_enqueue"){assert.equal(p.video_id,vid);assert.equal(p.asset_sha256,assetDigest([jpeg]));writes++;return Response.json(true);}
    throw Error("unexpected_call");
  });
  assert.equal(await w.preparePilot(),"pilot_enqueued");
  assert.equal(await w.preparePilot(),"no_new_pilot");assert.equal(writes,1);
});

test("global scope discovers multiple owners; duplicate jobs are skipped and writes are advisory only",async()=>{
  const other="55555555-5555-5555-5555-555555555555";
  const otherOwner="66666666-6666-6666-6666-666666666666";
  const second={id:other,user_id:otherOwner,video_url:"https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos/"+otherOwner+"/p.jpg",is_active:true,moderation_disabled:false};
  const globalControl={enabled:true,scope:"all"};
  const calls:string[]=[];
  const run=(payload:unknown)=>handleGateway(request(payload),env,mockDb(async (url,init)=>{
    const u=new URL(String(url));calls.push(u.pathname);
    if(u.pathname.endsWith("/site_settings"))return Response.json([{value:globalControl}]);
    if(u.pathname.endsWith("/social_videos")){
      if(u.searchParams.has("id"))return Response.json([second]);
      assert.equal(u.searchParams.get("order"),"created_at.desc");
      assert.equal(u.searchParams.get("limit"),"25");
      return Response.json([row,second]);
    }
    if(u.pathname.endsWith("/secondary_ai_review_jobs")){
      assert.equal(u.searchParams.get("policy_version"),"eq.secondary-v1");
      assert.ok(u.searchParams.get("video_id")?.startsWith("in.("));
      return Response.json([{video_id:vid}]);
    }
    throw Error("unexpected database route");
  }),true);
  const discovered=await run({op:"all_source",page:0});
  assert.equal(discovered.status,200);
  assert.deepEqual(await discovered.json(),{sources:[second],has_more:false});
  assert.ok(calls.includes("/rest/v1/secondary_ai_review_jobs"));
  assert.equal((await run({op:"all_source",page:200})).status,400);
  assert.equal((await run({op:"all_enqueue",video_id:other,video_url:"https://evil.example/a.jpg",asset_sha256:"a".repeat(64)})).status,409);
  assert.equal((await run({op:"all_source",page:0})).status,200);
});
test("global enqueue records a bounded deduplicated advisory job, never an automatic removal",async()=>{
  const globalControl={enabled:true,scope:"all"};
  let write:Record<string,unknown>|null=null;
  const response=await handleGateway(request({op:"all_enqueue",video_id:vid,video_url:row.video_url,asset_sha256:"a".repeat(64)}),env,mockDb(async (url,init)=>{
    const u=new URL(String(url));
    if(u.pathname.endsWith("/site_settings"))return Response.json([{value:globalControl}]);
    if(u.pathname.endsWith("/social_videos"))return Response.json([row]);
    if(u.pathname.endsWith("/secondary_ai_review_jobs")){
      write=JSON.parse(String(init?.body));return Response.json(null,{status:201});
    }
    throw Error("unexpected path");
  }),true);
  assert.equal(response.status,200);
  assert.equal(write?.video_id,vid);
  assert.equal(write?.priority,1);
  assert.equal(write?.frame_count,3);
  assert.equal(write?.status,undefined);
  assert.equal(write?.candidate,undefined);
});
test("pilot settings fail closed against global discovery and enqueue",async()=>{
  const control={enabled:true,pilot_owner_id:owner,pilot_video_id:vid};
  const run=(payload:unknown)=>handleGateway(request(payload),env,mockDb(async(url)=>{
    if(String(url).includes("site_settings"))return Response.json([{value:control}]);
    throw Error("must not expose global sources");
  }),true);
  const r=await run({op:"all_source",page:0});
  assert.deepEqual(await r.json(),{sources:[],has_more:false});
  const denied=await run({op:"all_enqueue",video_id:vid,video_url:row.video_url,asset_sha256:"a".repeat(64)});
  assert.equal(denied.status,400);
});

test("scheduled global producer hashes stored image bytes and enqueues once",async()=>{
  const jpeg=execFileSync("ffmpeg",["-v","error","-f","lavfi","-i","color=c=blue:s=32x32","-frames:v","1","-c:v","mjpeg","-threads","1","-f","image2pipe","pipe:1"]);
  let writes=0;
  const w=createWorker({runnerSecret:secret,runnerEndpoint:RUNNER_ENDPOINT,storageOrigin:"https://"+"b".repeat(32)+".r2.cloudflarestorage.com",aiAccount:"a".repeat(32),aiToken:"fake"},async(url,init)=>{
    if(String(url)===row.video_url)return new Response(jpeg);
    if(String(url)!==RUNNER_ENDPOINT)throw Error("unexpected destination");
    const op=JSON.parse(String(init?.body));
    if(op.op==="check")return Response.json({ok:true,enabled:true,scope:"all"});
    if(op.op==="all_source")return Response.json({sources:[row],has_more:false});
    if(op.op==="all_enqueue"){
      writes++;
      assert.equal(op.video_id,vid);
      assert.equal(op.video_url,row.video_url);
      assert.equal(op.asset_sha256,assetDigest([jpeg]));
      return Response.json(true);
    }
    throw Error("unexpected gateway operation");
  });
  assert.equal(await w.prepareAll(),"all_enqueued");
  assert.equal(writes,1);
});
