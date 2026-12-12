-- 0001_init.sql: Unscroll schema v1 (tables, RLS, Realtime publication).
-- Source of truth: docs/architecture.md (Remote data model, Privacy rules).
-- Privacy (ADR 0004): no minutes, package names or diagnosis are stored here. Only `met` booleans
-- and rounded half-hours, the latter readable only as a group sum through an RPC (#19).
-- Writes that must not be spoofed (groups, members, goals, feed, weekly gains) have no client
-- policies: security definer RPCs and triggers (#18, #19) do them.

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

create table public.profiles (
  id           uuid primary key references auth.users (id) on delete cascade,
  display_name text check (char_length(display_name) <= 40),
  created_at   timestamptz not null default now()
);

create table public.app_config (
  key   text primary key,
  value jsonb not null
);

create table public.groups (
  id          uuid primary key default gen_random_uuid(),
  name        text not null check (char_length(name) between 1 and 40),
  emoji       text,
  invite_code text not null unique,
  created_by  uuid references auth.users (id) on delete set null,
  created_at  timestamptz not null default now()
);

create table public.group_members (
  group_id  uuid not null references public.groups (id) on delete cascade,
  user_id   uuid not null references auth.users (id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (group_id, user_id)
);
create index group_members_user_id_idx on public.group_members (user_id);

create table public.goal_templates (
  id                    text primary key,
  metric_type           text not null,
  params                jsonb not null default '{}'::jsonb,
  title_key             text not null,
  default_duration_days int not null check (default_duration_days > 0),
  default_required_days int not null check (default_required_days between 1 and default_duration_days),
  success_rule          text not null default 'all_members_same_day',
  active                boolean not null default true
);

create table public.group_goals (
  id            uuid primary key default gen_random_uuid(),
  group_id      uuid not null references public.groups (id) on delete cascade,
  template_id   text not null references public.goal_templates (id),
  params        jsonb not null default '{}'::jsonb,
  start_date    date not null,
  duration_days int not null check (duration_days > 0),
  required_days int not null check (required_days between 1 and duration_days),
  success_rule  text not null,
  status        text not null default 'active' check (status in ('active', 'succeeded', 'ended'))
);
create index group_goals_group_id_idx on public.group_goals (group_id);

create table public.daily_results (
  goal_id   uuid not null references public.group_goals (id) on delete cascade,
  user_id   uuid not null references auth.users (id) on delete cascade,
  day       date not null,
  met       boolean not null,
  show_name boolean not null default true,
  primary key (goal_id, user_id, day)
);
create index daily_results_user_id_idx on public.daily_results (user_id);

create table public.weekly_gains (
  group_id   uuid not null references public.groups (id) on delete cascade,
  user_id    uuid not null references auth.users (id) on delete cascade,
  week_start date not null,
  half_hours int not null check (half_hours >= 0),
  primary key (group_id, user_id, week_start)
);

create table public.feed_events (
  id         bigserial primary key,
  group_id   uuid not null references public.groups (id) on delete cascade,
  type       text not null,
  actor_id   uuid references auth.users (id) on delete set null,
  payload    jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index feed_events_group_id_idx on public.feed_events (group_id, id desc);

create table public.reactions (
  event_id bigint not null references public.feed_events (id) on delete cascade,
  user_id  uuid not null references auth.users (id) on delete cascade,
  kind     text not null check (kind in ('clap', 'fire', 'strong')),
  primary key (event_id, user_id, kind)
);

create table public.encouragements (
  id           bigserial primary key,
  group_id     uuid not null references public.groups (id) on delete cascade,
  from_user    uuid not null default auth.uid() references auth.users (id) on delete cascade,
  to_user      uuid not null references auth.users (id) on delete cascade,
  template_key text not null check (template_key ~ '^[a-z0-9_]{1,40}$'), -- a string key, never free text
  created_at   timestamptz not null default now(),
  check (from_user <> to_user)
);
create index encouragements_to_user_idx on public.encouragements (to_user, created_at desc);

-- ---------------------------------------------------------------------------
-- Helper: is the caller a member of the group?
-- security definer so policies can call it without recursing into group_members' own RLS.
-- ---------------------------------------------------------------------------

create or replace function public.is_member(gid uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.group_members m
    where m.group_id = gid
      and m.user_id = (select auth.uid())
  );
$$;

revoke execute on function public.is_member(uuid) from public, anon;
grant execute on function public.is_member(uuid) to authenticated;

-- ---------------------------------------------------------------------------
-- Row level security: on for every table, policies only for `authenticated`
-- (anonymous sign-ins get this role). No policy = no access.
-- ---------------------------------------------------------------------------

alter table public.profiles       enable row level security;
alter table public.app_config     enable row level security;
alter table public.groups         enable row level security;
alter table public.group_members  enable row level security;
alter table public.goal_templates enable row level security;
alter table public.group_goals    enable row level security;
alter table public.daily_results  enable row level security;
alter table public.weekly_gains   enable row level security;
alter table public.feed_events    enable row level security;
alter table public.reactions      enable row level security;
alter table public.encouragements enable row level security;

-- profiles: you, and the people you share a group with (the feed shows names).
create policy profiles_select on public.profiles
  for select to authenticated
  using (
    id = (select auth.uid())
    or exists (
      select 1 from public.group_members m
      where m.user_id = profiles.id and public.is_member(m.group_id)
    )
  );
create policy profiles_insert_own on public.profiles
  for insert to authenticated
  with check (id = (select auth.uid()));
create policy profiles_update_own on public.profiles
  for update to authenticated
  using (id = (select auth.uid()))
  with check (id = (select auth.uid()));

-- app_config: read-only for clients.
create policy app_config_select on public.app_config
  for select to authenticated
  using (true);

-- groups, group_members: members only. Created and joined through RPCs (#18).
create policy groups_select_member on public.groups
  for select to authenticated
  using (public.is_member(id));

create policy group_members_select_member on public.group_members
  for select to authenticated
  using (public.is_member(group_id));

-- goal_templates: active ones only.
create policy goal_templates_select_active on public.goal_templates
  for select to authenticated
  using (active);

-- group_goals: members only. Started through an RPC (#19).
create policy group_goals_select_member on public.group_goals
  for select to authenticated
  using (public.is_member(group_id));

-- daily_results: only your own rows, only for goals of your groups and only for days inside the
-- goal's window (start_date .. start_date + duration_days - 1). Not readable by other members, so a missed day stays private; progress is shown via feed events.
create policy daily_results_select_own on public.daily_results
  for select to authenticated
  using (user_id = (select auth.uid()));
create policy daily_results_insert_own on public.daily_results
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.group_goals g
      where g.id = daily_results.goal_id
        and public.is_member(g.group_id)
        and daily_results.day between g.start_date and g.start_date + g.duration_days - 1
    )
  );
create policy daily_results_update_own on public.daily_results
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.group_goals g
      where g.id = daily_results.goal_id
        and public.is_member(g.group_id)
        and daily_results.day between g.start_date and g.start_date + g.duration_days - 1
    )
  );

-- weekly_gains: RLS on and deliberately no policies. Written and summed only through
-- security definer RPCs (#19), which return null under recap.minMembers.

-- feed_events: members read. Written only by triggers and RPCs (#18, #19).
create policy feed_events_select_member on public.feed_events
  for select to authenticated
  using (public.is_member(group_id));

-- reactions: members read; you add or remove only your own.
create policy reactions_select_member on public.reactions
  for select to authenticated
  using (
    exists (
      select 1 from public.feed_events e
      where e.id = reactions.event_id and public.is_member(e.group_id)
    )
  );
create policy reactions_insert_own on public.reactions
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.feed_events e
      where e.id = reactions.event_id and public.is_member(e.group_id)
    )
  );
create policy reactions_delete_own on public.reactions
  for delete to authenticated
  using (user_id = (select auth.uid()));

-- encouragements: sender and recipient read; you send only as yourself, to a member of your group.
create policy encouragements_select_party on public.encouragements
  for select to authenticated
  using (from_user = (select auth.uid()) or to_user = (select auth.uid()));
create policy encouragements_insert_own on public.encouragements
  for insert to authenticated
  with check (
    from_user = (select auth.uid())
    and public.is_member(group_id)
    and exists (
      select 1 from public.group_members m
      where m.group_id = encouragements.group_id and m.user_id = encouragements.to_user
    )
  );

-- ---------------------------------------------------------------------------
-- Realtime: publish feed_events, reactions, encouragements (RLS still applies to subscribers).
-- Guarded so it also runs on a plain Postgres without the supabase_realtime publication.
-- ---------------------------------------------------------------------------

do $$
declare
  t text;
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    foreach t in array array['feed_events', 'reactions', 'encouragements'] loop
      if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = t
      ) then
        execute format('alter publication supabase_realtime add table public.%I', t);
      end if;
    end loop;
  end if;
end;
$$;
