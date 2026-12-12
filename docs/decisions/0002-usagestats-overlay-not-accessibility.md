# 0002. UsageStatsManager + overlay, not AccessibilityService; grayscale via an adb grant

- Status: accepted
- Date: 2026-12-12
- Issue/PR: plan PR

## Context
Since December 2025 Google Play rejects apps that use AccessibilityService without being a real
accessibility tool, and screen-time apps are listed as non-tools. Android has no API for one app to
gradually desaturate another, or to change its scrolling or loading.

## Decision
- Detect foreground apps by polling `UsageStatsManager.queryEvents` (about every 1 s) from a
  foreground service, and draw a touch-through `TYPE_APPLICATION_OVERLAY` window for the tint, the
  time bar and the cards.
- Imitate desaturation with a growing muted overlay. Then, if `WRITE_SECURE_SETTINGS` was granted
  over adb (demo phone), turn on the system monochrome daltonizer, and always turn it off again when
  the user leaves.
- Drop scroll inertia and load delay.

## Alternatives considered
- AccessibilityService: better detection (Reels vs DMs), but a Play policy rejection risk and
  against our "no control" philosophy.
- System grayscale only: binary and needs adb, so no gradual feel.

## Consequences
Detection latency is about 1 s, and we can't tell feed from messages inside one app. True grayscale
is a demo-phone extra. On normal installs only the overlay fade is used.
