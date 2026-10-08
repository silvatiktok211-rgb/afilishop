begin;

-- All enforcement is server-side. Rejected rows return NULL rather than raising:
-- raising an exception would roll back the strike, evidence and pair lock too.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table private.social_text_rules (
  id text primary key,
  kind text not null check(kind in ('profanity','sexual','minor','age_question','dm_risk')),
  pattern text not null,
  enabled boolean not null default true
);
insert into private.social_text_rules(id,kind,pattern) values
 ('swearing_pt','profanity','(^|[^a-z0-9])(porra|caralho|merda|puta|puto|putaria|buceta|cacete|cu|foder|foda|fodase|foda[ -]*se|arrombado|arrombada|pqp|fdp)([^a-z0-9]|$)'),
 ('swearing_en','profanity','(^|[^a-z0-9])(fuck[a-z]*|shit|bitch|asshole|cunt|motherfucker)([^a-z0-9]|$)'),
 ('swearing_spaced','profanity','(^|[^a-z0-9])(p[ ._*-]*o[ ._*-]*r[ ._*-]*r[ ._*-]*a|c[ ._*-]*a[ ._*-]*r[ ._*-]*a[ ._*-]*l[ ._*-]*h[ ._*-]*o|f[ ._*-]*d[ ._*-]*p|p[ ._*-]*q[ ._*-]*p)([^a-z0-9]|$)'),
 ('sexual_explicit','sexual','(^|[^a-z0-9])(sexo|sexual[a-z]*|transar|transa|nudes?|pelad[oa]s?|porn[a-z]*|penis|vagina|buceta|boquete|masturb[a-z]*|orgasmo|gozar|gozo|estupro|estupr[a-z]*|tesao|sexting|naked|nude|sex|rape|dick|pussy)([^a-z0-9]|$)'),
 ('sexual_phrase','sexual','(fazer amor|dormir comigo|manda(r)? (uma )?foto intima|sem roupa|tirar (a )?roupa|me chupar)'),
 ('sexual_spaced','sexual','(^|[^a-z0-9])(s[ ._*-]*e[ ._*-]*x[ ._*-]*o|n[ ._*-]*u[ ._*-]*d[ ._*-]*e[ ._*-]*s?)([^a-z0-9]|$)'),
 ('minor_explicit','minor','(^|[^a-z0-9])(menor(es)?|crianca(s)?|adolescente(s)?|pre[ -]?adolescente(s)?|underage|child(ren)?|minor(s)?|pedofil[a-z]*)([^a-z0-9]|$)'),
 ('age_question','age_question','(quantos anos (voce|vc|tu) (tem|tens)|quantos anos (tem|tens)([^a-z]|$)|qual (e )?(a )?sua idade|qual (e )?(a )?tua idade|que idade (voce|vc|tu) (tem|tens)|how old are you|what is your age)'),
 ('dm_pressure','dm_risk','(nosso segredo|nao conte (a |para )?ninguem|nao conta (a |para )?ninguem|esconde (dos|de seus) pais|manda(r)? (uma )?foto|vem (pro|para o) (whatsapp|zap)|vou te (matar|machucar)|keep (it|this) (a )?secret|send (me )?(a )?(photo|picture))');

create table private.social_text_state (
 user_id uuid primary key,
 light_strikes integer not null default 0 check(light_strikes>=0),
 last_light_at timestamptz,
 comments_until timestamptz,
 serious_until timestamptz
);
create table private.social_text_attempts (
 actor_id uuid not null, request_id uuid not null,
 fingerprint text not null, receipt jsonb not null,
 created_at timestamptz not null default clock_timestamp(),
 primary key(actor_id,request_id)
);
create index social_text_attempts_recent on private.social_text_attempts(actor_id,created_at desc);
create table private.social_pair_locks (
 user_a uuid not null, user_b uuid not null,
 event_id uuid not null, locked_at timestamptz not null default clock_timestamp(),
 released_at timestamptz,
 primary key(user_a,user_b), check(user_a<user_b)
);
create table private.social_age_context (
 conversation_id uuid primary key,
 asked_by uuid, asked_at timestamptz, turns_since_question integer not null default 0,
 minor_user_id uuid, minor_at timestamptz,
 question_text text
);
create table private.social_text_violations (
 id uuid primary key default gen_random_uuid(),
 actor_id uuid not null, penalized_user_id uuid,
 kind text not null, target_id uuid not null, request_id uuid not null,
 severity text not null check(severity in ('light','sexual','serious')),
 reason text not null, rule_ids text[] not null default '{}',
 content text not null, context jsonb not null default '{}',
 action text not null, blocked_until timestamptz,
 created_at timestamptz not null default clock_timestamp(),
 reviewer_id uuid, reviewed_at timestamptz, review_decision text, review_note text,
 unique(actor_id,request_id)
);
create index social_text_violations_review on private.social_text_violations(created_at desc) where reviewed_at is null;
create table private.social_text_reviews (
 id uuid primary key default gen_random_uuid(), event_id uuid not null references private.social_text_violations(id),
 reviewer_id uuid not null, decision text not null, note text not null,
 created_at timestamptz not null default clock_timestamp()
);
do $$ declare t text; begin
 foreach t in array array['social_text_rules','social_text_state','social_text_attempts','social_pair_locks','social_age_context','social_text_violations','social_text_reviews'] loop
  execute format('alter table private.%I enable row level security',t);
  execute format('revoke all on private.%I from public,anon,authenticated',t);
  execute format('grant all on private.%I to service_role',t);
 end loop;
end $$;
grant usage on schema private to service_role;

create function private.normalize_social_text(value text) returns text
language sql immutable set search_path='' as $$
 select regexp_replace(translate(lower(normalize(coalesce(value,''),NFKC)),
 'áàâãäéèêëíìîïóòôõöúùûüç',
 'aaaaaeeeeiiiiooooouuuuc'), '[​‌‍⁠﻿]', '', 'g')
$$;
-- A second representation handles common leetspeak without turning ages into letters.
create function private.match_social_rules(value text, rule_kind text) returns text[]
language sql stable security definer set search_path='' as $$
 select coalesce(array_agg(id order by id),'{}') from private.social_text_rules
 where enabled and kind=rule_kind and (
   private.normalize_social_text(value) ~ pattern or
   translate(private.normalize_social_text(value),'013457@$!','oieastasi') ~ pattern)
$$;
create function private.declared_minor_age(value text, bare_answer boolean default false) returns integer
language plpgsql immutable set search_path='' as $$
declare s text := trim(private.normalize_social_text(value)); m text[]; n integer;
begin
 -- Price, order numbers and quantities are not self-reported ages.
 m := regexp_match(s,'(^|[^a-z0-9])(tenho|eu tenho|i am|im|i''m) ([0-9]{1,2})( anos| years( old)?)?([^a-z0-9]|$)');
 if m is not null then n:=m[3]::integer; if n between 1 and 17 then return n; end if; end if;
 m := regexp_match(s,'^([0-9]{1,2})( anos| years( old)?)?[.! ]*$');
 if m is not null and (bare_answer or s ~ '( anos| years)') then
  n:=m[1]::integer; if n between 1 and 17 then return n; end if;
 end if;
 if (bare_answer or s ~ '^(eu )?tenho ') then
  s:=regexp_replace(s,'^(eu )?tenho ',''); s:=regexp_replace(s,'( anos)?[.! ]*$','');
  n:=case s when 'doze' then 12 when 'treze' then 13 when 'catorze' then 14 when 'quatorze' then 14
   when 'quinze' then 15 when 'dezesseis' then 16 when 'dezasseis' then 16 when 'dezessete' then 17 else null end;
  return n;
 end if;
 return null;
end $$;
create function public.social_pair_is_locked(a uuid,b uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select (auth.uid() in(a,b) or auth.role()='service_role' or public.has_role(auth.uid(),'admin'::public.app_role))
  and exists(select 1 from private.social_pair_locks where user_a=least(a,b) and user_b=greatest(a,b) and released_at is null)
$$;
revoke all on function public.social_pair_is_locked(uuid,uuid) from public,anon;
grant execute on function public.social_pair_is_locked(uuid,uuid) to authenticated,service_role;

alter table public.conversations add column if not exists moderation_locked boolean not null default false;
create function public.protect_conversation_safety() returns trigger
language plpgsql security definer set search_path='' as $$
begin
 if tg_op='INSERT' then new.moderation_locked:=public.social_pair_is_locked(new.user_a,new.user_b);
 elsif new.moderation_locked is distinct from old.moderation_locked and pg_trigger_depth() < 2
   and auth.role()<>'service_role' and not public.has_role(auth.uid(),'admin'::public.app_role) then
  -- Even participants cannot remove a safety lock by editing the conversation.
  raise exception 'Safety state cannot be changed by a participant' using errcode='42501';
 end if;
 return new;
end $$;
create trigger protect_conversation_safety before insert or update on public.conversations
for each row execute function public.protect_conversation_safety();

-- Keep the conversation shell visible so both clients receive its safety UPDATE.
-- Hide all messages after quarantine. Already downloaded data cannot be remotely erased.
create policy social_safety_message_read on public.messages as restrictive for select to authenticated
using (not exists(select 1 from public.conversations c where c.id=conversation_id
 and public.social_pair_is_locked(c.user_a,c.user_b)));

create function public.social_chat_media_allowed(_name text,_write boolean default false) returns boolean
language sql stable security definer set search_path='' as $$
 select exists(select 1 from public.conversations c where c.id::text=split_part(_name,'/',1)
  and auth.uid() in(c.user_a,c.user_b) and not public.social_pair_is_locked(c.user_a,c.user_b)
  and (not _write or (public.account_is_active(auth.uid()) and not exists(select 1 from private.social_text_state
    where user_id=auth.uid() and serious_until>now()))))
$$;
revoke all on function public.social_chat_media_allowed(text,boolean) from public,anon;
grant execute on function public.social_chat_media_allowed(text,boolean) to authenticated;
create policy social_safety_chat_media_read on storage.objects as restrictive for select to authenticated
using(bucket_id<>'chat-media' or public.social_chat_media_allowed(name,false));
create policy social_safety_chat_media_insert on storage.objects as restrictive for insert to authenticated
with check(bucket_id<>'chat-media' or public.social_chat_media_allowed(name,true));
create policy social_safety_chat_media_update on storage.objects as restrictive for update to authenticated
using(bucket_id<>'chat-media' or public.social_chat_media_allowed(name,true))
with check(bucket_id<>'chat-media' or public.social_chat_media_allowed(name,true));

create function public.enforce_chat_safety_reaction() returns trigger
language plpgsql security definer set search_path='' as $$
declare c public.conversations%rowtype;
begin
 if auth.role()='service_role' then return new; end if;
 select conv.* into c from public.messages m join public.conversations conv on conv.id=m.conversation_id where m.id=new.message_id for update of conv;
 if not found or auth.uid() is null or new.user_id<>auth.uid() or auth.uid() not in(c.user_a,c.user_b)
   or public.social_pair_is_locked(c.user_a,c.user_b) or exists(select 1 from private.social_text_state where user_id=auth.uid() and serious_until>now()) then
  raise exception 'Conversation unavailable for interaction' using errcode='42501'; end if;
 return new;
end $$;
create trigger a00_chat_safety_reaction before insert or update on public.message_likes
for each row execute function public.enforce_chat_safety_reaction();
create trigger a00_chat_safety_reaction before insert or update on public.message_reactions
for each row execute function public.enforce_chat_safety_reaction();

create function public.social_text_receipt(_request_id uuid) returns jsonb
language sql stable security definer set search_path='' as $$
 select receipt from private.social_text_attempts where actor_id=auth.uid() and request_id=_request_id
$$;
revoke all on function public.social_text_receipt(uuid) from public,anon;
grant execute on function public.social_text_receipt(uuid) to authenticated;

create function public.enforce_social_text_safety() returns trigger
language plpgsql security definer set search_path='' as $$
declare
 actor uuid:=auth.uid(); now_at timestamptz:=clock_timestamp(); req uuid;
 target uuid; channel text; s private.social_text_state%rowtype;
 c public.conversations%rowtype; ctx private.social_age_context%rowtype;
 norm text; bad text[]; sexual text[]; minor_words text[]; risk text[];
 asked boolean; age integer; contextual_answer boolean:=false; known_minor boolean:=false; referenced_minor boolean:=false;
 severity text; reason text; punished uuid; until_at timestamptz; event uuid;
 receipt jsonb; fp text; prior private.social_text_attempts%rowtype; count_recent integer;
begin
 if tg_op='UPDATE' then
  if tg_table_name='messages' and to_jsonb(new)->>'deleted_at' is not null then return new; end if;
  if new.content is not distinct from old.content and
     (tg_table_name<>'messages' or (to_jsonb(new)->>'attachment_url') is not distinct from (to_jsonb(old)->>'attachment_url')) then return new; end if;
 end if;
 if auth.role()='service_role' then return new; end if;
 channel:=case tg_table_name when 'messages' then 'message' when 'video_comments' then 'video' else 'product' end;
 if channel='message' then actor:=new.sender_id; target:=new.conversation_id;
 else actor:=new.user_id; target:=coalesce((to_jsonb(new)->>'video_id')::uuid,(to_jsonb(new)->>'product_id')::uuid); end if;
 if auth.uid() is null or actor<>auth.uid() then raise exception 'Authenticated author required' using errcode='42501'; end if;
 if length(coalesce(new.content,''))>(case when channel='message' then 4000 else 500 end) then
  raise exception 'Invalid text length' using errcode='22023'; end if;
 if not public.account_is_active(actor) or not public.social_features_allowed(actor) then
  raise exception 'Social access unavailable' using errcode='42501'; end if;
 if channel='message' then
  select * into c from public.conversations where id=target for update;
  if not found or actor not in(c.user_a,c.user_b) then raise exception 'Conversation unavailable' using errcode='42501'; end if;
 else
  if channel='video' and not exists(select 1 from public.social_videos where id=target and is_active and not moderation_disabled) then
   raise exception 'Video unavailable' using errcode='42501'; end if;
  if channel='product' and not exists(select 1 from public.products where id=target and not moderation_disabled) then
   raise exception 'Product unavailable' using errcode='42501'; end if;
  if new.parent_id is not null and ((channel='video' and not exists(select 1 from public.video_comments where id=new.parent_id and video_id=target))
     or (channel='product' and not exists(select 1 from public.product_comments where id=new.parent_id and product_id=target))) then
   raise exception 'Reply target unavailable' using errcode='42501'; end if;
 end if;
 req:=coalesce(nullif(current_setting('app.social_text_request',true),'')::uuid,
  case when tg_op='INSERT' then new.id else gen_random_uuid() end);
 -- The request identifier never grants permission. Reuse only suppresses a write.
 perform pg_advisory_xact_lock(hashtextextended(actor::text||req::text,712));
 fp:=md5(channel||target::text||new.id::text||coalesce(new.content,'')||coalesce(to_jsonb(new)->>'attachment_url',''));
 select * into prior from private.social_text_attempts where actor_id=actor and request_id=req;
 if found then
  if prior.fingerprint<>fp then raise exception 'Request already used' using errcode='22023'; end if;
  return null;
 end if;
 if channel='message' then
  insert into private.social_text_state(user_id) select unnest(array[c.user_a,c.user_b]) order by 1 on conflict do nothing;
  perform 1 from private.social_text_state where user_id in(c.user_a,c.user_b) order by user_id for update;
 else insert into private.social_text_state(user_id) values(actor) on conflict do nothing; end if;
 select * into s from private.social_text_state where user_id=actor for update;
 if s.last_light_at<=now_at-interval '14 days' then
  s.light_strikes:=0; s.comments_until:=null;
  update private.social_text_state set light_strikes=0,comments_until=null,last_light_at=null where user_id=actor;
 end if;
 select count(*) into count_recent from private.social_text_attempts where actor_id=actor and created_at>now_at-interval '1 minute';
 if channel='message' and public.social_pair_is_locked(c.user_a,c.user_b) then reason:='conversation_locked';
 elsif s.serious_until>now_at then reason:='safety_pause'; until_at:=s.serious_until;
 elsif count_recent>=30 then reason:='rate_limited';
 end if;
 -- Classify prohibited content before the light comment pause, so repeated
 -- explicit profanity attempts still count, as requested. Rate-limited retries don't.
 if reason is null then
  norm:=private.normalize_social_text(new.content);
  bad:=private.match_social_rules(new.content,'profanity');
  sexual:=private.match_social_rules(new.content,'sexual');
  minor_words:=private.match_social_rules(new.content,'minor');
  risk:=private.match_social_rules(new.content,'dm_risk');
  referenced_minor:=norm ~ '(^|[^0-9])(1[0-7]|[1-9]) (anos|years|year old)([^a-z0-9]|$)';
  asked:=cardinality(private.match_social_rules(new.content,'age_question'))>0;
  if channel='message' then
   insert into private.social_age_context(conversation_id) values(target) on conflict do nothing;
   select * into ctx from private.social_age_context where conversation_id=target for update;
   contextual_answer:=ctx.asked_by is not null and ctx.asked_by<>actor
      and ctx.asked_at>now_at-interval '30 minutes' and ctx.turns_since_question<=6;
   age:=private.declared_minor_age(new.content,contextual_answer);
   known_minor:=(ctx.minor_user_id is not null and ctx.minor_at>now_at-interval '30 days') or
    exists(select 1 from public.account_age_assurance a where a.user_id in(c.user_a,c.user_b)
     and ((a.declared_birth_date>current_date-interval '18 years' and a.declared_birth_date<=current_date)
      or a.age_upper between 0 and 17));
  else
   age:=private.declared_minor_age(new.content,false);
   -- A direct public reply to an age question is contextual, not any unrelated number.
   if new.parent_id is not null then
    if channel='video' then select user_id,content into ctx.asked_by,ctx.question_text from public.video_comments
      where id=new.parent_id and video_id=target;
    else select user_id,content into ctx.asked_by,ctx.question_text from public.product_comments
      where id=new.parent_id and product_id=target; end if;
    contextual_answer:=ctx.asked_by is not null and ctx.asked_by<>actor and cardinality(private.match_social_rules(ctx.question_text,'age_question'))>0;
    age:=private.declared_minor_age(new.content,contextual_answer);
   end if;
  end if;
  if contextual_answer and age is not null then
   severity:='serious'; reason:='minor_age_exchange';
   -- Protect the responder. The asker is restricted pending human review.
   punished:=ctx.asked_by; until_at:=now_at+interval '24 hours';
  elsif (cardinality(sexual)>0 and (cardinality(minor_words)>0 or age is not null or known_minor or referenced_minor))
    or (cardinality(risk)>0 and (known_minor or age is not null or cardinality(minor_words)>0 or referenced_minor)) then
   severity:='serious'; reason:='minor_sexual_or_grooming'; punished:=actor; until_at:=now_at+interval '3 days';
  elsif cardinality(sexual)>0 or (channel='message' and norm ~ '(fica(r)? pelad|foto(s)? (do|da) (corpo|peito)|quero te pegar)') then
   severity:='sexual'; reason:='sexual_content';
  elsif cardinality(bad)>0 then
   severity:='light'; reason:='profanity'; punished:=actor;
   s.light_strikes:=s.light_strikes+1;
   until_at:=case s.light_strikes when 1 then null when 2 then now_at+interval '15 minutes'
     when 3 then now_at+interval '1 hour' when 4 then now_at+interval '6 hours'
     when 5 then now_at+interval '24 hours' else now_at+interval '3 days' end;
   update private.social_text_state set light_strikes=s.light_strikes,last_light_at=now_at,
    comments_until=greatest(comments_until,until_at) where user_id=actor;
  elsif channel<>'message' and s.comments_until>now_at then
   reason:='comment_pause'; until_at:=s.comments_until;
  end if;
 end if;
 if severity is not null then
  event:=gen_random_uuid();
  insert into private.social_text_violations(id,actor_id,penalized_user_id,kind,target_id,request_id,severity,reason,rule_ids,content,context,action,blocked_until)
  values(event,actor,punished,channel,target,req,severity,reason,coalesce(bad,'{}')||coalesce(sexual,'{}')||coalesce(minor_words,'{}')||coalesce(risk,'{}'),
   coalesce(new.content,''),jsonb_build_object('age',age,'question',ctx.question_text,'asked_by',ctx.asked_by,
   'asked_at',ctx.asked_at,'user_a',c.user_a,'user_b',c.user_b,'known_minor',known_minor,'rule_version',1),
   case severity when 'serious' then 'quarantine_and_review' when 'light' then 'comment_strike' else 'block_text' end,until_at);
  if severity='serious' then
   -- Both participant state rows were locked in UUID order above.
   insert into private.social_text_state(user_id,serious_until) values(punished,until_at)
    on conflict(user_id) do update set serious_until=greatest(private.social_text_state.serious_until,excluded.serious_until);
   if channel='message' then
    insert into private.social_pair_locks(user_a,user_b,event_id) values(c.user_a,c.user_b,event)
     on conflict(user_a,user_b) do update set event_id=excluded.event_id,locked_at=now_at,released_at=null;
    update public.conversations set moderation_locked=true,last_message_preview='Conversa indisponível por segurança',
     unread_a=0,unread_b=0,updated_at=now_at where user_a=c.user_a and user_b=c.user_b;
   end if;
  end if;
 end if;
 receipt:=jsonb_build_object('accepted',reason is null,'reason',coalesce(reason,'allowed'),'strikes',s.light_strikes,
  'blocked_until',until_at,'conversation_locked',coalesce(channel='message' and (severity='serious' or reason='conversation_locked'),false),
  'message',case reason
   when 'profanity' then case when s.light_strikes=1 then 'Esse texto não foi enviado. Evite palavrões; este é seu primeiro aviso.' else 'Esse texto não foi enviado. Seus comentários estão temporariamente pausados.' end
   when 'comment_pause' then 'Seus comentários estão temporariamente pausados. Você pode continuar usando o app.'
   when 'sexual_content' then 'Esse texto não foi enviado. Remova o conteúdo sexual.'
   when 'minor_age_exchange' then 'Conversa indisponível por segurança. O caso foi encaminhado para revisão.'
   when 'minor_sexual_or_grooming' then 'Esse texto não foi enviado. Sua comunicação foi pausada para revisão de segurança.'
   when 'conversation_locked' then 'Conversa indisponível por segurança.'
   when 'safety_pause' then 'Sua comunicação está temporariamente pausada por segurança.'
   when 'rate_limited' then 'Aguarde um minuto antes de tentar novamente.' else null end);
 insert into private.social_text_attempts(actor_id,request_id,fingerprint,receipt) values(actor,req,fp,receipt);
 if reason is not null then return null; end if;
 if channel='message' then
  update private.social_age_context set turns_since_question=turns_since_question+1,
   minor_user_id=case when age is not null then actor else minor_user_id end,
   minor_at=case when age is not null then now_at else minor_at end where conversation_id=target;
  if asked then update private.social_age_context set asked_by=actor,asked_at=now_at,question_text=new.content,turns_since_question=0 where conversation_id=target; end if;
 end if;
 return new;
end $$;

-- Alphabetical ordering runs this guard before legacy flags, notifications and
-- request-intro counters. Rejected rows cannot reach downstream INSERT triggers.
create trigger a00_social_text_safety before insert or update on public.messages
for each row execute function public.enforce_social_text_safety();
create trigger a00_social_text_safety before insert or update on public.video_comments
for each row execute function public.enforce_social_text_safety();
create trigger a00_social_text_safety before insert or update on public.product_comments
for each row execute function public.enforce_social_text_safety();

create function public.submit_social_text(_kind text,_target_id uuid,_content text,_request_id uuid,
 _parent_id uuid default null,_attachment_type text default null,_attachment_url text default null)
returns jsonb language plpgsql security invoker set search_path='' as $$
declare me uuid:=auth.uid(); written uuid; r jsonb;
begin
 if me is null or _request_id is null or _target_id is null or _kind not in('message','video','product') then
  raise exception 'Invalid social request' using errcode='22023'; end if;
 if length(coalesce(_content,''))>(case when _kind='message' then 4000 else 500 end) or
  (length(trim(coalesce(_content,'')))=0 and (_kind<>'message' or _attachment_url is null)) then
  raise exception 'Invalid text' using errcode='22023'; end if;
 perform set_config('app.social_text_request',_request_id::text,true);
 case _kind
  when 'message' then insert into public.messages(id,conversation_id,sender_id,content,attachment_type,attachment_url)
    values(_request_id,_target_id,me,trim(coalesce(_content,'')),_attachment_type,_attachment_url) returning id into written;
  when 'video' then insert into public.video_comments(id,video_id,user_id,content,parent_id)
    values(_request_id,_target_id,me,trim(_content),_parent_id) returning id into written;
  when 'product' then insert into public.product_comments(id,product_id,user_id,content,parent_id)
    values(_request_id,_target_id,me,trim(_content),_parent_id) returning id into written;
 end case;
 perform set_config('app.social_text_request','',true);
 r:=public.social_text_receipt(_request_id);
 return coalesce(r,jsonb_build_object('accepted',false,'reason','unavailable'))||jsonb_build_object('id',coalesce(written,_request_id));
end $$;

create function public.moderated_edit_social_text(_kind text,_id uuid,_content text,_request_id uuid)
returns jsonb language plpgsql security definer set search_path='' as $$
declare me uuid:=auth.uid(); written uuid; r jsonb;
begin
 if me is null or not public.account_is_active(me) or not public.social_features_allowed(me) then
  raise exception 'Social access unavailable' using errcode='42501'; end if;
 if _request_id is null or length(trim(coalesce(_content,''))) not between 1 and (case when _kind='message' then 4000 else 500 end) then
  raise exception 'Invalid text' using errcode='22023'; end if;
 perform set_config('app.social_text_request',_request_id::text,true);
 case _kind
  when 'video' then update public.video_comments set content=trim(_content),edited_at=now() where id=_id and user_id=me returning id into written;
  when 'product' then update public.product_comments set content=trim(_content),edited_at=now() where id=_id and user_id=me returning id into written;
  when 'message' then update public.messages m set content=trim(_content),edited_at=now()
   where m.id=_id and m.sender_id=me and m.deleted_at is null and exists(select 1 from public.conversations c
    where c.id=m.conversation_id and me in(c.user_a,c.user_b) and c.status='accepted'
    and not public.is_blocked_between(c.user_a,c.user_b)) returning id into written;
  else raise exception 'Unknown kind' using errcode='22023';
 end case;
 perform set_config('app.social_text_request','',true);
 r:=public.social_text_receipt(_request_id);
 if written is null and r is null then raise exception 'Text unavailable or not owned' using errcode='42501'; end if;
 return coalesce(r,jsonb_build_object('accepted',true,'reason','allowed'))||jsonb_build_object('id',_id);
end $$;
-- Old clients must not raise after a rejected UPDATE and undo its evidence.
create or replace function public.edit_social_text(_kind text,_id uuid,_content text) returns boolean
language sql security invoker set search_path='' as $$
 select coalesce((public.moderated_edit_social_text(_kind,_id,_content,gen_random_uuid())->>'accepted')::boolean,false)
$$;

create function public.admin_social_text_violations(_limit integer default 50) returns setof private.social_text_violations
language plpgsql security definer set search_path='' as $$
begin
 if not public.has_role(auth.uid(),'admin'::public.app_role) or not public.account_is_active(auth.uid()) then
  raise exception 'Administrator required' using errcode='42501'; end if;
 return query select * from private.social_text_violations where severity='serious' order by created_at desc limit least(greatest(_limit,1),100);
end $$;

create function public.admin_review_social_text(_event_id uuid,_decision text,_note text) returns boolean
language plpgsql security definer set search_path='' as $$
declare e private.social_text_violations%rowtype; a uuid; b uuid;
begin
 if not public.has_role(auth.uid(),'admin'::public.app_role) or not public.account_is_active(auth.uid()) then
  raise exception 'Administrator required' using errcode='42501'; end if;
 if _decision not in('uphold','release','ban') or length(trim(coalesce(_note,''))) not between 5 and 1000 then
  raise exception 'Decision and review note required' using errcode='22023'; end if;
 select * into e from private.social_text_violations where id=_event_id and severity='serious';
 if not found then return false; end if;
 a:=(e.context->>'user_a')::uuid; b:=(e.context->>'user_b')::uuid;
 -- Acquire the same conversation lock before modifying pair state.
 perform 1 from public.conversations where user_a=a and user_b=b for update;
 if _decision='release' then
  update private.social_pair_locks set released_at=clock_timestamp() where user_a=a and user_b=b and event_id=e.id;
  -- Only an authenticated administrator can release quarantine.
  update public.conversations set moderation_locked=public.social_pair_is_locked(user_a,user_b),updated_at=now() where user_a=a and user_b=b;
  if not exists(select 1 from private.social_text_violations where id<>e.id and penalized_user_id=e.penalized_user_id
    and severity='serious' and blocked_until>clock_timestamp() and coalesce(review_decision,'uphold')<>'release') then
   update private.social_text_state set serious_until=null where user_id=e.penalized_user_id;
  end if;
 elsif _decision='ban' then
  if e.penalized_user_id is null then raise exception 'No attributable sender' using errcode='22023'; end if;
  perform public.admin_moderate_user(e.penalized_user_id,'ban',_note);
 end if;
 update private.social_text_violations set reviewer_id=auth.uid(),reviewed_at=clock_timestamp(),review_decision=_decision,review_note=trim(_note) where id=e.id;
 insert into private.social_text_reviews(event_id,reviewer_id,decision,note) values(e.id,auth.uid(),_decision,trim(_note));
 return true;
end $$;

revoke all on function private.normalize_social_text(text),private.match_social_rules(text,text),private.declared_minor_age(text,boolean),
 public.enforce_social_text_safety(),public.protect_conversation_safety(),public.enforce_chat_safety_reaction() from public,anon,authenticated;
revoke all on function public.submit_social_text(text,uuid,text,uuid,uuid,text,text),public.moderated_edit_social_text(text,uuid,text,uuid),
 public.admin_social_text_violations(integer),public.admin_review_social_text(uuid,text,text) from public,anon;
grant execute on function public.submit_social_text(text,uuid,text,uuid,uuid,text,text),public.moderated_edit_social_text(text,uuid,text,uuid),
 public.admin_social_text_violations(integer),public.admin_review_social_text(uuid,text,text) to authenticated;
notify pgrst,'reload schema';
commit;
