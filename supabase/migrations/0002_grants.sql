-- 0002_grants.sql: table privileges for the API roles.
-- New Supabase projects don't grant SELECT/INSERT/UPDATE/DELETE on new public tables to `anon` or
-- `authenticated`. Without a grant a role gets "permission denied" before RLS is even checked.
-- Grants here match the policies in 0001_init.sql one to one, so RLS stays the only row filter:
--   - `anon` gets nothing (the app always signs in, anonymously at least).
--   - `weekly_gains` gets nothing (read and written only through security definer RPCs, #19).
--   - Tables that clients never write (groups, members, goals, feed) are select-only.

grant select, insert, update on public.profiles       to authenticated;
grant select                 on public.app_config     to authenticated;
grant select                 on public.groups         to authenticated;
grant select                 on public.group_members  to authenticated;
grant select                 on public.goal_templates to authenticated;
grant select                 on public.group_goals    to authenticated;
grant select, insert, update on public.daily_results  to authenticated;
grant select                 on public.feed_events    to authenticated;
grant select, insert, delete on public.reactions      to authenticated;
grant select, insert         on public.encouragements to authenticated;

-- encouragements.id is a bigserial, so inserting needs the sequence.
grant usage on sequence public.encouragements_id_seq to authenticated;
