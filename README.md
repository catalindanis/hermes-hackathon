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
Two devices on the internet: the presenter's phone and a friend (a second phone or an emulator).

### Before you go on stage
1. Build both installs from **one computer** with `SUPABASE_URL` and `SUPABASE_ANON_KEY` set:
   `node scripts/gradle.mjs installDebug`. An install made on another computer is signed with another key, so
   uninstall that one first. The shared Supabase project needs the migrations and `seed.sql` from [supabase/](supabase/) applied.
2. **Phone:** go through onboarding and allow usage access, display over other apps and notifications. Then
   **Today → Settings**, tap **Version** at the bottom 5 times, **Turn on demo mode**, **Set up Night Owls**.
   Note the invite code. The screen turns gray in step 4 only if you also run this once from the computer:
   `adb shell pm grant app.unscroll android.permission.WRITE_SECURE_SETTINGS`. Without it there is just a light
   tint, hard to see on a projector.
3. **Friend:** go through onboarding, then **Group**, type a name, enter the code, **Join**. Turn on demo mode
   the same way.
4. In the Supabase SQL editor, put the invite code into [supabase/demo_reset.sql](supabase/demo_reset.sql) and
   run it. The curfew goal is now on day 5 of 7 with 4 of 5 good days. Run it again before every rehearsal.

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

In steps 7 and 8, tap **Load sample data again** right before **Evaluate today now**: the demo clock runs 60 times
faster, so a few minutes later it is already another day and the server refuses the result.

To show one cue on its own, open **Clemio Debug** (the second launcher icon) and tap **Show breath pause**,
**Show wind-down chip**, **Show stopping point** or **Show soft landing**.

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
