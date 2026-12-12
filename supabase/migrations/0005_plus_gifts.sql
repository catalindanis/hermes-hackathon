-- 0005_plus_gifts.sql: "has Plus" entitlements and gift codes (#77, ADR 0006).
-- Contracts: docs/architecture.md (Grow, harvest, gift; API contracts). Only new tables and functions: nothing that
-- exists is altered.
-- There is no payment. A person gets Plus from the demo button (demo_subscribe) or from a friend's gift code
-- (redeem_gift_code). Clients never write plus_entitlements or gift_codes directly; these security definer RPCs do, so
-- one server row is the only source of truth for "has Plus". Each RPC acts on the caller, taken from auth.uid().
-- Privacy (ADR 0004, 0006): the server learns your Plus end date and how you got it, which gift kinds you created
-- (so that you reached that stage; never good days, minutes or apps) and who redeemed whose code. The creator of a
-- code can see that it was redeemed but never by whom.
-- Tunables come from app_config (ADR 0005): gift.weekDays (7), gift.monthDays (30), plus.days (30).
-- Errors are raised with SQLSTATE P0001 and a stable code as the message: not_authenticated, invalid_plan,
-- invalid_kind, invalid_code, own_code, already_redeemed.
-- Needs 0003 (new_invite_code) and 0004 (config_int).

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

-- One row per person: until when they have Plus, and how they got it the last time.
create table public.plus_entitlements (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  plus_until timestamptz not null,
  source     text not null check (source in ('demo', 'gift')),
  updated_at timestamptz not null default now()
);

-- One code per person and kind. `days` is frozen when the code is created, so a later config change does not
-- change a code that was already shared.
create table public.gift_codes (
  code        text primary key,
  kind        text not null check (kind in ('week', 'month')),
  days        int  not null check (days > 0),
  created_by  uuid not null references auth.users (id) on delete cascade,
  created_at  timestamptz not null default now(),
  -- null when the redeemer's account was deleted: redeemed_at, not redeemed_by, says that a code was used.
  redeemed_by uuid references auth.users (id) on delete set null,
  redeemed_at timestamptz,
  constraint gift_codes_created_by_kind_key unique (created_by, kind)
);
create index gift_codes_redeemed_by_idx on public.gift_codes (redeemed_by);

-- ---------------------------------------------------------------------------
-- Row level security and grants (new Supabase projects grant the API roles nothing by default).
-- plus_entitlements: you read your own row. gift_codes: the creator reads their own codes, but the column grant leaves
-- out created_by and redeemed_by, so not even the creator can read who redeemed a code. Nobody writes either table.
-- ---------------------------------------------------------------------------

alter table public.plus_entitlements enable row level security;
alter table public.gift_codes        enable row level security;

create policy plus_entitlements_select_own on public.plus_entitlements
  for select to authenticated
  using (user_id = (select auth.uid()));

create policy gift_codes_select_creator on public.gift_codes
  for select to authenticated
  using (created_by = (select auth.uid()));

-- Start from nothing, so a project that still has Supabase's old default grants on new tables ends up the same.
revoke all on public.plus_entitlements, public.gift_codes from public, anon, authenticated;

grant select on public.plus_entitlements to authenticated;
grant select (code, kind, days, created_at, redeemed_at) on public.gift_codes to authenticated;

-- ---------------------------------------------------------------------------
-- my_plus() -> (plus_until, source), no row for a person who never had Plus
-- ---------------------------------------------------------------------------

create or replace function public.my_plus()
returns table (plus_until timestamptz, source text)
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

  return query
    select e.plus_until, e.source
    from public.plus_entitlements e
    where e.user_id = uid;
end;
$$;

-- ---------------------------------------------------------------------------
-- demo_subscribe(plan_id) -> plus_until
-- NO PAYMENT. plan_id is 'plus' or 'organisation'; in the demo both give the caller Plus (organisation seats are not
-- built). Adds plus.days to greatest(now(), plus_until), so subscribing twice stacks and an expired Plus restarts
-- from now.
-- ---------------------------------------------------------------------------

create or replace function public.demo_subscribe(plan_id text)
returns timestamptz
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid       uuid := (select auth.uid());
  new_until timestamptz;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if demo_subscribe.plan_id is null or demo_subscribe.plan_id not in ('plus', 'organisation') then
    raise exception 'invalid_plan' using errcode = 'P0001';
  end if;

  insert into public.plus_entitlements (user_id, plus_until, source)
  values (uid, now() + make_interval(days => public.config_int('plus.days', 30)), 'demo')
  on conflict (user_id) do update
    set plus_until = greatest(now(), public.plus_entitlements.plus_until)
                     + make_interval(days => public.config_int('plus.days', 30)),
        source     = 'demo',
        updated_at = now()
  returning plus_until into new_until;

  return new_until;
end;
$$;

-- ---------------------------------------------------------------------------
-- create_gift_code(kind) -> {code, kind, days}
-- kind is 'week' or 'month'. One code per person and kind: a second call returns the same code. The code uses the
-- invite-code alphabet and length. The unlock (the mandarin's stage) is decided on the phone, because good days
-- never leave it (ADR 0006): the server only limits abuse to one code per kind per account.
-- ---------------------------------------------------------------------------

create or replace function public.create_gift_code(kind text)
returns jsonb
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid       uuid := (select auth.uid());
  gift_days int;
  g         public.gift_codes;
  attempts  int := 0;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if create_gift_code.kind is null or create_gift_code.kind not in ('week', 'month') then
    raise exception 'invalid_kind' using errcode = 'P0001';
  end if;

  select * into g
  from public.gift_codes c
  where c.created_by = uid and c.kind = create_gift_code.kind;

  if not found then
    gift_days := case create_gift_code.kind
      when 'week' then public.config_int('gift.weekDays', 7)
      else public.config_int('gift.monthDays', 30)
    end;

    loop
      begin
        insert into public.gift_codes (code, kind, days, created_by)
        values (public.new_invite_code(), create_gift_code.kind, gift_days, uid)
        returning * into g;
        exit;
      exception when unique_violation then
        -- Either a parallel call from the same person made this kind a moment ago (return that code), or the
        -- random code clashed with another one (very unlikely: try a fresh code a few times).
        select * into g
        from public.gift_codes c
        where c.created_by = uid and c.kind = create_gift_code.kind;
        exit when found;
        attempts := attempts + 1;
        if attempts >= 10 then
          raise;
        end if;
      end;
    end loop;
  end if;

  return jsonb_build_object('code', g.code, 'kind', g.kind, 'days', g.days);
end;
$$;

-- ---------------------------------------------------------------------------
-- redeem_gift_code(code) -> plus_until
-- Codes are matched case-insensitively and ignore any whitespace (a pasted code often ends in a newline). The row is
-- locked (for update) first, so two people redeeming the same code at once cannot both get it: a code works once.
-- Checked in this order: unknown (invalid_code), yours (own_code), used (already_redeemed). Plus is extended from
-- greatest(now(), plus_until) by the code's days, and the source becomes 'gift'.
-- ---------------------------------------------------------------------------

create or replace function public.redeem_gift_code(code text)
returns timestamptz
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid       uuid := (select auth.uid());
  g         public.gift_codes;
  new_until timestamptz;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  select * into g
  from public.gift_codes c
  where c.code = upper(regexp_replace(redeem_gift_code.code, '\s', '', 'g'))
  for update;

  if not found then
    raise exception 'invalid_code' using errcode = 'P0001';
  end if;
  if g.created_by = uid then
    raise exception 'own_code' using errcode = 'P0001';
  end if;
  if g.redeemed_at is not null then
    raise exception 'already_redeemed' using errcode = 'P0001';
  end if;

  update public.gift_codes c
  set redeemed_by = uid, redeemed_at = now()
  where c.code = g.code;

  insert into public.plus_entitlements (user_id, plus_until, source)
  values (uid, now() + make_interval(days => g.days), 'gift')
  on conflict (user_id) do update
    set plus_until = greatest(now(), public.plus_entitlements.plus_until) + make_interval(days => g.days),
        source     = 'gift',
        updated_at = now()
  returning plus_until into new_until;

  return new_until;
end;
$$;

-- ---------------------------------------------------------------------------
-- my_gift_codes() -> (code, kind, days, redeemed)
-- The caller's own codes, oldest first. `redeemed` is true or false: who redeemed a code is never returned.
-- ---------------------------------------------------------------------------

create or replace function public.my_gift_codes()
returns table (code text, kind text, days int, redeemed boolean)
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

  return query
    select c.code, c.kind, c.days, c.redeemed_at is not null
    from public.gift_codes c
    where c.created_by = uid
    order by c.created_at, c.kind;
end;
$$;

-- Supabase grants execute on new functions to anon and authenticated by default: take it back from anon, keep it
-- for authenticated (anonymous sign-ins get this role).
revoke execute on function public.my_plus()                   from public, anon;
revoke execute on function public.demo_subscribe(text)        from public, anon;
revoke execute on function public.create_gift_code(text)      from public, anon;
revoke execute on function public.redeem_gift_code(text)      from public, anon;
revoke execute on function public.my_gift_codes()             from public, anon;
grant  execute on function public.my_plus()                   to authenticated;
grant  execute on function public.demo_subscribe(text)        to authenticated;
grant  execute on function public.create_gift_code(text)      to authenticated;
grant  execute on function public.redeem_gift_code(text)      to authenticated;
grant  execute on function public.my_gift_codes()             to authenticated;
