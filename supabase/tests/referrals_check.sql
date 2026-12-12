-- referrals_check.sql: manual check for the referral and Plus RPCs in 0006_referrals.sql (#100, ADR 0007).
-- Paste the whole file into the Supabase SQL editor and press Run. The result is one table with a PASS or FAIL per
-- check; every row should say PASS. Needs 0001..0006 and seed.sql applied.
--
-- The editor runs the script as one transaction, so if any statement errors, nothing is kept. On success the script
-- restores app_config and deletes its own test data before the final SELECT. now() is fixed inside a transaction, so
-- the end dates below are exact: "now() + 30 days" is a check, not an approximation.
--
-- What it does: users U1..U5 sign in (role `authenticated`, JWT sub = Un).
--   U1 gets a referral code. U2, U3 and U4 use it (U2 and U3 qualify). U5 uses U2's code and has an old gift Plus row.
--   Everyone's Plus plans are checked. bonusDays is lowered to 3 for one check, so a week already earned keeps its 7.

insert into auth.users (id) values
  ('00000000-0000-4000-a000-000000000201'),
  ('00000000-0000-4000-a000-000000000202'),
  ('00000000-0000-4000-a000-000000000203'),
  ('00000000-0000-4000-a000-000000000204'),
  ('00000000-0000-4000-a000-000000000205');

-- Runs `select <rpc>` as the current role and returns its result as text ('' for a function that returns nothing), the
-- error code we raise (invalid_code, own_code, ...), 'denied' for a permission error, or 'error <sqlstate>'.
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

-- Acts as user n (1..5), or as a signed-in session with no user when n is null.
create or replace function pg_temp.act_as(n int) returns void language sql as $$
  select set_config('request.jwt.claims',
    case when n is null then '{"role": "authenticated"}'
         else format('{"sub": "00000000-0000-4000-a000-00000000020%s", "role": "authenticated"}', n) end,
    false);
$$;

-- What my_access() says about the caller's referrals, as 'invited:qualified:bonus_days'.
create or replace function pg_temp.referrals_seen() returns text language sql as $$
  select invited || ':' || qualified || ':' || bonus_days from public.my_access();
$$;

create temp table check_results (check_name text, actual text, expected text) on commit drop;
create temp table check_codes (k text primary key, code text) on commit drop;
create temp table check_config (key text primary key, value jsonb) on commit drop;
grant select, insert on check_results, check_codes to authenticated, anon;

insert into check_config select key, value from public.app_config
where key in ('referral.bonusDays', 'plus.days', 'plus.yearlyDays', 'gift.weekDays', 'gift.monthDays');

-- Owner-only checks: the seed has the keys, the gift pieces are gone, and clients cannot call the private helpers.
insert into check_results (check_name, actual, expected) values
  ('seed: referral.bonusDays, plus.days, plus.yearlyDays and no gift keys',
   (select string_agg(key || '=' || (value #>> '{}'), ',' order by key) from check_config),
   'plus.days=30,plus.yearlyDays=365,referral.bonusDays=7'),
  ('gone: gift_codes table',                      coalesce(to_regclass('public.gift_codes')::text, 'gone'), 'gone'),
  ('gone: the three gift functions',
   (select count(*) from pg_proc where pronamespace = 'public'::regnamespace
      and proname in ('create_gift_code', 'redeem_gift_code', 'my_gift_codes'))::text, '0'),
  ('structure: the new tables have RLS on',
   (select string_agg(relname || ':' || relrowsecurity, ',' order by relname) from pg_class
      where oid in ('public.referral_codes'::regclass, 'public.referrals'::regclass)),
   'referral_codes:true,referrals:true'),
  ('structure: no policy on the new tables',
   (select count(*) from pg_policies where tablename in ('referral_codes', 'referrals'))::text, '0');

-- ---------------------------------------------------------------------------
-- U1: a code of their own, and nothing else yet.
-- ---------------------------------------------------------------------------
set role authenticated;
select pg_temp.act_as(1);

insert into check_codes (k, code) select 'u1', public.my_referral_code();
insert into check_codes (k, code) select 'u1_again', public.my_referral_code();

insert into check_results (check_name, actual, expected) values
  ('code: 6 unambiguous characters',              ((select code from check_codes where k = 'u1') ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$')::text, 'true'),
  ('code: a second call returns the same code',   (select (a.code = b.code)::text from check_codes a, check_codes b where a.k = 'u1' and b.k = 'u1_again'), 'true'),
  ('my_access: a person with nothing',            (select count(*) || ':' || coalesce(max(plus_until)::text, 'no plus') || ':' || coalesce(max(source), 'no source') from public.my_access()), '1:no plus:no source'),
  ('my_access: no referrals yet',                 pg_temp.referrals_seen(), '0:0:0'),
  ('my_access: columns say nothing about who',    (select array_to_string(proargnames, ',') from pg_proc where oid = 'public.my_access()'::regprocedure), 'plus_until,source,invited,qualified,bonus_days'),
  ('own_code: using your own code',               pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u1'))), 'own_code'),
  ('report: nobody invited U1, nothing happens',  pg_temp.call($q$select public.report_referral_qualified()$q$), ''),
  ('rls: cannot select referral_codes',           pg_temp.call($q$select count(*) from public.referral_codes$q$), 'denied'),
  ('rls: cannot select referrals',                pg_temp.call($q$select count(*) from public.referrals$q$), 'denied'),
  ('client cannot insert a referral code',        pg_temp.call($q$insert into public.referral_codes (user_id, code) values ('00000000-0000-4000-a000-000000000201', 'AAAAAA') returning code$q$), 'denied'),
  ('client cannot insert a referral',             pg_temp.call($q$insert into public.referrals (invitee_id, inviter_id) values ('00000000-0000-4000-a000-000000000201', '00000000-0000-4000-a000-000000000202') returning invitee_id$q$), 'denied'),
  ('client cannot update a referral',             pg_temp.call($q$update public.referrals set bonus_days = 99 returning invitee_id$q$), 'denied'),
  ('client cannot insert an entitlement',         pg_temp.call($q$insert into public.plus_entitlements (user_id, plus_until, source) values ('00000000-0000-4000-a000-000000000201', now() + interval '99 days', 'demo') returning user_id$q$), 'denied'),
  ('client cannot call new_invite_code',          pg_temp.call($q$select public.new_invite_code()$q$), 'denied');

-- ---------------------------------------------------------------------------
-- U2 uses U1's code (typed in lower case with spaces and a newline). A second code, of any kind, is refused.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(2);

insert into check_codes (k, code) select 'u2', public.my_referral_code();

insert into check_results (check_name, actual, expected) values
  ('code: U2 gets another code than U1',          (select (a.code <> b.code)::text from check_codes a, check_codes b where a.k = 'u1' and b.k = 'u2'), 'true'),
  ('use: unknown code',                           pg_temp.call($q$select public.use_referral_code('000000')$q$), 'invalid_code'),
  ('use: null code',                              pg_temp.call($q$select public.use_referral_code(null)$q$), 'invalid_code'),
  ('use: blank code',                             pg_temp.call($q$select public.use_referral_code('  ')$q$), 'invalid_code'),
  ('use: U2 lower case, spaces, newline',         pg_temp.call(format('select public.use_referral_code(%L)', ' ' || lower((select code from check_codes where k = 'u1')) || E' \n')), '');
-- A statement does not see the rows a function it calls writes, so each write and the read of its effect are separate.
insert into check_results (check_name, actual, expected) values
  ('use: the same code again is already_invited', pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u1'))), 'already_invited'),
  ('use: another code is already_invited',        pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u2'))), 'already_invited'),
  ('use: a wrong code is already_invited too',    pg_temp.call($q$select public.use_referral_code('000000')$q$), 'already_invited'),
  ('my_access: U2 invited nobody',                pg_temp.referrals_seen(), '0:0:0');

-- U3 and U4 use U1's code, U5 will use U2's.
select pg_temp.act_as(3);
insert into check_results (check_name, actual, expected) values
  ('use: U3',                                      pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u1'))), '');
select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('use: U4',                                      pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u1'))), '');

-- ---------------------------------------------------------------------------
-- U1 sees how many joined, never who. Reports count once and keep the days they were worth when they happened.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('my_access: U1 has 3 joined, none qualified',   pg_temp.referrals_seen(), '3:0:0');

select pg_temp.act_as(2);
insert into check_results (check_name, actual, expected) values
  ('report: U2 qualifies',                         pg_temp.call($q$select public.report_referral_qualified()$q$), '');

select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('my_access: U1 earned 7 days from U2',          pg_temp.referrals_seen(), '3:1:7');

-- Lower the bonus: U2 reporting again changes nothing, U3 qualifies for 3 days.
reset role;
update public.app_config set value = '3'::jsonb where key = 'referral.bonusDays';
set role authenticated;

select pg_temp.act_as(2);
insert into check_results (check_name, actual, expected) values
  ('report: U2 again is accepted and ignored',     pg_temp.call($q$select public.report_referral_qualified()$q$), '');
select pg_temp.act_as(3);
insert into check_results (check_name, actual, expected) values
  ('report: U3 qualifies for the lowered bonus',   pg_temp.call($q$select public.report_referral_qualified()$q$), '');

reset role;
update public.app_config set value = '7'::jsonb where key = 'referral.bonusDays';
set role authenticated;

select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('my_access: 7 + 3 days, U2 counted once',       pg_temp.referrals_seen(), '3:2:10');

-- U5 uses U2's code: it counts for U2 and does not touch U1.
select pg_temp.act_as(5);
insert into check_results (check_name, actual, expected) values
  ('use: U5 uses U2''s code',                      pg_temp.call(format('select public.use_referral_code(%L)', (select code from check_codes where k = 'u2'))), '');
select pg_temp.act_as(2);
insert into check_results (check_name, actual, expected) values
  ('my_access: U2 has 1 joined, none qualified',   pg_temp.referrals_seen(), '1:0:0');
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('my_access: U1 is unchanged by U5',             pg_temp.referrals_seen(), '3:2:10');

-- ---------------------------------------------------------------------------
-- Plus plans. U5 has an expired gift row from 0005 (set by the owner, as no client can).
-- ---------------------------------------------------------------------------
reset role;
insert into public.plus_entitlements (user_id, plus_until, source)
values ('00000000-0000-4000-a000-000000000205', now() - interval '10 days', 'gift');
set role authenticated;

select pg_temp.act_as(3);
insert into check_results (check_name, actual, expected) values
  ('demo: plan "plus" is no longer accepted',      pg_temp.call($q$select public.demo_subscribe('plus')$q$), 'invalid_plan'),
  ('demo: plan "gold"',                            pg_temp.call($q$select public.demo_subscribe('gold')$q$), 'invalid_plan'),
  ('demo: plan "MONTHLY" is case sensitive',       pg_temp.call($q$select public.demo_subscribe('MONTHLY')$q$), 'invalid_plan'),
  ('demo: plan null',                              pg_temp.call($q$select public.demo_subscribe(null)$q$), 'invalid_plan'),
  ('demo: monthly gives 30 days',                  (pg_temp.call($q$select public.demo_subscribe('monthly')$q$)::timestamptz = now() + interval '30 days')::text, 'true');
insert into check_results (check_name, actual, expected) values
  ('my_access: U3 has demo Plus for 30 days',      (select (plus_until = now() + interval '30 days')::text || ':' || source from public.my_access()), 'true:demo'),
  ('demo: yearly stacks 365 days on top',          (pg_temp.call($q$select public.demo_subscribe('yearly')$q$)::timestamptz = now() + interval '395 days')::text, 'true');

select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('demo: organisation gives the caller 365 days', (pg_temp.call($q$select public.demo_subscribe('organisation')$q$)::timestamptz = now() + interval '365 days')::text, 'true');

select pg_temp.act_as(5);
insert into check_results (check_name, actual, expected) values
  ('my_access: U5 starts with an expired gift row', (select (plus_until < now())::text || ':' || source from public.my_access()), 'true:gift'),
  ('demo: an expired Plus restarts from now',       (pg_temp.call($q$select public.demo_subscribe('monthly')$q$)::timestamptz = now() + interval '30 days')::text, 'true');
insert into check_results (check_name, actual, expected) values
  ('my_access: U5 is now demo',                    (select (plus_until = now() + interval '30 days')::text || ':' || source from public.my_access()), 'true:demo');

-- Plus days follow the config.
reset role;
update public.app_config set value = '400'::jsonb where key = 'plus.yearlyDays';
set role authenticated;
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('config: yearly follows plus.yearlyDays',       (pg_temp.call($q$select public.demo_subscribe('yearly')$q$)::timestamptz = now() + interval '400 days')::text, 'true');

-- ---------------------------------------------------------------------------
-- No user in the JWT, the anon role.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(null);
insert into check_results (check_name, actual, expected) values
  ('no user: my_access',                           pg_temp.call($q$select count(*) from public.my_access()$q$), 'not_authenticated'),
  ('no user: my_referral_code',                    pg_temp.call($q$select public.my_referral_code()$q$), 'not_authenticated'),
  ('no user: use_referral_code',                   pg_temp.call($q$select public.use_referral_code('AAAAAA')$q$), 'not_authenticated'),
  ('no user: report_referral_qualified',           pg_temp.call($q$select public.report_referral_qualified()$q$), 'not_authenticated'),
  ('no user: demo_subscribe',                      pg_temp.call($q$select public.demo_subscribe('monthly')$q$), 'not_authenticated');
reset role;
set role anon;
insert into check_results (check_name, actual, expected) values
  ('anon: my_access not executable',               pg_temp.call($q$select count(*) from public.my_access()$q$), 'denied'),
  ('anon: my_referral_code not executable',        pg_temp.call($q$select public.my_referral_code()$q$), 'denied'),
  ('anon: use_referral_code not executable',       pg_temp.call($q$select public.use_referral_code('AAAAAA')$q$), 'denied'),
  ('anon: report_referral_qualified not executable', pg_temp.call($q$select public.report_referral_qualified()$q$), 'denied'),
  ('anon: demo_subscribe not executable',          pg_temp.call($q$select public.demo_subscribe('monthly')$q$), 'denied'),
  ('anon: referrals not readable',                 pg_temp.call($q$select count(*) from public.referrals$q$), 'denied');

-- ---------------------------------------------------------------------------
-- Back to the owner: what is stored, the table rules, then restore the config and clean up.
-- ---------------------------------------------------------------------------
reset role;
select set_config('request.jwt.claims', '', false);

insert into check_results (check_name, actual, expected) values
  ('owner: who invited whom is stored',
   (select string_agg(right(inviter_id::text, 1) || '>' || right(invitee_id::text, 1), ',' order by invitee_id)
      from public.referrals where inviter_id::text like '00000000-0000-4000-a000-00000000020_'),
   '1>2,1>3,1>4,2>5'),
  ('owner: bonus days are frozen per referral',
   (select string_agg(right(invitee_id::text, 1) || ':' || coalesce(bonus_days::text, 'null'), ',' order by invitee_id)
      from public.referrals where inviter_id::text like '00000000-0000-4000-a000-00000000020_'),
   '2:7,3:3,4:null,5:null'),
  ('owner: U1 was nobody''s invitee',
   (select count(*) from public.referrals where invitee_id = '00000000-0000-4000-a000-000000000201')::text, '0'),
  ('table: a person cannot invite themselves',
   pg_temp.call($q$insert into public.referrals (invitee_id, inviter_id) values ('00000000-0000-4000-a000-000000000204', '00000000-0000-4000-a000-000000000204')$q$), 'error 23514'),
  ('table: one inviter per person',
   pg_temp.call($q$insert into public.referrals (invitee_id, inviter_id) values ('00000000-0000-4000-a000-000000000204', '00000000-0000-4000-a000-000000000203')$q$), 'error 23505'),
  ('table: qualified_at and bonus_days go together',
   pg_temp.call($q$update public.referrals set qualified_at = now() where invitee_id = '00000000-0000-4000-a000-000000000204'$q$), 'error 23514'),
  ('table: one code per person',
   pg_temp.call($q$insert into public.referral_codes (user_id, code) values ('00000000-0000-4000-a000-000000000201', 'ZZZZZZ')$q$), 'error 23505');

update public.app_config a set value = c.value from check_config c where a.key = c.key;
-- 0006 deleted the gift keys: the restore above only touches keys that existed, so none come back.

delete from public.referrals where inviter_id in (select id from auth.users where id::text like '00000000-0000-4000-a000-00000000020_');
delete from public.referral_codes where user_id in (select id from auth.users where id::text like '00000000-0000-4000-a000-00000000020_');
delete from public.plus_entitlements where user_id in (select id from auth.users where id::text like '00000000-0000-4000-a000-00000000020_');
delete from auth.users where id::text like '00000000-0000-4000-a000-00000000020_';

insert into check_results (check_name, actual, expected) values
  ('cleanup: no test rows left',
   ((select count(*) from public.referrals where inviter_id::text like '00000000-0000-4000-a000-00000000020_')
    + (select count(*) from public.referral_codes where user_id::text like '00000000-0000-4000-a000-00000000020_')
    + (select count(*) from public.plus_entitlements where user_id::text like '00000000-0000-4000-a000-00000000020_'))::text, '0'),
  ('cleanup: config restored',
   (select string_agg(key || '=' || (value #>> '{}'), ',' order by key) from public.app_config
      where key in ('referral.bonusDays', 'plus.days', 'plus.yearlyDays')),
   'plus.days=30,plus.yearlyDays=365,referral.bonusDays=7');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from check_results;
