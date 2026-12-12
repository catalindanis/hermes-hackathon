# Unscroll – design handoff (Jetpack Compose + Material 3)

Source of truth: the HTML mockups in `screens/` (one file per screen, 390×844 dp frame).
Read each file's markup and inline styles for exact sizes, colors, and copy. Ignore the
`<x-dc>`, `<sc-if>`, `{{...}}` template syntax and the `<script type="text/x-dc">` block:
those only drive the clickable prototype (selection state, toggles).

## Design tokens
| Token | Value | Use |
|---|---|---|
| background | #FAF7F0 | warm cream screen background (dot texture on Welcome / Open pause) |
| surface | #FFFFFF | cards |
| outline | #EFEAE0 / #E3DED3 | card + secondary button borders |
| ink (onBackground, primary button) | #16181D | text, primary buttons, dark cards |
| muted text | #3F4450 (body), #5A5F6B (labels) | |
| amber (brand accent) | #F5A524, soft #FFF1D6, pale #FFE3AE | mascot, highlights, selected state bg, current step |
| teal (success) | #0E7C66, soft #DDF1EA | good days, done, switches on |
| blue (secondary) | #2E5BDB, soft #E6ECFB | quests accent |
| switch off | #A9AEB8 | |
| focus ring | #2E5BDB 3dp | |

Typography: headings **Fraunces** SemiBold (serif, letter-spacing -0.4), body **Figtree**
(400–800). Title 32sp, section headline 24–28sp, body 16sp, labels 13sp ExtraBold uppercase
+0.7 tracking.

Shapes: cards 20–26dp radius; pill buttons 56dp tall (primary, ink) / 52dp (secondary, white
with 2dp outline); selectable tiles 20dp radius, 2dp border, selected = ink border + #FFF1D6 bg
+ small ink check badge top-right. Bottom nav: floating white pill (68dp, radius 26, shadow),
4 tabs Today / Quests / Reflect / Group, active tab = #FFF1D6 pill.

Mascot "Mugur": amber blob with a two-leaf sprout; moods smile / calm (eyes closed) / wow.
SVG is inline in every file: convert to a VectorDrawable or Compose `ImageVector`.

## Screens (files in `screens/`)
Onboarding (3 taps): `Main` welcome → `OnbPermissions` (Usage access + Display over other
apps switches, Continue enabled only when both on; optional notifications) → `OnbApps`
(Instagram + TikTok preselected) → `OnbHobby` (single select) → `OnbDone` (week 1 of 8).

Overlays (draw with OverlayManager on top of the target app): `OpenPause` (breathing pebble,
scale 0.9↔1.04 over 8 s, disabled when animations are off; "I don't need this now" /
"Open Instagram"), `SoftLanding` (next suggestion + quest progress, "Another idea" cycles),
`InSession` (time bar at top, wind-down heads-up card, colour fade), `StopPoint` (bottom sheet
"good stopping point" + "This helped" / "Annoying" rating feeding the bandit).

App: `Today`, `Quests`, `QuestDone`, `Reflection` (8-week plan timeline, good days grid,
insight + experiment), `Settings` (cue toggles, privacy note, demo mode: clock speed + seed
history), `GroupStart` (join by code / create), `GroupGoal` (templates, duration, threshold
stepper, invite code), `GroupHome` (goal card, members, hide my name today, bot feed with
reactions 👏 🔥 💪 drawn as icons in the mockup, Encourage, weekly recap).

## Accessibility
Touch targets ≥ 44dp; every icon-only button has a contentDescription (see `aria-label`);
selectable tiles = `Modifier.toggleable`/`selectable` with Role; switches = Role.Switch;
progress bars expose progress semantics; text contrast ≥ 4.5:1.
