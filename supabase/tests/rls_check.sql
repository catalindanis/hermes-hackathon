-- rls_check.sql: manual RLS check for 0001_init.sql. Paste into the Supabase SQL editor and run.
-- Everything happens in one transaction that is rolled back, so it leaves no data behind.
--
-- Setup (as the table owner, RLS bypassed): users A and B, group A (A only), group B (B only),
-- one goal per group, a daily result, weekly gain, feed event and reaction in group A.
-- Then it acts as user B (role `authenticated`, JWT sub = B) and checks what B can see and write.
-- Expected: every row of the final result says PASS.

begin;

insert into auth.users (id) values
  ('00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-a000-00000000000b');

insert into public.profiles (id, display_name) values
  ('00000000-0000-4000-a000-00000000000a', 'Ana'),
  ('00000000-0000-4000-a000-00000000000b', 'Bogdan');

insert into public.groups (id, name, emoji, invite_code, created_by) values
  ('00000000-0000-4000-b000-00000000000a', 'Group A', '🦉', 'RLSAAA', '00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-b000-00000000000b', 'Group B', '🌱', 'RLSBBB', '00000000-0000-4000-a000-00000000000b');

insert into public.group_members (group_id, user_id) values
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000a'),
  ('00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-a000-00000000000b');

insert into public.group_goals (id, group_id, template_id, start_date, duration_days, required_days, success_rule) values
  ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-b000-00000000000a', 'no_phone_after_11pm',
   date '2026-12-07', 7, 5, 'all_members_same_day'),
  ('00000000-0000-4000-c000-00000000000b', '00000000-0000-4000-b000-00000000000b', 'no_phone_after_11pm',
   date '2026-12-07', 7, 5, 'all_members_same_day');

insert into public.daily_results (goal_id, user_id, day, met) values
  ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-a000-00000000000a', date '2026-12-07', true);

insert into public.weekly_gains (group_id, user_id, week_start, half_hours) values
  ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000a', date '2026-12-07', 4);

insert into public.feed_events (id, group_id, type, actor_id, payload) values
  (900000001, '00000000-0000-4000-b000-00000000000a', 'goal_met', '00000000-0000-4000-a000-00000000000a', '{}');

insert into public.reactions (event_id, user_id, kind) values
  (900000001, '00000000-0000-4000-a000-00000000000a', 'clap');

-- Runs a statement as the current role and reports whether RLS allowed it.
create function pg_temp.try_sql(q text) returns text language plpgsql as $$
begin
  execute q;
  return 'allowed';
exception when others then
  return 'denied';
end;
$$;

create temp table rls_results (check_name text, actual text, expected text) on commit drop;
grant select, insert on rls_results to authenticated;

-- Become user B.
set local role authenticated;
select set_config('request.jwt.claims',
  '{"sub": "00000000-0000-4000-a000-00000000000b", "role": "authenticated"}', true);

insert into rls_results (check_name, actual, expected) values
  -- B cannot read anything belonging to group A
  ('B reads group A',               (select count(*) from public.groups where id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A members',       (select count(*) from public.group_members where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A goals',         (select count(*) from public.group_goals where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads A daily_results',       (select count(*) from public.daily_results where user_id = '00000000-0000-4000-a000-00000000000a')::text, '0'),
  ('B reads group A feed',          (select count(*) from public.feed_events where group_id = '00000000-0000-4000-b000-00000000000a')::text, '0'),
  ('B reads group A reactions',     (select count(*) from public.reactions where event_id = 900000001)::text, '0'),
  ('B reads A profile',             (select count(*) from public.profiles where id = '00000000-0000-4000-a000-00000000000a')::text, '0'),
  ('B reads any weekly_gains',      (select count(*) from public.weekly_gains)::text, '0'),
  -- B can read its own things and the shared config
  ('B reads own group',             (select count(*) from public.groups where id = '00000000-0000-4000-b000-00000000000b')::text, '1'),
  ('B reads own profile',           (select count(*) from public.profiles where id = '00000000-0000-4000-a000-00000000000b')::text, '1'),
  ('B reads app_config keys',       (select count(*) from public.app_config where key in ('group.maxMembers', 'goals.maxActivePerGroup', 'recap.minMembers'))::text, '3'),
  ('B reads active templates >= 4', ((select count(*) from public.goal_templates where active) >= 4)::text, 'true');

insert into rls_results (check_name, actual, expected) values
  ('B writes result for A goal',    pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000a', '00000000-0000-4000-a000-00000000000b', date '2026-12-08', true)$q$), 'denied'),
  ('B writes result as A',          pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000b', '00000000-0000-4000-a000-00000000000a', date '2026-12-08', true)$q$), 'denied'),
  ('B writes own result',           pg_temp.try_sql($q$insert into public.daily_results (goal_id, user_id, day, met) values ('00000000-0000-4000-c000-00000000000b', '00000000-0000-4000-a000-00000000000b', date '2026-12-08', true)$q$), 'allowed'),
  ('B reacts to group A event',     pg_temp.try_sql($q$insert into public.reactions (event_id, user_id, kind) values (900000001, '00000000-0000-4000-a000-00000000000b', 'fire')$q$), 'denied'),
  ('B joins group A directly',      pg_temp.try_sql($q$insert into public.group_members (group_id, user_id) values ('00000000-0000-4000-b000-00000000000a', '00000000-0000-4000-a000-00000000000b')$q$), 'denied'),
  ('B writes own weekly_gains',     pg_temp.try_sql($q$insert into public.weekly_gains (group_id, user_id, week_start, half_hours) values ('00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-a000-00000000000b', date '2026-12-07', 2)$q$), 'denied'),
  ('B writes a feed event',         pg_temp.try_sql($q$insert into public.feed_events (group_id, type) values ('00000000-0000-4000-b000-00000000000b', 'goal_met')$q$), 'denied'),
  ('B encourages A (not in group)', pg_temp.try_sql($q$insert into public.encouragements (group_id, to_user, template_key) values ('00000000-0000-4000-b000-00000000000b', '00000000-0000-4000-a000-00000000000a', 'keep_going')$q$), 'denied');

-- RLS filters an UPDATE silently (0 rows), so try it, then check the row as the owner.
update public.profiles set display_name = 'hacked' where id = '00000000-0000-4000-a000-00000000000a';
update public.daily_results set met = false where user_id = '00000000-0000-4000-a000-00000000000a';

reset role;

insert into rls_results (check_name, actual, expected) values
  ('A profile unchanged after B update', (select display_name from public.profiles where id = '00000000-0000-4000-a000-00000000000a'), 'Ana'),
  ('A result unchanged after B update',  (select met::text from public.daily_results where user_id = '00000000-0000-4000-a000-00000000000a'), 'true');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from rls_results;

rollback;
