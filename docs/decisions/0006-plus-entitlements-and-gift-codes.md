# 0006. Plus entitlements and gift codes on the server, with no real payment

- Status: accepted; the gift-code parts are superseded by 0007
- Date: 2026-12-12
- Issue/PR: plan PR (docs/mandarin-plus-plan)

## Context
The "grow, harvest, gift" extension adds a paid tier, Plus, to show the business model, and a gift
that a person unlocks by keeping up with the plan and gives to a friend. The friend is on another
phone, so a gift code has to be checked on the server: it works once, and not for the person who
created it. We still have no payment provider, accounts stay anonymous (ADR 0003), and raw usage must
stay on the phone (ADR 0004). What Plus adds over Free isn't decided yet.

## Decision
- **One source of truth for "has Plus":** a server row `plus_entitlements(user_id, plus_until,
  source)`. Only `security definer` RPCs write it: `demo_subscribe(plan_id)` (no payment, the button
  says it's a demo) and `redeem_gift_code(code)`. A user can read only their own row. The app reads it
  through `PlusRepository.status()` and treats offline or no Supabase as Free.
- **Gift codes:** `gift_codes(code, kind, days, created_by, redeemed_by, redeemed_at)`.
  `create_gift_code(kind)` gives one code per user and kind (calling it again returns the same code).
  `redeem_gift_code(code)` locks the row, refuses your own code and a code that was already used, and
  extends `plus_until` from `greatest(now(), plus_until)`. The days come from `app_config`.
- **The unlock is decided on the phone.** The server can't check good days, because they never leave
  the phone, so `create_gift_code` trusts the app. Abuse is limited to one code per kind per
  anonymous account, and there is no money involved.
- **Nothing is locked behind Plus** until the Free vs Plus issue is decided by the team.

## What newly reaches the server
- Your Plus end date and how you got it (`demo` or `gift`).
- Which gift kinds you created. This implies "reached the mid stage" or "mandarin is ripe", but never
  good days, minutes or apps.
- Who redeemed whose code, which links two anonymous accounts.

The Settings privacy text lists these.

## Alternatives considered
- **Plus on the device only (DataStore):** less SQL, but the friend's Plus would come from a value
  their own app writes, and the demo purchase and the gift would be two sources of truth.
- **A real billing integration (Play Billing, Stripe):** out of scope for a hackathon. It would need
  accounts, store setup and payment data we don't want to hold.
- **The server verifying the unlock:** that would mean sending good days or usage, which breaks
  ADR 0004.
- **A gift that also joins the giver's group:** the team chose to keep the gift and the group
  invite separate.

## Consequences
- Plus is tied to the anonymous account and is lost on reinstall, like groups.
- Someone who modifies the app can create their two gift codes early. That's acceptable for a demo
  with no payment, and it's documented here.
- A real payment provider later replaces only `demo_subscribe`. The `PlusStatus` contract stays.
