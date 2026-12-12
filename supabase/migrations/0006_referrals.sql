-- 0006_referrals.sql: referrals replace gift codes; Plus plans change (#100, ADR 0007).
-- Contracts: docs/architecture.md (Free period, Plus and referrals; API contracts). 0005 is applied on the shared
-- project and is never edited: this file drops what 0005 made for gifts and adds what referrals need.
-- Each person has one referral code to share. A friend enters a code once, in onboarding (use_referral_code). When the
-- friend's mandarin is ripe the friend's app reports it (report_referral_qualified) and the inviter earns
-- referral.bonusDays. The server trusts the app for that report, because good days never leave the phone (ADR 0004,
-- 0007): the worst abuse is one free week per fake friend, and no money is involved.
-- Clients never write referral_codes, referrals or plus_entitlements directly; these security definer RPCs do. Each RPC
-- acts on the caller, taken from auth.uid().
-- Privacy (ADR 0004, 0007): the server learns your Plus end date and how you got it, your referral code, who invited
-- whom, and that an invited friend qualified (and when). Never good days, minutes or apps. An inviter sees only how many
-- friends joined and qualified, never who.
-- Tunables come from app_config (ADR 0005): referral.bonusDays (7), plus.days (30), plus.yearlyDays (365).
-- Errors are raised with SQLSTATE P0001 and a stable code as the message: not_authenticated, invalid_plan,
-- invalid_code, own_code, already_invited.
-- Needs 0003 (new_invite_code), 0004 (config_int) and 0005 (plus_entitlements, my_plus).

-- ---------------------------------------------------------------------------
-- Gifts out. The RPCs go first (they use the table). plus_entitlements and my_plus() stay: a row whose source is
-- 'gift' is still valid Plus.
-- ---------------------------------------------------------------------------

drop function if exists public.create_gift_code(text);
drop function if exists public.redeem_gift_code(text);
drop function if exists public.my_gift_codes();
drop table if exists public.gift_codes;

-- The gift keys are not read any more.
delete from public.app_config where key in ('gift.weekDays', 'gift.monthDays');

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

-- One code per person, created the first time they ask for it.
create table public.referral_codes (
  user_id    uuid primary key references auth.users (id) on delete cascade,
  code       text not null unique,
  created_at timestamptz not null default now()
);

-- One row per invited person: who invited them, and when (if ever) their mandarin was reported ripe. `bonus_days` is
-- frozen when the friend qualifies, so a later change of referral.bonusDays does not change weeks already earned.
create table public.referrals (
  invitee_id   uuid primary key references auth.users (id) on delete cascade,
  inviter_id   uuid not null references auth.users (id) on delete cascade,
  joined_at    timestamptz not null default now(),
  qualified_at timestamptz,
  bonus_days   int check (bonus_days >= 0),
  constraint referrals_not_self check (invitee_id <> inviter_id),
  constraint referrals_qualified_has_days check ((qualified_at is null) = (bonus_days is null))
);
create index referrals_inviter_id_idx on public.referrals (inviter_id);

-- ---------------------------------------------------------------------------
-- Row level security and grants. Nobody reads or writes these tables directly: the app gets counts through
-- my_access() and its own code through my_referral_code(), so it can never see who was invited.
-- ---------------------------------------------------------------------------

alter table public.referral_codes enable row level security;
alter table public.referrals      enable row level security;

-- Start from nothing, so a project that still has Supabase's old default grants on new tables ends up the same.
revoke all on public.referral_codes, public.referrals from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- my_access() -> one row (plus_until, source, invited, qualified, bonus_days)
-- The caller's Plus row (nulls for a person who never had Plus), how many people used their code, how many of those
-- qualified, and the sum of the bonus_days stored on the qualified ones. Never who.
-- ---------------------------------------------------------------------------

create or replace function public.my_access()
returns table (plus_until timestamptz, source text, invited bigint, qualified bigint, bonus_days bigint)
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
    select e.plus_until,
           e.source,
           (select count(*) from public.referrals r where r.inviter_id = uid),
           (select count(*) from public.referrals r where r.inviter_id = uid and r.qualified_at is not null),
           (select coalesce(sum(r.bonus_days), 0) from public.referrals r where r.inviter_id = uid)
    -- A person with no Plus row still gets one row, with null plus_until and source.
    from (select 1) one
    left join public.plus_entitlements e on e.user_id = uid;
end;
$$;

-- ---------------------------------------------------------------------------
-- my_referral_code() -> code
-- Creates the caller's code the first time (invite-code alphabet and length) and returns the same one after that.
-- ---------------------------------------------------------------------------

create or replace function public.my_referral_code()
returns text
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid      uuid := (select auth.uid());
  mine     text;
  attempts int := 0;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  select c.code into mine from public.referral_codes c where c.user_id = uid;

  if mine is null then
    loop
      begin
        insert into public.referral_codes (user_id, code)
        values (uid, public.new_invite_code())
        returning code into mine;
        exit;
      exception when unique_violation then
        -- Either a parallel call from the same person made the code a moment ago (return that one), or the random
        -- code clashed with another person's (very unlikely: try a fresh code a few times).
        select c.code into mine from public.referral_codes c where c.user_id = uid;
        exit when mine is not null;
        attempts := attempts + 1;
        if attempts >= 10 then
          raise;
        end if;
      end;
    end loop;
  end if;

  return mine;
end;
$$;

-- ---------------------------------------------------------------------------
-- use_referral_code(code) -> void
-- Sets the caller's inviter, once. Codes are matched case-insensitively and ignore any whitespace (a pasted code often
-- ends in a newline). Checked in this order: already invited (already_invited, whatever the second code is), unknown
-- (invalid_code), yours (own_code). Two parallel calls cannot both win: the primary key on referrals.invitee_id makes
-- the second one raise already_invited.
-- ---------------------------------------------------------------------------

create or replace function public.use_referral_code(code text)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  uid     uuid := (select auth.uid());
  inviter uuid;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;

  if exists (select 1 from public.referrals r where r.invitee_id = uid) then
    raise exception 'already_invited' using errcode = 'P0001';
  end if;

  select c.user_id into inviter
  from public.referral_codes c
  where c.code = upper(regexp_replace(use_referral_code.code, '\s', '', 'g'));

  if inviter is null then
    raise exception 'invalid_code' using errcode = 'P0001';
  end if;
  if inviter = uid then
    raise exception 'own_code' using errcode = 'P0001';
  end if;

  begin
    insert into public.referrals (invitee_id, inviter_id) values (uid, inviter);
  exception when unique_violation then
    raise exception 'already_invited' using errcode = 'P0001';
  end;
end;
$$;

-- ---------------------------------------------------------------------------
-- report_referral_qualified() -> void
-- The caller says their own mandarin is ripe. For the caller's referrals row it sets qualified_at = now() and
-- bonus_days = referral.bonusDays, once. A second call, or a caller nobody invited, does nothing and raises nothing.
-- ---------------------------------------------------------------------------

create or replace function public.report_referral_qualified()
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

  update public.referrals r
  set qualified_at = now(),
      bonus_days   = greatest(public.config_int('referral.bonusDays', 7), 0)
  where r.invitee_id = uid and r.qualified_at is null;
end;
$$;

-- ---------------------------------------------------------------------------
-- demo_subscribe(plan_id) -> plus_until   (recreated: 0005 accepted 'plus' and 'organisation')
-- NO PAYMENT. plan_id is 'monthly' (plus.days, 30), 'yearly' or 'organisation' (plus.yearlyDays, 365). In the demo
-- organisation gives only the caller Plus (seats are not built). Adds the days to greatest(now(), plus_until), so
-- subscribing twice stacks and an expired Plus restarts from now. 'plus' is no longer accepted: invalid_plan.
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
  plan_days int;
  new_until timestamptz;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = 'P0001';
  end if;
  if demo_subscribe.plan_id is null or demo_subscribe.plan_id not in ('monthly', 'yearly', 'organisation') then
    raise exception 'invalid_plan' using errcode = 'P0001';
  end if;

  plan_days := case demo_subscribe.plan_id
    when 'monthly' then public.config_int('plus.days', 30)
    else public.config_int('plus.yearlyDays', 365)
  end;

  insert into public.plus_entitlements (user_id, plus_until, source)
  values (uid, now() + make_interval(days => plan_days), 'demo')
  on conflict (user_id) do update
    set plus_until = greatest(now(), public.plus_entitlements.plus_until) + make_interval(days => plan_days),
        source     = 'demo',
        updated_at = now()
  returning plus_until into new_until;

  return new_until;
end;
$$;

-- Supabase grants execute on new functions to anon and authenticated by default: take it back from anon, keep it
-- for authenticated (anonymous sign-ins get this role). demo_subscribe(text) keeps the grants it got in 0005.
revoke execute on function public.my_access()                      from public, anon;
revoke execute on function public.my_referral_code()               from public, anon;
revoke execute on function public.use_referral_code(text)          from public, anon;
revoke execute on function public.report_referral_qualified()      from public, anon;
revoke execute on function public.demo_subscribe(text)            from public, anon;
grant  execute on function public.my_access()                      to authenticated;
grant  execute on function public.my_referral_code()               to authenticated;
grant  execute on function public.use_referral_code(text)          to authenticated;
grant  execute on function public.report_referral_qualified()      to authenticated;
grant  execute on function public.demo_subscribe(text)            to authenticated;
