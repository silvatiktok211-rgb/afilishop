import assert from "node:assert/strict";
import test from "node:test";
import { execFileSync } from "node:child_process";
import { mediaSources, assetDigest, sampleIndices, createWorker } from "../scripts/secondary-ai-worker.ts";

const owner="11111111-1111-1111-1111-111111111111";
const video="22222222-2222-2222-2222-222222222222";
const evidence="33333333-3333-3333-3333-333333333333";
const lease="44444444-4444-4444-4444-444444444444";
const db="https://mdfmqslxlpwjczleyfjn.supabase.co";
const bridge="https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos/";
const row={id:video,user_id:owner,video_url:bridge+owner+"/photo.jpg",is_active:true,moderation_disabled:false};
const config={serviceKey:"fake",storageOrigin:"https://"+"b".repeat(32)+".r2.cloudflarestorage.com",aiAccount:"a".repeat(32),aiToken:"fake"};
test("only owner-bound media from trusted origins is accepted",()=>{
  assert.deepEqual(mediaSources(row),[{url:row.video_url,kind:"image"}]);
  for(const video_url of ["https://example.org/a.jpg",bridge+"other/photo.jpg",bridge+owner+"/../photo.jpg",bridge+owner+"/a.jpg&extra=1"])
    assert.throws(()=>mediaSources({...row,video_url}));
  assert.throws(()=>mediaSources({...row,is_active:false}));
});
test("album binds fallback and every image in order; samples never duplicate",()=>{
  const media=mediaSources({...row,video_url:bridge+owner+"/posts/photos-v1-3-"+video+"/video.mp4"});
  assert.equal(media.length,4);
  assert.ok(media[3].url.endsWith("/3.jpg"));
  assert.deepEqual(sampleIndices(2,5),[0,1]);
  assert.equal(new Set(sampleIndices(35,5)).size,5);
  const a=new Uint8Array([1]),b=new Uint8Array([2]);
  assert.notEqual(assetDigest([a,b]),assetDigest([b,a]));
  assert.notEqual(assetDigest([a,b]),assetDigest([a,a]));
});
test("real FFmpeg decodes stored photo, one reservation, advisory only",async()=>{
  const jpeg=execFileSync("ffmpeg",["-v","error","-f","lavfi","-i","color=c=blue:s=32x32","-frames:v","1","-c:v","mjpeg","-threads","1","-f","image2pipe","pipe:1"]);
  const calls:string[]=[];
  const worker=createWorker(config,async(input,init)=>{
    const url=String(input);
    if(url===row.video_url){
      assert.equal(new Headers(init?.headers).get("authorization"),null);
      return new Response(jpeg);
    }
    if(url.startsWith(db+"/rest/v1/social_videos?"))return Response.json([row]);
    if(url.endsWith("/claim_secondary_ai_review_job"))return Response.json([{id:video,video_id:video,asset_sha256:assetDigest([jpeg]),policy_version:"secondary-v1",evidence_revision:evidence,frame_count:3,lease_id:lease}]);
    if(url.endsWith("/reserve_secondary_ai_job_frame")){calls.push("reserve");return Response.json("reserved");}
    if(url.includes("api.cloudflare.com/")){
      calls.push("infer");
      assert.ok(url.endsWith("/@cf/cloudflare/clef-omni"));
      const payload=JSON.parse(String(init?.body));
      assert.equal(payload.images.length,1);
      assert.equal(payload.audio,undefined);
      assert.equal(payload.videos,undefined);
      return Response.json({success:true,result:{answers:{
        category:{type:"choice",choice:"none",confidence:0.8,probabilities:{none:0.9,sensitive_conflict:0.01,dangerous_activity:0.01,mature_theme:0.01,prohibited:0.01,uncertain:0.06}},
        exposure:{type:"noul",noul:0.01},protection:{type:"noul",noul:0.01},synthetic:{type:"noul",noul:0.9}
      },usage:{input_tokens:850}}});
    }
    if(url.endsWith("/finish_secondary_ai_review_job")){
      calls.push("finish");
      const body=JSON.parse(String(init?.body));
      assert.equal(body.p_outcome,"candidate");
      assert.deepEqual(body.p_candidate.labels,[]);
      assert.equal(body.p_candidate.needsReview,true);
      return Response.json(true);
    }
    throw Error("unexpected_url");
  });
  assert.equal(await worker.run(),"candidate");
  assert.deepEqual(calls,["reserve","infer","finish"]);
});
test("changed bytes and unapproved redirect cannot reach inference",async()=>{
  for(const redirect of [false,true]){
    let reserved=false;
    const worker=createWorker(config,async(input,init)=>{
      const url=String(input);
      if(url===row.video_url)return redirect?new Response(null,{status:302,headers:{location:"https://example.org/private"}}):new Response(new Uint8Array(16));
      if(url.startsWith(db+"/rest/v1/social_videos?"))return Response.json([row]);
      if(url.endsWith("/claim_secondary_ai_review_job"))return Response.json([{id:video,video_id:video,asset_sha256:"a".repeat(64),policy_version:"secondary-v1",evidence_revision:evidence,frame_count:3,lease_id:lease}]);
      if(url.endsWith("/reserve_secondary_ai_job_frame")){reserved=true;return Response.json("reserved");}
      if(url.endsWith("/finish_secondary_ai_review_job")){assert.equal(JSON.parse(String(init?.body)).p_outcome,"retry_before_inference");return Response.json(true);}
      throw Error("unexpected_url");
    });
    assert.equal(await worker.run(),"retry_before_inference");
    assert.equal(reserved,false);
  }
});
