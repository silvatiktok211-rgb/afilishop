import assert from "node:assert/strict";
import test from "node:test";
import { adviseVisual,parseClefResponse } from "../src/lib/srv/clef-visual-pilot.server.ts";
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
