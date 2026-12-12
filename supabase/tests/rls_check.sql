-- rls_check.sql: manual RLS and privilege check for 0001_init.sql + 0002_grants.sql.
-- Paste the whole file into the Supabase SQL editor and press Run. The result is one table with a
-- PASS or FAIL per check; every row should say PASS.
--
-- The editor runs the script as one implicit transaction, so if any statement errors, nothing is
-- kept. On success the script deletes its own test data before the final SELECT. (The editor only
-- shows the last statement's result, which is why there is no BEGIN/ROLLBACK here.)
--
-- Setup, as the table owner (RLS bypassed):
--   users A, B, X
--   group A: A and X   (B is not a member)
--   group B: B
--   group C: A and B   (shared, to check what a fellow member can and cannot see)
-- Then it acts as user B (role `authenticated`, JWT sub = B) and checks what B can read and write.

insert into auth.users (id) values
  ('00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-a000-00000000000b'),
  ('00000000-0000-4000-a000-00000000000f');

insert into public.profiles (id, display_name) values
  ('00000000-0000-4000-a000-00000000000a', 'Ana'),
  ('00000000-0000-4000-a000-00000000000b', 'Bogdan'),
  ('00000000-0000-4000-a000-00000000000f', 'Xenia');

insert into public.groups (id, name, emoji, invite_code, created_by) values
  ('00000000-0000-4000-b000-00000000000a', 'Group A', '🦉', 'RLSAAA', '00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-b000-00000000000b', 'Group B', '🌱', 'RLSBBB', '00000000-0000-4000-a000-00000000000b'),
  ('00000000-0000-4000-b000-00000000000c', 'Group C', '🤝', 'RLSCCC', '00000000-0000-4000-a000-00000000000a');

insert into public.group_members (group_id, user_id) values
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000f'),
  ('00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-a000-00000000000b'),
  ('00000000-0000-4000-b000-00000000000c', '00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-b000-00000000000c', '00000000-0000-4000-a000-00000000000b');

-- One goal per group, running 2026-12-07 .. 2026-12-13.
insert into public.group_goals (id, group_id, template_id, start_date, duration_days, required_days, success_rule) values
  ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-b000-00000000000a', 'no_phone_after_11pm',
   date '2026-12-07', 7, 5, 'all_members_same_day'),
  ('00000000-0000-4000-c000-00000000000b', '00000000-0000-4000-b000-00000000000b', 'no_phone_after_11pm',
   date '2026-12-07', 7, 5, 'all_members_same_day'),
  ('00000000-0000-4000-c000-00000000000c', '00000000-0000-4000-b000-00000000000c', 'no_phone_after_11pm',
   date '2026-12-07', 7, 5, 'all_members_same_day');

-- A met the goal in group A and missed it in shared group C.
insert into public.daily_results (goal_id, user_id, day, met) values
  ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-a000-00000000000a', date '2026-12-07', true),
  ('00000000-0000-4000-c000-00000000000c', '00000000-0000-4000-a000-00000000000a', date '2026-12-07', false);

insert into public.weekly_gains (group_id, user_id, week_start, half_hours) values
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000a', date '2026-12-07', 4);

insert into public.feed_events (id, group_id, type, actor_id, payload) values
  (900000001, '00000000-0000-4000-b000-00000000000a', 'goal_met', '00000000-0000-4000-a000-00000000000a', '{}'),
  (900000002, '00000000-0000-4000-b000-00000000000c', 'goal_started', null, '{}');

insert into public.reactions (event_id, user_id, kind) values
  (900000001, '00000000-0000-4000-a000-00000000000a', 'clap');

insert into public.encouragements (group_id, from_user, to_user, template_key) values
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000a',
   '00000000-0000-4000-a000-00000000000f', 'keep_going');

-- Runs a statement as the current role. 'denied' only for RLS/permission errors (SQLSTATE 42501),
-- so a foreign key or check error shows up as 'error <sqlstate>' and fails the check.
create or replace function pg_temp.try_sql(q text) returns text language plpgsql as $$
begin
  execute q;
  return 'allowed';
exception
  when insufficient_privilege then return 'denied';
  when others then return 'error ' || sqlstate;
end;
$$;

create temp table rls_results (check_name text, actual text, expected text) on commit drop;
grant select, insert on rls_results to authenticated;

-- Become user B.
set role authenticated;
select set_config('request.jwt.claims',
  '{"sub": "00000000-0000-4000-a000-00000000000b", "role": "authenticated"}', false);

insert into rls_results (check_name, actual, expected) values
  -- B cannot read anything from group A
  ('B reads group A',                     (select count(*) from public.groups where id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A members',             (select count(*) from public.group_members where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A goals',               (select count(*) from public.group_goals where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A feed',                (select count(*) from public.feed_events where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A reactions',           (select count(*) from public.reactions where event_id = 900000001)::text, '0'),
  ('B reads encouragement A to X',        (select count(*) from public.encouragements where to_user = '00000000-0000-4000-a000-00000000000f')::text, '0'),
  ('B reads X profile (no shared group)', (select count(*) from public.profiles where id = '00000000-0000-4000-a000-00000000000f')::text, '0'),
  -- even in shared group C, B cannot see A's results (a miss stays private)
  ('B reads A results (any group)',       (select count(*) from public.daily_results where user_id = '00000000-0000-4000-a000-00000000000a')::text, '0'),
  -- B can read its own groups, fellow members and the shared config
  ('B reads own groups (B and C)',        (select count(*) from public.groups)::text, '2'),
  ('B reads group C members',             (select count(*) from public.group_members where group_id = '00000000-0000-4000-b000-00000000000c')::text, '2'),
  ('B reads A profile (shared group)',    (select count(*) from public.profiles where id = '00000000-0000-4000-a000-00000000000a')::text, '1'),
  ('B reads group C feed',                (select count(*) from public.feed_events where group_id = '00000000-0000-4000-b000-00000000000c')::text, '1'),
  ('B reads app_config keys',             (select count(*) from public.app_config where key in ('group.maxMembers', 'goals.maxActivePerGroup', 'recap.minMembers'))::text, '3'),
  ('B reads active templates >= 4',       ((select count(*) from public.goal_templates where active) >= 4)::text, 'true');

insert into rls_results (check_name, actual, expected) values
  -- weekly_gains has no grant at all (0002_grants.sql): even reading it is a permission error
  ('B reads any weekly_gains',            pg_temp.try_sql($q$select count(*) from public.weekly_gains$q$), 'denied'),
  ('B writes result for group A goal',    pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-a000-00000000000b', date '2026-12-08', true)$q$), 'denied'),
  ('B writes result as A',                pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000c', '00000000-0000-4000-a000-00000000000a', date '2026-12-08', true)$q$), 'denied'),
  ('B writes own result outside window',  pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000c', '00000000-0000-4000-a000-00000000000b', date '2026-12-20', true)$q$), 'denied'),
  ('B writes own result',                 pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000c', '00000000-0000-4000-a000-00000000000b', date '2026-12-08', true)$q$), 'allowed'),
  ('B reacts to group A event',           pg_temp.try_sql($q$insert into public.reactions (event_id, user_id, kind) values (900000001, '00000000-0000-4000-a000-00000000000b', 'fire')$q$), 'denied'),
  ('B reacts as A',                       pg_temp.try_sql($q$insert into public.reactions (event_id, user_id, kind) values (900000002, '00000000-0000-4000-a000-00000000000a', 'fire')$q$), 'denied'),
  ('B reacts in group C',                 pg_temp.try_sql($q$insert into public.reactions (event_id, user_id, kind) values (900000002, '00000000-0000-4000-a000-00000000000b', 'fire')$q$), 'allowed'),
  ('B joins group A directly',            pg_temp.try_sql($q$insert into public.group_members (group_id, user_id) values ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000b')$q$), 'denied'),
  ('B writes own weekly_gains',           pg_temp.try_sql($q$insert into public.weekly_gains (group_id, user_id, week_start, half_hours) values ('00000000-0000-4000-b000-00000000000c', '00000000-0000-4000-a000-00000000000b', date '2026-12-07', 2)$q$), 'denied'),
  ('B writes a feed event',               pg_temp.try_sql($q$insert into public.feed_events (group_id, type) values ('00000000-0000-4000-b000-00000000000c', 'goal_met')$q$), 'denied'),
  ('B encourages A in group B (not in)',  pg_temp.try_sql($q$insert into public.encouragements (group_id, to_user, template_key) values ('00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-a000-00000000000a', 'keep_going')$q$), 'denied'),
  ('B sends encouragement as A',          pg_temp.try_sql($q$insert into public.encouragements (group_id, from_user, to_user, template_key) values ('00000000-0000-4000-b000-00000000000c', '00000000-0000-4000-a000-00000000000a', '00000000-0000-4000-a000-00000000000b', 'keep_going')$q$), 'denied'),
  ('B encourages A in group C',           pg_temp.try_sql($q$insert into public.encouragements (group_id, to_user, template_key) values ('00000000-0000-4000-b000-00000000000c', '00000000-0000-4000-a000-00000000000a', 'keep_going')$q$), 'allowed');

-- RLS filters an UPDATE silently (0 rows), so try them here and check the rows as the owner below.
update public.profiles set display_name = 'changed' where id = '00000000-0000-4000-a000-00000000000a';
update public.daily_results set met = true where user_id = '00000000-0000-4000-a000-00000000000a';

-- Back to the owner.
reset role;
select set_config('request.jwt.claims', '', false);

insert into rls_results (check_name, actual, expected) values
  ('A profile unchanged after B update', (select display_name from public.profiles where id = '00000000-0000-4000-a000-00000000000a'), 'Ana'),
  ('A miss unchanged after B update',    (select met::text from public.daily_results where user_id = '00000000-0000-4000-a000-00000000000a' and goal_id = '00000000-0000-4000-c000-00000000000c'), 'false');

-- Clean up the test data (cascades to members, goals, results, feed, reactions, profiles).
delete from public.groups where id in (
  '00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-b000-00000000000c');
delete from auth.users where id in (
  '00000000-0000-4000-a000-00000000000a', '00000000-0000-4000-a000-00000000000b', '00000000-0000-4000-a000-00000000000f');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from rls_results;
