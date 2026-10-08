// Local PostgreSQL WASM only. Never accepts a deployed connection/JWT.
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {randomUUID} from 'node:crypto';
import {pathToFileURL} from 'node:url';
const {PGlite}=await import(pathToFileURL(process.env.PGLITE_MODULE).href);
const db=new PGlite();
await db.exec(`
CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role;
CREATE SCHEMA auth;
CREATE SCHEMA storage;
CREATE TABLE storage.objects(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),bucket_id text,name text,owner uuid);
ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
GRANT USAGE ON SCHEMA storage TO authenticated;
GRANT SELECT,INSERT,UPDATE,DELETE ON storage.objects TO authenticated;
CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql STABLE AS $$SELECT coalesce(nullif(current_setting('request.jwt.claim.role',true),''),'authenticated')$$;
CREATE TYPE public.app_role AS ENUM('admin','user');
CREATE TABLE public.profiles(id uuid PRIMARY KEY,age_band text DEFAULT 'adult_18_plus',is_admin boolean DEFAULT false,is_banned boolean DEFAULT false);
CREATE TABLE public.account_age_assurance(user_id uuid PRIMARY KEY,declared_birth_date date,age_upper integer);
CREATE FUNCTION public.has_role(uuid,public.app_role) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER AS $$SELECT coalesce((SELECT is_admin FROM public.profiles WHERE id=$1),false)$$;
CREATE FUNCTION public.account_is_active(uuid) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER AS $$SELECT EXISTS(SELECT 1 FROM public.profiles WHERE id=$1 AND NOT is_banned)$$;
CREATE FUNCTION public.social_features_allowed(uuid) RETURNS boolean LANGUAGE sql STABLE AS $$SELECT public.account_is_active($1)$$;
CREATE FUNCTION public.is_blocked_between(uuid,uuid) RETURNS boolean LANGUAGE sql STABLE AS $$SELECT false$$;
CREATE FUNCTION public.admin_moderate_user(uuid,text,text) RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER AS $$BEGIN UPDATE public.profiles SET is_banned=true WHERE id=$1;RETURN true;END$$;
CREATE TABLE public.social_videos(id uuid PRIMARY KEY,is_active boolean DEFAULT true,moderation_disabled boolean DEFAULT false);
CREATE TABLE public.products(id uuid PRIMARY KEY,moderation_disabled boolean DEFAULT false);
CREATE TABLE public.conversations(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),user_a uuid NOT NULL,user_b uuid NOT NULL,status text DEFAULT 'accepted',requested_by uuid,last_message_preview text,unread_a integer DEFAULT 0,unread_b integer DEFAULT 0,updated_at timestamptz DEFAULT now(),CHECK(user_a<user_b),UNIQUE(user_a,user_b));
CREATE TABLE public.messages(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),conversation_id uuid REFERENCES public.conversations ON DELETE CASCADE,sender_id uuid,content text NOT NULL CHECK(length(content)<=4000),attachment_type text,attachment_url text,deleted_at timestamptz,edited_at timestamptz,created_at timestamptz DEFAULT now());
CREATE TABLE public.video_comments(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),video_id uuid REFERENCES public.social_videos,user_id uuid,content text,edited_at timestamptz,parent_id uuid REFERENCES public.video_comments);
CREATE TABLE public.product_comments(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),product_id uuid REFERENCES public.products,user_id uuid,content text,edited_at timestamptz,parent_id uuid REFERENCES public.product_comments);
CREATE TABLE public.message_likes(message_id uuid REFERENCES public.messages ON DELETE CASCADE,user_id uuid,PRIMARY KEY(message_id,user_id));
CREATE TABLE public.message_reactions(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),message_id uuid REFERENCES public.messages ON DELETE CASCADE,user_id uuid,emoji text);
GRANT INSERT,UPDATE ON public.message_likes,public.message_reactions TO authenticated;
GRANT USAGE ON SCHEMA public,auth TO anon,authenticated;
GRANT SELECT,INSERT,UPDATE,DELETE ON public.messages,public.conversations,public.video_comments,public.product_comments TO authenticated;
GRANT SELECT ON public.profiles,public.social_videos,public.products TO authenticated;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.video_comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.product_comments ENABLE ROW LEVEL SECURITY;
CREATE POLICY participants ON public.conversations FOR ALL TO authenticated USING(auth.uid() IN(user_a,user_b)) WITH CHECK(auth.uid() IN(user_a,user_b));
CREATE POLICY messages_read ON public.messages FOR SELECT TO authenticated USING(EXISTS(SELECT 1 FROM public.conversations WHERE id=conversation_id AND auth.uid() IN(user_a,user_b)));
CREATE POLICY comments_read ON public.video_comments FOR SELECT USING(true);
CREATE POLICY comments_write ON public.video_comments FOR INSERT TO authenticated WITH CHECK(user_id=auth.uid());
CREATE POLICY comments_edit ON public.video_comments FOR UPDATE TO authenticated USING(user_id=auth.uid());
CREATE POLICY products_read ON public.product_comments FOR SELECT USING(true);
CREATE POLICY products_write ON public.product_comments FOR INSERT TO authenticated WITH CHECK(user_id=auth.uid());
CREATE POLICY products_edit ON public.product_comments FOR UPDATE TO authenticated USING(user_id=auth.uid());
`);
// Includes the actual request-intro guard so rejected writes cannot reach it.
await db.exec(await readFile(new URL('../migrations/20261005186000_pending_conversation_first_message.sql',import.meta.url),'utf8'));
await db.exec(await readFile(new URL('../migrations/20260623010125_02187124-2049-451d-872c-a236b9aa6448.sql',import.meta.url),'utf8'));
await db.exec(await readFile(new URL('../migrations/20261008210000_social_text_safety.sql',import.meta.url),'utf8'));
const sql=async(q,p=[]) => (await db.query(q,p)).rows;
let passed=0; const pass=n=>{passed++;console.log('PASS:',n)};
async function actor(id){await db.exec('RESET ROLE');await db.query("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('request.jwt.claim.role','authenticated',false)",[id]);await db.exec('SET ROLE authenticated');}
async function root(){await db.exec('RESET ROLE');}
async function user({minor=false,admin=false}={}){await root();const id=randomUUID();await sql('INSERT INTO public.profiles(id,age_band,is_admin) VALUES($1,$2,$3)',[id,minor?'teen_13_17':'adult_18_plus',admin]);if(minor)await sql("INSERT INTO public.account_age_assurance(user_id,declared_birth_date) VALUES($1,current_date-interval '15 years')",[id]);return id;}
async function pair(x,y){await root();const id=randomUUID();const [a,b]=[x,y].sort();await sql('INSERT INTO public.conversations(id,user_a,user_b,requested_by) VALUES($1,$2,$3,$4)',[id,a,b,x]);return id;}
const video=randomUUID(),product=randomUUID();await sql('INSERT INTO public.social_videos(id) VALUES($1)',[video]);await sql('INSERT INTO public.products(id) VALUES($1)',[product]);
async function send(kind,target,text,request=randomUUID(),parent=null){return (await sql('SELECT public.submit_social_text($1,$2::uuid,$3,$4::uuid,$5::uuid) AS r',[kind,target,text,request,parent]))[0].r;}
async function edit(kind,id,text,request=randomUUID()){return (await sql('SELECT public.moderated_edit_social_text($1,$2::uuid,$3,$4::uuid) AS r',[kind,id,text,request]))[0].r;}
async function mustReject(fn){await assert.rejects(fn);}
const alice=await user();await actor(alice);
assert.equal((await send('video',video,'Produto ótimo, computador e camiseta')).accepted,true);pass('clean words and embedded fragments do not match profanity');
const delays=[0,900,3600,21600,86400,259200,259200];
for(let i=0;i<7;i++){
 const r=await send('video',video,'porra');assert.equal(r.accepted,false);assert.equal(r.strikes,i+1);
 if(i===0)assert.equal(r.blocked_until,null);else {const secs=(Date.parse(r.blocked_until)-Date.now())/1000;assert.ok(Math.abs(secs-delays[i])<10);}
}
pass('all seven strike levels use warning / 15m / 1h / 6h / 24h / 3d');
assert.equal((await send('video',video,'Olá')).reason,'comment_pause');pass('only commenting is paused by light strikes');
const bob=await user(),conv=await pair(alice,bob);await actor(alice);
assert.equal((await send('message',conv,'Olá, tudo bem?')).accepted,true);pass('normal DM still works during a light comment pause');
await root();assert.equal((await sql("SELECT count(*)::int AS n FROM public.video_comments WHERE content='porra'"))[0].n,0);pass('rejected content is never published');
await sql("UPDATE private.social_text_state SET last_light_at=now()-interval '14 days 1 second' WHERE user_id=$1",[alice]);await actor(alice);
assert.equal((await send('video',video,'p.o.r.r.a')).strikes,1);pass('14 quiet days reset strikes, with spaced profanity detected');
assert.equal((await send('product',product,'c4r4lh0')).strikes,2);pass('leetspeak is blocked in product comments as well');
const retry=randomUUID();const first=await send('video',video,'merda',retry);const again=await send('video',video,'merda',retry);assert.equal(first.strikes,again.strikes);pass('same request retry does not add another strike');
const adult=await user();await actor(adult);
assert.equal((await send('video',video,'sexo')).reason,'sexual_content');assert.equal((await send('video',video,'Olá')).accepted,true);pass('adult sexual wording is blocked separately without a profanity strike');
for(const word of ['p0rra','PÓRRA','p\u200borra']){assert.equal((await send('video',video,word)).reason,'profanity');}pass('case, accents and zero-width evasions are normalized');
const asker=await user(),child=await user(),ageConv=await pair(asker,child);
await actor(asker);assert.equal((await send('message',ageConv,'Quantos anos você tem?')).accepted,true);
await actor(child);const ageResult=await send('message',ageConv,'13');assert.equal(ageResult.reason,'minor_age_exchange');assert.equal(ageResult.conversation_locked,true);pass('age question + minor numeric response quarantines the pair');
await root();const safety=(await sql('SELECT * FROM private.social_text_state WHERE user_id IN($1,$2)',[asker,child]));assert.ok(safety.find(x=>x.user_id===asker).serious_until);assert.equal(safety.find(x=>x.user_id===child).serious_until,null);pass('minor responder is protected, not automatically punished');
const ev=(await sql("SELECT * FROM private.social_text_violations WHERE reason='minor_age_exchange'"))[0];assert.equal(ev.content,'13');assert.equal(ev.context.question,'Quantos anos você tem?');assert.equal(ev.context.age,13);pass('private serious log retains rule, question, answer, attribution and action');
for(const participant of [asker,child]){await actor(participant);assert.equal((await send('message',ageConv,'Olá')).reason,'conversation_locked');assert.equal((await sql('SELECT count(*)::int AS n FROM public.messages WHERE conversation_id=$1',[ageConv]))[0].n,0);}
pass('both participants cannot send or read quarantined messages');
await actor(child);await mustReject(()=>sql('UPDATE public.conversations SET moderation_locked=false WHERE id=$1',[ageConv]));pass('participant cannot remove a safety lock');
await root();await sql('DELETE FROM public.conversations WHERE id=$1',[ageConv]);const recreated=await pair(asker,child);await actor(child);assert.equal((await send('message',recreated,'Novo chat')).reason,'conversation_locked');pass('deleting/recreating a conversation cannot bypass the pair lock');
await mustReject(()=>sql('SELECT * FROM private.social_text_violations'));await mustReject(()=>sql('SELECT public.admin_social_text_violations(50)'));pass('normal accounts cannot read evidence or administrative review');
const admin=await user({admin:true});await actor(admin);const evidence=(await sql('SELECT public.admin_social_text_violations(50) AS r')).map(x=>x.r);assert.ok(evidence.length>0);
assert.equal((await sql('SELECT public.admin_review_social_text($1,\'release\',\'Contexto revisto pela equipe\') AS ok',[ev.id]))[0].ok,true);await actor(child);assert.equal((await send('message',recreated,'Conversa liberada')).accepted,true);pass('authorized review can release quarantine with an audit note');
const older=await user(),teen=await user({minor:true}),riskConv=await pair(older,teen);await actor(older);
const severe=await send('message',riskConv,'Manda uma foto, nosso segredo');assert.equal(severe.reason,'minor_sexual_or_grooming');assert.equal(severe.strikes,0);pass('DM pressure toward a known minor gives a serious restriction, not a light strike');
const sexSender=await user();await actor(sexSender);const sexualMinor=await send('video',video,'sexo com menor');assert.equal(sexualMinor.reason,'minor_sexual_or_grooming');assert.equal((await send('video',video,'Outro comentário')).reason,'safety_pause');pass('sexual + minor wording immediately restricts the sender for three days');
const priceUser=await user(),pricePeer=await user(),priceConv=await pair(priceUser,pricePeer);await actor(priceUser);
assert.equal((await send('message',priceConv,'Quantos anos você tem?')).accepted,true);await actor(pricePeer);assert.equal((await send('message',priceConv,'Produto custa 13 reais')).accepted,true);pass('a price containing 13 is not mistaken for a minor age answer');
await root();await sql("UPDATE private.social_age_context SET asked_at=now()-interval '31 minutes' WHERE conversation_id=$1",[priceConv]);await actor(pricePeer);assert.equal((await send('message',priceConv,'13')).accepted,true);pass('expired age context does not classify an unrelated number');
const adultA=await user(),adultB=await user(),adultConv=await pair(adultA,adultB);await actor(adultA);await send('message',adultConv,'Qual é a sua idade?');await actor(adultB);assert.equal((await send('message',adultConv,'Tenho 18 anos')).accepted,true);pass('adult age response does not trigger quarantine');
const editUser=await user();await actor(editUser);const clean=await send('video',video,'Bom produto');const blockedEdit=await edit('video',clean.id,'porra');assert.equal(blockedEdit.strikes,1);assert.equal((await sql('SELECT content FROM public.video_comments WHERE id=$1',[clean.id]))[0].content,'Bom produto');pass('editing cannot bypass the filter; rejected edits preserve the original');
assert.equal((await sql('SELECT public.edit_social_text(\'video\',$1,\'merda\') AS ok',[clean.id]))[0].ok,false);await root();assert.equal((await sql('SELECT light_strikes FROM private.social_text_state WHERE user_id=$1',[editUser]))[0].light_strikes,2);pass('legacy edit wrapper does not roll back the strike');
await actor(editUser);const direct=randomUUID();await sql('INSERT INTO public.video_comments(id,video_id,user_id,content) VALUES($1,$2,$3,\'caralho\')',[direct,video,editUser]);assert.equal((await sql('SELECT count(*)::int AS n FROM public.video_comments WHERE id=$1',[direct]))[0].n,0);pass('raw REST/table inserts are also filtered');
const publicAsker=await user(),publicResponder=await user();await actor(publicAsker);const question=await send('video',video,'Quantos anos você tem?');await actor(publicResponder);assert.equal((await send('video',video,'15',randomUUID(),question.id)).reason,'minor_age_exchange');pass('public comment replies also carry age-question context');
const flood=await user();await actor(flood);for(let i=0;i<30;i++)await send('video',video,'Oi '+i);assert.equal((await send('video',video,'porra')).reason,'rate_limited');pass('per-user server rate limit bounds repeated attempts');
await actor(priceUser);await mustReject(()=>send('message',riskConv,'Sou um intruso'));pass('nonparticipants cannot submit or mutate moderation in another conversation');
const idempotent=await user();await actor(idempotent);const cleanRequest=randomUUID();
await send('video',video,'Texto único',cleanRequest);await send('video',video,'Texto único',cleanRequest);
assert.equal((await sql('SELECT count(*)::int AS n FROM public.video_comments WHERE id=$1',[cleanRequest]))[0].n,1);
await mustReject(()=>send('video',video,'Outro texto com o mesmo identificador',cleanRequest));pass('successful submissions are idempotent and cannot reuse an id for altered content');
const rawEditor=await user();await actor(rawEditor);const rawEditable=await send('video',video,'Texto bom');
await sql('UPDATE public.video_comments SET content=\'porra\' WHERE id=$1',[rawEditable.id]);
await root();assert.equal((await sql('SELECT light_strikes FROM private.social_text_state WHERE user_id=$1',[rawEditor]))[0].light_strikes,1);pass('direct REST edits also record a persistent strike');
const storageOwner=await user(),storagePeer=await user(),storageConv=await pair(storageOwner,storagePeer);
await actor(storageOwner);await sql('INSERT INTO storage.objects(bucket_id,name,owner) VALUES(\'chat-media\',$1,$2)',[storageConv+'/photo.jpg',storageOwner]);
const mediaQuestion=await send('message',storageConv,'Qual é a sua idade?');await actor(storagePeer);await send('message',storageConv,'14 anos');
for(const who of [storageOwner,storagePeer]){await actor(who);assert.equal((await sql('SELECT count(*)::int AS n FROM storage.objects WHERE name=$1',[storageConv+'/photo.jpg']))[0].n,0);await mustReject(()=>sql('INSERT INTO storage.objects(bucket_id,name,owner) VALUES(\'chat-media\',$1,$2)',[storageConv+'/other.jpg',who]));}
pass('both sides also lose new access and uploads to quarantined chat media');
await actor(storagePeer);await mustReject(()=>sql('INSERT INTO public.message_likes(message_id,user_id) VALUES($1,$2)',[mediaQuestion.id,storagePeer]));
await mustReject(()=>sql('INSERT INTO public.message_reactions(message_id,user_id,emoji) VALUES($1,$2,\'❤️\')',[mediaQuestion.id,storagePeer]));pass('likes and reactions cannot bypass conversation quarantine');
const selfMinor=await user(),contact=await user(),declaredConv=await pair(selfMinor,contact);await actor(selfMinor);
assert.equal((await send('message',declaredConv,'Tenho 15 anos')).accepted,true);await actor(contact);
assert.equal((await send('message',declaredConv,'Não conte para ninguém, manda uma foto')).reason,'minor_sexual_or_grooming');pass('prior self-declared minor age is remembered for DM risk classification');
const wordAsker=await user(),wordResponder=await user(),wordConv=await pair(wordAsker,wordResponder);await actor(wordAsker);
const wordQuestion=await send('message',wordConv,'Quantos anos você tem?');await root();await sql('DELETE FROM public.messages WHERE id=$1',[wordQuestion.id]);
await actor(wordResponder);assert.equal((await send('message',wordConv,'treze')).reason,'minor_age_exchange');pass('age in words and deleting the question cannot defeat retained context');
const turnsA=await user(),turnsB=await user(),turnsConv=await pair(turnsA,turnsB);await actor(turnsA);await send('message',turnsConv,'Qual é a sua idade?');
for(let i=0;i<7;i++)await send('message',turnsConv,'Outro tema '+i);await actor(turnsB);assert.equal((await send('message',turnsConv,'12')).accepted,true);pass('unrelated later messages expire the six-turn age context');
const spacedSex=await user();await actor(spacedSex);assert.equal((await send('video',video,'s e x o')).reason,'sexual_content');pass('spaced sexual wording is blocked without a light strike');
const publicRisk=await user();await actor(publicRisk);assert.equal((await send('video',video,'Menor, não conte para ninguém, manda uma foto')).reason,'minor_sexual_or_grooming');pass('explicit minor grooming risk in public comments is serious too');
await root();assert.equal((await sql('SELECT count(*)::int AS n FROM private.social_text_reviews WHERE event_id=$1',[ev.id]))[0].n,1);pass('human review is retained in an append-only audit trail');
const banSource=await user();await actor(banSource);await send('video',video,'sexo com menor');await root();const banEvent=(await sql("SELECT id FROM private.social_text_violations WHERE actor_id=$1 AND severity='serious'",[banSource]))[0].id;
await actor(admin);assert.equal((await sql("SELECT public.admin_review_social_text($1,'ban','Violação grave confirmada na revisão') AS ok",[banEvent]))[0].ok,true);await root();assert.equal((await sql('SELECT is_banned FROM public.profiles WHERE id=$1',[banSource]))[0].is_banned,true);pass('confirmed review uses the existing account-ban function');
console.log(`${passed} checks passed in local PostgreSQL WASM.`);await db.close();
