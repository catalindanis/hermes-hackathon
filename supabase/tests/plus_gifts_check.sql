-- plus_gifts_check.sql: manual check for the Plus and gift RPCs in 0005_plus_gifts.sql (#77, ADR 0006).
-- Paste the whole file into the Supabase SQL editor and press Run. The result is one table with a PASS or FAIL per
-- check; every row should say PASS. Needs 0001..0005 and seed.sql applied.
--
-- The editor runs the script as one transaction, so if any statement errors, nothing is kept. On success the script
-- restores app_config and deletes its own test data before the final SELECT. now() is fixed inside a transaction, so
-- the end dates below are exact: "now() + 7 days" is a check, not an approximation.
--
-- What it does: users U1..U4 sign in (role `authenticated`, JWT sub = Un).
--   U1 creates a week and a month gift code. U2 redeems the week one, U3 the month one (after a demo subscription).
--   U4 starts with an expired Plus and redeems a 3-day code made while gift.weekDays is lowered to 3.

insert into auth.users (id) values
  ('00000000-0000-4000-a000-000000000191'),
  ('00000000-0000-4000-a000-000000000192'),
  ('00000000-0000-4000-a000-000000000193'),
  ('00000000-0000-4000-a000-000000000194');

-- Runs `select <rpc>` as the current role and returns its result as text, the error code we raise
-- (invalid_kind, own_code, ...), 'denied' for a permission error, or 'error <sqlstate>'.
create or replace function pg_temp.call(q text) returns text language plpgsql as $$
declare
  r text;
begin
  execute q into r;
  return coalesce(r, 'null');
exception
  when insufficient_privilege then return 'denied';
  when raise_exception then return sqlerrm;
  when others then return 'error ' || sqlstate;
end;
$$;

-- Acts as user n (1..4), or as a signed-in session with no user when n is null.
create or replace function pg_temp.act_as(n int) returns void language sql as $$
  select set_config('request.jwt.claims',
    case when n is null then '{"role": "authenticated"}'
         else format('{"sub": "00000000-0000-4000-a000-00000000019%s", "role": "authenticated"}', n) end,
    false);
$$;

-- The code and days that create_gift_code returned, to feed the redeem calls.
create temp table check_results (check_name text, actual text, expected text) on commit drop;
create temp table check_codes (k text primary key, code text, days int) on commit drop;
create temp table check_config (key text primary key, value jsonb) on commit drop;
grant select, insert on check_results, check_codes to authenticated, anon;

insert into check_config select key, value from public.app_config where key in ('gift.weekDays', 'gift.monthDays', 'plus.days');

-- Owner-only checks: the seed has the keys, and clients cannot call the private helpers the RPCs use.
insert into check_results (check_name, actual, expected) values
  ('seed: gift.weekDays, gift.monthDays, plus.days',
   (select string_agg(key || '=' || (value #>> '{}'), ',' order by key) from check_config),
   'gift.monthDays=30,gift.weekDays=7,plus.days=30');

-- ---------------------------------------------------------------------------
-- U1 creates a week and a month code.
-- ---------------------------------------------------------------------------
set role authenticated;
select pg_temp.act_as(1);

insert into check_results (check_name, actual, expected) values
  ('my_plus: nothing before any Plus',          (select count(*) from public.my_plus())::text, '0'),
  ('create: kind "year"',                       pg_temp.call($q$select public.create_gift_code('year')$q$), 'invalid_kind'),
  ('create: kind is case sensitive ("WEEK")',   pg_temp.call($q$select public.create_gift_code('WEEK')$q$), 'invalid_kind'),
  ('create: kind null',                         pg_temp.call($q$select public.create_gift_code(null)$q$), 'invalid_kind');

insert into check_codes (k, code, days)
select 'week', r ->> 'code', (r ->> 'days')::int from (select public.create_gift_code('week') as r) s;
insert into check_codes (k, code, days)
select 'week_again', r ->> 'code', (r ->> 'days')::int from (select public.create_gift_code('week') as r) s;
insert into check_codes (k, code, days)
select 'month', r ->> 'code', (r ->> 'days')::int from (select public.create_gift_code('month') as r) s;

insert into check_results (check_name, actual, expected) values
  ('create: week code is 6 unambiguous chars', ((select code from check_codes where k = 'week') ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$')::text, 'true'),
  ('create: week days come from gift.weekDays', (select days::text from check_codes where k = 'week'), '7'),
  ('create: a second call returns the same code', (select (a.code = b.code)::text from check_codes a, check_codes b where a.k = 'week' and b.k = 'week_again'), 'true'),
  ('create: month code is another code',         (select (a.code <> b.code)::text from check_codes a, check_codes b where a.k = 'week' and b.k = 'month'), 'true'),
  ('create: month days come from gift.monthDays', (select days::text from check_codes where k = 'month'), '30'),
  ('create: still one row per kind',             (select count(*) from public.gift_codes)::text, '2'),
  ('my_gift_codes: both codes, none used',       (select string_agg(kind || ':' || days || ':' || redeemed, ',' order by kind) from public.my_gift_codes()), 'month:30:false,week:7:false'),
  ('rls: creator cannot read redeemed_by',       pg_temp.call($q$select redeemed_by from public.gift_codes limit 1$q$), 'denied'),
  ('rls: creator cannot read created_by',        pg_temp.call($q$select created_by from public.gift_codes limit 1$q$), 'denied'),
  ('rls: creator cannot select *',               pg_temp.call($q$select * from public.gift_codes limit 1$q$), 'denied'),
  ('rls: creator can read the allowed columns',  (select count(*) from (select code, kind, days, created_at, redeemed_at from public.gift_codes) s)::text, '2'),
  ('client cannot insert a gift code',           pg_temp.call($q$insert into public.gift_codes (code, kind, days, created_by) values ('AAAAAA', 'week', 7, '00000000-0000-4000-a000-000000000191') returning code$q$), 'denied'),
  ('client cannot update a gift code',           pg_temp.call($q$update public.gift_codes set redeemed_at = now() returning code$q$), 'denied'),
  ('client cannot insert an entitlement',        pg_temp.call($q$insert into public.plus_entitlements (user_id, plus_until, source) values ('00000000-0000-4000-a000-000000000191', now() + interval '99 days', 'demo') returning user_id$q$), 'denied'),
  ('client cannot update an entitlement',        pg_temp.call($q$update public.plus_entitlements set plus_until = now() + interval '99 days' returning user_id$q$), 'denied'),
  ('client cannot call new_invite_code',         pg_temp.call($q$select public.new_invite_code()$q$), 'denied');

-- Your own code never works for you, used or not.
insert into check_results (check_name, actual, expected) values
  ('redeem: U1 with own unused month code',      pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'month'))), 'own_code');

-- ---------------------------------------------------------------------------
-- U2 redeems the week code (typed in lower case with spaces and a newline).
-- ---------------------------------------------------------------------------
select pg_temp.act_as(2);

-- A statement does not see the rows a function it calls writes, so each write and the read of its effect are separate.
insert into check_results (check_name, actual, expected) values
  ('redeem: unknown code',                        pg_temp.call($q$select public.redeem_gift_code('000000')$q$), 'invalid_code'),
  ('redeem: U2 lower case, spaces, newline',      (pg_temp.call(format('select public.redeem_gift_code(%L)', ' ' || lower((select code from check_codes where k = 'week')) || E' \n'))::timestamptz = now() + interval '7 days')::text, 'true');
insert into check_results (check_name, actual, expected) values
  ('my_plus: U2 has gift Plus for 7 days',        (select (plus_until = now() + interval '7 days')::text || ':' || source from public.my_plus()), 'true:gift'),
  ('redeem: U2 again is already_redeemed',        pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'week'))), 'already_redeemed'),
  ('rls: U2 sees only their own entitlement',     (select count(*) from public.plus_entitlements)::text, '1'),
  ('rls: the redeemer cannot read the code row',  (select count(*) from public.gift_codes)::text, '0'),
  ('demo: plan "gold"',                           pg_temp.call($q$select public.demo_subscribe('gold')$q$), 'invalid_plan'),
  ('demo: plan null',                             pg_temp.call($q$select public.demo_subscribe(null)$q$), 'invalid_plan'),
  ('demo: plan "plus" adds 30 days to the gift',  (pg_temp.call($q$select public.demo_subscribe('plus')$q$)::timestamptz = now() + interval '37 days')::text, 'true');
insert into check_results (check_name, actual, expected) values
  ('my_plus: U2 is now demo, 37 days',            (select (plus_until = now() + interval '37 days')::text || ':' || source from public.my_plus()), 'true:demo');

-- U3 redeems after the same code was used: refused. Then a demo subscription, then the month code on top of it.
select pg_temp.act_as(3);

insert into check_results (check_name, actual, expected) values
  ('redeem: U3 on a code U2 used',                pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'week'))), 'already_redeemed'),
  ('demo: plan "organisation" gives U3 30 days',  (pg_temp.call($q$select public.demo_subscribe('organisation')$q$)::timestamptz = now() + interval '30 days')::text, 'true'),
  ('redeem: U3 month code extends from 30 days',  (pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'month')))::timestamptz = now() + interval '60 days')::text, 'true');
insert into check_results (check_name, actual, expected) values
  ('my_plus: U3 is gift, 60 days',                (select (plus_until = now() + interval '60 days')::text || ':' || source from public.my_plus()), 'true:gift');

-- U1 sees that both codes were used, and nothing about by whom.
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('my_gift_codes: both used now',                (select string_agg(kind || ':' || redeemed, ',' order by kind) from public.my_gift_codes()), 'month:true,week:true'),
  ('my_gift_codes: columns say nothing about who', (select array_to_string(proargnames, ',') from pg_proc where oid = 'public.my_gift_codes()'::regprocedure), 'code,kind,days,redeemed'),
  ('redeem: U1 with own used code',               pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'week'))), 'own_code');

-- ---------------------------------------------------------------------------
-- Expired Plus and a config-driven code. U4 has Plus that ended 10 days ago (set by the owner, as no client can).
-- gift.weekDays is lowered to 3 while U2 creates a week code: the new code is worth 3 days, U1's still 7.
-- ---------------------------------------------------------------------------
reset role;
insert into public.plus_entitlements (user_id, plus_until, source)
values ('00000000-0000-4000-a000-000000000194', now() - interval '10 days', 'demo');
update public.app_config set value = '3'::jsonb where key = 'gift.weekDays';
set role authenticated;

select pg_temp.act_as(2);
insert into check_codes (k, code, days)
select 'week3', r ->> 'code', (r ->> 'days')::int from (select public.create_gift_code('week') as r) s;
insert into check_results (check_name, actual, expected) values
  ('config: new week code is worth 3 days',       (select days::text from check_codes where k = 'week3'), '3');

select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('my_plus: U4 starts expired',                  (select (plus_until < now())::text from public.my_plus()), 'true'),
  ('redeem: expired Plus restarts from now',      (pg_temp.call(format('select public.redeem_gift_code(%L)', (select code from check_codes where k = 'week3')))::timestamptz = now() + interval '3 days')::text, 'true');

-- ---------------------------------------------------------------------------
-- No user in the JWT, the anon role, and the structure of the lock.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(null);
insert into check_results (check_name, actual, expected) values
  ('no user: my_plus',                            pg_temp.call($q$select count(*) from public.my_plus()$q$), 'not_authenticated'),
  ('no user: demo_subscribe',                     pg_temp.call($q$select public.demo_subscribe('plus')$q$), 'not_authenticated'),
  ('no user: create_gift_code',                   pg_temp.call($q$select public.create_gift_code('week')$q$), 'not_authenticated'),
  ('no user: redeem_gift_code',                   pg_temp.call($q$select public.redeem_gift_code('AAAAAA')$q$), 'not_authenticated'),
  ('no user: my_gift_codes',                      pg_temp.call($q$select count(*) from public.my_gift_codes()$q$), 'not_authenticated');
reset role;
set role anon;
insert into check_results (check_name, actual, expected) values
  ('anon: my_plus not executable',                pg_temp.call($q$select count(*) from public.my_plus()$q$), 'denied'),
  ('anon: demo_subscribe not executable',         pg_temp.call($q$select public.demo_subscribe('plus')$q$), 'denied'),
  ('anon: create_gift_code not executable',       pg_temp.call($q$select public.create_gift_code('week')$q$), 'denied'),
  ('anon: redeem_gift_code not executable',       pg_temp.call($q$select public.redeem_gift_code('AAAAAA')$q$), 'denied'),
  ('anon: gift_codes not readable',               pg_temp.call($q$select count(*) from public.gift_codes$q$), 'denied');

-- ---------------------------------------------------------------------------
-- Back to the owner: final state, then restore the config and clean up.
-- ---------------------------------------------------------------------------
reset role;
select set_config('request.jwt.claims', '', false);

insert into check_results (check_name, actual, expected) values
  ('owner: the code shared before the change keeps its 7 days', (select days::text from public.gift_codes where code = (select code from check_codes where k = 'week')), '7'),
  ('owner: who redeemed what is stored',          (select string_agg(right(created_by::text, 1) || '>' || right(redeemed_by::text, 1), ',' order by redeemed_by) from public.gift_codes where created_by::text like '00000000-0000-4000-a000-00000000019_'), '1>2,1>3,2>4'),
  ('owner: redeem takes the row lock',            (select (pg_get_functiondef('public.redeem_gift_code(text)'::regprocedure) ~* 'for update')::text), 'true');

update public.app_config a set value = c.value from check_config c where a.key = c.key;

delete from public.gift_codes where created_by in (select id from auth.users where id::text like '00000000-0000-4000-a000-00000000019_');
delete from public.plus_entitlements where user_id in (select id from auth.users where id::text like '00000000-0000-4000-a000-00000000019_');
delete from auth.users where id::text like '00000000-0000-4000-a000-00000000019_';

insert into check_results (check_name, actual, expected) values
  ('cleanup: no test rows left',                  (select (select count(*) from public.gift_codes where created_by::text like '00000000-0000-4000-a000-00000000019_') + (select count(*) from public.plus_entitlements where user_id::text like '00000000-0000-4000-a000-00000000019_'))::text, '0'),
  ('cleanup: config restored',                    (select string_agg(key || '=' || (value #>> '{}'), ',' order by key) from public.app_config where key in ('gift.weekDays', 'gift.monthDays', 'plus.days')), 'gift.monthDays=30,gift.weekDays=7,plus.days=30');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from check_results;
