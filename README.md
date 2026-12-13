# Clemio

Clemio is an Android app that helps young people use social media on purpose, gradually and without blocking
anything.

## The idea
Blockers are bypassed in seconds and feel like punishment. Clemio adds gentle friction instead, growing over an
8-week plan: a breath pause when you open a feed app, colours that fade to gray, a time bar, a vibration, and cards
for winding down and finding a good place to stop. Small groups of friends share goals and see each other's
progress, with no chat and no shaming. Clemi, a clementine, ripens as your good days add up. Usage data stays on
the phone: the server gets only whether a goal was met and rounded group totals.

## Technologies

### Languages
- **Kotlin** 2.0 on JDK 17: the Android app (`:app`) and the logic module (`:engine`, no Android imports)
- **SQL / PL/pgSQL:** database schema, row-level security, triggers and functions
- **JavaScript** (Node.js): cross-platform build and check scripts

### Frameworks and libraries
- **UI:** Jetpack Compose, Material 3, Navigation Compose, AndroidX Lifecycle and ViewModel
- **Data on the phone:** Room, Jetpack DataStore
- **Background work and concurrency:** WorkManager, Kotlin Coroutines and Flow
- **Network and serialization:** supabase-kt, Ktor (OkHttp), kotlinx.serialization
- **Testing:** JUnit 4, kotlin-test, kotlinx-coroutines-test, Turbine, Robolectric, Ktor MockEngine
- **Build and code style:** Gradle 8.9 (Kotlin DSL), Android Gradle Plugin 8.7, KSP, Spotless with ktlint

### APIs and services
- **Supabase:** anonymous Auth, Postgres with Row Level Security, RPC functions and Realtime
- **Android:** `UsageStatsManager` (usage access), overlay windows (`SYSTEM_ALERT_WINDOW`), foreground service,
  notifications, vibration, boot broadcast, `FileProvider` and deep links (`clemio://`). No AccessibilityService.
- **AI:** no LLMs or external AI APIs. The adaptive parts (a bandit that picks the prompt variant, usage insights)
  are small deterministic models that run on the phone.
