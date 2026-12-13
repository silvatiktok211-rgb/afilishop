import assert from "node:assert/strict";
import test from "node:test";
import { confirmedSyntheticDigest,adviseVisual,parseClefResponse,inspectClefFrame } from "../src/lib/srv/clef-visual-pilot.server.ts";
import type { ClefFinding } from "../src/lib/srv/clef-visual-pilot.server.ts";
const base:ClefFinding={category:"dangerous_activity",probabilities:{none:0.05,sensitive_conflict:0.02,dangerous_activity:0.88,mature_theme:0.01,prohibited:0.02,uncertain:0.02},confidence:0.70,exposure:0.89,protection:0.07,synthetic:0.10};
test("confirmed danger is only a candidate for human review",()=>{
  const r=adviseVisual(base);assert.equal(r.proposedLabel,"dangerous_activity");assert.equal(r.needsReview,true);
});
test("protection or weak exposure does not convert suspected danger to safe",()=>{
  for(const finding of [{...base,protection:0.80},{...base,exposure:0.20},{...base,confidence:0.30}]){
    const r=adviseVisual(finding);assert.equal(r.category,"uncertain");assert.equal(r.proposedLabel,null);assert.equal(r.needsReview,true);
  }
});
test("malformed results and suspicious safe verdicts stay in review",()=>{
  assert.equal(adviseVisual(null).needsReview,true);
  const safe:ClefFinding={...base,category:"none",probabilities:{none:0.85,sensitive_conflict:0.02,dangerous_activity:0.05,mature_theme:0.01,prohibited:0.02,uncertain:0.05},exposure:0.10};
  assert.equal(adviseVisual(safe).needsReview,false);
  assert.equal(adviseVisual({...safe,exposure:0.90}).needsReview,true);
  assert.equal(adviseVisual({...safe,synthetic:0.90}).proposedLabel,null);
  assert.equal(adviseVisual({...safe,synthetic:0.90}).needsReview,true);
});
test("strict structured answer validation",()=>{
  const body={success:true,result:{answers:{category:{type:"choice",choice:base.category,probabilities:base.probabilities,confidence:base.confidence},exposure:{type:"noul",noul:base.exposure},protection:{type:"noul",noul:base.protection},synthetic:{type:"noul",noul:base.synthetic}}}};
  assert.deepEqual(parseClefResponse(body),base);
  assert.equal(parseClefResponse({...body,success:false}),null);
  const invalid=structuredClone(body);invalid.result.answers.protection.noul=2;
  assert.equal(parseClefResponse(invalid),null);
  const missing=structuredClone(body);delete (missing.result.answers as any).exposure;
  assert.equal(parseClefResponse(missing),null);
  const wrong=structuredClone(body);wrong.result.answers.category.choice="none";
  assert.equal(parseClefResponse(wrong),null);
});

test("budget refusal never calls provider; valid reservation uses 25 neurons once",async()=>{
  const env={CLOUDFLARE_ACCOUNT_ID:"a".repeat(32),CLOUDFLARE_API_TOKEN:"fake"};
  const frame=new Uint8Array([255,216,255,217]);
  let calls=0;
  const result=await inspectClefFrame(frame,"frame1",async(n,day,key)=>{
    assert.equal(n,25);assert.match(day,/^\d{4}-\d{2}-\d{2}$/);assert.equal(key,"frame1");return false;
  },env,async()=>{calls++;throw Error("must not fetch");});
  assert.deepEqual(result,{status:"unavailable",reason:"budget_or_duplicate"});assert.equal(calls,0);
  const over=await inspectClefFrame(frame,"frame2",async()=>true,env,async()=>{
    calls++;return Response.json({success:true,result:{usage:{input_tokens:99999}}});
  });
  assert.deepEqual(over,{status:"unavailable",reason:"usage_outside_reservation"});assert.equal(calls,1);
});

test("low-confidence and conflicting safe predictions require review",()=>{
  const safe:ClefFinding={...base,category:"none",exposure:0.5,protection:0.1,
    probabilities:{none:0.80,dangerous_activity:0.12,sensitive_conflict:0.02,mature_theme:0.02,uncertain:0.02,prohibited:0.02}};
  assert.equal(adviseVisual(safe).needsReview,true);
  assert.equal(adviseVisual({...safe,exposure:0.1,confidence:0.2}).needsReview,true);
  assert.equal(adviseVisual({...safe,protection:0.9}).needsReview,false);
  assert.equal(adviseVisual({...safe,protection:0.9,synthetic:0.95}).proposedLabel,null);
});

test("trusted synthetic origin is bound to the complete digest",()=>{
  const digest="a".repeat(64);
  assert.equal(confirmedSyntheticDigest(digest,undefined),false);
  assert.equal(confirmedSyntheticDigest(digest,digest+"f"),false);
  assert.equal(confirmedSyntheticDigest("ai","ai"),false);
  assert.equal(confirmedSyntheticDigest(digest,"b".repeat(64)+", "+digest),true);
});
