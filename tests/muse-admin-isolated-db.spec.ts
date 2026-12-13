// In-memory database only. No project URL, credential, or network database connection.
import { PGlite } from '@electric-sql/pglite';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
test('Muse v1: isolated transaction and authorization checks',async()=>{
 const db=new PGlite();
 const owner='00000000-0000-0000-0000-000000000001';
 const hash='1'.repeat(64),readHash='2'.repeat(64),expired='3'.repeat(64),revoked='4'.repeat(64);
 try{
 await db.exec(`
 CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role BYPASSRLS;
 CREATE TABLE public.profiles(id uuid PRIMARY KEY,display_name text,avatar_url text,status text,is_banned boolean,created_at timestamptz,phone text,fcm_token text);
 CREATE TABLE public.user_roles(user_id uuid,role text);
 CREATE TABLE public.lives(id uuid PRIMARY KEY,title text,cover_url text,is_live boolean,viewers_count int,started_at timestamptz,ended_at timestamptz);
 CREATE TABLE public.social_videos(id uuid PRIMARY KEY,description text,video_url text,thumbnail_url text,is_active boolean,is_featured boolean,views_count bigint,likes_count int,created_at timestamptz);
 CREATE TABLE public.live_gifts(id uuid PRIMARY KEY,name text,emoji text,image_url text,video_url text,cost_points int,sort_order int,is_active boolean,updated_at timestamptz);
 CREATE TABLE public.live_gift_sends(id uuid PRIMARY KEY);
 CREATE TABLE public.user_reports(id uuid PRIMARY KEY,status text,created_at timestamptz);
 CREATE TABLE public.notifications(id uuid PRIMARY KEY,user_id uuid,title text,body text,type text,is_system_protected bool,is_active bool DEFAULT true,created_at timestamptz DEFAULT now());
 GRANT SELECT ON ALL TABLES IN SCHEMA public TO service_role;
 GRANT INSERT ON public.notifications TO service_role;
 INSERT INTO profiles VALUES ('${owner}','Owner','https://example.com/a?token=private','active',false,now(),'private-phone','private-fcm');
 INSERT INTO user_roles VALUES ('${owner}','admin');
 `);
 await db.exec(await readFile(new URL('../docs/sql/muse-admin-v1-staging.sql',import.meta.url),'utf8'));
 await db.exec("UPDATE muse_service_accounts SET enabled=true;");
 for(const [h,scopes,expiry,rev] of [[hash,['read','visual.write','visual.publish','notifications.write','notifications.send'],'1 day',null],[readHash,['read'],'1 day',null],[expired,['read'],'-1 day',null],[revoked,['read'],'1 day',new Date().toISOString()]] as const){
 await db.query("INSERT INTO muse_api_keys(account_id,name,key_hash,scopes,expires_at,revoked_at) SELECT id,'test-key',$1,$2,now()+$3::interval,$4::timestamptz FROM muse_service_accounts",[h,scopes,expiry,rev]);
 }
 await db.exec("SET ROLE service_role");
 async function run(op:string,opt:{key?:string|null;owner?:string|null;id?:string|null;body?:object;idem?:string|null}={}){
 const result=await db.query<{result:Record<string,any>}>("SELECT public.muse_admin_dispatch($1,$2,$3,NULL,$4,NULL,NULL,NULL,$5,$6) AS result",[opt.key===undefined?hash:opt.key,opt.owner??null,op,opt.id??null,JSON.stringify(opt.body??{}),opt.idem??null]);return result.rows[0].result;
 }
 const idem=(n:number)=>'test_action_'+String(n).padStart(8,'0');
 assert.equal((await run('health',{key:null})).status,401);
 assert.equal((await run('health',{key:expired})).status,401);
 assert.equal((await run('health',{key:revoked})).status,401);
 assert.equal((await run('visual.create',{key:readHash,body:{config:{primaryColor:'#123456'}},idem:idem(1)})).status,403);
 const users=await run('users.list');assert.equal(users.items[0].avatar_url,null);assert.ok(!JSON.stringify(users).includes('private-phone'));assert.ok(!JSON.stringify(users).includes('private-fcm'));
 const draft=await run('visual.create',{body:{config:{primaryColor:'#123456'}},idem:idem(2)});assert.ok(draft.ok,JSON.stringify(draft));
 assert.deepEqual(await run('visual.create',{body:{config:{primaryColor:'#123456'}},idem:idem(2)}),draft);
 assert.equal((await run('visual.create',{body:{config:{primaryColor:'#654321'}},idem:idem(2)})).status,409);
 const patch=await run('visual.patch',{id:draft.draft.id,body:{revision:1,config:{primaryColor:'#654321'}},idem:idem(3)});assert.equal(patch.draft.payload.primaryColor,'#654321');
 assert.equal((await run('visual.preview',{id:draft.draft.id})).revision,2);
 const prop=await run('visual.publish',{id:draft.draft.id,body:{revision:2},idem:idem(4)});assert.equal(prop.status,202);
 assert.equal((await run('pending.approve',{id:prop.action.id,idem:idem(5)})).status,403);
 const approval=await run('pending.approve',{key:null,owner,id:prop.action.id,idem:idem(5)});assert.equal(approval.action.status,'executed');
 assert.deepEqual(await run('pending.approve',{key:null,owner,id:prop.action.id,idem:idem(5)}),approval);
 assert.equal((await run('pending.approve',{key:null,owner,id:prop.action.id,idem:idem(6)})).status,409);
 const current=await run('visual.current');assert.equal(current.current.config.primaryColor,'#654321');
 const rollback=await run('visual.rollback',{body:{version:Number(current.current.version)},idem:idem(7)});assert.equal(rollback.status,202);
 assert.equal((await run('pending.approve',{key:null,owner,id:rollback.action.id,idem:idem(8)})).action.status,'executed');
 const note=await run('notification.create',{body:{config:{title:'isolated test',body:'test only',target:'all'}},idem:idem(9)});
 const send=await run('notifications.send',{id:note.draft.id,body:{revision:1},idem:idem(10)});
 assert.equal(send.status,202);
 assert.equal((await db.query('SELECT count(*)::int AS n FROM notifications')).rows[0].n,0);
 const sent=await run('pending.approve',{key:null,owner,id:send.action.id,idem:idem(11)});assert.equal(sent.action.status,'executed');
 await run('pending.approve',{key:null,owner,id:send.action.id,idem:idem(11)});
 assert.equal((await db.query('SELECT count(*)::int AS n FROM notifications')).rows[0].n,1);
 assert.ok((await db.query('SELECT count(*)::int AS n FROM muse_audit')).rows[0].n>=9);
 for(let i=0;i<60;i++)await run('health',{key:readHash});
 assert.equal((await run('health',{key:readHash})).status,429);
 await db.exec('RESET ROLE; SET ROLE authenticated');
 await assert.rejects(()=>db.query('SELECT key_hash FROM muse_api_keys'));
 await assert.rejects(()=>db.query("SELECT public.muse_admin_dispatch(NULL,NULL,'health',NULL,NULL,NULL,NULL,NULL,'{}',NULL)"));
 }finally{await db.close();}
});
