# 0001. Native Kotlin + Jetpack Compose, with a pure-Kotlin engine module

- Status: accepted
- Date: 2026-12-12
- Issue/PR: plan PR

## Context
The app has to read other apps' usage (`UsageStatsManager`), draw over them (`SYSTEM_ALERT_WINDOW`),
run a foreground service, change a system setting (grayscale) and vibrate. Four people work in
parallel for 10 hours, and the logic (friction, the bandit, goals) has to be testable quickly.

## Decision
Build a native Android app in Kotlin with Jetpack Compose (Material 3), minSdk 26 and targetSdk 35.
All decision logic goes in a separate `engine` Gradle module (Kotlin/JVM, no Android imports).

## Alternatives considered
- React Native / Expo: faster UI work, but usage and overlay need custom native modules. Too risky
  in 10 hours.
- Flutter: same problem, through platform channels.
- A single module: simpler, but slower tests and more merge conflicts between tracks.

## Consequences
The engine tests run in seconds on any OS, and the engine and Android tracks can work in parallel
against the contracts in `architecture.md`. The cost is two Gradle modules to set up during
scaffolding. iOS is out of scope.
