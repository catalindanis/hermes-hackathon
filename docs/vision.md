# Vision

**Clemio** is an Android app that helps young people use social media on purpose,
gradually and without blocking anything. Friction grows slowly over an 8-week plan, elapsed time is
something you see and feel, and a small group of friends shares goals without chat and without
shame.

## Problem
Students, and especially those with ADHD or anxiety, open feed apps on impulse and lose track of
time. Blockers fail them: they are bypassed in seconds, they need willpower to start, and they feel
like punishment. Research on friction apps shows that a short pause with an easy "I don't need this
now" works. It also shows that people stop noticing interventions that repeat, so the app has to
change what it shows and adapt to each person.

## Users
- **Primary:** students aged 18–24 who scroll compulsively, including people with ADHD or anxiety
  (diagnosed or self-identified). We **never ask about a diagnosis**.
- **Positioning:** "co-designed with neurodivergent young people, for anyone the phone pulls back
  in". It is not a medical device and never claims to treat anything.

## Demo script
The demo runs on a real Android phone, with a teammate's phone or an emulator as the second group
member. An emulator run from Android Studio is the fallback. **Demo mode** speeds up the clock and
seeds 7 days of history, so every step shows within seconds.

1. **Onboarding in about 3 taps:** grant usage access and overlay permission, accept the default
   target apps (Instagram, TikTok) and pick one hobby suggestion. There are no questionnaires.
2. **Open Instagram:** a breath animation with the prompt "Still want to open it?". Tap "I don't
   need this now" and you get a soft landing: "Here's your next thing: a glass of water". That
   counts toward a quest.
3. **Open it intentionally:** a time bar fills, the phone gives a gentle vibration every
   "10 minutes", and the colours fade. A 2-minute "wind down" heads-up comes first, then the "good
   stopping point" card. Rate it "this helped" and the next prompt you see is a different one.
4. **Today and Reflection:** intentional opens, "good days this month", the 8-week plan ("week 3 of
   8"), one insight ("Your longest scrolls happen right after 18:00") and one experiment.
5. **Group "Night Owls 🦉":** the group goal is "No phone after 11 PM, 5 of 7 days". The bot feed
   shows "Andrei kept the goal today" and "The group is at 4/7 days, 3 to go!". React with 👏 or
   tap **Encourage**, and the notification arrives live on the second device.
6. **Grow, harvest, gift:** on Today, Clemi the mandarin is small, green and a bit sad at week 1. In
   the demo controls, jump to week 4: it has grown ("4 more good days to the next stage") and the
   first gift (a free week of Plus) is unlocked. Jump to week 8: it's big, orange and happy. Tap
   **Harvest**, create a gift code and share it. The second device redeems it ("You have Plus until
   …"), then joins the group with the usual invite. The Plus screen shows the plans and a
   **"Start Plus (demo, no payment)"** button: that's the business model.

## MVP scope (must-have, milestone M2)
- Usage sensing with no AccessibilityService: a foreground service and `UsageStatsManager`.
- Session tracking. Friction grows with session length and with opens today, and resets over time.
- Ambient cues: a time bar that fills, a vibration every 10 minutes, a fading colour overlay over
  15–30 minutes, and true system grayscale at the end where the permission is granted.
- Pause on opening ("Still want to open it?") with an easy "I don't need this now".
- "Wind down in 2 minutes" heads-up, a dismissible "good stopping point" card and a soft landing
  with the next suggestion.
- Suggestions catalog (stretch, water, text a friend, walk, a page of a book, a hobby step) linked
  to quests.
- Rotating variants chosen by an on-device bandit, with "this helped" / "annoying" ratings.
- The 8-week plan: week 1 is observation only, weeks 2–8 ramp the friction up, and the app
  computes your personal danger zones.
- Forgiving progress: weekly trend and "good days this month". There are no breakable streaks.
- Groups: name, emoji, invite code or link, and a maximum of 6 members (a config value).
- Group goals from templates, with a duration and a threshold; each day is evaluated on the device
  and only `met: true/false` is shared.
- Bot feed, reactions (👏 🔥 💪), the Encourage button, "hide my name today" and a weekly recap.
- Demo mode: a faster clock and seeded history.

## Grow, harvest, gift (extension, after the MVP above was merged)
- **Clemi the mandarin** (the mascot, renamed from Mugur): five stages from small, green and sad to
  big, ripe, orange and happy. It grows with **good days** (the same rule as "good days this month",
  counted since install) and can't run ahead of the plan week, so it ripens at week 8 at the
  earliest. **It never shrinks**: the highest stage reached is kept, because there are no streaks to
  break. Today shows the progress ("2 more good days to the next stage") and a short animation when
  it grows (none with reduce motion).
- **Plus, with no real payment:** a plans screen with Plus at €3.99 and Organisation at €2 per
  member (per month, config values) and a button that clearly says it's a demo. There are no card or payment fields.
  *What Plus adds over Free is not decided yet* (its own issue); until then **no existing feature is
  locked behind Plus**.
- **Gift for a friend:** reaching the mid stage (by default it needs week 4 and enough good days)
  unlocks a code for a free week of Plus, and a ripe mandarin unlocks a free month. Both are config
  values. You share the code with the Android share sheet. A code works once, and you can't redeem
  your own. The gift doesn't add the friend to a group; the existing invite does that.
- **Demo support:** in demo mode, chips jump to week 1, 4 or 8 with seeded history so judges see
  the mandarin grow.
- Nice-to-have, each in its own issue and only with time left: a shareable "My mandarin is ripe"
  card, a home-screen widget, and a group orchard (this would send each person's growth stage to
  the server, so it needs the team's approval first).

## Nice-to-have (milestone M3, only after the demo flow works end-to-end)
- Weekly reflection with richer insight rules and the experiment tracker.
- A "A friend is also taking a break now" presence ping.
- More goal templates and suggestion packs, and a Romanian translation.

## Non-goals
- Blocking apps or using AccessibilityService. These carry Google Play policy risk and go against
  the product's philosophy.
- Changing another app's scrolling or loading. Android offers no way to do it.
- Chat, comments or free text between users. With nothing to moderate, there is no moderation work.
- Medical claims, diagnosis questions, LLMs or cloud ML. All models are small, deterministic and run
  on the device.
- iOS, and feed interpretation or event recommendations.
- Real payments: no payment provider, no card or billing data, no store billing. Plus is granted by a
  demo button or a gift code (see ADR 0006).
- Email or social login. Accounts stay anonymous, so Plus is tied to the anonymous account and is
  lost on reinstall.
- Locking existing features behind Plus before the team decides what Plus adds.
- Co-focus rooms. They are designed as an extension point but not built.

## Success criteria / judging
- The 5-step demo runs live on a real phone in under 4 minutes, and on the emulator as a fallback.
- Privacy is visible: raw usage, app names and minutes never leave the device, and the server only
  sees booleans and rounded group totals, plus the Plus end date and the gift codes you create or
  redeem (ADR 0006).
- The mandarin story (step 6) shows motivation, growth through friends and the business model.
- Extensibility is visible: a new group goal is one database row, and group size and timings are
  config values.
- Social impact story: built neurodivergent-first, no shame, measures intentional use and not only
  minutes.
