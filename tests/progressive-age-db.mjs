import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import { PGlite } from '@electric-sql/pglite';
const db = new PGlite();
const sql = (s, p = []) => db.query(s, p);
const scalar = async (s, p=[]) => Object.values((await sql(s,p)).rows[0])[0];
const uid = n => `00000000-0000-4000-8000-${String(n).padStart(12,'0')}`;
const user = async (n,dob) => {
 await sql('INSERT INTO auth.users(id) VALUES($1)',[uid(n)]);
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claim.role','authenticated',false)",[uid(n)]);
 if(dob) await sql('SELECT public.progressive_declare_birth_date($1)',[dob]);
};
const service = () => sql("SELECT set_config('request.jwt.claim.role','service_role',false)");
const signal = (n,rule,source='test') => sql('SELECT age_guard.signal($1,$2,$3)',[uid(n),rule,source]);
const snapshot = async () => scalar('SELECT public.progressive_age_snapshot()');
await db.exec(`CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role BYPASSRLS;
 CREATE SCHEMA auth;
 CREATE TABLE auth.users(id uuid PRIMARY KEY,created_at timestamptz DEFAULT now());
 CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
 CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql STABLE AS $$ SELECT nullif(current_setting('request.jwt.claim.role',true),'') $$;
 GRANT USAGE ON SCHEMA auth TO anon,authenticated,service_role;
 CREATE TABLE public.social_videos(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),user_id uuid REFERENCES auth.users,description text,views_count integer DEFAULT 0);
 CREATE TABLE public.profiles(id uuid PRIMARY KEY REFERENCES auth.users,bio text,display_name text,username text);
 CREATE TABLE public.user_roles(user_id uuid REFERENCES auth.users,role text);
 CREATE TABLE public.user_reports(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),reporter_id uuid,reported_user_id uuid,reason text);
 CREATE TABLE public.live_viewers(user_id uuid);
 GRANT SELECT,INSERT ON public.live_viewers TO authenticated;
 CREATE TABLE public.products(id uuid); CREATE TABLE public.categories(id uuid);
 GRANT SELECT,INSERT,UPDATE,DELETE ON public.social_videos TO authenticated;
 ALTER TABLE public.social_videos ENABLE ROW LEVEL SECURITY;
 CREATE POLICY baseline ON public.social_videos TO authenticated USING(true) WITH CHECK(true);`);
await db.exec(await readFile(new URL('../supabase/sql/step1_install_age_assurance_safe_20261008.sql',import.meta.url),'utf8'));
await db.exec(await readFile(new URL('../supabase/sql/didit_age_assurance.sql',import.meta.url),'utf8'));
const install=await readFile(new URL('../supabase/sql/progressive_age_assurance.sql',import.meta.url),'utf8');
await db.exec(install);
await db.exec(install); // idempotent installation
const upgrade=await readFile(new URL('../supabase/sql/progressive_age_observation_upgrade.sql',import.meta.url),'utf8');
await db.exec(upgrade);await db.exec(upgrade); // existing SQL 1–9 upgrade is repeatable
let passed=0;
const check=async(name,fn)=>{await fn();passed++;console.log(`PASS ${name}`);};
await check('exact age at 13th birthday and leap-day boundaries',async()=>{
 assert.equal(await scalar("SELECT age_guard.years('2013-10-09','2026-10-09')"),13);
 assert.equal(await scalar("SELECT age_guard.years('2013-10-10','2026-10-09')"),12);
 assert.equal(await scalar("SELECT age_guard.years('2012-02-29','2025-02-28')"),12);
 assert.equal(await scalar("SELECT age_guard.years('2012-02-29','2025-03-01')"),13);
});
await check('installation preserves legacy behavior while disabled',async()=>{
 await user(1,'2000-01-01'); assert.equal((await snapshot()).enabled,false);
 assert.equal((await snapshot()).social_allowed,false);
});
await sql('SELECT age_guard.set_enabled(true)');
await check('seven days and three distinct active days required before KYC',async()=>{
 await user(900,'2000-01-01');
 for(let i=0;i<5;i++)await snapshot();
 assert.equal(await scalar('SELECT count(*)::int FROM age_guard.usage_days WHERE user_id=$1',[uid(900)]),1);
 await service();await signal(900,'confirmed_report');await signal(900,'explicit_under13');
 assert.equal((await snapshot()).age_verification_status,'self_declared');
 assert.equal((await scalar('SELECT public.reserve_progressive_age_attempt($1)',[uid(900)])).error,'verification_not_required');
 await sql("INSERT INTO age_guard.usage_days(user_id,used_on,first_seen_at) VALUES($1,current_date-1,now()-interval '1 day'),($1,current_date-2,now()-interval '2 days')",[uid(900)]);
 assert.equal((await snapshot()).age_verification_status,'self_declared');
 await sql("UPDATE age_guard.usage_days SET first_seen_at=now()-interval '8 days' WHERE user_id=$1 AND used_on=current_date-2",[uid(900)]);
 assert.equal((await snapshot()).age_verification_status,'under_review');
 await sql('DELETE FROM auth.users WHERE id=$1',[uid(900)]);
});
await check('backend polling cannot fabricate active days and clients cannot write history',async()=>{
 await user(901,'2000-01-01');await service();
 await sql('DELETE FROM age_guard.usage_days WHERE user_id=$1',[uid(901)]);await snapshot();
 assert.equal(await scalar('SELECT count(*)::int FROM age_guard.usage_days WHERE user_id=$1',[uid(901)]),0);
 await sql("SELECT set_config('request.jwt.claim.role','authenticated',false)");await db.exec('SET ROLE authenticated');
 await assert.rejects(sql('INSERT INTO age_guard.usage_days(user_id,used_on) VALUES($1,current_date-30)',[uid(901)]),/permission denied/);
 await db.exec('RESET ROLE');
 await sql('DELETE FROM auth.users WHERE id=$1',[uid(901)]);
});
// Older behavior regressions explicitly bypass only the observation window in this fixture.
await sql('UPDATE age_guard.policy SET min_observation_days=0,min_active_days=0');
await sql("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claim.role','authenticated',false)",[uid(1)]);
await check('adult declaration releases normal access without KYC',async()=>{
 const a=await snapshot();assert.equal(a.age_verification_status,'self_declared');assert.equal(a.social_allowed,true);assert.equal(a.suspicion_score,0);
});
await check('under13 blocked completely and DOB immutable',async()=>{
 await user(2,new Date().getUTCFullYear()+'-01-01');const a=await snapshot();
 assert.equal(a.age_verification_status,'banned_underage');assert.equal(a.read_allowed,false);
 await assert.rejects(sql("SELECT public.progressive_declare_birth_date('2000-01-01')"),/birth_date_immutable/);
});
await check('13–17 social allowed but adult functions denied',async()=>{
 await user(3,`${new Date().getUTCFullYear()-15}-01-01`);const a=await snapshot();assert.equal(a.social_allowed,true);assert.equal(a.adult_allowed,false);
});
await check('missing DOB cannot use app',async()=>{
 await user(4);assert.equal((await snapshot()).read_allowed,false);
});
await check('weak/context signals never request document',async()=>{
 await user(5,'2000-01-01');await service();
 for(const r of ['school_context','new_account_context','confirmed_minor_interactions','username_birth_year','restricted18_attempt','school_hours','little_adult_activity'])await signal(5,r);
 const a=await snapshot();assert.equal(a.age_verification_status,'self_declared');assert.ok(a.suspicion_score<=30);
});
await check('two independent strong signals trigger at75; repeated sources do not multiply',async()=>{
 await user(6,'2000-01-01');await service();await signal(6,'confirmed_report');
 for(let i=0;i<10;i++)await signal(6,'confirmed_report','duplicate'+i);
 assert.equal((await snapshot()).suspicion_score,40);
 await signal(6,'explicit_under13');const a=await snapshot();assert.equal(a.suspicion_score,75);assert.equal(a.age_verification_status,'under_review');assert.equal(a.social_allowed,false);assert.equal(a.read_allowed,true);
});
await check('direct clients cannot mutate score or call service-only RPC',async()=>{
 await sql("SELECT set_config('request.jwt.claim.role','authenticated',false)");
 await db.exec('SET ROLE authenticated');
 await assert.rejects(sql("UPDATE public.account_age_assurance SET suspicion_score=0 WHERE user_id=$1",[uid(6)]),/permission denied/);
 await assert.rejects(sql("SELECT public.record_age_signal($1,'school_hours','x',true)",[uid(6)]),/permission denied/);
 await assert.rejects(sql('SELECT * FROM age_guard.signals'),/permission denied/);
 await db.exec('RESET ROLE');
});
await check('RLS denies reads when DOB missing; normal feed stays readable for eligible users',async()=>{
 await service();await sql('INSERT INTO public.social_videos(user_id,description) VALUES($1,$2)',[uid(1),'normal video']);
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claim.role','authenticated',false)",[uid(4)]);
 await db.exec('SET ROLE authenticated');assert.equal(await scalar('SELECT count(*)::int FROM public.social_videos'),0);await db.exec('RESET ROLE');
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false)",[uid(1)]);
 await db.exec('SET ROLE authenticated');assert.equal(await scalar('SELECT count(*)::int FROM public.social_videos'),1);await db.exec('RESET ROLE');
});
const attempt=async(n)=>{
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false)",[uid(n)]);
 await service();const a=await scalar('SELECT public.reserve_progressive_age_attempt($1)',[uid(n)]);
 const s=crypto.randomUUID();await sql('INSERT INTO public.didit_verification_sessions(session_id,user_id) VALUES($1,$2)',[s,uid(n)]);
 await sql('SELECT public.bind_progressive_age_session($1,$2)',[a.attempt_id,s]);return {a,s};
};
const doc=(n,s,status,dob=null)=>sql('SELECT public.apply_didit_age_assurance($1,$2,$3,$4)',[uid(n),status,dob,s]);
await check('declined/expired verification stays in review, never bans',async()=>{
 const {s}=await attempt(6);await doc(6,s,'Declined');assert.equal((await snapshot()).age_verification_status,'under_review');
 const b=await attempt(6);await doc(6,b.s,'Expired');assert.equal((await snapshot()).age_verification_status,'under_review');
});
await check('approved adult resets score; duplicate/late failures do not revoke progressive access',async()=>{
 const {s}=await attempt(6);await doc(6,s,'Approved','2000-01-01');await doc(6,s,'Approved','2000-01-01');await doc(6,s,'Declined');
 const a=await snapshot();assert.equal(a.age_verification_status,'document_verified');assert.equal(a.suspicion_score,0);assert.equal(a.social_allowed,true);
 assert.equal(await scalar('SELECT count(*)::int FROM age_guard.feedback'),1);
});
await check('verified accounts cannot be re-gated by text or reports',async()=>{
 await signal(6,'confirmed_report');await signal(6,'explicit_under13');assert.equal((await snapshot()).age_verification_status,'document_verified');assert.equal((await snapshot()).suspicion_score,0);
});
await check('approved document under13 bans and learns only once',async()=>{
 await user(7,'2000-01-01');await service();await signal(7,'confirmed_report');await signal(7,'explicit_under13');const {s}=await attempt(7);
 await doc(7,s,'Approved',`${new Date().getUTCFullYear()-10}-01-01`);await doc(7,s,'Approved',`${new Date().getUTCFullYear()-10}-01-01`);
 const a=await snapshot();assert.equal(a.age_verification_status,'banned_underage');assert.equal(a.read_allowed,false);
 assert.equal(await scalar("SELECT true_positives FROM age_guard.rules WHERE code='confirmed_report'"),1);
 assert.equal(await scalar("SELECT weight FROM age_guard.rules WHERE code='confirmed_report'"),40);
});
await check('conservative text: explicit self-age yes; third party, school grade and ambiguous birthyear no',async()=>{
 await user(8,'2000-01-01');await service();
 await sql("SELECT age_guard.scan_text($1,'profile','tenho 12 anos','')",[uid(8)]);assert.equal((await snapshot()).suspicion_score,35);
 for(const text of ['meu filho: tenho 12 anos','sou professora de ensino fundamental','faço 13 esse ano','sou de '+(new Date().getUTCFullYear()-13)]){
  await sql("SELECT age_guard.scan_text($1,'profile',$2,'')",[uid(8),text]);assert.ok((await snapshot()).suspicion_score<35);
 }
});
await check('one strong family plus weak signals does not trigger even near threshold',async()=>{
 await signal(8,'confirmed_report');await signal(8,'username_birth_year');await signal(8,'school_context');assert.equal((await snapshot()).age_verification_status,'self_declared');
});
await check('reports queue does not change score; reporter dedup; moderation restricted',async()=>{
 await user(9,'2000-01-01');const before=await scalar('SELECT suspicion_score FROM public.account_age_assurance WHERE user_id=$1',[uid(8)]);
 const a=await scalar('SELECT public.report_underage_account($1,$2)',[uid(8),'Evidência a ser examinada pelo moderador']);
 const b=await scalar('SELECT public.report_underage_account($1,$2)',[uid(8),'Mesma denúncia repetida']);assert.equal(a,b);
 assert.equal(await scalar('SELECT suspicion_score FROM public.account_age_assurance WHERE user_id=$1',[uid(8)]),before);
 await assert.rejects(sql('SELECT public.moderate_age_report($1,true)',[a]),/service_required/);
});
await check('appeal works for banned accounts and deduplicates',async()=>{
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false)",[uid(7)]);
 const a=await scalar("SELECT public.appeal_age_decision('Gostaria de contestar a data confirmada')");
 assert.equal(await scalar("SELECT public.appeal_age_decision('Gostaria de contestar novamente')"),a);
});
await check('verified teen retains13+ access and18+ restriction',async()=>{
 await user(10,'2000-01-01');await service();await signal(10,'confirmed_report');await signal(10,'explicit_under13');const {s}=await attempt(10);
 await doc(10,s,'Approved',`${new Date().getUTCFullYear()-15}-01-01`);const a=await snapshot();assert.equal(a.social_allowed,true);assert.equal(a.adult_allowed,false);
});
await check('owner exemption never bypasses DOB or minimum age',async()=>{
 await user(11,'2000-01-01');await service();await sql("INSERT INTO public.user_roles VALUES($1,'admin')",[uid(11)]);
 await signal(11,'confirmed_report');await signal(11,'explicit_under13');assert.equal((await snapshot()).social_allowed,true);assert.equal((await snapshot()).age_verification_status,'self_declared');
 await user(12);await sql("INSERT INTO public.user_roles VALUES($1,'admin')",[uid(12)]);assert.equal((await snapshot()).read_allowed,false);
});
await check('original report menu queues an age report without adding suspicion',async()=>{
 await user(13,'2000-01-01');await sql('INSERT INTO public.user_reports(reporter_id,reported_user_id,reason) VALUES($1,$2,$3)',[uid(13),uid(1),'video:example:Conta de menor de 13 anos']);
 assert.equal(await scalar('SELECT count(*)::int FROM age_guard.reports WHERE reporter_id=$1',[uid(13)]),1);
 assert.equal(await scalar('SELECT suspicion_score FROM public.account_age_assurance WHERE user_id=$1',[uid(1)]),0);
});
await check('stronger learned weight plus context cannot cross70 with a single strong family',async()=>{
 await user(14,'2000-01-01');await service();await sql("UPDATE age_guard.rules SET weight=50 WHERE code='confirmed_report'");
 for(const rule of ['confirmed_report','school_context','new_account_context','username_birth_year','confirmed_minor_interactions'])await signal(14,rule);
 assert.ok((await snapshot()).suspicion_score<70);assert.equal((await snapshot()).age_verification_status,'self_declared');
 await sql("UPDATE age_guard.rules SET weight=40 WHERE code='confirmed_report'");
});
await check('RLS installation preserves pre-existing reads while denying underage writes to adult tables',async()=>{
 await sql("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claim.role','authenticated',false)",[uid(3)]);
 await db.exec('SET ROLE authenticated');assert.equal(await scalar('SELECT count(*)::int FROM public.live_viewers'),0);
 await assert.rejects(sql('INSERT INTO public.live_viewers(user_id) VALUES($1)',[uid(3)]),/age_access_denied/);await db.exec('RESET ROLE');
});
await check('learning increases only after20 independent verified positives and reduces after false positives',async()=>{
 await service();
 await sql("UPDATE age_guard.rules SET true_positives=0,false_positives=0,weight=base_weight");
 for(let i=0;i<20;i++){
  await sql('INSERT INTO auth.users(id) VALUES($1)',[uid(100+i)]);
  const id=crypto.randomUUID();await sql("INSERT INTO age_guard.reviews(id,user_id,expires_at,score,rules_snapshot,policy_version,state) VALUES($1,$2,now(),75,'{\"explicit_under13\":35}',1,'under13')",[id,uid(100+i)]);
  await sql("SELECT age_guard.learn($1,'under13')",[id]);await sql("SELECT age_guard.learn($1,'under13')",[id]);
 }
 assert.equal(await scalar("SELECT weight FROM age_guard.rules WHERE code='explicit_under13'"),40);
 for(let i=0;i<2;i++){
  await sql('INSERT INTO auth.users(id) VALUES($1)',[uid(120+i)]);
  const id=crypto.randomUUID();await sql("INSERT INTO age_guard.reviews(id,user_id,expires_at,score,rules_snapshot,policy_version,state) VALUES($1,$2,now(),75,'{\"explicit_under13\":35}',1,'verified')",[id,uid(120+i)]);
  await sql("SELECT age_guard.learn($1,'eligible')",[id]);
 }
 assert.equal(await scalar("SELECT weight FROM age_guard.rules WHERE code='explicit_under13'"),35);
});
await check('legacy verified document without declared DOB still requires birth-date collection',async()=>{
 await user(15);await snapshot();await service();
 await sql("UPDATE public.account_age_assurance SET status='verified_18_plus',verification_provider='didit:approved',verified_at=now(),verified_birth_date='2000-01-01',age_verification_status='document_verified' WHERE user_id=$1",[uid(15)]);
 const missing=await snapshot();assert.equal(missing.age_verification_status,'pending_birth_date');assert.equal(missing.read_allowed,false);
 await sql("SELECT set_config('request.jwt.claim.role','authenticated',false)");
 await sql("SELECT public.progressive_declare_birth_date('2000-01-01')");
 const declared=await snapshot();assert.equal(declared.age_verification_status,'document_verified');assert.equal(declared.read_allowed,true);
});
console.log(`${passed} database behavior checks passed`);
await db.close();

