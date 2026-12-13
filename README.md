# Hermes Hackathon

**Clemio**: an Android app that helps you use social media on purpose, gradually and without blocking. Gentle friction grows over an 8-week plan, and small friend groups share goals without chat. See [docs/vision.md](docs/vision.md).

## Build the app
Needs JDK 17 and the Android SDK (platform 35; install it from Android Studio). Point Gradle at the SDK with
`ANDROID_HOME` or a `sdk.dir=<path>` line in `local.properties` (git-ignored).

```
node scripts/gradle.mjs assembleDebug    # build
node scripts/gradle.mjs installDebug     # install on a running device or emulator
node .claude/scripts/check.mjs           # all pre-PR checks
```

`SUPABASE_URL` and `SUPABASE_ANON_KEY` are optional at build time: env vars or `local.properties`.

## Demo
Two devices on the internet: the presenter's phone and a friend (a second phone or an emulator). The grow and
invite steps (10 to 18) need a third install, **New friend** (another emulator): it must not be in Night Owls.

### Before you go on stage
1. Build both installs from **one computer** with `SUPABASE_URL` and `SUPABASE_ANON_KEY` set:
   `node scripts/gradle.mjs installDebug`. An install made on another computer is signed with another key, so
   uninstall that one first. The shared Supabase project needs the migrations and `seed.sql` from [supabase/](supabase/) applied.
2. **Phone:** go through onboarding and allow usage access, display over other apps and notifications. Then
   **Today → Settings**, tap **Version** at the bottom 5 times, **Turn on demo mode**, **Set up Night Owls**.
   Note the invite code. The colour fade in step 4 is a light tint, hard to see on a projector, so point the
   audience at it.
3. **Friend:** go through onboarding, then **Group**, type a name, enter the code, **Join**. Turn on demo mode
   the same way.
4. In the Supabase SQL editor, put the invite code into [supabase/demo_reset.sql](supabase/demo_reset.sql) and
   run it. The curfew goal is now on day 5 of 7 with 4 of 5 good days, and the demo users have no invites or
   Plus. Run it again before every rehearsal, then close and open the app on the phone so it drops its old copy.
5. **New friend:** wipe the app (`adb -s <serial> shell pm clear app.unscroll`), then go through onboarding up to
   the last step, the one with **Have an invite code?**, and stop there.

The goal needs **every** member on the same day. A device that was wiped or reinstalled joins as a new person and
the old one stays behind, so wipe both and start a new group instead.

### Script
| # | Device | Tap | What to say |
|---|---|---|---|
| 1 | Phone | **Today** | Week by week the app adds friction. It never blocks. |
| 2 | Phone | Open **Instagram**, tap **I don't need this now** | A breath first. You are home again, with one thing to do instead. |
| 3 | Phone | Open **Instagram** again, tap **Open anyway** | Both answers are fine. |
| 4 | Phone | Stay in Instagram for half a minute | A time bar, a vibration every 10 seconds, the wind-down and stopping-point cards, then the screen turns gray. |
| 5 | Phone | Clemio → **Reflect** | The insights are worked out on the phone. Usage never leaves it. |
| 6 | Phone | **Group** | Night Owls: day 5 of 7, one good day to go. |
| 7 | Friend | **Today → Settings → Load sample data again → Evaluate today now** | The friend kept the curfew. |
| 8 | Phone | **Today → Settings → Load sample data again → Evaluate today now**, then **Group** | The whole group made it. |
| 9 | Friend | **Group**, tap 👏 or **Encourage** on one of your lines | No chat, only a cheer. The phone gets a notification. |

| 10 | Phone | **Today → Settings → Week 1**, back to **Today** | Clemi is small, green and a bit sad. |
| 11 | Phone | **Today → Settings → Week 3**, back to **Today** | Good days make it grow. |
| 12 | Phone | **Today → Settings → Week 4**, back to **Today**, **Invite a friend** | It's ripe. Anyone can share a code, from day 1. |
| 13 | New friend | Type the phone's code, **Apply**, **Go to Today** | A friend starts with that code. |
| 14 | New friend | **Today → Settings**, tap **Version** 5 times, **Turn on demo mode**, **Week 4**, back to **Today** | Four weeks later their clementine is ripe. |
| 15 | Phone | Back to **Today**, **Invite a friend** | 1 friend qualified, +7 days. Never who. |
| 16 | Phone | **Today → Settings → Week 5**, back to **Today** | Day 29, still open: that is the week earned. |
| 17 | New friend | **Today → Settings → Week 5** | Without it, the free weeks are over: the paywall. |
| 18 | New friend | **See Clemio Plus**, **Start Plus (demo, no payment)** under **Plus yearly** | €3.99 a month, €29.99 a year, €2 per user for organisations. No payment in the demo, and the app opens again. |

Step 16 works only after step 15, which saves the earned week on the phone.

In steps 7 and 8, tap **Load sample data again** right before **Evaluate today now**: the demo clock runs 60 times
faster, so a few minutes later it is already another day and the server refuses the result.

To show one cue on its own, open **Clemio Debug** (the second launcher icon) and tap **Show breath pause**,
**Show wind-down chip**, **Show stopping point** or **Show soft landing**.

### If Supabase is unreachable
Say so, and show what runs on the phone alone:
- Steps 1 to 5 and 10 to 12: the pause, the cues, the insights and Clemi growing need no server. In step 12 stop
  before **Invite a friend**, whose code comes from the server.
- The paywall and the three plans: **Week 5** on an install that has no earned week and no Plus, then
  **See Clemio Plus**. **Start Plus** only shows that the server can't be reached.
- Skip the group (6 to 9) and the invite code and +7 days (13 to 15). Show the screenshots or the
  recording taken in the last rehearsal instead, so take them.

### If the phone fails: emulator only
Use an Android 14 (API 34) emulator and the same steps as for the phone above.
1. `node scripts/gradle.mjs installDebug`, onboard, turn on demo mode, **Set up Night Owls**. This is a new group:
   run `supabase/demo_reset.sql` with its code too, best before going on stage.
2. There is no Instagram on a fresh emulator, so show steps 2 to 4 from **Clemio Debug**.
3. **Today → Settings → Load sample data again → Evaluate today now**, then **Group**. With one member, your own
   result is enough to reach the goal.

## Getting started
See [docs/workflow.md](docs/workflow.md) for setup and the team workflow, and [CLAUDE.md](CLAUDE.md) for the agent rules.

```
/plan-project <idea>      # once: docs + backlog
/deliver-task <issue#>    # each task: clarify → plan → implement → PR
/review-pr <pr#>          # review a teammate's PR
```
