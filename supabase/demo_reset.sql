-- demo_reset.sql: puts the "Night Owls" curfew goal at day 5 of 7, with 4 of 5 good days, for a demo (#31).
-- A phone can't send past days (a goal starts today and results are only accepted inside its window), so this
-- runs as the owner: paste the whole file into the Supabase SQL editor, set the invite code below and press Run.
-- Needs 0001..0006 and seed.sql applied, and every phone already joined to the group.
--
-- Safe to run before every rehearsal. In that one group it deletes the curfew goals, their results and their
-- feed lines, then starts a fresh goal 4 days in the past and marks those days met for every member. Today is
-- left open: "Evaluate today now" on each phone completes the goal live. The feed lines come from the same
-- trigger the phones use. It refuses a group that isn't named Night Owls.
--
-- It also resets demo step 6 for the demo users: the group's members and everyone who used a member's invite
-- code (the fresh install of step 6 is not in the group). It deletes their referrals, invite codes and Plus, so
-- a member's next code is a new one. A phone keeps its own copy: close and open the app on each demo phone after
-- running this, and wipe the app's data on the install that entered a code.

drop table if exists demo_reset_target;
create temp table demo_reset_target (code text not null);
insert into demo_reset_target values ('PASTE_INVITE_CODE');

do $$
declare
  curfew constant text := 'no_phone_after_11pm';
  g      public.groups;
  tpl    public.goal_templates;
  goal   public.group_goals;
  member record;
  demo_users uuid[];
begin
  select * into g from public.groups
  where invite_code = (select upper(regexp_replace(t.code, '\s', '', 'g')) from demo_reset_target t);
  if not found then
    raise exception 'No group has that invite code. Set it at the top of this file.';
  end if;
  if lower(g.name) <> 'night owls' then
    raise exception 'Refusing to reset "%": only a group named Night Owls', g.name;
  end if;
  select * into tpl from public.goal_templates where id = curfew;
  if not found then
    raise exception 'The % template is missing: run seed.sql first', curfew;
  end if;

  select array_agg(u.id) into demo_users from (
    select m.user_id as id from public.group_members m where m.group_id = g.id
    union
    select r.invitee_id from public.referrals r
    join public.group_members m on m.user_id = r.inviter_id
    where m.group_id = g.id
  ) u;
  delete from public.referrals r where r.inviter_id = any (demo_users) or r.invitee_id = any (demo_users);
  delete from public.referral_codes c where c.user_id = any (demo_users);
  delete from public.plus_entitlements p where p.user_id = any (demo_users);

  delete from public.feed_events e
  where e.group_id = g.id
    and e.payload ->> 'goalId' in (
      select gg.id::text from public.group_goals gg where gg.group_id = g.id and gg.template_id = curfew);
  delete from public.group_goals gg where gg.group_id = g.id and gg.template_id = curfew;

  -- A day only counts for members who had joined by then.
  update public.group_members m set joined_at = least(m.joined_at, now() - interval '5 days')
  where m.group_id = g.id;

  insert into public.group_goals
    (group_id, template_id, params, start_date, duration_days, required_days, success_rule)
  values (g.id, tpl.id, tpl.params, current_date - 4, 7, 5, tpl.success_rule)
  returning * into goal;

  insert into public.feed_events (group_id, type, actor_id, payload)
  values (g.id, 'goal_started', g.created_by,
          jsonb_build_object('goalId', goal.id, 'templateId', goal.template_id,
                             'durationDays', goal.duration_days, 'daysNeeded', goal.required_days));

  -- One statement per member and day, so the progress line follows the last member's result.
  for n in 0..3 loop
    for member in
      select m.user_id from public.group_members m where m.group_id = g.id order by m.joined_at, m.user_id
    loop
      insert into public.daily_results (goal_id, user_id, day, met)
      values (goal.id, member.user_id, goal.start_date + n, true);
    end loop;
  end loop;
end;
$$;

-- What the phones now show: the newest feed line first.
select e.type, coalesce(p.display_name, '-') as who, e.payload - 'goalId' as payload
from public.feed_events e
join public.groups g on g.id = e.group_id
left join public.profiles p on p.id = e.actor_id
where g.invite_code = (select upper(regexp_replace(t.code, '\s', '', 'g')) from demo_reset_target t)
order by e.id desc
limit 20;
