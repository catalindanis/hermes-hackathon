# Hermes Hackathon

**Unscroll**: an Android app that helps you use social media on purpose, gradually and without blocking. Gentle friction grows over an 8-week plan, and small friend groups share goals without chat. See [docs/vision.md](docs/vision.md).

## Build the app
Needs JDK 17 and the Android SDK (platform 35; install it from Android Studio). Point Gradle at the SDK with
`ANDROID_HOME` or a `sdk.dir=<path>` line in `local.properties` (git-ignored).

```
node scripts/gradle.mjs assembleDebug    # build
node scripts/gradle.mjs installDebug     # install on a running device or emulator
node .claude/scripts/check.mjs           # all pre-PR checks
```

`SUPABASE_URL` and `SUPABASE_ANON_KEY` are optional at build time: env vars or `local.properties`.

## Getting started
See [docs/workflow.md](docs/workflow.md) for setup and the team workflow, and [CLAUDE.md](CLAUDE.md) for the agent rules.

```
/plan-project <idea>      # once: docs + backlog
/deliver-task <issue#>    # each task: clarify → plan → implement → PR
/review-pr <pr#>          # review a teammate's PR
```
