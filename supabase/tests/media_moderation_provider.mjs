// Node 24 executes the same erasable TypeScript used by the Deno function.
// No user media, production credentials or real network calls in this suite.
import test from 'node:test';
import assert from 'node:assert/strict';
import {decide, categorize} from '../functions/media-moderation/provider.ts';
import {runJob, digest} from '../functions/media-moderation/worker.ts';
import {createHandler, createBackend} from '../functions/media-moderation/backend.ts';
const clean={status:'OK',data:{classification:'neutral',nsfw:false,porn:false,confidence:99}};
const r2={accountId:'0123456789abcdef0123456789abcdef',accessKeyId:'test-access',
 secretAccessKey:'test-secret',stagingBucket:'private-pending',publicBucket:'videos',
 publicBaseUrl:'https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos'};
const config={url:'https://project.example',functionUrl:'https://bridge.example/functions/v1/media-moderation',serviceKey:'server',workerSecret:'x'.repeat(32),r2};
const jpeg=new Blob([new Uint8Array([255,216,255,...Array(20).fill(0)])],{type:'image/jpeg'});
const asset=(n,status='pending')=>({path:`owner/posts/photos-v1-3-job/${n}.jpg`,ordinal:n,mime:'image/jpeg',status,sha256:null,published:false});
const job=(state='pending')=>({id:'job',lease:'lease',state,assets:[asset(1),asset(2),asset(3)]});

test('neutral explicitly false flags approves; all unsafe flags/labels reject',()=>{
 assert.equal(decide(clean).status,'approved');
 for(const change of [{nsfw:true},{porn:true},{classification:'nsfw'},{classification:'porn'},{classification:'PORN'}])
  assert.equal(decide({...clean,data:{...clean.data,...change}}).status,'rejected');
});
test('unknown, inconsistent and malformed replies never publish',()=>{
 for(const reply of [null,{}, {status:'OK'}, {status:'OK',data:null}, {status:'OK',data:{classification:'neutral'}},
  {...clean,data:{...clean.data,classification:'unknown'}},{status:'ERR'},{status:'NOQUOTA'}])
  assert.equal(decide(reply).status,'pending');
});
test('multipart uses image, exact endpoint and lets fetch set boundary',async()=>{
 const decision=await categorize(jpeg,'1.jpg',async(url,init)=>{
  assert.equal(url,'https://nsfw-categorize.it/api/upload');assert.equal(init.method,'POST');assert.equal(init.headers,undefined);
  assert.equal(init.body.get('image').name,'1.jpg');assert.deepEqual(await init.body.get('image').arrayBuffer(),await jpeg.arrayBuffer());
  return Response.json(clean);
 });assert.equal(decision.status,'approved');
});
test('timeout, quota, non-JSON and HTTP failures stay pending',async()=>{
 for(const fetcher of [async()=>{throw new Error('timeout')},async()=>new Response('down',{status:503}),
  async()=>new Response('invalid json'),async()=>Response.json({status:'NOQUOTA'})])
  assert.equal((await categorize(jpeg,'1.jpg',fetcher)).status,'pending');
});
test('scan saves bounded progress without any public promotion',async()=>{
 const calls=[];let scans=0;
 assert.equal(await runJob(job(),{download:async()=>jpeg,scan:async()=>{scans++;return decide(clean)},
  promote:async()=>assert.fail('pending bytes became public'),rpc:async(n,p)=>{calls.push([n,p]);return {status:'pending'}}}),true);
 assert.equal(scans,2);assert.equal(calls.filter(([n])=>n==='record_media_asset').length,2);
 assert.match(calls[0][1]._sha256,/^[a-f0-9]{64}$/);assert.equal(calls.at(-1)[0],'release_media_job');
});
test('rejection stops carousel immediately, including an unsafe compatibility MP4',async()=>{
 const j=job();j.assets=[{...asset(1),path:'owner/posts/photos-v1-3-job/video.mp4',mime:'video/mp4'}];
 const video=new Blob([new Uint8Array([0,0,0,24,102,116,121,112,105,115,111,109])],{type:'video/mp4'});
 let records=0;
 assert.equal(await runJob(j,{download:async()=>video,scan:async()=>decide({...clean,data:{...clean.data,porn:true}}),
  promote:async()=>assert.fail('rejected bytes became public'),rpc:async(n,p)=>{assert.equal(n,'record_media_asset');assert.equal(p._status,'rejected');records++;return {status:'rejected'}}}),false);
 assert.equal(records,1);
});
test('exhausted quota schedules next day without promoting or approving',async()=>{
 const calls=[];
 assert.equal(await runJob(job(),{download:async()=>jpeg,scan:async()=>decide({status:'NOQUOTA'}),
  promote:async()=>assert.fail('quota failure published'),rpc:async(n,p)=>{calls.push([n,p]);return {status:'pending'}}}),false);
 assert.equal(calls.at(-1)[1]._delay,86400);assert.equal(calls.at(-1)[1]._reason,'quota_exhausted');
});
test('promotion verifies bytes and only acknowledges after the storage write',async()=>{
 const j=job('promoting');j.assets=[{...asset(1,'approved'),sha256:await digest(jpeg)}];const calls=[];
 await runJob(j,{download:async()=>jpeg,promote:async()=>{calls.push('public-upload')},rpc:async n=>{calls.push(n);}});
 assert.deepEqual(calls,['public-upload','mark_media_published','release_media_job']);
});
test('changed or invalid media remains hidden and is logged for retry',async()=>{
 for(const j of [job(),{...job('promoting'),assets:[{...asset(1,'approved'),sha256:'wrong'}]}]){
  let released;await runJob(j,{download:async()=>j.state==='pending'?new Blob(['bad']):jpeg,
   promote:async()=>assert.fail('tampered bytes published'),rpc:async(n,p)=>{assert.equal(n,'release_media_job');released=p}});
  assert.equal(released._delay,300);assert.ok(['invalid_media','asset_changed'].includes(released._reason));
 }
});
test('public R2 collision is accepted only after exact content hash comparison',async()=>{
 const calls=[];const file={...asset(1,'approved'),sha256:await digest(jpeg)};
 const backend=createBackend(config,async(url,init)=>{
  calls.push([url,init?.method]);
  if(url.includes('claim_media_job'))return Response.json({...job('promoting'),assets:[file]});
  if(url.includes('media_cleanup_candidate'))return Response.json(null);
  if(url.includes('private-pending/') && init.method==='GET')return new Response(jpeg);
  if(url.includes('/videos/videos/') && init.method==='PUT')return new Response('exists',{status:412});
  if(url.includes('/videos/videos/') && init.method==='GET')return new Response(jpeg);
  if(url.includes('/rest/v1/rpc/'))return Response.json(null);
  return Response.json({status:'pending'},{status:202});
 });
 await backend.work('job');
 assert.deepEqual(calls.filter(([url])=>url.includes('/videos/videos/')).map(([,method])=>method),['PUT','GET']);
 assert.ok(calls.every(([url])=>!url.includes('/storage/v1/object/')));
 assert.ok(calls.some(([url])=>url===config.functionUrl),'continuations must call R2 bridge function');
 assert.ok(calls.every(([url])=>!url.startsWith(config.url+'/functions/v1/')),'must not invoke absent Lovable function');
});
test('endpoint rejects anonymous/invalid requests and checks owner before background work',async()=>{
 let backgroundCalls=0;let fetches=0;
 const handler=createHandler(config,()=>backgroundCalls++,async()=>{fetches++;return new Response('{}',{status:403})});
 const id='aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa';
 assert.equal((await handler(new Request('https://worker',{method:'GET'}))).status,405);
 assert.equal((await handler(new Request('https://worker',{method:'POST',body:'invalid'}))).status,400);
 assert.equal((await handler(new Request('https://worker',{method:'POST',body:JSON.stringify({id:'bad'})}))).status,400);
 assert.equal((await handler(new Request('https://worker',{method:'POST',body:JSON.stringify({id})}))).status,401);
 assert.equal(fetches,0);assert.equal(backgroundCalls,0);
 assert.equal((await handler(new Request('https://worker',{method:'POST',headers:{Authorization:'Bearer fake'},body:JSON.stringify({id})}))).status,401);
 assert.equal(backgroundCalls,0);
 const otherOwner=createHandler(config,()=>backgroundCalls++,async url=>url.endsWith('/user')?Response.json({id:'other'}):new Response('{}',{status:403}));
 assert.equal((await otherOwner(new Request('https://worker',{method:'POST',headers:{Authorization:'Bearer user'},body:JSON.stringify({id})}))).status,403);
 assert.equal(backgroundCalls,0);
});
test('the signed private R2 URL is denied without the owner draft authorization',async()=>{
 const id='aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa';
 const body={action:'upload-url',id,path:'owner/posts/media-v1-id/video.mp4',
  contentType:'video/mp4',sizeBytes:2048};
 let backgroundCalls=0,allow=false;
 const handler=createHandler(config,()=>backgroundCalls++,async (url,init)=>{
  if(url.endsWith('/auth/v1/user'))return Response.json({id:'owner'});
  if(url.endsWith('/rest/v1/rpc/media_asset_upload_authorized')){
   const input=JSON.parse(init.body);
   assert.equal(input._path,body.path);
   return Response.json(allow);
  }
  assert.fail('Unexpected gateway URL '+url);
 });
 const req=payload=>new Request('https://worker',{
  method:'POST',headers:{Authorization:'Bearer user','Content-Type':'application/json'},
  body:JSON.stringify(payload),
 });
 assert.equal((await handler(req(body))).status,403);
 allow=true;
 const ok=await handler(req(body));
 assert.equal(ok.status,200);
 const signed=(await ok.json()).uploadUrl;
 assert.match(signed,/private-pending/);
 assert.doesNotMatch(signed,/videos\.example\.com/);
 assert.equal((await handler(req({...body,sizeBytes:41943041}))).status,400);
 assert.equal((await handler(req({...body,contentType:'application/octet-stream'}))).status,400);
 assert.equal(backgroundCalls,0);
});
test('cleanup deletes only from private R2 and only then marks done',async()=>{
 const calls=[];const paths=['owner/posts/media-v1-job/video.mp4'];
 const backend=createBackend(config,async(url,init)=>{
  if(url.includes('claim_media_job'))return Response.json(null);
  if(url.includes('media_cleanup_candidate'))return Response.json({id:'job',paths});
  if(url.includes('/private-pending/') && init.method==='DELETE'){
   calls.push('delete-private');return new Response(null,{status:204});
  }
  if(url.includes('mark_media_cleanup_done')){calls.push('mark-cleaned');return Response.json(null)}
  assert.fail(`Unexpected URL ${url}`);
 });await backend.work(null);
 assert.deepEqual(calls,['delete-private','mark-cleaned']);
});
