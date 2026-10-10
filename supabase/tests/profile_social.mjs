// Run with PGLITE_MODULE pointing to an installed @electric-sql/pglite module.
// Isolated PostgreSQL fixture; this does not contact or modify production.
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
const { PGlite } = await import(process.env.PGLITE_MODULE || '@electric-sql/pglite');
const db = new PGlite();
let passed = 0;
const ids = Array.from({length: 5}, (_, i) => `00000000-0000-0000-0000-00000000000${i+1}`);
const [a,b,c,d,e] = ids;
await db.exec(`
  create role anon; create role authenticated; create role service_role;
  create schema auth;
  create function auth.uid() returns uuid language sql stable as
    $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
  grant usage on schema public,auth to anon,authenticated,service_role;
  create table public.profiles(id uuid primary key, display_name text, avatar_url text);
  create table public.fixture_blocks(actor uuid,target uuid);
  create table public.fixture_restricted(user_id uuid primary key);
  create function public.is_blocked_between(a uuid,b uuid) returns boolean language sql stable as
    $$ select exists(select 1 from public.fixture_blocks where (actor=a and target=b) or (actor=b and target=a)) $$;
  create function public.social_features_allowed(a uuid) returns boolean language sql stable as
    $$ select not exists(select 1 from public.fixture_restricted where user_id=a) $$;
`);
for(const [i,id] of ids.entries()) await db.query('insert into public.profiles values($1,$2,null)',[id,`Person ${i+1}`]);
const sql = await readFile(new URL('../sql/profile_visits_and_likes.sql',import.meta.url),'utf8');
await db.exec(sql);
await db.exec(sql); // Installation is repeatable.
passed++;
async function actor(id,role='authenticated') {
  await db.exec('reset role');
  await db.query("select set_config('request.jwt.claim.sub',$1,false)",[id||'']);
  await db.exec(`set role ${role}`);
}
async function rpc(name,args=[]) {
  const placeholders=args.map((_,i)=>`$${i+1}`).join(',');
  return (await db.query(`select public.${name}(${placeholders}) as result`,args)).rows[0].result;
}
async function visitors(before=null,beforeId=null,limit=30) {
  return (await db.query('select * from public.native_profile_visitors_get($1,$2,$3)',[before,beforeId,limit])).rows;
}
function ok(value) { assert.ok(value); passed++; }
function eq(value,want) { assert.deepEqual(value,want); passed++; }
async function denied(fn,code='42501') {
  let caught; try { await fn(); } catch(err) { caught=err; }
  assert.equal(caught?.code,code); passed++;
}
await actor(a,'anon');
await denied(()=>rpc('native_profile_social_get',[a]));
await actor(null);
await denied(()=>rpc('native_profile_social_get',[a]));
await actor(a);
eq((await rpc('native_profile_social_get',[a])).history_enabled,false);
await denied(()=>db.query('select * from afilishop_profile_social.visits'));
await denied(()=>db.query('insert into afilishop_profile_social.likes values($1,$2,now())',[b,a]));
eq(await rpc('native_profile_visit_record',[b]),false);
eq((await rpc('native_profile_history_set',[true])).history_enabled,true);
eq(await rpc('native_profile_visit_record',[b]),false);
await actor(b);
await rpc('native_profile_history_set',[true]);
await actor(a);
eq(await rpc('native_profile_visit_record',[b]),true);
eq(await rpc('native_profile_visit_record',[b]),true);
eq(await rpc('native_profile_visit_record',[a]),false);
eq((await visitors()).length,0); // Cannot read B's list while authenticated as A.
await actor(b);
eq((await visitors()).map(x=>x.user_id),[a]);
eq((await visitors())[0].display_name,'Person 1');
await actor(a);
eq((await rpc('native_profile_like_set',[b,true])).likes_count,1);
eq((await rpc('native_profile_like_set',[b,true])).likes_count,1);
eq((await rpc('native_profile_like_set',[b,true])).liked_by_me,true);
await denied(()=>rpc('native_profile_like_set',[a,true]),'22023');
await actor(c);
await rpc('native_profile_history_set',[true]);
await rpc('native_profile_visit_record',[b]);
eq((await rpc('native_profile_like_set',[b,true])).likes_count,2);
await actor(b);
eq((await visitors()).length,2);
await db.exec('reset role');
await db.query('update afilishop_profile_social.visits set last_visited_at=$1 where profile_user_id=$2',['2099-01-01T00:00:00Z',b]);
await actor(b);
const page=await visitors(null,null,1);
eq(page.length,1);
eq((await visitors(page[0].last_visited_at,page[0].user_id,1))[0].user_id,c);
await db.exec('reset role');
await db.query('insert into public.fixture_blocks values($1,$2)',[a,b]);
await actor(b);
eq((await visitors()).map(x=>x.user_id),[c]);
eq((await rpc('native_profile_social_get',[b])).likes_count,1);
await actor(a);
eq(await rpc('native_profile_visit_record',[b]),false);
await denied(()=>rpc('native_profile_like_set',[b,true]));
eq((await rpc('native_profile_like_set',[b,false])).liked_by_me,false);
await actor(c);
await rpc('native_profile_history_set',[false]);
await actor(b);
eq((await visitors()).length,0);
await actor(c);
await rpc('native_profile_history_set',[true]);
await actor(b);
eq((await visitors()).length,0); // Re-enabling cannot retroactively reveal visits.
await actor(c);
await rpc('native_profile_visit_record',[b]);
await db.exec('reset role');
await db.query("update afilishop_profile_social.visits set last_visited_at=now()-interval '31 days' where viewer_user_id=$1",[c]);
await actor(b);
eq((await visitors()).length,0);
await db.exec('reset role');
await db.query('insert into public.fixture_restricted values($1)',[d]);
await actor(d);
await denied(()=>rpc('native_profile_like_set',[b,true]));
eq((await rpc('native_profile_social_get',[b])).can_like,false);
await actor(b);
eq((await rpc('native_profile_social_get',[b])).can_like,false);
await denied(()=>rpc('native_profile_history_set',[null]),'22023');
await denied(()=>rpc('native_profile_social_get',['00000000-0000-0000-0000-000000000099']),'22023');
await db.exec('reset role');
const exposure=(await db.query(`select count(*)::int as n from pg_proc p join pg_namespace s on s.oid=p.pronamespace
  where s.nspname='public' and p.proname like 'native_profile_%' and p.prosecdef`)).rows[0].n;
eq(exposure,0);
const tables=(await db.query("select bool_and(relrowsecurity) as enabled from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='afilishop_profile_social' and c.relkind='r'")).rows[0].enabled;
eq(tables,true);
await db.query('delete from public.profiles where id=$1',[c]);
eq((await db.query('select count(*)::int as n from afilishop_profile_social.likes where user_id=$1',[c])).rows[0].n,0);
await db.close();
console.log(`Profile social: ${passed} PostgreSQL assertions passed.`);
