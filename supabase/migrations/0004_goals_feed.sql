-- 0004_goals_feed.sql: group goals, the daily results trigger that writes the feed, and weekly gains (#19).
-- Contracts: docs/architecture.md (API contracts, success_rule values, privacy rules). Clients never write
-- group_goals, feed_events or weekly_gains directly (0001_init.sql, 0002_grants.sql); these security definer
-- RPCs and the trigger do, so the feed cannot be spoofed. Each RPC acts on the caller from auth.uid().
-- Privacy (ADR 0004): a missed day never writes a feed event, a hidden name writes a null actor, and a weekly
-- gain is only ever returned as a group sum.
-- Tunables come from app_config (ADR 0005): goals.maxActivePerGroup, recap.minMembers.
-- Errors are raised with SQLSTATE P0001 and a stable code as the message: not_authenticated, not_member,
-- invalid_template, invalid_params, invalid_duration, invalid_required, too_many_goals, invalid_week,
-- invalid_half_hours.

-- ---------------------------------------------------------------------------
-- Private helpers (no execute for the API roles; the functions below run as the owner).
-- ---------------------------------------------------------------------------

-- An integer from app_config, or the fallback when the key is missing (a project without the seed).
-- Fallbacks match seed.sql and assets/config/defaults.json.
create or replace function public.config_int(key text, fallback int)
returns int
language sql
stable
set search_path = ''
as $$
  select coalesce(
    (select floor((c.value #>> '{}')::numeric)::int from public.app_config c where c.key = config_int.key),
    fallback);
$$;

-- How many days a goal has done so far, by its success_rule. A new rule is a new WHEN branch here.
-- An unknown rule returns null: the trigger then writes goal_met events but no progress.
--   all_members_same_day: days in the goal's window on which every current member who had joined by that
--     day met the goal (so someone joining mid-goal does not undo days already counted).
--   each_member_n_days: the met-day count of the slowest current member.
create or replace function public.goal_days_done(goal public.group_goals)
returns int
language plpgsql
stable
set search_path = ''
as $$
declare
  last_day date := goal.start_date + goal.duration_days - 1;
  done     int;
begin
  case goal.success_rule
    when 'all_members_same_day' then
      select count(*)::int into done
      from (
        select r.day
        from public.daily_results r
        join public.group_members m on m.group_id = goal.group_id and m.user_id = r.user_id
        where r.goal_id = goal.id
          and r.met
          and r.day between goal.start_date and last_day
          and m.joined_at::date <= r.day
        group by r.day
        having count(*) = (
          select count(*) from public.group_members m2
          where m2.group_id = goal.group_id and m2.joined_at::date <= r.day)
      ) counted;
    when 'each_member_n_days' then
      select coalesce(min(s.met_days), 0)::int into done
      from (
        select count(r.day) as met_days
        from public.group_members m
        left join public.daily_results r
          on r.goal_id = goal.id
         and r.user_id = m.user_id
         and r.met
         and r.day between goal.start_date and last_day
        where m.group_id = goal.group_id
        group by m.user_id
      ) s;
    else
      done := null;
  end case;
  return done;
end;
$$;

revoke execute on function public.config_int(text, int)               from public, anon, authenticated;
revoke execute on function public.goal_days_done(public.group_goals)  from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- start_goal(group_id, template_id, params?, duration?, required?) -> group_goals row
-- Starts a goal from an active template, today (server date). params override the template's params key by
-- key: only keys the template has, with the same JSON type. duration and required default to the template's
-- (required is capped at the duration). At most goals.maxActivePerGroup active goals per group. Writes a
-- goal_started event.
-- ---------------------------------------------------------------------------

create or replace function public.start_goal(
  group_id    uuid,
  template_id text,
  params      jsonb default null,
  duration    int   default null,
  required    int   default null)
returns public.group_goals
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid  uuid := (select auth.uid());
  tpl  public.goal_templates;
  days int;
  need int;
  goal public.group_goals;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  -- Same group lock as join_group and leave_group: two goals started at once cannot pass the cap.
  perform 1 from public.groups g where g.id = start_goal.group_id for no key update;

  if not exists (
    select 1 from public.group_members m where m.group_id = start_goal.group_id and m.user_id = uid
  ) then
    raise exception 'not_member' using errcode = 'P0001';
  end if;

  select * into tpl from public.goal_templates t where t.id = start_goal.template_id and t.active;
  if not found then
    raise exception 'invalid_template' using errcode = 'P0001';
  end if;

  if start_goal.params is not null and (
    jsonb_typeof(start_goal.params) <> 'object'
    or exists (
      select 1 from jsonb_each(start_goal.params) p
      where jsonb_typeof(tpl.params -> p.key) is distinct from jsonb_typeof(p.value))
  ) then
    raise exception 'invalid_params' using errcode = 'P0001';
  end if;

  days := coalesce(start_goal.duration, tpl.default_duration_days);
  if days < 1 then
    raise exception 'invalid_duration' using errcode = 'P0001';
  end if;
  need := coalesce(start_goal.required, least(tpl.default_required_days, days));
  if need not between 1 and days then
    raise exception 'invalid_required' using errcode = 'P0001';
  end if;

  if (select count(*) from public.group_goals gg
      where gg.group_id = start_goal.group_id and gg.status = 'active')
     >= public.config_int('goals.maxActivePerGroup', 2) then
    raise exception 'too_many_goals' using errcode = 'P0001';
  end if;

  insert into public.group_goals
    (group_id, template_id, params, start_date, duration_days, required_days, success_rule)
  values
    (start_goal.group_id, tpl.id, tpl.params || coalesce(start_goal.params, '{}'::jsonb), current_date,
     days, need, tpl.success_rule)
  returning * into goal;

  insert into public.feed_events (group_id, type, actor_id, payload)
  values (goal.group_id, 'goal_started', uid,
          jsonb_build_object('goalId', goal.id, 'templateId', goal.template_id,
                             'durationDays', goal.duration_days, 'daysNeeded', goal.required_days));

  return goal;
end;
$$;

-- ---------------------------------------------------------------------------
-- Trigger on daily_results (the app upserts one row per goal, user and day).
-- Only a result that turns into met makes news: it writes goal_met (null actor when show_name is false).
-- Then, for an active goal, it recounts the days done; a count above the last announced one writes
-- group_progress {daysDone, daysNeeded}, and reaching required_days marks the goal succeeded and writes
-- goal_completed. A miss, or the same result sent again, writes nothing.
-- The goal row is locked first (for no key update, which does not block the foreign key checks of other
-- inserts), so when two members submit at the same moment the second one counts the first one's row.
-- ---------------------------------------------------------------------------

create or replace function public.daily_results_feed()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  goal      public.group_goals;
  keys      jsonb;
  done      int;
  announced int;
begin
  if not new.met or (tg_op = 'UPDATE' and old.met) then
    return null;
  end if;

  select * into goal from public.group_goals g where g.id = new.goal_id for no key update;
  if not found or goal.status = 'ended' then
    return null;
  end if;

  keys := jsonb_build_object('goalId', goal.id, 'templateId', goal.template_id);

  insert into public.feed_events (group_id, type, actor_id, payload)
  values (goal.group_id, 'goal_met', case when new.show_name then new.user_id end,
          keys || jsonb_build_object('day', new.day));

  if goal.status <> 'active' then
    return null;
  end if;

  done := public.goal_days_done(goal);
  if done is null then
    return null;
  end if;

  select coalesce(max((e.payload ->> 'daysDone')::int), 0) into announced
  from public.feed_events e
  where e.group_id = goal.group_id
    and e.type = 'group_progress'
    and e.payload ->> 'goalId' = goal.id::text;

  if done > announced then
    insert into public.feed_events (group_id, type, payload)
    values (goal.group_id, 'group_progress',
            keys || jsonb_build_object('daysDone', done, 'daysNeeded', goal.required_days));
  end if;

  if done >= goal.required_days then
    update public.group_goals g set status = 'succeeded' where g.id = goal.id;
    insert into public.feed_events (group_id, type, payload)
    values (goal.group_id, 'goal_completed',
            keys || jsonb_build_object('daysDone', done, 'daysNeeded', goal.required_days));
  end if;

  return null;
end;
$$;

revoke execute on function public.daily_results_feed() from public, anon, authenticated;

create trigger daily_results_feed
  after insert or update on public.daily_results
  for each row execute function public.daily_results_feed();

-- ---------------------------------------------------------------------------
-- Weekly gains. Weeks start on Monday (as in the engine). half_hours is the caller's rounded gain from
-- ForgivingProgress.weeklyGain (0 for a week with more time); a week has 336 half-hours.
-- Rows are never readable one by one: only sums of current members leave the database.
-- ---------------------------------------------------------------------------

-- submit_weekly_gain(group_id, week_start, half_hours): upserts the caller's own row.
create or replace function public.submit_weekly_gain(group_id uuid, week_start date, half_hours int)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid uuid := (select auth.uid());
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if not exists (
    select 1 from public.group_members m where m.group_id = submit_weekly_gain.group_id and m.user_id = uid
  ) then
    raise exception 'not_member' using errcode = 'P0001';
  end if;
  if submit_weekly_gain.week_start is null or extract(isodow from submit_weekly_gain.week_start) <> 1 then
    raise exception 'invalid_week' using errcode = 'P0001';
  end if;
  if submit_weekly_gain.half_hours is null or submit_weekly_gain.half_hours not between 0 and 336 then
    raise exception 'invalid_half_hours' using errcode = 'P0001';
  end if;

  insert into public.weekly_gains (group_id, user_id, week_start, half_hours)
  values (submit_weekly_gain.group_id, uid, submit_weekly_gain.week_start, submit_weekly_gain.half_hours)
  on conflict on constraint weekly_gains_pkey do update set half_hours = excluded.half_hours;
end;
$$;

-- group_weekly_gain(group_id, week_start) -> int | null: the current members' summed half-hours, or null
-- when the group has fewer than recap.minMembers members.
create or replace function public.group_weekly_gain(group_id uuid, week_start date)
returns int
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  uid uuid := (select auth.uid());
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if not exists (
    select 1 from public.group_members m where m.group_id = group_weekly_gain.group_id and m.user_id = uid
  ) then
    raise exception 'not_member' using errcode = 'P0001';
  end if;
  if group_weekly_gain.week_start is null or extract(isodow from group_weekly_gain.week_start) <> 1 then
    raise exception 'invalid_week' using errcode = 'P0001';
  end if;

  if (select count(*) from public.group_members m where m.group_id = group_weekly_gain.group_id)
     < public.config_int('recap.minMembers', 3) then
    return null;
  end if;

  return (
    select coalesce(sum(w.half_hours), 0)::int
    from public.weekly_gains w
    join public.group_members m on m.group_id = w.group_id and m.user_id = w.user_id
    where w.group_id = group_weekly_gain.group_id and w.week_start = group_weekly_gain.week_start);
end;
$$;

-- post_weekly_recap(group_id, week_start) -> boolean: writes weekly_recap {weekStart, hoursGained} once per
-- group and week. It waits until at least recap.minMembers current members have submitted that week (so the
-- first phone to call cannot post its own gain as the group's), and returns false until then. Returns true
-- when the recap exists, whether this call wrote it or an earlier one did. The group row is locked, so two
-- phones calling at once write one recap.
create or replace function public.post_weekly_recap(group_id uuid, week_start date)
returns boolean
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid        uuid := (select auth.uid());
  submitters int;
  total      int;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  perform 1 from public.groups g where g.id = post_weekly_recap.group_id for no key update;

  if not exists (
    select 1 from public.group_members m where m.group_id = post_weekly_recap.group_id and m.user_id = uid
  ) then
    raise exception 'not_member' using errcode = 'P0001';
  end if;
  if post_weekly_recap.week_start is null or extract(isodow from post_weekly_recap.week_start) <> 1 then
    raise exception 'invalid_week' using errcode = 'P0001';
  end if;

  if exists (
    select 1 from public.feed_events e
    where e.group_id = post_weekly_recap.group_id
      and e.type = 'weekly_recap'
      and e.payload ->> 'weekStart' = post_weekly_recap.week_start::text
  ) then
    return true;
  end if;

  select count(*), coalesce(sum(w.half_hours), 0) into submitters, total
  from public.weekly_gains w
  join public.group_members m on m.group_id = w.group_id and m.user_id = w.user_id
  where w.group_id = post_weekly_recap.group_id and w.week_start = post_weekly_recap.week_start;

  if submitters < public.config_int('recap.minMembers', 3) then
    return false;
  end if;

  insert into public.feed_events (group_id, type, payload)
  values (post_weekly_recap.group_id, 'weekly_recap',
          jsonb_build_object('weekStart', post_weekly_recap.week_start, 'hoursGained', round(total / 2.0, 1)));

  return true;
end;
$$;

-- Supabase grants execute on new functions to anon and authenticated by default: take it back from anon,
-- keep it for authenticated (anonymous sign-ins get this role).
revoke execute on function public.start_goal(uuid, text, jsonb, int, int)  from public, anon;
revoke execute on function public.submit_weekly_gain(uuid, date, int)      from public, anon;
revoke execute on function public.group_weekly_gain(uuid, date)            from public, anon;
revoke execute on function public.post_weekly_recap(uuid, date)            from public, anon;
grant  execute on function public.start_goal(uuid, text, jsonb, int, int)  to authenticated;
grant  execute on function public.submit_weekly_gain(uuid, date, int)      to authenticated;
grant  execute on function public.group_weekly_gain(uuid, date)            to authenticated;
grant  execute on function public.post_weekly_recap(uuid, date)            to authenticated;
