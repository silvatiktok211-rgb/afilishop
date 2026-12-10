import test from "node:test";
import assert from "node:assert/strict";
import { createClient } from "@supabase/supabase-js";
import { createGatewayFetch, handleSecondaryReview } from "../src/lib/srv/secondary-review-gateway.server.ts";
import type { GatewayDbClient } from "../src/lib/srv/secondary-review-gateway.server.ts";

const db="https://mdfmqslxlpwjczleyfjn.supabase.co";
const secret="a".repeat(64);
const request=()=>new Request("https://afilishop.lovable.app/api/public/secondary-review",{
  method:"POST",headers:{"Content-Type":"application/json","x-secondary-review-secret":secret},body:JSON.stringify({op:"check"})
});
const check=(key:string,fetcher:typeof fetch)=>handleSecondaryReview(request(),{
  SUPABASE_URL:db,SUPABASE_SERVICE_ROLE_KEY:key,SECONDARY_AI_RUNNER_SECRET:secret,SECONDARY_AI_GATEWAY_ENABLED:"false"
},(url,k)=>createClient(url,k,{
  auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false},
  db:{retry:false},global:{fetch:createGatewayFetch(url,k,fetcher)}
}) as unknown as GatewayDbClient);

test("actual Supabase SDK makes one bounded read with legacy or opaque key",async()=>{
  for(const key of ["fake.legacy.jwt","sb_secret_test_only"]){
    let calls=0;
    const response=await check(key,async(url,init)=>{
      calls++;
      assert.equal(String(url),db+"/rest/v1/secondary_ai_review_jobs?select=id&limit=1");
      assert.equal(init?.method,"GET");assert.equal(init?.redirect,"manual");
      const headers=new Headers(init?.headers);
      assert.equal(headers.get("apikey"),key);
      assert.equal(headers.get("authorization"),key.startsWith("sb_secret_")?null:"Bearer "+key);
      return Response.json([]);
    });
    assert.deepEqual(await response.json(),{ok:true,enabled:false,scope:"disabled"});
    assert.equal(calls,1);
  }
});
test("actual SDK reports sanitized network and redirect failures without retrying",async()=>{
  for(const [code,fetcher] of [
    ["transport_invocation",async()=>{throw new TypeError("Illegal invocation: internal details")}],
    ["transport_redirect",async()=>new Response(null,{status:302,headers:{location:"https://example.org/private"}})]
  ] as const){
    let calls=0;
    const response=await check("fake.legacy.jwt",async()=>{calls++;return fetcher();});
    assert.equal(response.status,503);
    assert.deepEqual(await response.json(),{error:"gateway_unavailable",db_status:0,db_code:code});
    assert.equal(calls,1);
  }
});
