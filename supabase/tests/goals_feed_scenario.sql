-- goals_feed_scenario.sql: a 3 users x 7 days walk-through of 0004_goals_feed.sql (#19) that prints the
-- feed the phones would show. Paste the whole file into the Supabase SQL editor and press Run. Needs
-- 0001..0004 and seed.sql applied. It deletes its own test data before the final SELECT (and the editor
-- rolls everything back if a statement errors).
--
-- Ana creates "Night owls", Bogdan and Cristi join, Ana starts "No phone after 11 PM, 5 of 7 days". The
-- goal is moved back 6 days (as the owner) so the week is in the past. Each day every member's phone
-- upserts its daily result; a day counts only when all three kept the goal. Then everyone submits a weekly
-- gain and the recap is posted.
--
--   day   Ana  Bogdan  Cristi
--   1     yes  yes     yes            -> 1/5
--   2     yes  no      yes (hidden)
--   3     yes  yes     yes            -> 2/5
--   4     yes  yes     no
--   5     yes  yes     yes            -> 3/5
--   6     yes  yes     yes            -> 4/5
--   7     yes  yes     yes            -> 5/5, completed

insert into auth.users (id) values
  ('00000000-0000-4000-a000-0000000001a1'),
  ('00000000-0000-4000-a000-0000000001a2'),
  ('00000000-0000-4000-a000-0000000001a3');
insert into public.profiles (id, display_name) values
  ('00000000-0000-4000-a000-0000000001a1', 'Ana'),
  ('00000000-0000-4000-a000-0000000001a2', 'Bogdan'),
  ('00000000-0000-4000-a000-0000000001a3', 'Cristi');

create temp table scenario (k text primary key, id uuid, code text) on commit drop;
create temp table scenario_feed (n bigint, type text, who text, payload jsonb) on commit drop;
grant select, insert on scenario, scenario_feed to authenticated;

create or replace function pg_temp.act_as(n int) returns void language sql as $$
  select set_config('request.jwt.claims',
    format('{"sub": "00000000-0000-4000-a000-0000000001a%s", "role": "authenticated"}', n), false);
$$;

-- The phone's daily upsert for day d (1..7) of the goal.
create or replace function pg_temp.day(d int, is_met boolean, show boolean default true) returns void language sql as $$
  insert into public.daily_results (goal_id, user_id, day, met, show_name)
  select g.id, auth.uid(), g.start_date + $1 - 1, $2, $3
  from public.group_goals g where g.id = (select s.id from scenario s where s.k = 'goal')
  on conflict (goal_id, user_id, day) do update set met = excluded.met, show_name = excluded.show_name;
$$;

set role authenticated;
select pg_temp.act_as(1);
insert into scenario (k, id, code)
select 'group', (g).id, (g).invite_code from (select public.create_group('Night owls', '🦉') as g) s;
select pg_temp.act_as(2);
select public.join_group((select code from scenario where k = 'group'));
select pg_temp.act_as(3);
select public.join_group((select code from scenario where k = 'group'));
select pg_temp.act_as(1);
insert into scenario (k, id)
select 'goal', (public.start_goal((select id from scenario where k = 'group'), 'no_phone_after_11pm')).id;

-- Move the week into the past (owner only; phones cannot change goals or memberships).
reset role;
update public.group_members set joined_at = now() - interval '10 days' where group_id = (select id from scenario where k = 'group');
update public.group_goals set start_date = current_date - 6 where id = (select id from scenario where k = 'goal');
set role authenticated;

-- Day by day: Ana, then Bogdan, then Cristi.
select pg_temp.act_as(1); select pg_temp.day(1, true);
select pg_temp.act_as(2); select pg_temp.day(1, true);
select pg_temp.act_as(3); select pg_temp.day(1, true);

select pg_temp.act_as(1); select pg_temp.day(2, true);
select pg_temp.act_as(2); select pg_temp.day(2, false);
select pg_temp.act_as(3); select pg_temp.day(2, true, false);

select pg_temp.act_as(1); select pg_temp.day(3, true);
select pg_temp.act_as(2); select pg_temp.day(3, true);
select pg_temp.act_as(3); select pg_temp.day(3, true);

select pg_temp.act_as(1); select pg_temp.day(4, true);
select pg_temp.act_as(2); select pg_temp.day(4, true);
select pg_temp.act_as(3); select pg_temp.day(4, false);

select pg_temp.act_as(1); select pg_temp.day(5, true);
select pg_temp.act_as(2); select pg_temp.day(5, true);
select pg_temp.act_as(3); select pg_temp.day(5, true);

select pg_temp.act_as(1); select pg_temp.day(6, true);
select pg_temp.act_as(2); select pg_temp.day(6, true);
select pg_temp.act_as(3); select pg_temp.day(6, true);

select pg_temp.act_as(1); select pg_temp.day(7, true);
select pg_temp.act_as(2); select pg_temp.day(7, true);
select pg_temp.act_as(3); select pg_temp.day(7, true);

-- Monday: weekly gains (half-hours) and the recap. The first two calls are too early (fewer than
-- recap.minMembers submitted) and return false; the third posts it.
select set_config('scenario.week', (date_trunc('week', current_date)::date - 7)::text, false);
select pg_temp.act_as(1);
select public.submit_weekly_gain((select id from scenario where k = 'group'), current_setting('scenario.week')::date, 3);
select public.post_weekly_recap((select id from scenario where k = 'group'), current_setting('scenario.week')::date);
select pg_temp.act_as(2);
select public.submit_weekly_gain((select id from scenario where k = 'group'), current_setting('scenario.week')::date, 2);
select public.post_weekly_recap((select id from scenario where k = 'group'), current_setting('scenario.week')::date);
select pg_temp.act_as(3);
select public.submit_weekly_gain((select id from scenario where k = 'group'), current_setting('scenario.week')::date, 4);
select public.post_weekly_recap((select id from scenario where k = 'group'), current_setting('scenario.week')::date);
select public.post_weekly_recap((select id from scenario where k = 'group'), current_setting('scenario.week')::date);

-- What Cristi's phone reads (RLS applies): the group's feed, names from profiles.
insert into scenario_feed (n, type, who, payload)
select row_number() over (order by e.id), e.type,
       case when e.actor_id is null and e.type = 'goal_met' then 'Someone in the group'
            else coalesce(p.display_name, '') end,
       e.payload - 'goalId'
from public.feed_events e
left join public.profiles p on p.id = e.actor_id
where e.group_id = (select id from scenario where k = 'group');

-- Clean up as the owner, then show the feed.
reset role;
select set_config('request.jwt.claims', '', false);
delete from public.groups where id = (select id from scenario where k = 'group');
delete from auth.users where id in (
  '00000000-0000-4000-a000-0000000001a1', '00000000-0000-4000-a000-0000000001a2',
  '00000000-0000-4000-a000-0000000001a3');

select n, type, who, payload from scenario_feed order by n;
