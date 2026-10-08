/** Runs only in an isolated in-memory PostgreSQL WASM instance.
 * PGLITE_MODULE points to a local installation of @electric-sql/pglite.
 * No connection string, deployed project, JWT or live database is accepted.
 */
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { randomUUID } from 'node:crypto';
import { pathToFileURL } from 'node:url';
const { PGlite } = await import(pathToFileURL(process.env.PGLITE_MODULE).href);
const db = new PGlite();
await db.exec(`
 CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role;
 CREATE SCHEMA auth;
 CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
 $$SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
 CREATE TABLE public.social_videos(id uuid PRIMARY KEY, user_id uuid, title text,
   is_active boolean DEFAULT true, views_count integer DEFAULT 0, updated_at timestamptz DEFAULT now());
 CREATE TABLE public.video_view_events(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
   video_id uuid NOT NULL REFERENCES public.social_videos(id) ON DELETE CASCADE,
   user_id uuid, progress_pct integer DEFAULT 0, completed boolean DEFAULT false, created_at timestamptz DEFAULT now());
 GRANT USAGE ON SCHEMA public,auth TO anon,authenticated;
 GRANT SELECT,INSERT,UPDATE ON public.social_videos TO authenticated;
 GRANT SELECT ON public.social_videos TO anon;
 GRANT INSERT,UPDATE,DELETE ON public.video_view_events TO anon,authenticated;
 CREATE FUNCTION public.admin_set_video_metrics_full(uuid,integer,integer,integer,integer,integer)
 RETURNS void LANGUAGE sql SECURITY DEFINER AS
 $$UPDATE public.social_videos SET views_count=$2 WHERE id=$1$$;
 GRANT EXECUTE ON FUNCTION public.admin_set_video_metrics_full(uuid,integer,integer,integer,integer,integer) TO authenticated;
`);
// Upgrade the actual previous counter trigger/RPC, rather than testing only a
// blank schema. Otherwise an old trigger could silently double the increment.
await db.exec(await readFile(new URL('../migrations/20261005184500_idempotent_video_views.sql', import.meta.url),'utf8'));
const video = randomUUID();
await db.query('INSERT INTO public.social_videos(id,views_count) VALUES($1,37)', [video]);
await db.exec(await readFile(new URL('../migrations/20261008190000_qualified_video_views.sql', import.meta.url),'utf8'));
let passed = 0;
const pass = name => { passed++; console.log('PASS:', name); };
const sql = async (q,p=[]) => (await db.query(q,p)).rows;
async function actor(id) {
 await db.exec('RESET ROLE');
 await db.query("SELECT set_config('request.jwt.claim.sub',$1,false)", [id ?? '']);
 await db.exec(`SET ROLE ${id ? 'authenticated' : 'anon'}`);
}
async function begin(id=video, guest=null, impression=randomUUID()) {
 return (await sql('SELECT public.begin_qualified_video_view($1::uuid,$2::uuid,$3::text) AS r',[id,impression,guest]))[0].r;
}
async function confirm(token,watched=3000,guest=null) {
 return (await sql('SELECT public.confirm_qualified_video_view($1::uuid,$2::bigint,$3::text) AS r',[token,watched,guest]))[0].r;
}
async function age(token,seconds=4) {
 await db.exec('RESET ROLE');
 await db.query("UPDATE private.video_view_attempts SET started_at=clock_timestamp()-($2::int * interval '1 second') WHERE token=$1::uuid",[token,seconds]);
}
const viewer=randomUUID();
await actor(viewer);
const impression=randomUUID(); const start=await begin(video,null,impression);
assert.ok(start.view_token);
assert.equal((await begin(video,null,impression)).view_token,start.view_token);
pass('retrying start returns the same server challenge');
assert.equal((await confirm(start.view_token,2999)).reason,'insufficient_play'); pass('below 3 seconds is not a view');
assert.equal((await confirm(start.view_token)).reason,'too_early'); pass('forged instant 3s is rejected by server time');
await age(start.view_token); await actor(viewer);
assert.equal((await confirm(start.view_token,100000)).reason,'invalid_time'); pass('claimed watched time cannot exceed server elapsed time');
const receipt=await confirm(start.view_token);
assert.equal(receipt.counted,true); assert.equal(receipt.views_count,38); pass('qualified view increments atomically and preserves historical count');
assert.equal((await confirm(start.view_token)).reason,'duplicate'); pass('same challenge retry does not increment');
assert.equal((await begin()).reason,'cooldown'); pass('new impression for same user/video is blocked for 45 minutes');
const overlappingViewer=randomUUID(); await actor(overlappingViewer);
const overlappingA=await begin(); const overlappingB=await begin();
await age(overlappingA.view_token); await age(overlappingB.view_token); await actor(overlappingViewer);
assert.equal((await confirm(overlappingA.view_token)).counted,true);
assert.equal((await confirm(overlappingB.view_token)).reason,'cooldown');
pass('multiple challenges opened before counting still share the viewer cooldown');
let previousCount=(await sql('SELECT views_count FROM public.social_videos WHERE id=$1',[video]))[0].views_count;
for(let i=0;i<2;i++) {
 const independentViewer=randomUUID(); await actor(independentViewer);
 const independent=await begin(); await age(independent.view_token); await actor(independentViewer);
 const independentReceipt=await confirm(independent.view_token);
 assert.equal(independentReceipt.counted,true);
 assert.equal(independentReceipt.views_count,Number(previousCount)+1);
 previousCount=independentReceipt.views_count;
}
pass('different viewers count independently without losing an increment');
await db.exec('RESET ROLE');
await db.query("UPDATE private.video_view_cooldowns SET counted_at=clock_timestamp()-interval '46 minutes' WHERE viewer_key=$1",['u:'+viewer]);
await actor(viewer); const later=await begin(); await age(later.view_token); await actor(viewer);
assert.equal((await confirm(later.view_token)).counted,true); pass('same user can count again after cooldown');
await actor(null); const guest=await begin(); assert.equal(guest.viewer_token.length,64);
await age(guest.view_token); await actor(null);
assert.equal((await confirm(guest.view_token,3000,guest.viewer_token)).counted,true);
assert.equal((await begin(video,guest.viewer_token)).reason,'cooldown'); pass('opaque guest identity persists across impressions');
const stranger=await begin();
assert.equal((await confirm(guest.view_token,3000,stranger.viewer_token)).reason,'invalid_token'); pass('guest cannot confirm another viewer challenge');
assert.equal((await begin(video,'x'.repeat(64))).reason,'invalid_guest'); pass('caller cannot invent a registered guest identity');
await actor(randomUUID());
await assert.rejects(()=>db.query('UPDATE public.social_videos SET views_count=999999 WHERE id=$1',[video]));
await assert.rejects(()=>db.query('INSERT INTO public.social_videos(id,views_count) VALUES($1,99999)',[randomUUID()]));
await db.query("UPDATE public.social_videos SET title='Allowed metadata edit' WHERE id=$1",[video]); pass('front-end count UPDATE/INSERT blocked; metadata edit allowed');
await assert.rejects(()=>db.query('INSERT INTO public.video_view_events(video_id) VALUES($1)',[video]));
assert.equal((await sql('SELECT public.record_video_view($1::uuid,$2::uuid) AS r',[video,randomUUID()]))[0].r,false);
pass('raw INSERT and legacy instant RPC cannot bypass qualification');
await assert.rejects(()=>db.query('SELECT public.admin_set_video_metrics_full($1,999,0,0,0,0)',[video]));
pass('legacy manual-metrics RPC cannot bypass server-managed views');
const unauthorized=await begin(); await age(unauthorized.view_token); await actor(randomUUID());
assert.equal((await confirm(unauthorized.view_token)).reason,'invalid_token'); pass('JWT identity is server-derived, not caller-supplied userId');
const retryViewer=randomUUID(); await actor(retryViewer); const repeated=await begin(); await age(repeated.view_token); await actor(retryViewer);
const repeats=await Promise.all(Array.from({length:32},()=>confirm(repeated.view_token)));
assert.equal(repeats.filter(x=>x.counted).length,1); pass('32 queued duplicate confirmations produce exactly one increment');
// PGlite uses one database connection: this tests idempotent transactions, not
// multi-connection lock contention. Production locking remains PostgreSQL row
// UPDATE + transaction advisory locks, exercised by the same SQL statements.
await db.exec('RESET ROLE');
const rateViewer=randomUUID(); await actor(rateViewer);
for(let i=0;i<60;i++) {
 const id=randomUUID(); await db.exec('RESET ROLE');
 await db.query('INSERT INTO public.social_videos(id) VALUES($1)',[id]); await actor(rateViewer); await begin(id);
}
assert.equal((await begin()).reason,'rate_limit'); pass('server limits one actor to 60 start requests/minute');
const countViewer=randomUUID();
for(let i=0;i<21;i++) {
 await db.exec('RESET ROLE'); const id=randomUUID(); await db.query('INSERT INTO public.social_videos(id) VALUES($1)',[id]);
 await actor(countViewer); const s=await begin(id); await age(s.view_token); await actor(countViewer);
 const result=await confirm(s.view_token);
 assert.equal(result.reason,i<20?'counted':'rate_limit');
}
pass('server limits one actor to 20 qualified views/minute');
await db.exec('RESET ROLE');
const expiredViewer=randomUUID(); await actor(expiredViewer); const expired=await begin(); await age(expired.view_token,601); await actor(expiredViewer);
assert.equal((await confirm(expired.view_token)).reason,'expired'); pass('challenge expires after ten minutes');
await db.exec('RESET ROLE'); const inactiveId=randomUUID();
await db.query('INSERT INTO public.social_videos(id) VALUES($1)',[inactiveId]);
const inactiveViewer=randomUUID(); await actor(inactiveViewer); const inactiveStart=await begin(inactiveId);
await age(inactiveStart.view_token); await db.query('UPDATE public.social_videos SET is_active=false WHERE id=$1',[inactiveId]);
await actor(inactiveViewer);
assert.equal((await begin(inactiveId)).reason,'unavailable');
assert.equal((await confirm(inactiveStart.view_token)).reason,'unavailable');
pass('inactive videos cannot start or confirm a view');
await db.exec('RESET ROLE');
const huge=randomUUID(); await db.query('INSERT INTO public.social_videos(id,views_count) VALUES($1,3500000000)',[huge]);
const hugeActor=randomUUID(); await actor(hugeActor);
const hugeStart=await begin(huge); await age(hugeStart.view_token);
await actor(hugeActor); assert.equal((await confirm(hugeStart.view_token)).views_count,3500000001);
pass('64-bit counter supports billions without overflow');
await db.exec('RESET ROLE');
await db.exec(await readFile(new URL('../migrations/20261008190000_qualified_video_views.sql', import.meta.url),'utf8'));
assert.equal(Number((await sql('SELECT views_count FROM public.social_videos WHERE id=$1',[huge]))[0].views_count),3500000001);
pass('migration can be rerun without resetting counts');
await db.close(); console.log(`RESULT: ${passed} PostgreSQL checks passed`);
