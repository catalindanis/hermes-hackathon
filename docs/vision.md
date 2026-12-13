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
6. **Grow, invite, pay:** on Today, Clemi the clementine is small, green and sad at week 1. In the demo
   controls, jump to week 3: it has grown. Jump to week 4: it's big, orange and happy (ripe) and **Share my ripe
   Clemi** appears. Open **Invite a friend** and share your code. A new install (a third one, outside the group) enters
   that code in onboarding; jump it to week 4 and its ripe clementine earns the first device a free week ("1 friend
   qualified, +7 days earned"). Jump the first device to week 5: still open, thanks to that week. Jump the new install
   to week 5: the paywall, with Plus at €3.99 a month or €29.99 a year, Organisation at €2 per user a year and a
   **"Start Plus (demo, no payment)"** button. That's the business model. The exact taps are in the
   [README](../README.md#demo).

## MVP scope (must-have, milestone M2)
- Usage sensing with no AccessibilityService: a foreground service and `UsageStatsManager`.
- Session tracking. Friction grows with session length and with opens today, and resets over time.
- Ambient cues: a time bar that fills, a vibration every 10 minutes, a fading colour overlay over
  15–30 minutes. The app never changes system display settings.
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

## Free period, Plus and referrals (extension, ADR 0007)
- **4 weeks free, then Plus:** every person gets 28 days from install. After that, without Plus or bonus weeks,
  **everything stops**: monitoring, the pause, fade, time bar, vibration and cards, Today, quests, reflection, groups,
  friend notifications, goal sync and the clementine. Only the Plus screen and the invite screen stay. The 8-week friction
  plan stays, so weeks 5–8 need Plus or bonus weeks.
- **Plus, with no real payment:** Plus at €3.99 a month or €29.99 a year (save 37%), Organisation at €2 per user a
  year (in the demo it gives only you Plus). Config values. The button says it's a demo; there are no card or payment
  fields.
- **Referrals:** share your code any time, from day 1 (Today's clementine card, the Plus screen, the paywall). A friend
  enters it in onboarding (only there, once, never your own). When the
  friend's clementine is ripe, you get 1 free week. One week per qualifying friend, no limit. The friend gets nothing
  extra.
- **Clemi the clementine** is only visual: five stages from small, green and sad to big, ripe, orange and happy. It grows
  with good days (the "good days this month" rule, counted since install) and ripens at week 4 with 20 good days at the
  earliest. **It never shrinks.** There is no harvest.
- **Demo support:** in demo mode, buttons jump to week 1, 3, 4 (ripe) or 5 (paywall) with seeded history. The demo
  controls stay reachable from the paywall.
- **Known limit:** reinstalling restarts the free period (the install date lives on the phone, accounts are
  anonymous).
- **Share card:** when Clemi is ripe, **Share my ripe Clemi** on the Today card sends a picture (Clemi and "My clementine is
  ripe") through the share sheet. It has no usage numbers, apps or minutes, and no code or link.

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
- Real payments: no payment provider, no card or billing data, no store billing. Plus is granted only by a
  demo button (ADR 0006, 0007).
- Email or social login. Accounts stay anonymous, so Plus is tied to the anonymous account and is
  lost on reinstall.
- Gifts of Plus, a reward for the invited friend, or a group orchard (ADR 0007).
- Co-focus rooms. They are designed as an extension point but not built.

## Success criteria / judging
- The 5-step demo runs live on a real phone in under 4 minutes, and on the emulator as a fallback.
- Privacy is visible: raw usage, app names and minutes never leave the device, and the server only
  sees booleans and rounded group totals, plus the Plus end date, who invited whom and whether an invited
  friend qualified (ADR 0007).
- The story in step 6 shows motivation (Clemi), growth through friends (referrals) and the business model (the
  paywall after 4 free weeks).
- Extensibility is visible: a new group goal is one database row, and group size and timings are
  config values.
- Social impact story: built neurodivergent-first, no shame, measures intentional use and not only
  minutes.
