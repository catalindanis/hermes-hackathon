# Supabase backend

Schema, row level security, triggers and RPCs for Unscroll's groups. The data model and privacy rules
are in [docs/architecture.md](../docs/architecture.md#remote-supabase-postgres); the reasons are in
ADR [0003](../docs/decisions/0003-supabase-backend-no-fcm.md) and
[0004](../docs/decisions/0004-privacy-by-design-on-device-deterministic-models.md).

```
supabase/
├── migrations/NNNN_*.sql   # applied in order; never edit one that is merged, add a new file
├── seed.sql                # app_config values and goal templates (safe to re-run)
├── tests/rls_check.sql     # manual RLS check, cleans up after itself
└── tests/group_rpcs_check.sql  # manual check of the group RPCs (#18), cleans up after itself
```

## 1. Create the project

1. Create a free project at [supabase.com](https://supabase.com).
2. In **Project Settings → API**, copy the project URL and the `anon` public key into
   `local.properties` (or environment variables) as `SUPABASE_URL` and `SUPABASE_ANON_KEY`.
   See [`.env.example`](../.env.example). Never commit real values.

## 2. Apply the migrations and the seed

Either way works. Run the migrations in number order, then the seed.

**Dashboard (no install):** open **SQL Editor → New query**, paste the contents of each file in
`migrations/` in order (`0001_init.sql`, `0002_grants.sql`, `0003_group_rpcs.sql`, …), press **Run**, then do the same with `seed.sql`.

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

## 7. Check the app's sign-in (one user, one profile)

Put `SUPABASE_URL` and `SUPABASE_ANON_KEY` in `local.properties` (or as environment variables) and run:

1. In **Authentication → Users** and in **Table Editor → profiles**, note the number of rows.
2. Uninstall the app if it's installed (`adb uninstall app.unscroll`), then `node scripts/gradle.mjs installDebug`
   and open it. On launch it signs in anonymously and creates its `profiles` row (empty `display_name`).
3. Refresh both pages: exactly **one** new anonymous user and **one** new `profiles` row whose `id` is that user's id.
4. Close the app completely and open it again. Neither count changes: the saved session is reused.

If nothing appears, check Logcat for `AppContainer`: it logs only the error kind (for example `AUTH` when anonymous
sign-ins are off, `NETWORK` without internet). Without a URL or key the app logs that it runs offline.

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

## Adding things

- **A goal template:** add a row to `seed.sql` (or a new migration) with an existing `metric_type`.
- **A server tunable:** add a key to `app_config` in `seed.sql` and to `assets/config/defaults.json`.
- **A schema change:** add `migrations/NNNN_description.sql` with the next number. Every new table
  needs `enable row level security`, explicit policies, and a `grant` to `authenticated` for the
  operations those policies allow (plus `usage` on any serial sequence it inserts into).
