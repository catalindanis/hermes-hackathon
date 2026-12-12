# 0003. Supabase (anonymous auth, Postgres + RLS) for groups; notifications via Realtime in our service

- Status: accepted
- Date: 2026-12-12
- Issue/PR: plan PR

## Context
Groups, shared goals, a bot feed, reactions and Encourage need a shared backend. We have no time to
build or host our own API. The server must never see usage details. Our app already runs a
foreground service all the time.

## Decision
- Use hosted Supabase: anonymous sign-in, Postgres with RLS on every table, triggers that write
  `feed_events`, and `security definer` RPCs for the rules (group cap, joining, weekly totals).
- The phone listens on Supabase Realtime inside the foreground service and shows local
  notifications. There is no FCM.

## Alternatives considered
- Firebase (Firestore + FCM): NoSQL rules make the aggregate and privacy logic harder, and FCM adds
  about 1.5 h of setup.
- Our own Node or FastAPI server: the most control, the most work, and something to host.

## Consequences
The feed and the caps can't be spoofed by clients. Notifications only arrive while the service is
alive, which it always is for this app. The Supabase URL and anon key are build-time config. We
depend on a free-tier project that someone on the team owns.
