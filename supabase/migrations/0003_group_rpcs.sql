-- 0003_group_rpcs.sql: create, join and leave groups (#18).
-- Contracts: docs/architecture.md (API contracts). Clients never write groups, group_members or
-- feed_events directly (0001_init.sql, 0002_grants.sql); these security definer RPCs do.
-- Each one acts only on the caller, taken from auth.uid(), never from a parameter.
-- The member cap is app_config.group.maxMembers (ADR 0005): changing that row changes the cap.
-- Errors are raised with SQLSTATE P0001 and a stable code as the message, which PostgREST returns
-- to the app: not_authenticated, invalid_name, invalid_emoji, invalid_code, group_full.

-- ---------------------------------------------------------------------------
-- Invite codes: 6 characters with no look-alikes (no 0/O, 1/I/L), so a code read aloud or typed
-- from a screenshot works. 31^6 is about 887 million codes. The bytes come from gen_random_uuid()
-- (built in, cryptographically strong; bytes 0..5 of a v4 UUID are all random). Only the RPCs
-- below call it.
-- ---------------------------------------------------------------------------

create or replace function public.new_invite_code()
returns text
language sql
volatile
set search_path = ''
as $$
  select string_agg(substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', get_byte(r.b, i) % 31 + 1, 1), '' order by i)
  from (select uuid_send(gen_random_uuid()) as b) r,
       generate_series(0, 5) as i;
$$;

revoke execute on function public.new_invite_code() from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- create_group(name, emoji) -> groups row
-- Creates the group, adds the caller as its first member and writes a member_joined event.
-- ---------------------------------------------------------------------------

create or replace function public.create_group(name text, emoji text default null)
returns public.groups
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid        uuid := (select auth.uid());
  -- \s also strips tabs and newlines, which btrim() alone would keep.
  clean_name text := regexp_replace(create_group.name, '^\s+|\s+$', '', 'g');
  clean_emoj text := nullif(regexp_replace(create_group.emoji, '^\s+|\s+$', '', 'g'), '');
  g          public.groups;
  attempts   int := 0;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if clean_name is null or char_length(clean_name) not between 1 and 40 then
    raise exception 'invalid_name' using errcode = 'P0001';
  end if;
  if char_length(clean_emoj) > 16 then
    raise exception 'invalid_emoji' using errcode = 'P0001';
  end if;

  -- A clash with an existing code is very unlikely; try a fresh code a few times.
  loop
    begin
      insert into public.groups (name, emoji, invite_code, created_by)
      values (clean_name, clean_emoj, public.new_invite_code(), uid)
      returning * into g;
      exit;
    exception when unique_violation then
      attempts := attempts + 1;
      if attempts >= 10 then
        raise;
      end if;
    end;
  end loop;

  insert into public.group_members (group_id, user_id) values (g.id, uid);
  insert into public.feed_events (group_id, type, actor_id) values (g.id, 'member_joined', uid);

  return g;
end;
$$;

-- ---------------------------------------------------------------------------
-- join_group(code) -> group id
-- Codes are matched case-insensitively and ignore any whitespace (a pasted code often ends in a
-- newline). Joining a group you are already in returns its id and changes nothing (even when it is
-- full). The group row is locked
-- first (for no key update, which still lets other members insert feed rows meanwhile), so two
-- people joining at once cannot push it over the cap.
-- ---------------------------------------------------------------------------

create or replace function public.join_group(code text)
returns uuid
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid          uuid := (select auth.uid());
  gid          uuid;
  max_members  int;
  member_count int;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  select g.id into gid
  from public.groups g
  where g.invite_code = upper(regexp_replace(join_group.code, '\s', '', 'g'))
  for no key update;

  if gid is null then
    raise exception 'invalid_code' using errcode = 'P0001';
  end if;

  if exists (select 1 from public.group_members m where m.group_id = gid and m.user_id = uid) then
    return gid;
  end if;

  -- Fallback 6 matches seed.sql and assets/config/defaults.json, for a project without the seed.
  max_members := coalesce(
    (select floor((c.value #>> '{}')::numeric)::int from public.app_config c where c.key = 'group.maxMembers'),
    6);
  select count(*) into member_count from public.group_members m where m.group_id = gid;

  if member_count >= max_members then
    raise exception 'group_full' using errcode = 'P0001';
  end if;

  insert into public.group_members (group_id, user_id) values (gid, uid);
  insert into public.feed_events (group_id, type, actor_id) values (gid, 'member_joined', uid);

  return gid;
end;
$$;

-- ---------------------------------------------------------------------------
-- leave_group(group_id)
-- Removes the caller. When nobody is left the group is deleted (cascading to its goals and feed),
-- so its invite code stops working. Leaving a group you are not in does nothing. No feed event.
-- ---------------------------------------------------------------------------

create or replace function public.leave_group(group_id uuid)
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

  -- Same lock as join_group, so a join and the last leave cannot interleave.
  perform 1 from public.groups g where g.id = leave_group.group_id for no key update;

  delete from public.group_members m
  where m.group_id = leave_group.group_id and m.user_id = uid;

  if not found then
    return;
  end if;

  if not exists (select 1 from public.group_members m where m.group_id = leave_group.group_id) then
    delete from public.groups g where g.id = leave_group.group_id;
  end if;
end;
$$;

-- Supabase grants execute on new functions to anon and authenticated by default: take it back from
-- anon, keep it for authenticated (anonymous sign-ins get this role).
revoke execute on function public.create_group(text, text) from public, anon;
revoke execute on function public.join_group(text)         from public, anon;
revoke execute on function public.leave_group(uuid)        from public, anon;
grant  execute on function public.create_group(text, text) to authenticated;
grant  execute on function public.join_group(text)         to authenticated;
grant  execute on function public.leave_group(uuid)        to authenticated;
