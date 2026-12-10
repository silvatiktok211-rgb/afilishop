import assert from "node:assert/strict";
import test from "node:test";
import { planSecondaryReview, inspectFrame, proposeDecision, parseFrameFinding, MODEL, needsSecondOpinion, reconcileFrameFindings } from "../src/lib/srv/cloudflare-secondary-moderation.server.ts";
const normal = { primary: "approved" as const, credibleReports: 0, credibleSevereReport: false,
  confirmedRecentViolations: false, contextualRisk: false, syntheticOriginSuspected: false,
  auditSample: false, reviewedSameVersion: false, newMaterialEvidence: false };
const env = { CLOUDFLARE_ACCOUNT_ID: "a".repeat(32), CLOUDFLARE_API_TOKEN: "mock-token" };
const frame = new Uint8Array([255,216,255,217]);
test("ordinary approved posts spend nothing; risk selects a bounded sample", () => {
  assert.equal(planSecondaryReview(normal).frames, 0);
  assert.equal(planSecondaryReview({...normal, contextualRisk:true}).frames, 3);
  assert.equal(planSecondaryReview({...normal, credibleSevereReport:true}).frames, 5);
  assert.equal(planSecondaryReview({...normal, primary:"unchecked"}).frames, 5);
});
test("rejected and already reviewed assets do not repeat requests without evidence", () => {
  assert.equal(planSecondaryReview({...normal, primary:"rejected", credibleSevereReport:true}).frames, 0);
  assert.equal(planSecondaryReview({...normal, reviewedSameVersion:true, contextualRisk:true}).frames, 0);
  assert.equal(planSecondaryReview({...normal, reviewedSameVersion:true, newMaterialEvidence:true, credibleSevereReport:true}).frames, 5);
});
test("no budget no API request", async () => {
  const result = await inspectFrame(frame, "asset:version:frame", async()=>false, env, async()=>{throw Error("unexpected network")});
  assert.deepEqual(result, {status:"unavailable",reason:"budget_or_duplicate"});
});
test("vision request uses tested model, bounded output, byte array and reservation", async () => {
  const result = await inspectFrame(frame,"asset:version:frame",async(n,day,key)=>{
    assert.equal(n,25); assert.match(day,/^\d{4}-\d{2}-\d{2}$/); assert.equal(key,"asset:version:frame"); return true;
  },env,async(url,init)=>{
    assert.ok(String(url).endsWith(MODEL)); assert.equal(init?.redirect,"error");
    assert.equal(new Headers(init?.headers).get("authorization"),"Bearer mock-token");
    const body=JSON.parse(String(init?.body)); assert.deepEqual(body.image,[255,216,255,217]); assert.equal(body.max_tokens,250);
    return Response.json({success:true,result:{response:JSON.stringify({category:"mature_theme",synthetic_suspicion:false})}});
  });
  assert.deepEqual(result,{status:"ok",finding:{category:"mature_theme",synthetic_suspicion:false}});
});
test("visual AI suspicion never produces confirmed label",()=>{
  const d=proposeDecision([{status:"ok",finding:{category:"none",synthetic_suspicion:true}}],false);
  assert.deepEqual(d.labels,[]); assert.equal(d.needsReview,true);
  assert.deepEqual(proposeDecision([{status:"ok",finding:{category:"none",synthetic_suspicion:false}}],true).labels,["ai_generated"]);
});
test("advisory decision retains only the actual parsed findings for each sampled frame",()=>{
  const d=proposeDecision([
    {status:"ok",finding:{category:"dangerous_activity",synthetic_suspicion:false}},
    {status:"ok",finding:{category:"none",synthetic_suspicion:true}},
    {status:"unavailable",reason:"request_or_parse_failure"},
  ],false);
  assert.deepEqual(d.frameObservations,[
    {frame:1,category:"dangerous_activity",syntheticSuspicion:false},
    {frame:2,category:"none",syntheticSuspicion:true},
    {frame:3,category:"unavailable",syntheticSuspicion:null},
  ]);
  assert.deepEqual(d.labels,["dangerous_activity"]);
  assert.equal(d.needsReview,true);
  assert.equal(JSON.stringify(d).includes("reason"),false); // no invented narrative
});

test("mature and prohibited findings propose restriction or review, never enforce it",()=>{
  const d=proposeDecision([{status:"ok",finding:{category:"mature_theme",synthetic_suspicion:false}},{status:"ok",finding:{category:"prohibited",synthetic_suspicion:false}}],false);
  assert.deepEqual(d.labels,["age_18"]); assert.equal(d.suggestTemporaryHide,true); assert.equal(d.needsReview,true);
});
test("quota errors and invalid JSON require review",async()=>{
  const r=await inspectFrame(frame,"asset:version:frame",async()=>true,env,async()=>new Response("",{status:429}));
  assert.equal(r.status,"unavailable"); assert.equal(proposeDecision([r],false).needsReview,true);
  const malformed=await inspectFrame(frame,"asset:version:other",async()=>true,env,async()=>Response.json({success:true,result:{response:"Safe"}}));
  assert.equal(malformed.status,"unavailable");
});

test("real reported Markdown format is recognized", () => {
  const raw = "**Content Safety Review**\nBased on the provided image, I do not identify any visible concerns...\n**Categories:**\n* **none (no visible concern)**\n**Synthetic Suspicion:** False";
  assert.deepEqual(parseFrameFinding(raw), {category:"none",synthetic_suspicion:false});
});
test("accepts fenced JSON and exact single-quoted fields", () => {
  assert.deepEqual(parseFrameFinding('```json\n{"category":"mature_theme","synthetic_suspicion":true}\n```'), {category:"mature_theme",synthetic_suspicion:true});
  assert.deepEqual(parseFrameFinding("{'synthetic_suspicion':false,'category':'dangerous_activity'}"), {category:"dangerous_activity",synthetic_suspicion:false});
});
test("ambiguous, missing, duplicate or truncated decisions stay unavailable", () => {
  for (const raw of ["Safe", '{"category":"none"}', '{"category":"none","category":"prohibited","synthetic_suspicion":false}', 'Categories:\n* none\n* prohibited\nSynthetic Suspicion: False', 'Category: none\nSynthetic Suspicion:', 'Category: none\nCategory: prohibited\nSynthetic Suspicion: False', '{"category":"none","synthetic_suspicion":"false"}', 'Category: unknown\nSynthetic Suspicion: False']) assert.equal(parseFrameFinding(raw),null,raw);
});
test("provider truncation marker is never accepted as a complete finding", async () => {
  const result = await inspectFrame(frame,"asset:version:truncated",async()=>true,env,async()=>Response.json({success:true,result:{response:'{"category":"none","synthetic_suspicion":false}',finish_reason:"length"}}));
  assert.deepEqual(result,{status:"unavailable",reason:"truncated_response"});
});

test("accepts explicit Markdown fields separated by blank lines and known disclaimer", () => {
  const raw = "**Content Safety Review**\n\n**Categories:**\n\n* **none (no visible concern)**\n\n**Synthetic Suspicion:** False\n\nThis review is based solely on the visual content of the image.";
  assert.deepEqual(parseFrameFinding(raw), {category:"none",synthetic_suspicion:false});
  assert.deepEqual(parseFrameFinding("Category: mature_theme\r\n\r\nSynthetic Suspicion: True"), {category:"mature_theme",synthetic_suspicion:true});
});
test("rejects unknown or contradictory trailing prose and repeated fields", () => {
  for (const suffix of ["\n\nHowever, the content is prohibited.", "\n\nCategory: prohibited", "\n\nSynthetic Suspicion: true", "\n\nThis review is based solely on the visual content of the image, which contains prohibited violence."]) {
    assert.equal(parseFrameFinding("Category: none\n\nSynthetic Suspicion: false"+suffix),null);
  }
});
test("accepts the new compact format and retains advisory result", async () => {
  const result = await inspectFrame(frame,"asset:version:compact",async()=>true,env,async(_,init)=>{
    assert.match(JSON.parse(String(init?.body)).prompt,/Return exactly two lines/);
    return Response.json({success:true,result:{response:"Category: none\n\nSynthetic Suspicion: false"}});
  });
  assert.deepEqual(result,{status:"ok",finding:{category:"none",synthetic_suspicion:false}});
});

test("observed single-line response preserves risk and suspicion; malformed variants stay unavailable", () => {
  const raw = "Category: sensitive_conflict Synthetic Suspicion: true";
  const finding = parseFrameFinding(raw);
  assert.deepEqual(finding,{category:"sensitive_conflict",synthetic_suspicion:true});
  const d = proposeDecision([{status:"ok",finding:finding!}],false);
  assert.deepEqual(d.labels,["sensitive_conflict"]);
  assert.equal(d.needsReview,true);
  for (const invalid of ["Category: unknown Synthetic Suspicion: true", raw+" Category: none", "Category: none Synthetic Suspicion: maybe", raw+" Synthetic Suspicion: false", "Category: none Synthetic Suspicion: false but prohibited", "Category: none Synthetic Suspicion:"]) {
    assert.equal(parseFrameFinding(invalid),null,invalid);
  }
});

test("second opinion keeps disagreement advisory and preserves confirmed risks", () => {
  const benign = {status:"ok",finding:{category:"none",synthetic_suspicion:false}} as const;
  const risk = {status:"ok",finding:{category:"sensitive_conflict",synthetic_suspicion:false}} as const;
  const severe = {status:"ok",finding:{category:"prohibited",synthetic_suspicion:false}} as const;
  const unavailable = {status:"unavailable",reason:"http_429"} as const;
  const suspected = {status:"ok",finding:{category:"none",synthetic_suspicion:true}} as const;
  assert.equal(needsSecondOpinion(benign),false);
  assert.equal(needsSecondOpinion(risk),true);
  assert.equal(needsSecondOpinion(suspected),true);
  for (const second of [benign, unavailable, severe]) {
    const d=proposeDecision([reconcileFrameFindings(risk,second)],false);
    assert.deepEqual(d.labels,[]); assert.equal(d.needsReview,true); assert.equal(d.notifyCreatorAfterConfirmation,false);
  }
  assert.equal(proposeDecision([reconcileFrameFindings(severe,benign)],false).needsReview,true);
  assert.deepEqual(proposeDecision([reconcileFrameFindings(risk,risk)],false).labels,["sensitive_conflict"]);
  assert.equal(proposeDecision([reconcileFrameFindings(severe,severe)],false).suggestTemporaryHide,true);
  assert.equal(proposeDecision([reconcileFrameFindings(suspected,benign)],false).needsReview,true);
});
test("confirmation uses separate prompt and requires its own budget reservation",async()=>{
  const out=await inspectFrame(frame,"asset:confirm",async(_,__,key)=>{assert.equal(key,"asset:confirm");return true;},env,async(_,init)=>{
    assert.match(JSON.parse(String(init?.body)).prompt,/Independently examine/);
    return Response.json({success:true,result:{response:"Category: none Synthetic Suspicion: false"}});
  },"confirmation");
  assert.equal(out.status,"ok");
  const denied=await inspectFrame(frame,"asset:confirm",async()=>false,env,async()=>{throw Error("must not call");},"confirmation");
  assert.deepEqual(denied,{status:"unavailable",reason:"budget_or_duplicate"});
});
