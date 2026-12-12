# 0002. UsageStatsManager + overlay, not AccessibilityService

- Status: accepted, amended by #74 (true grayscale dropped)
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
- Imitate desaturation with a growing muted overlay. (Originally also: turn on the system monochrome
  daltonizer when `WRITE_SECURE_SETTINGS` was granted over adb. Dropped, see the update below.)
- Drop scroll inertia and load delay.

## Alternatives considered
- AccessibilityService: better detection (Reels vs DMs), but a Play policy rejection risk and
  against our "no control" philosophy.
- System grayscale only: binary and needs adb, so no gradual feel.

## Consequences
Detection latency is about 1 s, and we can't tell feed from messages inside one app. Only the
overlay fade is used.

## Update (#74, 2026-12-13): true grayscale dropped
`WRITE_SECURE_SETTINGS` can only be granted from a computer (`adb shell pm grant`). A normal user can't
do that, and the Settings text explaining it was too technical. The system daltonizer, its permission,
the `SYSTEM_GRAYSCALE` intervention and its Settings and debug controls were removed. The app no longer
changes any system display setting. The gradual colour fade toward grayscale (the overlay) stays.
