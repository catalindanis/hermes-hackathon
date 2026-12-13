# Supabase backend

Schema, row level security, triggers and RPCs for Clemio's groups, and for Plus and referrals (no payment). The data model and privacy rules
are in [docs/architecture.md](../docs/architecture.md#remote-supabase-postgres); the reasons are in
ADR [0003](../docs/decisions/0003-supabase-backend-no-fcm.md) and
[0004](../docs/decisions/0004-privacy-by-design-on-device-deterministic-models.md).

```
supabase/
├── migrations/NNNN_*.sql   # applied in order; never edit one that is merged, add a new file
├── seed.sql                # app_config values and goal templates (safe to re-run)
├── demo_reset.sql          # before a demo: "Night Owls" back to day 5 of 7, demo invites and Plus cleared
├── tests/rls_check.sql     # manual RLS check, cleans up after itself
├── tests/group_rpcs_check.sql  # manual check of the group RPCs (#18), cleans up after itself
├── tests/goals_feed_check.sql  # manual check of goals, the feed trigger and weekly gains (#19)
├── tests/referrals_check.sql   # manual check of referrals and Plus (#100), cleans up after itself
└── tests/goals_feed_scenario.sql  # 3 users x 7 days, prints the feed (#19)
```

## 1. Create the project

1. Create a free project at [supabase.com](https://supabase.com).
2. In **Project Settings → API**, copy the project URL and the `anon` public key into
   `local.properties` (or environment variables) as `SUPABASE_URL` and `SUPABASE_ANON_KEY`.
   See [`.env.example`](../.env.example). Never commit real values.

## 2. Apply the migrations and the seed

Either way works. Run the migrations in number order, then the seed.

**Dashboard (no install):** open **SQL Editor → New query**, paste the contents of each file in
`migrations/` in order (`0001_init.sql`, `0002_grants.sql`, `0003_group_rpcs.sql`, `0004_goals_feed.sql`, `0005_plus_gifts.sql`, `0006_referrals.sql`, …), press **Run**, then do the same with `seed.sql`.

**Supabase CLI:**

```sh
# from the repo root
supabase login
supabase init                    # only if supabase/config.toml doesn't exist yet; keeps migrations/
supabase link --project-ref <your-project-ref>
supabase db push                 # applies supabase/migrations/*
```

Then run `seed.sql` in the SQL editor.

`seed.sql` uses `on conflict … do update`, so you can run it again after you change a value.

## 3. Turn on Anonymous sign-ins

In **Authentication → Sign In / Providers**, turn on **Allow anonymous sign-ins** and save. The app calls
`auth.signInAnonymously()` and then upserts its row in `profiles`.

## 4. Check Realtime

The app listens for changes on `feed_events`, `reactions` and `encouragements`. `0001_init.sql`
already adds these three tables to the `supabase_realtime` publication. To check, open
**Database → Publications → supabase_realtime** (or **Table Editor → table → Realtime**) and make
sure the three tables are switched on. Switch them on there if they aren't. RLS still applies to
Realtime subscribers, so each phone only receives rows from its own groups.

## 5. Check RLS

Paste all of [`tests/rls_check.sql`](tests/rls_check.sql) into the SQL editor and run it. It creates
three test users and three groups, acts as one of the users, and shows one row per check with `PASS`
or `FAIL`. Every row should say `PASS`. It deletes its test data before the final result, and if
anything errors the editor rolls the whole run back, so nothing is left behind either way.

## 6. Check the group RPCs

Paste all of [`tests/group_rpcs_check.sql`](tests/group_rpcs_check.sql) into the SQL editor and run it. Five test
users create, join and leave groups, and the script lowers `group.maxMembers` to 3 and then raises it to 4 to show
the cap follows `app_config`. Every row should say `PASS`. It puts the cap back and deletes its test data.

## 7. Check goals, the feed and weekly gains

Paste all of [`tests/goals_feed_check.sql`](tests/goals_feed_check.sql) into the SQL editor and run it. Five test users
start goals, submit daily results and weekly gains; every row should say `PASS`. It adds a temporary
`each_member_n_days` template and deletes it with the rest of its test data.

To see the feed the phones get, run [`tests/goals_feed_scenario.sql`](tests/goals_feed_scenario.sql): Ana, Bogdan
and Cristi keep "No phone after 11 PM" for a week (two misses and one hidden name) and post a weekly recap. The
result is the group's feed in order, ending in `group_progress 5/5`, `goal_completed` and `weekly_recap 4.5`.

## 8. Check referrals and Plus

Paste all of [`tests/referrals_check.sql`](tests/referrals_check.sql) into the SQL editor and run it (needs `0006_referrals.sql`
and the seed). Five test users get codes, use each other's codes, qualify and subscribe in the demo; every row should say
`PASS`. The script lowers `referral.bonusDays` to 3 and raises `plus.yearlyDays` to 400 for one check each, puts them back and
deletes its test data. It covers: one inviter per account, never yourself, a second code (any code) raises `already_invited`,
a report counts once and keeps the days it was worth, the inviter sees only counts, the new tables cannot be read or
written by clients, and each demo plan's days.

## 9. Check the app's sign-in (one user, one profile)

Put `SUPABASE_URL` and `SUPABASE_ANON_KEY` in `local.properties` (or as environment variables) and run:

1. In **Authentication → Users** and in **Table Editor → profiles**, note the number of rows.
2. Uninstall the app if it's installed (`adb uninstall app.unscroll`), then `node scripts/gradle.mjs installDebug`
   and open it. On launch it signs in anonymously and creates its `profiles` row (empty `display_name`).
3. Refresh both pages: exactly **one** new anonymous user and **one** new `profiles` row whose `id` is that user's id.
4. Close the app completely and open it again. Neither count changes: the saved session is reused.

If nothing appears, check Logcat for `AppContainer`: it logs only the error kind (for example `AUTH` when anonymous
sign-ins are off, `NETWORK` without internet). Without a URL or key the app logs that it runs offline.

## Before a demo

The app's **Set up Night Owls** button (Settings → Demo) creates the group and its curfew goal, but a phone can't
send past days. Once every phone has joined, paste [`demo_reset.sql`](demo_reset.sql) into the SQL editor, set the
invite code at the top and run it: the goal is then at day 5 of 7 with 4 of 5 good days. Run it again before each
rehearsal. It deletes and recreates that group's curfew goal, its results and its feed lines, and refuses a group with
another name. It also deletes the referrals, invite codes and Plus of the demo users: the group's members and everyone
who used a member's code. Needs `0006_referrals.sql`. Close and open the app on each demo phone afterwards.

## What clients can do (v1)

Policies apply to the `authenticated` role, which anonymous users also get. `anon` gets nothing.
New Supabase projects don't grant table privileges to the API roles, so `0002_grants.sql` grants
`authenticated` exactly the operations listed below and nothing else. Without a grant a request fails
with "permission denied" before RLS runs.

| Table | Read | Write from the app |
|---|---|---|
| `profiles` | yourself and people in your groups | insert or update your own row |
| `app_config` | everyone signed in | none |
| `goal_templates` | active templates | none |
| `groups`, `group_members`, `group_goals`, `feed_events` | members of the group | none: RPCs and triggers write them |
| `daily_results` | **your own rows only**, so a missed day stays private | insert or update your own rows, for goals of your groups, on days inside the goal's window |
| `weekly_gains` | nobody (no grant, no policy) | none: RPCs write it and return only the group sum |
| `reactions` | members of the event's group | add or remove your own (plain insert, not a merge upsert: there is no UPDATE policy) |
| `encouragements` | sender and recipient | send as yourself to a member of your group |

`is_member(group_id)` is a `security definer` helper the policies use to check membership.

**Group RPCs** (`0003_group_rpcs.sql`), executable by `authenticated` only. Each acts on the caller (`auth.uid()`):

| RPC | Returns | Errors (message, SQLSTATE `P0001`) |
|---|---|---|
| `create_group(name, emoji)` | the `groups` row | `invalid_name` (blank or over 40 chars), `invalid_emoji` (over 16 chars) |
| `join_group(code)` | the group id | `invalid_code`, `group_full` (members ≥ `app_config.group.maxMembers`) |
| `leave_group(group_id)` | nothing | none; leaving a group you aren't in does nothing |

All three raise `not_authenticated` without a signed-in user. Creating and joining write a `member_joined` feed
event; joining a group you're already in returns its id and writes nothing. When the last member leaves, the group
is deleted and its code stops working.

**Goals, feed and weekly gains** (`0004_goals_feed.sql`), executable by `authenticated` only, members of the group only:

| RPC | Returns | Errors (message, SQLSTATE `P0001`) |
|---|---|---|
| `start_goal(group_id, template_id, params?, duration?, required?)` | the `group_goals` row; writes `goal_started` | `not_member`, `invalid_template`, `invalid_params` (only numeric template keys, whole numbers 1..1440), `invalid_duration` (not 1..56), `invalid_required`, `too_many_goals` (active goals ≥ `app_config.goals.maxActivePerGroup`; expired goals are ended first) |
| `submit_weekly_gain(group_id, week_start, half_hours)` | nothing (upserts your row) | `not_member`, `invalid_week` (not a Monday), `invalid_half_hours` (not 0..336) |
| `group_weekly_gain(group_id, week_start)` | the half-hours frozen in the week's `weekly_recap`, or null until it's posted | `not_member`, `invalid_week` |
| `post_weekly_recap(group_id, week_start)` | true once the week's `weekly_recap` exists; false while the week isn't over or fewer than `recap.minMembers` submitted | `not_member`, `invalid_week` |

Before every `daily_results` write, `daily_results_guard` raises `invalid_day` for a day after tomorrow or an update
that moves a row, and keeps a met day met. After it, the trigger `daily_results_feed` runs. When `met` turns true it writes
`goal_met` (no actor if `show_name` is false), then recounts the goal's days by `success_rule`: a new counted day
writes `group_progress`, and reaching `required_days` marks the goal `succeeded` and writes `goal_completed`. A miss
writes nothing. `config_int`, `goal_days_done` and the trigger functions are not executable by clients.

**Plus and referrals** (`0005_plus_gifts.sql` made `plus_entitlements`; `0006_referrals.sql`, ADR 0007, dropped the gift codes and
added referrals), executable by `authenticated` only. There is no payment: Plus comes from the demo button. Apply `0006` after
`0005`, then run `seed.sql` again (it adds `referral.bonusDays` and `plus.yearlyDays`; `0006` deletes the unused `gift.*` rows).

| RPC | Returns | Errors (message, SQLSTATE `P0001`) |
|---|---|---|
| `my_plus()` | rows `(plus_until, source)`, none for a person who never had Plus (kept from 0005; the app uses `my_access`) | none |
| `my_access()` | one row `(plus_until, source, invited, qualified, bonus_days)`: your Plus row (nulls without one), how many people used your code, how many qualified, and the sum of their stored `bonus_days`. Never who | none |
| `my_referral_code()` | your code (invite-code alphabet, 6 characters), created on the first call; the same one every time | none |
| `use_referral_code(code)` | nothing. Sets your inviter once; the code ignores case and whitespace | `already_invited` (checked first, whatever the code), `invalid_code`, `own_code` |
| `report_referral_qualified()` | nothing. Marks your own referral as qualified and stores `referral.bonusDays` (7) on it, once. A second call, or a caller nobody invited, does nothing | none |
| `demo_subscribe(plan_id)` | the new `plus_until` (adds `plus.days` 30 for `monthly`, `plus.yearlyDays` 365 for `yearly` and `organisation`, to `greatest(now(), plus_until)`, source `demo`) | `invalid_plan` (anything else, including 0005's `plus`) |

All of them raise `not_authenticated` without a signed-in user. `plus_entitlements` is readable only by its owner.
`referral_codes` and `referrals` have RLS on, no policy and no grant: clients never read or write them, so nobody can see who
invited whom. Bonus days are stored on the referral when the friend qualifies, so a later change of `referral.bonusDays`
does not change weeks already earned. The server trusts the app for "my friend qualified" (ADR 0007).

## Adding things

- **A goal template:** add a row to `seed.sql` (or a new migration) with an existing `metric_type`.
- **A server tunable:** add a key to `app_config` in `seed.sql` and to `assets/config/defaults.json`.
- **A schema change:** add `migrations/NNNN_description.sql` with the next number. Every new table
  needs `enable row level security`, explicit policies, and a `grant` to `authenticated` for the
  operations those policies allow (plus `usage` on any serial sequence it inserts into).
