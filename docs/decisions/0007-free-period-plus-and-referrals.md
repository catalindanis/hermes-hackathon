# 0007. A 4-week free period, then Plus; referrals earn free weeks

- Status: accepted
- Date: 2026-12-13
- Issue/PR: plan PR (docs/plus-pivot-plan). Supersedes the gift-code parts of ADR 0006.

## Context
ADR 0006 added Plus with no real payment and gift codes that gave a friend free Plus days. The team has now decided
what Plus is for: the app builds a habit for free, then asks the person to pay to keep it. Gifting free Plus days to
someone who is already free has no value, so gifts are replaced by referrals. Accounts stay anonymous (ADR 0003) and
raw usage stays on the phone (ADR 0004).

## Decision
- **Free period:** every person gets `access.freeDays` (28) days from the install date. After that, without Plus or
  bonus days, **everything we ship stops**: monitoring, every overlay and card, Today, quests, reflection, groups, friend
  notifications, goal sync and the clementine. Only the Plus screen and the invite screen stay (and, in demo mode, the
  hidden demo controls).
- **One access rule, in the engine:** `Access.state(...)` is allowed while
  `days since install < access.freeDays + bonusDays`, or while Plus is active. The app applies it at the app root, in the
  monitor service, the boot receiver, the goal sync worker and the friend notifications (they run in the service).
- **Referrals:** each account has one referral code, which the person can share at any time from day 1. A friend can enter a code **only during onboarding**, once, and not
  their own. When the friend's clementine is ripe (plan week 4 and 20 good days, the same rule as the clementine), the
  friend's app reports it once and the inviter earns `referral.bonusDays` (7). One week per qualifying friend, no limit.
  The friend gets nothing extra.
- **Server:** `0006_referrals.sql` drops the gift codes and adds `referral_codes` and `referrals`. Bonus days are
  stored on each qualified referral when it qualifies, so a later config change doesn't change earned weeks. Plus stays
  in `plus_entitlements` (from 0005). `demo_subscribe` now takes `monthly` (30 days), `yearly` or `organisation`
  (365 days). There is still no payment.
- **The phone keeps a copy** of the Plus end date and the bonus days, so a person who paid isn't locked out offline.
- **The server trusts the app** for "my friend qualified", because good days never leave the phone. Abuse gives at
  most one free week per fake friend, with no money involved.
- **Prices (shown only):** Plus €3.99 per month or €29.99 per year; Organisation €2 per user per year. Config values.

## What reaches the server, compared with ADR 0006
- Still: your Plus end date and how you got it.
- New: your referral code; who invited whom; that the invited friend qualified (implies "reached week 4 with 20 good
  days"), and when. Never good days, minutes or apps. An inviter sees only how many friends joined and qualified, never
  who.
- Gone: gift codes.

## Alternatives considered
- **Keep gifts of Plus days:** worthless during a free period that every friend already has.
- **Lock only some features:** the team chose a simple story: the whole habit is the product.
- **A free month for the invited friend:** the team chose to reward only the inviter.
- **The server checks the friend's progress:** would need good days on the server, against ADR 0004.

## Consequences
- Reinstalling the app restarts the free period, because the install date lives on the phone and accounts are
  anonymous. Accepted for the hackathon; documented in the vision.
- Every background entry point must check the gate, or something keeps running after the free period. Each has a test.
- The demo needs a week 5 to show the paywall, and its demo controls must stay reachable while locked.
- ADR 0006's statement "nothing is locked behind Plus" no longer holds.
