import {PGlite} from '@electric-sql/pglite'
import {readFileSync} from 'node:fs'
import assert from 'node:assert/strict'
const db=new PGlite()
const [owner,user,other,live,gift,paid,key]=Array.from({length:7},()=>crypto.randomUUID())
await db.exec(`
create role anon; create role authenticated; create role service_role;
create schema auth; create schema age_guard;
create function auth.uid() returns uuid language sql as 'select current_setting(''test.actor'')::uuid';
create function public.account_is_active(uuid) returns boolean language sql as 'select true';
create function public.progressive_age_read_allowed() returns boolean language sql as 'select true';
create function age_guard.enabled() returns boolean language sql as 'select true';
create function age_guard.allowed(uuid,boolean) returns boolean language sql as 'select true';
create table lives(id uuid primary key,host_id uuid,is_live boolean,ended_at timestamptz,started_at timestamptz default now());
create table live_viewers(user_id uuid,live_id uuid,joined_at timestamptz default now());
create table live_gifts(id uuid primary key,cost_points integer,is_active boolean);
create table user_points(user_id uuid primary key,balance integer,updated_at timestamptz);
create table point_transactions(user_id uuid,delta integer,reason text,ref_id uuid);
create table live_gift_sends(id uuid primary key,live_id uuid,sender_id uuid,gift_id uuid,quantity integer,created_at timestamptz default now());
alter table live_gift_sends enable row level security;
create policy participants on live_gift_sends for select using(sender_id=auth.uid() or exists(select 1 from lives where lives.id=live_id and host_id=auth.uid()));
grant usage on schema auth to authenticated;
grant select on all tables in schema public to authenticated;
grant insert on live_gift_sends to authenticated;
create function handle_point_transaction() returns trigger language plpgsql as $$
BEGIN
 INSERT INTO public.user_points(user_id,balance,updated_at) VALUES(NEW.user_id,NEW.delta,now())
 ON CONFLICT(user_id) DO UPDATE SET balance=public.user_points.balance+NEW.delta,updated_at=now();
 RETURN NEW;
END; $$;
create trigger point_tx_apply after insert on point_transactions for each row execute function handle_point_transaction();
insert into lives values('${live}','${owner}',true,null);
insert into live_viewers values('${user}','${live}'),('${other}','${live}');
insert into live_gifts values('${gift}',0,true),('${paid}',25,true);
insert into user_points values('${user}',104);
`)
await db.exec(readFileSync(process.argv[2],'utf8'))
const one=async q=>(await db.query(q)).rows[0].v
const send=(g,n,k=crypto.randomUUID(),price=null,u=user)=>one(`select send_live_gift_guarded('${u}','${live}','${g}',${n}${k ? ",'"+k+"',"+price : ''}) v`)
const balance=()=>one('select balance v from user_points')
assert.equal((await send(gift,1,null)).cost,0)
assert.equal((await send(gift,1,null)).replayed,true)
assert.equal((await send(gift,99)).cost,0)
assert.equal(await balance(),104)
assert.equal(await one('select count(*) v from point_transactions'),0)
assert.equal((await send(paid,3,key,25)).cost,75)
assert.equal((await send(paid,3,key,25)).replayed,true)
assert.equal((await send(paid,1,key,25)).error,'gift_request_conflict')
assert.equal((await send(paid,2)).error,'insufficient_points')
assert.equal((await send(paid,1,crypto.randomUUID(),0)).error,'gift_price_changed')
assert.equal((await send(gift,100)).error,'invalid_request')
assert.equal((await send(gift,0)).error,'invalid_request')
assert.equal((await send(gift,1,null,null,owner)).error,'gift_self')
assert.equal((await send(gift,1,null,null,crypto.randomUUID())).error,'gift_not_joined')
assert.equal(await balance(),29)
assert.equal(await one('select count(*) v from point_transactions'),1)
await db.exec('alter table live_gift_sends add constraint fail_test check(quantity<>1) not valid')
await assert.rejects(send(paid,1))
assert.equal(await balance(),29)
await db.exec('alter table live_gift_sends drop constraint fail_test')
for(const [id,n] of [[user,3],[owner,3],[other,3],[crypto.randomUUID(),0]]){
 await db.exec("set role authenticated;set test.actor='"+id+"'")
 assert.equal(await one('select count(*) v from live_gift_sends'),n)
 await assert.rejects(send(gift,1),/permission denied/)
 await assert.rejects(db.exec('insert into live_gift_sends values(gen_random_uuid())'),/permission denied/)
 await db.exec('reset role')
}
await db.exec("update live_gifts set is_active=false")
assert.equal((await send(gift,1)).error,'gift_unavailable')
await db.exec("update lives set is_live=false")
assert.equal((await send(gift,1)).error,'live_not_active')
console.log('OK free 1/99, paid x3, balance, retries, conflict, invalid, price, membership, rollback, RLS x4, grants, deactivation, closed')
await db.close()
