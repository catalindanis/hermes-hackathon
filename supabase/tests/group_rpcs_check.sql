-- group_rpcs_check.sql: manual check for the group RPCs in 0003_group_rpcs.sql (#18).
-- Paste the whole file into the Supabase SQL editor and press Run. The result is one table with a
-- PASS or FAIL per check; every row should say PASS. Needs 0001..0003 and seed.sql applied.
--
-- The editor runs the script as one transaction, so if any statement errors, nothing is kept. On
-- success the script restores group.maxMembers and deletes its own test data before the final SELECT.
--
-- What it does: users U1..U5 sign in (role `authenticated`, JWT sub = Un) and call the RPCs.
-- Halfway through it lowers app_config.group.maxMembers to 3 as the owner, then raises it to 4, to
-- show the cap follows the config with no code change.

insert into auth.users (id) values
  ('00000000-0000-4000-a000-000000000181'),
  ('00000000-0000-4000-a000-000000000182'),
  ('00000000-0000-4000-a000-000000000183'),
  ('00000000-0000-4000-a000-000000000184'),
  ('00000000-0000-4000-a000-000000000185');

-- Runs `select <rpc>` as the current role and returns its result as text, the error code we raise
-- (invalid_code, group_full, ...), 'denied' for a permission error, or 'error <sqlstate>'.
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
         else format('{"sub": "00000000-0000-4000-a000-00000000018%s", "role": "authenticated"}', n) end,
    false);
$$;

create temp table check_results (check_name text, actual text, expected text) on commit drop;
create temp table check_groups (k text primary key, id uuid, invite_code text) on commit drop;
create temp table check_config (max_members jsonb) on commit drop;
grant select, insert on check_results, check_groups to authenticated, anon;

insert into check_config select value from public.app_config where key = 'group.maxMembers';

-- Owner-only checks: code shape and spread, and that clients cannot mint codes themselves.
insert into check_results (check_name, actual, expected)
select '200 new codes: 6 unambiguous chars, all distinct',
       (bool_and(c ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$') and count(distinct c) = 200)::text, 'true'
from (select public.new_invite_code() as c from generate_series(1, 200)) s;

-- ---------------------------------------------------------------------------
-- U1 creates a group.
-- ---------------------------------------------------------------------------
set role authenticated;
select pg_temp.act_as(1);

insert into check_groups (k, id, invite_code)
select 'owls', (g).id, (g).invite_code from (select public.create_group('  Night owls ', '🦉') as g) s;

insert into check_results (check_name, actual, expected) values
  ('create: name trimmed',                (select name from public.groups where id = (select id from check_groups where k = 'owls')), 'Night owls'),
  ('create: created_by = caller',         (select created_by::text from public.groups where id = (select id from check_groups where k = 'owls')), '00000000-0000-4000-a000-000000000181'),
  ('create: code is 6 unambiguous chars', ((select invite_code from check_groups where k = 'owls') ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$')::text, 'true'),
  ('create: caller is the only member',   (select string_agg(user_id::text, ',') from public.group_members where group_id = (select id from check_groups where k = 'owls')), '00000000-0000-4000-a000-000000000181'),
  ('create: one member_joined by caller', (select count(*) from public.feed_events where group_id = (select id from check_groups where k = 'owls') and type = 'member_joined' and actor_id = '00000000-0000-4000-a000-000000000181')::text, '1'),
  ('create: blank name',                  pg_temp.call($q$select public.create_group('   ', null)$q$), 'invalid_name'),
  ('create: tabs and newlines only',      pg_temp.call($q$select public.create_group(E'\t\n ', null)$q$), 'invalid_name'),
  ('create: 41-char name',                pg_temp.call($q$select public.create_group(repeat('x', 41), null)$q$), 'invalid_name'),
  ('client cannot mint codes',            pg_temp.call($q$select public.new_invite_code()$q$), 'denied'),
  ('client cannot insert a group',        pg_temp.call($q$insert into public.groups (name, invite_code) values ('x', 'XXXXXX') returning id$q$), 'denied');

-- ---------------------------------------------------------------------------
-- Cap 3: U2 and U3 join, U4 is refused, U2 joins again (idempotent).
-- ---------------------------------------------------------------------------
reset role;
update public.app_config set value = '3'::jsonb where key = 'group.maxMembers';
set role authenticated;

select pg_temp.act_as(2);
insert into check_results (check_name, actual, expected) values
  ('join: unknown code',                    pg_temp.call($q$select public.join_group('000000')$q$), 'invalid_code'),
  ('join: lower case, spaces, newline (U2)', pg_temp.call(format('select public.join_group(%L)', ' ' || lower((select invite_code from check_groups where k = 'owls')) || E' \n')),
                                            (select id::text from check_groups where k = 'owls'));
select pg_temp.act_as(3);
insert into check_results (check_name, actual, expected) values
  ('join: U3 fills the group (3 of 3)',     pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))),
                                            (select id::text from check_groups where k = 'owls'));
select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('join: U4 refused at cap 3',             pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))), 'group_full');
select pg_temp.act_as(2);
insert into check_results (check_name, actual, expected) values
  ('join: U2 again while full (idempotent)', pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))),
                                            (select id::text from check_groups where k = 'owls')),
  ('join: members after cap 3',             (select count(*) from public.group_members where group_id = (select id from check_groups where k = 'owls'))::text, '3'),
  ('join: member_joined events (no dupes)', (select count(*) from public.feed_events where group_id = (select id from check_groups where k = 'owls') and type = 'member_joined')::text, '3'),
  ('join: events name U1, U2, U3',          (select string_agg(right(actor_id::text, 1), ',' order by id) from public.feed_events where group_id = (select id from check_groups where k = 'owls')), '1,2,3');

-- ---------------------------------------------------------------------------
-- Cap 4 (config change only): U4 now gets in, U5 does not.
-- ---------------------------------------------------------------------------
reset role;
update public.app_config set value = '4'::jsonb where key = 'group.maxMembers';
set role authenticated;

select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('cap 4: U4 joins after config change',   pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))),
                                            (select id::text from check_groups where k = 'owls'));
select pg_temp.act_as(5);
insert into check_results (check_name, actual, expected) values
  ('cap 4: U5 refused',                     pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))), 'group_full');

-- ---------------------------------------------------------------------------
-- Leaving.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('leave: U4 leaves',                      pg_temp.call(format('select public.leave_group(%L)', (select id from check_groups where k = 'owls'))), ''),
  ('leave: U4 leaves again (no-op)',        pg_temp.call(format('select public.leave_group(%L)', (select id from check_groups where k = 'owls'))), '');
insert into check_results (check_name, actual, expected) values
  ('leave: U4 no longer sees the group',    (select count(*) from public.groups where id = (select id from check_groups where k = 'owls'))::text, '0');
select pg_temp.act_as(5);
insert into check_results (check_name, actual, expected) values
  ('leave: U5 joins the freed seat',        pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))),
                                            (select id::text from check_groups where k = 'owls'));

-- U5 makes a group alone and leaves it: the group is deleted and its code stops working.
insert into check_groups (k, id, invite_code)
select 'solo', (g).id, (g).invite_code from (select public.create_group('Solo', null) as g) s;
insert into check_results (check_name, actual, expected) values
  ('leave: last member leaves',             pg_temp.call(format('select public.leave_group(%L)', (select id from check_groups where k = 'solo'))), '');
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('leave: emptied group code is invalid',  pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'solo'))), 'invalid_code');

-- No user in the JWT, and the anon role.
select pg_temp.act_as(null);
insert into check_results (check_name, actual, expected) values
  ('no user: create_group',                 pg_temp.call($q$select public.create_group('x', null)$q$), 'not_authenticated');
reset role;
set role anon;
insert into check_results (check_name, actual, expected) values
  ('anon: join_group not executable',       pg_temp.call(format('select public.join_group(%L)', (select invite_code from check_groups where k = 'owls'))), 'denied');

-- ---------------------------------------------------------------------------
-- Back to the owner: final state, then restore the config and clean up.
-- ---------------------------------------------------------------------------
reset role;
select set_config('request.jwt.claims', '', false);

insert into check_results (check_name, actual, expected) values
  ('owner: solo group deleted',             (select count(*) from public.groups where id = (select id from check_groups where k = 'solo'))::text, '0'),
  ('owner: owls members are U1, U2, U3, U5', (select string_agg(right(user_id::text, 1), ',' order by user_id) from public.group_members where group_id = (select id from check_groups where k = 'owls')), '1,2,3,5');

update public.app_config set value = (select max_members from check_config) where key = 'group.maxMembers';

delete from public.groups where id in (select id from check_groups);
delete from auth.users where id in (
  '00000000-0000-4000-a000-000000000181', '00000000-0000-4000-a000-000000000182',
  '00000000-0000-4000-a000-000000000183', '00000000-0000-4000-a000-000000000184',
  '00000000-0000-4000-a000-000000000185');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from check_results;
