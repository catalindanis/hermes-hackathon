-- goals_feed_check.sql: manual check for 0004_goals_feed.sql (#19): start_goal, the daily_results feed
-- trigger and the weekly gain RPCs.
-- Paste the whole file into the Supabase SQL editor and press Run. The result is one table with a PASS or
-- FAIL per check; every row should say PASS. Needs 0001..0004 and seed.sql applied.
--
-- The editor runs the script as one transaction, so if any statement errors, nothing is kept. On success
-- the script deletes its own test data (users, groups, the temporary template) before the final SELECT.
--
-- What it does: users U1..U5 sign in (role `authenticated`, JWT sub = Un). Group A is U1, U2, U3 (U5 joins
-- later), group C is U1, U2. As the owner it moves goal start dates and join dates into the past, since a phone
-- cannot submit a day after tomorrow. Feed events are summarised as `type(detail)`: the actor (U1, or `anon` for a
-- hidden name), `daysDone/daysNeeded` for progress, or the hours for a recap.

insert into auth.users (id) values
  ('00000000-0000-4000-a000-000000000191'),
  ('00000000-0000-4000-a000-000000000192'),
  ('00000000-0000-4000-a000-000000000193'),
  ('00000000-0000-4000-a000-000000000194'),
  ('00000000-0000-4000-a000-000000000195');

-- A template with the second success rule, only for this check.
insert into public.goal_templates
  (id, metric_type, params, title_key, default_duration_days, default_required_days, success_rule, active)
values
  ('check_each_member_2_days', 'curfew', '{"from": "23:00", "to": "05:00"}'::jsonb, 'goal_title_check',
   7, 2, 'each_member_n_days', true);

create temp table check_results (check_name text, actual text, expected text) on commit drop;
create temp table check_groups (k text primary key, id uuid, invite_code text) on commit drop;
create temp table check_goals (k text primary key, id uuid) on commit drop;
grant select, insert on check_results, check_groups, check_goals to authenticated, anon;

-- Runs `select <rpc>` as the current role and returns its result as text, the error code we raise
-- (not_member, too_many_goals, ...), 'denied' for a permission error, or 'error <sqlstate>'.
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
         else format('{"sub": "00000000-0000-4000-a000-00000000019%s", "role": "authenticated"}', n) end,
    false);
$$;

-- The app's daily upsert, as the current user, for day `start_date + day_offset` of a goal.
create or replace function pg_temp.submit(goal_key text, day_offset int, is_met boolean, show boolean default true)
returns void language sql as $$
  insert into public.daily_results (goal_id, user_id, day, met, show_name)
  select g.id, auth.uid(), g.start_date + $2, $3, $4
  from public.group_goals g
  where g.id = (select c.id from check_goals c where c.k = $1)
  on conflict (goal_id, user_id, day) do update set met = excluded.met, show_name = excluded.show_name;
$$;

-- Remembers the newest feed event id; events_since() then lists a group's events after it.
create or replace function pg_temp.mark() returns void language sql as $$
  select set_config('check.mark', (select coalesce(max(id), 0) from public.feed_events)::text, false);
$$;

create or replace function pg_temp.events_since(group_key text) returns text language sql as $$
  select coalesce(string_agg(e.type || '(' ||
           case when e.type in ('group_progress', 'goal_completed')
                  then (e.payload ->> 'daysDone') || '/' || (e.payload ->> 'daysNeeded')
                when e.type = 'weekly_recap' then e.payload ->> 'hoursGained'
                else coalesce('U' || right(e.actor_id::text, 1), 'anon') end || ')',
           ' ' order by e.id), '')
  from public.feed_events e
  where e.group_id = (select c.id from check_groups c where c.k = $1)
    and e.id > current_setting('check.mark')::bigint;
$$;

-- ---------------------------------------------------------------------------
-- Group A: U1 creates it, U2 and U3 join.
-- ---------------------------------------------------------------------------
set role authenticated;
select pg_temp.act_as(1);
insert into check_groups (k, id, invite_code)
select 'a', (g).id, (g).invite_code from (select public.create_group('Check A', null) as g) s;
select pg_temp.act_as(2);
select public.join_group((select invite_code from check_groups where k = 'a'));
select pg_temp.act_as(3);
select public.join_group((select invite_code from check_groups where k = 'a'));

-- ---------------------------------------------------------------------------
-- start_goal: errors.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(4);
insert into check_results (check_name, actual, expected) values
  ('start: non-member',              pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'not_member');
select pg_temp.act_as(1);
insert into check_results (check_name, actual, expected) values
  ('start: unknown template',        pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'nope')), 'invalid_template'),
  ('start: params not an object',    pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm', '[1]')), 'invalid_params'),
  ('start: params unknown key',      pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm', '{"bogus": 1}')), 'invalid_params'),
  ('start: params wrong type',       pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm', '{"from": 23}')), 'invalid_params'),
  ('start: text param not overridable', pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm', '{"from": "22:00"}')), 'invalid_params'),
  ('start: package not overridable', pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'instagram_max_1h', '{"package": "com.example"}')), 'invalid_params'),
  ('start: number 0',                pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'instagram_max_1h', '{"maxMinutes": 0}')), 'invalid_params'),
  ('start: number not whole',        pg_temp.call(format('select (public.start_goal(%L, %L, %L)).id', (select id from check_groups where k = 'a'), 'instagram_max_1h', '{"maxMinutes": 1.5}')), 'invalid_params'),
  ('start: duration 57',             pg_temp.call(format('select (public.start_goal(%L, %L, null, 57)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'invalid_duration'),
  ('start: duration 0',              pg_temp.call(format('select (public.start_goal(%L, %L, null, 0)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'invalid_duration'),
  ('start: required > duration',     pg_temp.call(format('select (public.start_goal(%L, %L, null, 7, 8)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'invalid_required'),
  ('start: required 0',              pg_temp.call(format('select (public.start_goal(%L, %L, null, null, 0)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'invalid_required'),
  ('client cannot insert a goal',    pg_temp.call(format('insert into public.group_goals (group_id, template_id, start_date, duration_days, required_days, success_rule) values (%L, %L, current_date, 7, 5, %L) returning id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm', 'all_members_same_day')), 'denied'),
  ('client cannot insert feed',      pg_temp.call(format('insert into public.feed_events (group_id, type) values (%L, %L) returning id', (select id from check_groups where k = 'a'), 'goal_completed')), 'denied');
select pg_temp.act_as(null);
insert into check_results (check_name, actual, expected) values
  ('start: no user',                 pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'not_authenticated');

-- ---------------------------------------------------------------------------
-- start_goal: defaults, overrides and the cap (goals.maxActivePerGroup = 2).
-- ---------------------------------------------------------------------------
select pg_temp.act_as(1);
select pg_temp.mark();
insert into check_goals (k, id)
select 'a7', (public.start_goal((select id from check_groups where k = 'a'), 'no_phone_after_11pm')).id;
insert into check_results (check_name, actual, expected)
select 'start: template defaults',
       format('%s %s %s %s %s %s', g.duration_days, g.required_days, g.success_rule, g.status, (g.start_date = current_date)::text, g.params),
       '7 5 all_members_same_day active true {"to": "05:00", "from": "23:00"}'
from public.group_goals g where g.id = (select id from check_goals where k = 'a7');
insert into check_results (check_name, actual, expected) values
  ('start: goal_started by U1',      pg_temp.events_since('a'), 'goal_started(U1)'),
  ('start: goal_started payload',    (select (payload - 'goalId')::text || ' ' || (payload ->> 'goalId' = (select id::text from check_goals where k = 'a7'))
                                      from public.feed_events where group_id = (select id from check_groups where k = 'a') and type = 'goal_started'),
                                     '{"daysNeeded": 5, "templateId": "no_phone_after_11pm", "durationDays": 7} true');

insert into check_goals (k, id)
select 'a3', (public.start_goal((select id from check_groups where k = 'a'), 'instagram_max_1h', '{"maxMinutes": 45}', 3)).id;
insert into check_results (check_name, actual, expected)
select 'start: override a number, duration 3 caps required',
       format('%s %s %s', g.duration_days, g.required_days, g.params),
       '3 3 {"package": "com.instagram.android", "maxMinutes": 45}'
from public.group_goals g where g.id = (select id from check_goals where k = 'a3');
insert into check_results (check_name, actual, expected) values
  ('start: third active goal',       pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'social_max_3h')), 'too_many_goals');

-- As the owner, move the past into place: group A's members joined 10 days ago, goal a7's 7 days end today
-- and goal a3 (3 days) started yesterday. Phones cannot claim a day after tomorrow (invalid_day).
reset role;
update public.group_members set joined_at = now() - interval '10 days' where group_id = (select id from check_groups where k = 'a');
update public.group_goals set start_date = current_date - 6 where id = (select id from check_goals where k = 'a7');
update public.group_goals set start_date = current_date - 1 where id = (select id from check_goals where k = 'a3');
set role authenticated;

-- ---------------------------------------------------------------------------
-- Trigger, all_members_same_day (goal a7: 7 days, 5 needed).
-- ---------------------------------------------------------------------------
select pg_temp.mark();
select pg_temp.act_as(1); select pg_temp.submit('a7', 0, true);
insert into check_results values ('day 0: U1 met, others not yet', pg_temp.events_since('a'), 'goal_met(U1)');

select pg_temp.mark();
select pg_temp.act_as(2); select pg_temp.submit('a7', 0, true, false);
insert into check_results values ('day 0: U2 met, name hidden', pg_temp.events_since('a'), 'goal_met(anon)');

select pg_temp.mark();
select pg_temp.act_as(3); select pg_temp.submit('a7', 0, false);
insert into check_results values ('day 0: U3 missed: no event', pg_temp.events_since('a'), '');

select pg_temp.mark();
select pg_temp.submit('a7', 0, true);
insert into check_results values ('day 0: U3 now met: first counted day', pg_temp.events_since('a'), 'goal_met(U3) group_progress(1/5)');

select pg_temp.mark();
select pg_temp.submit('a7', 0, true, false);
insert into check_results values ('day 0: U3 sends met again: no event', pg_temp.events_since('a'), '');

select pg_temp.mark();
select pg_temp.submit('a7', 0, false);
select pg_temp.submit('a7', 0, true);
insert into check_results values ('day 0: U3 flips met off and on: no event', pg_temp.events_since('a'), '');
insert into check_results values ('day 0: met stays met', (select met::text from public.daily_results where goal_id = (select id from check_goals where k = 'a7') and user_id = auth.uid() and day = current_date - 6), 'true');
insert into check_results values ('client cannot move a result', pg_temp.call(format('update public.daily_results set day = day + 1 where goal_id = %L and day = current_date - 6 returning day', (select id from check_goals where k = 'a7'))), 'invalid_day');

select pg_temp.mark();
select pg_temp.act_as(1); select pg_temp.submit('a7', 1, true);
select pg_temp.act_as(2); select pg_temp.submit('a7', 1, false);
select pg_temp.act_as(3); select pg_temp.submit('a7', 1, true);
insert into check_results values ('day 1: U2 missed: not counted', pg_temp.events_since('a'), 'goal_met(U1) goal_met(U3)');

select pg_temp.mark();
select pg_temp.act_as(1); select pg_temp.submit('a7', 2, true), pg_temp.submit('a7', 3, true), pg_temp.submit('a7', 4, true), pg_temp.submit('a7', 5, true);
select pg_temp.act_as(2); select pg_temp.submit('a7', 2, true), pg_temp.submit('a7', 3, true), pg_temp.submit('a7', 4, true), pg_temp.submit('a7', 5, true);
select pg_temp.act_as(3); select pg_temp.submit('a7', 2, true), pg_temp.submit('a7', 3, true), pg_temp.submit('a7', 4, true);
insert into check_results values ('days 2-4: progress 2..4', (select string_agg(payload ->> 'daysDone', ',' order by id) from public.feed_events
                                   where group_id = (select id from check_groups where k = 'a') and type = 'group_progress' and id > current_setting('check.mark')::bigint), '2,3,4');

select pg_temp.mark();
select pg_temp.submit('a7', 5, true);
insert into check_results values ('day 5: fifth counted day completes the goal', pg_temp.events_since('a'), 'goal_met(U3) group_progress(5/5) goal_completed(5/5)');
insert into check_results values ('goal a7 status', (select status from public.group_goals where id = (select id from check_goals where k = 'a7')), 'succeeded');

select pg_temp.mark();
select pg_temp.act_as(1); select pg_temp.submit('a7', 6, true);
insert into check_results values ('after success: goal_met only', pg_temp.events_since('a'), 'goal_met(U1)');
insert into check_goals (k, id)
select 'as', (public.start_goal((select id from check_groups where k = 'a'), 'social_max_3h')).id;
insert into check_results values ('a succeeded goal frees a slot', (select template_id from public.group_goals where id = (select id from check_goals where k = 'as')), 'social_max_3h');

-- Goal as started today: tomorrow is allowed (time zones), the day after is not.
select pg_temp.mark();
insert into check_results values
  ('day after tomorrow',            pg_temp.call($q$select pg_temp.submit('as', 2, true)$q$), 'invalid_day'),
  ('tomorrow is allowed',           pg_temp.call($q$select pg_temp.submit('as', 1, true)$q$), 'null');

-- ---------------------------------------------------------------------------
-- Late joiner (goal a3, 3 days, 3 needed, started yesterday). U5 joins today, so yesterday counts without
-- U5 and today needs U5 too.
-- ---------------------------------------------------------------------------
select pg_temp.act_as(5);
select public.join_group((select invite_code from check_groups where k = 'a'));

select pg_temp.mark();
select pg_temp.act_as(1); select pg_temp.submit('a3', 0, true), pg_temp.submit('a3', 1, true);
select pg_temp.act_as(2); select pg_temp.submit('a3', 0, true), pg_temp.submit('a3', 1, true);
select pg_temp.act_as(3); select pg_temp.submit('a3', 0, true), pg_temp.submit('a3', 1, true);
insert into check_results values ('late joiner: yesterday counts, today waits for U5',
  pg_temp.events_since('a'), 'goal_met(U1) goal_met(U1) goal_met(U2) goal_met(U2) goal_met(U3) group_progress(1/3) goal_met(U3)');
select pg_temp.mark();
select pg_temp.act_as(5); select pg_temp.submit('a3', 1, true);
insert into check_results values ('late joiner: U5 met today', pg_temp.events_since('a'), 'goal_met(U5) group_progress(2/3)');

-- Expiry: both slots are taken (a3, as). Once a3's window has passed, starting a goal ends it first.
select pg_temp.act_as(1);
insert into check_results values
  ('cap: both slots taken',         pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'gain_30min_vs_last_week')), 'too_many_goals');
reset role;
update public.group_goals set start_date = current_date - 3 where id = (select id from check_goals where k = 'a3');
set role authenticated;
insert into check_results values
  ('cap: expired goal frees a slot', pg_temp.call(format('select (public.start_goal(%L, %L)).template_id', (select id from check_groups where k = 'a'), 'gain_30min_vs_last_week')), 'gain_30min_vs_last_week');
insert into check_results values
  ('cap: expired goal is ended',     (select status from public.group_goals where id = (select id from check_goals where k = 'a3')), 'ended');

-- ---------------------------------------------------------------------------
-- each_member_n_days (group C: U1, U2; 2 days each).
-- ---------------------------------------------------------------------------
select pg_temp.act_as(1);
insert into check_groups (k, id, invite_code)
select 'c', (g).id, (g).invite_code from (select public.create_group('Check C', null) as g) s;
select pg_temp.act_as(2);
select public.join_group((select invite_code from check_groups where k = 'c'));
select pg_temp.act_as(1);
insert into check_goals (k, id)
select 'c2', (public.start_goal((select id from check_groups where k = 'c'), 'check_each_member_2_days')).id;
reset role;
update public.group_members set joined_at = now() - interval '10 days' where group_id = (select id from check_groups where k = 'c');
update public.group_goals set start_date = current_date - 6 where id = (select id from check_goals where k = 'c2');
set role authenticated;
select pg_temp.act_as(1);

select pg_temp.mark();
select pg_temp.submit('c2', 0, true), pg_temp.submit('c2', 3, true);
insert into check_results values ('n days: U1 done, U2 at 0: no progress', pg_temp.events_since('c'), 'goal_met(U1) goal_met(U1)');
select pg_temp.mark();
select pg_temp.act_as(2); select pg_temp.submit('c2', 1, true);
insert into check_results values ('n days: slowest member at 1', pg_temp.events_since('c'), 'goal_met(U2) group_progress(1/2)');
select pg_temp.mark();
select pg_temp.submit('c2', 2, false), pg_temp.submit('c2', 4, true);
insert into check_results values ('n days: both at 2: completed', pg_temp.events_since('c'), 'goal_met(U2) group_progress(2/2) goal_completed(2/2)');

-- ---------------------------------------------------------------------------
-- Weekly gains. Group A has 4 members (U1, U2, U3, U5); recap.minMembers = 3.
-- ---------------------------------------------------------------------------
select set_config('check.week', (date_trunc('week', current_date)::date - 7)::text, false);

select pg_temp.act_as(4);
insert into check_results values
  ('gain: non-member submit',         pg_temp.call(format('select public.submit_weekly_gain(%L, %L, 1)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'not_member'),
  ('gain: non-member read',           pg_temp.call(format('select public.group_weekly_gain(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'not_member');
select pg_temp.act_as(1);
insert into check_results values
  ('gain: not a Monday',              pg_temp.call(format('select public.submit_weekly_gain(%L, %L, 1)', (select id from check_groups where k = 'a'), current_setting('check.week')::date + 1)), 'invalid_week'),
  ('gain: negative',                  pg_temp.call(format('select public.submit_weekly_gain(%L, %L, -1)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'invalid_half_hours'),
  ('gain: more than a week',          pg_temp.call(format('select public.submit_weekly_gain(%L, %L, 337)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'invalid_half_hours'),
  ('gain: rows are not readable',     pg_temp.call('select count(*) from public.weekly_gains'), 'denied'),
  ('gain: helpers not executable',    pg_temp.call($q$select public.config_int('recap.minMembers', 3)$q$), 'denied');

select pg_temp.mark();
select public.submit_weekly_gain((select id from check_groups where k = 'a'), current_setting('check.week')::date, 4);
insert into check_results values
  ('recap: 1 submitter: not posted',  pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'false'),
  ('sum: null before the recap',      pg_temp.call(format('select public.group_weekly_gain(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'null');
select public.submit_weekly_gain((select id from check_groups where k = 'a'), current_setting('check.week')::date, 5);
select pg_temp.act_as(2);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), current_setting('check.week')::date, 3);
insert into check_results values
  ('recap: 2 submitters: not posted', pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'false');
select pg_temp.act_as(3);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), current_setting('check.week')::date, 0);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), date_trunc('week', current_date)::date, 0);
select pg_temp.act_as(1);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), date_trunc('week', current_date)::date, 0);
select pg_temp.act_as(2);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), date_trunc('week', current_date)::date, 0);
insert into check_results values
  ('recap: week not over yet',        pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'a'), date_trunc('week', current_date)::date)), 'false');
select pg_temp.act_as(3);
insert into check_results values
  ('recap: 3 submitters: posted',     pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'true');
select pg_temp.act_as(2);
insert into check_results values
  ('recap: second call (idempotent)', pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), 'true');
select pg_temp.act_as(5);
select public.submit_weekly_gain((select id from check_groups where k = 'a'), current_setting('check.week')::date, 6);
insert into check_results values
  ('sum: frozen at the recap (5+3+0)', pg_temp.call(format('select public.group_weekly_gain(%L, %L)', (select id from check_groups where k = 'a'), current_setting('check.week'))), '8'),
  ('recap: one event, (5+3+0)/2 h',   pg_temp.events_since('a'), 'weekly_recap(4.0)'),
  ('recap: payload weekStart',        (select payload ->> 'weekStart' from public.feed_events where group_id = (select id from check_groups where k = 'a') and type = 'weekly_recap'), current_setting('check.week'));

select pg_temp.act_as(1);
select public.submit_weekly_gain((select id from check_groups where k = 'c'), current_setting('check.week')::date, 2);
insert into check_results values
  ('sum: 2-member group is null',     pg_temp.call(format('select public.group_weekly_gain(%L, %L)', (select id from check_groups where k = 'c'), current_setting('check.week'))), 'null'),
  ('recap: 2-member group not posted', pg_temp.call(format('select public.post_weekly_recap(%L, %L)', (select id from check_groups where k = 'c'), current_setting('check.week'))), 'false');

-- The anon role.
reset role;
set role anon;
insert into check_results values
  ('anon: start_goal not executable', pg_temp.call(format('select (public.start_goal(%L, %L)).id', (select id from check_groups where k = 'a'), 'no_phone_after_11pm')), 'denied');

-- ---------------------------------------------------------------------------
-- Back to the owner: clean up.
-- ---------------------------------------------------------------------------
reset role;
select set_config('request.jwt.claims', '', false);

delete from public.groups where id in (select id from check_groups);
delete from public.goal_templates where id = 'check_each_member_2_days';
delete from auth.users where id in (
  '00000000-0000-4000-a000-000000000191', '00000000-0000-4000-a000-000000000192',
  '00000000-0000-4000-a000-000000000193', '00000000-0000-4000-a000-000000000194',
  '00000000-0000-4000-a000-000000000195');

select check_name, actual, expected,
       case when actual is not distinct from expected then 'PASS' else 'FAIL' end as result
from check_results;
