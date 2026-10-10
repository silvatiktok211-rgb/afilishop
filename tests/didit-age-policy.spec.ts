import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import ts from 'typescript';
import {reserveAgeAttempt,reservationHttpStatus} from '../src/lib/srv/progressive-age.server.ts';
const source=await readFile(new URL('../src/routes/api/mobile/didit/session.ts',import.meta.url),'utf8');
const js=ts.transpileModule(source,{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText;
async function requestSession(reservation:any) {
 let paidCalls=0;
 const admin={rpc:async()=>reservation,from:()=>({select:()=>({eq:()=>({maybeSingle:async()=>({data:{declared_birth_date:'1997-08-15'},error:null})})})})};
 const dependencies:any={
  '@supabase/supabase-js':{createClient:()=>({auth:{getUser:async()=>({data:{user:{id:'user'}},error:null})}})},
  '@tanstack/react-router':{createFileRoute:()=>((config:any)=>config)},
  '@/integrations/supabase/client.server':{supabaseAdmin:admin},
  '@/lib/srv/didit-session.server':{},
  '@/lib/srv/progressive-age.server':{reserveAgeAttempt,reservationHttpStatus},
 };
 const module:any={};
 new Function('require','exports','process','fetch','Response','AbortSignal','console',js)(
  (id:string)=>{assert.ok(dependencies[id],id);return dependencies[id]},module,
  {env:{DIDIT_API_KEY:'test-only',SUPABASE_URL:'https://example.test',SUPABASE_ANON_KEY:'test-only'}},
  async()=>{paidCalls++;return Response.json({}, {status:503})},Response,AbortSignal,{error:()=>{}});
 const response=await module.Route.server.handlers.POST({request:new Request('https://example.test/api/mobile/didit/session',{method:'POST',headers:{authorization:'Bearer token'}})});
 return {response,paidCalls};
}
for(const [name,result,status] of [
 ['normal account',{data:{enabled:true,error:'verification_not_required'},error:null},409],
 ['disabled policy',{data:{enabled:false},error:null},503],
 ['missing installation',{data:null,error:{code:'PGRST202'}},503],
 ['missing review binding',{data:{enabled:true,attempt_id:'attempt'},error:null},503],
 ['under13 account',{data:{enabled:true,error:'banned_underage'},error:null},403],
 ['rate limited review',{data:{enabled:true,error:'verification_rate_limited'},error:null},429],
] as const) test(`HTTP endpoint makes zero paid calls for ${name}`,async()=>{
 const {response,paidCalls}=await requestSession(result);assert.equal(response.status,status);assert.equal(paidCalls,0);
});
test('HTTP endpoint calls provider only after a valid review reservation',async()=>{
 const {response,paidCalls}=await requestSession({data:{enabled:true,review_id:'review',attempt_id:'attempt'},error:null});
 assert.equal(paidCalls,1);assert.equal(response.status,502);
});
