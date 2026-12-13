# Architecture

Clemio is an Android app (Kotlin, Jetpack Compose) with a pure-Kotlin `engine` module that holds
all the decision logic, and a Supabase backend that stores only group data. Usage data is processed
**only on the device**.

> **Status:** the scaffold (#1), the engine's shared types, `Clock` and `AppConfig` (#2), the app shell
> (#6: theme and navigation with placeholder screens), session tracking, the decayed open count and
> `FrictionModel` (#8), the weekly insight rules (#28), the plan schedule and danger zones (#9), the
> sensing spike (#3: a first `UsageMonitorService` and a debug-only `DebugActivity`), the Supabase schema (#4), the Supabase client with anonymous sign-in and the profile
> repository (#5), the variant selector and content catalogs (#10), the goal metrics, forgiving progress and
> quest rules (#12), the local data layer (#7: Room, `LocalRepository`, `SettingsStore`, wired in
> `AppContainer`), onboarding (#23), the intervention policy (#11), the quests and suggestions screen (#25),
> the Today screen (#24), the remote config overlay (#30), the group RPCs (#18), the goal, feed and weekly-gain SQL (#19), demo mode (#17),
> production sensing (#13: `UsageMonitor`, history backfill, daily summaries, boot restart), the weekly reflection and
> settings screens (#29), the intervention cards (#15: `CardController` and `overlay/cards/`), the ambient overlay
> layers (#14: tint, time bar, haptics), the group, goal and feed repositories (#20), the wiring
> from the service through the policy to the overlay and the bandit (#16: `InterventionCoordinator`, `BanditStore`),
> the daily goal evaluation and submission worker (#21) and the friend notifications (#22: `FriendsRepository`,
> `FriendsListener`), the clementine (#76 engine, #78 growth stages and Today card), the Plus and referral contract
> (#77, #100: `0005_plus_gifts.sql`, `0006_referrals.sql`, `PlusRepository` and its fake) and the access rule with
> `AccessGate` and the phone's Plus and referral cache (#98), applied at every entry point with a first paywall (#83),
> the invite screen with the onboarding invite-code field (#80) and the qualification report (#102) exist. Everything
> else here is the planned design, including the Plus screen and referrals
> (ADR 0007): see "Free period, Plus and referrals (planned)". The gift codes of 0005 are gone (0006).

## Overview

```mermaid
flowchart LR
  subgraph Phone["Android app (:app)"]
    svc[UsageMonitorService<br/>foreground service] --> sess[Session + open events]
    hist[UsageHistoryImporter<br/>~7 days backfill] --> room
    sess --> pol[engine: InterventionPolicy]
    pol --> ovl[OverlayManager<br/>tint, time bar, cards, haptics]
    ovl --> room[(Room DB)]
    room --> ui[Compose UI<br/>Onboarding, Today, Quests, Reflection, Groups]
    room --> goals[engine: GoalMetrics<br/>daily evaluation]
    goals --> repo[GroupRepository]
    ui --> repo
    rt[Realtime listener in service] --> notif[Local notifications]
  end
  subgraph Engine[":engine (pure Kotlin, no Android)"]
    pol
    goals
  end
  repo -->|met: bool, rounded half-hours| sb[(Supabase<br/>anon auth, Postgres + RLS, triggers, RPCs)]
  sb -->|feed, reactions, encouragements| rt
```

## Components
| Component | Responsibility | Location |
|---|---|---|
| Engine | Pure, deterministic logic: friction level, sessions, 8-week plan, danger zones, bandit, intervention policy, goal metrics, insights, quests, forgiving progress. Every time value comes from an injected `Clock`. | `engine/src/main/kotlin/app/unscroll/engine/` |
| Config | Loads `assets/config/defaults.json`, overlays the cached Supabase `app_config` table and the user's overrides, and exposes a typed `AppConfig` (see "Configuration & env vars") | `app/.../config/` |
| Sensing | `UsageMonitorService` (foreground service, type `specialUse`) polls `UsageStatsManager.queryEvents` every `poll.activeMs` while a target app is open and every `poll.idleMs` otherwise, and not at all while the screen is off. It feeds `UsageMonitor` (built in `AppContainer`), which records opens and sessions and publishes `events: SharedFlow<SensingEvent>`. `UsageHistoryImporter` backfills what Android still keeps on first run, and `BootReceiver` restarts the service. See "Sensing (#13)" below. | `app/.../sensing/` |
| Overlay | `OverlayManager.render(decisions)` takes each tick's decisions: a layer is on only while its decision is in the list. `TintLayer` (`muted` warm gray, or `warm` amber; any other variant is muted) and `TimeBarLayer` (slim top bar, glides unless animations are off) share one touch-through `TYPE_APPLICATION_OVERLAY` window. `HAPTIC_PULSE` calls `Haptics.pulse()`. `clear()` removes everything when you leave the target app, the screen turns off or the service stops. `CardController` shows the cards (`PauseCard`, `WindDownCard`, `StoppingPointCard`, `SoftLandingCard`), each in its own touchable window (see Cards below). | `app/.../overlay/`, `app/.../overlay/cards/` |
| Local data | Room: opens, sessions, intervention shows and ratings, bandit arms, suggestion completions, quest progress, daily summaries. DataStore holds settings. | `app/.../data/local/` |
| Remote data | `supabase-kt`: auth, groups, goals, daily results, feed, reactions, encouragements, Realtime. `SupabaseProvider` builds the client from `BuildConfig` (null when the URL or key is empty = offline mode). Repositories return `kotlin.Result`, and failures are a `RemoteError` (kind + friendly string). `AuthRepository.ensureSignedIn()` signs in anonymously only when no session is stored (an anonymous user can't be recovered, so a stored session that can't refresh right now returns a `NETWORK` error instead of a new user), and `AppContainer.startSession()` runs it with `ProfileRepository.ensureProfile()` on every launch. `GroupRepository`, `GoalRepository` and `FeedRepository` wrap the RPCs, tables and Realtime (see "Remote repositories" below), and `PlusRepository` the Plus and gift RPCs (see "Grow, harvest, gift"). | `app/.../data/remote/` (`dto/`, `model/`) |
| Goal sync | `GoalEvaluator` decides each active group goal for each finished day on the device and sends only `met` and `show_name`, then the weekly half-hour gain. `GoalSyncWorker` (WorkManager) runs it after local midnight and on every app start. See "Daily goal evaluation (#21)" below. | `app/.../sync/` |
| Notifications | `UsageMonitorService` runs `FriendsListener`, which collects `FriendsRepository.notices()` (Realtime, see "Friend notifications" below) and shows each on the "Friends" channel through `AndroidFriendsNotifier`. Tapping opens `clemio://group/{id}`. Encourage texts come from the `EncouragementTemplate` registry. There is no FCM. | `app/.../notifications/` |
| UI | Compose + Material 3 (light only, from the design handoff in `docs/new_fe/`), Navigation Compose, ViewModels with `StateFlow`. Tokens are in `ui/theme/` (`UnscrollColors`, Fraunces and Figtree bundled in `res/font/`, OFL licences in `assets/licenses/`); shared pieces (buttons, cards, tiles, switches, steppers, the `Clemi` mascot, `UnscrollIcons`) are in `ui/components/`. Four tabs in a floating bar: Today, Quests, Reflect, Group; Settings opens from the gear on Today. Routes are in `ui/nav/Routes.kt`; `clemio://join/{code}` opens the group start screen with the code filled in, and `clemio://invite/{code}` opens the invite screen (a placeholder for now, #80); codes are entered only during onboarding, so after it the link only says so (ADR 0007). The clementine card links to `invite` at every stage. `AppRoot` shows onboarding (not a route) until an install date is stored, and starts the monitor each time the app is in front once usage access is granted | `app/.../ui/` |
| Demo | `DemoClock` (in the engine) speeds up time by `demo.timeScale` (1 real s = 1 min). `DemoController` turns demo mode on, off or reseeds it, and `DemoSeeder` writes the history (7 days, or the weeks before a week jump). `DemoGroupSeeder` (a button next to it) creates or finds the "Night Owls" group and its curfew goal; `supabase/demo_reset.sql`, run by hand as the owner, adds the past good days. Tap the version label in Settings 5 times to show the controls. | `engine/.../time/`, `app/.../demo/` |
| Backend | SQL migrations: tables, RLS, triggers that write the feed, RPCs | `supabase/` |
| Clementine | `MandarinGrowth` (engine) turns good days since install and the plan week into a stage 0..4; ripe is also what qualifies an invited friend. The app keeps the highest stage reached, so it never shrinks. `Clemi` draws every stage. Only visual: no harvest. | `engine/.../mandarin/`, `app/.../ui/mandarin/`, `ui/components/Clemi.kt` |
| Access, Plus and referrals (partly planned) | `Access` (engine) decides whether the app may work: the 28 free days, bonus days or Plus. `AccessGate` (app) reads it from the cached Plus end date and bonus days. `PlusRepository` (#77, moving to referrals over `0006_referrals.sql`), the paywall, the Plus screen and the invite screen. No real payment. | `engine/.../access/`, `app/.../access/`, `app/.../data/remote/`, `app/.../ui/plus/`, `app/.../ui/invite/` |

**Brand.** The product is Clemio; the `applicationId`, packages and `unscroll.db` keep the working name, so installs
and data carry over. Deep links use the `clemio://` scheme (`Routes.SCHEME`, matched by the intent filter in
`AndroidManifest.xml`); older `unscroll://` invite links no longer open the app.
The logo sources are in `design/brand/`. The launcher icon (`ic_launcher_foreground`, `ic_launcher_monochrome`), the
notification icon (`ic_notification`) and the welcome logo (`ic_logo_horizontal`) in `res/drawable/` are drawn from those SVGs, so change them together.

## Extension points (how to add things)
| Add | Do this |
|---|---|
| A tunable value | Add a key to `defaults.json` (and its copy in `engine/src/test/resources/config/`), a field to `AppConfig` and a line in `ConfigOverrides.merge`. You can override it remotely through `app_config`. |
| A goal template on an existing metric | Insert a row in `goal_templates` (seed or migration) |
| A new goal metric | Implement `GoalMetric` in `engine/goals/`, register it in `GoalMetricRegistry` and add templates that use its `metric_type` |
| A new intervention | Implement `Intervention` in the engine and its view in `overlay/`, then register both. The bandit picks its variants from the catalog. |
| Prompts, suggestions, quests | Edit `assets/catalog/*.json` (stable `id`s; text goes through string resources where it's shown) |
| A feed message type | Add a `feed_events.type` value (trigger or RPC) and a renderer entry in `ui/feed/FeedRenderers.kt` (template string) |
| An insight rule | Implement `InsightRule` in `engine/insights/` and register it |
| A clementine stage | Change the arrays `mandarin.stageGoodDays` / `mandarin.stageMinWeek` (same length) and draw the stage in `Clemi` |
| Something that runs for the person | Check `AccessGate` before doing the work: a screen goes behind the paywall in `AppRoot`, a service/worker/receiver returns early (ADR 0007) |
| Co-focus rooms (future) | A new `presence` table plus a Realtime channel, and a new intervention "a friend is also taking a break" |

## Engine contracts (shared by tracks A, B, C, D)
These are Kotlin signatures in `engine`. Change them only in a dedicated issue.

```kotlin
interface Clock { fun now(): Instant; val zone: ZoneId }      // SystemClock, DemoClock, FakeClock (tests)

enum class OpenOutcome { DISMISSED, INTENTIONAL, IGNORED }
data class OpenEvent(val pkg: String, val at: Instant, val outcome: OpenOutcome, val id: Long = 0)
data class Session(val pkg: String, val start: Instant, val end: Instant?, val id: Long = 0) // null end = running

data class AppConfig(/* nested per prefix: config.friction, config.plan, config.fade, ... */)
object AppConfigParser { fun parse(json: String): AppConfig }  // missing keys = defaults, unknown ignored
object ConfigOverrides { fun merge(base: AppConfig, overrides: Map<String, JsonElement>): AppConfig }
                                                     // a wrong-typed or out-of-range value keeps the base value

data class FrictionInputs(
  val sessionMinutes: Double,     // current continuous session in a target app
  val opensToday: Double,         // decayed count (half-life = config friction.opensHalfLifeMinutes)
  val planWeek: Int,              // 1..plan.weeks (and beyond)
  val inDangerZone: Boolean,
)
object FrictionModel { fun level(i: FrictionInputs, c: FrictionConfig): Double } // 0.0..1.0

sealed interface AppEvent { val pkg: String; val at: Instant } // AppOpened, AppClosed; target apps only
class SessionTracker(config: SessionConfig, clock: Clock) {
  fun onEvent(event: AppEvent): List<Session>    // changed sessions; save them by (pkg, start)
  val currentStart: Instant?                     // the friction timer, shared across target apps
  fun sessionMinutes(): Double
}
object OpenCounter { fun decayed(opens: List<OpenEvent>, now: Instant, halfLife: Duration): Double }

enum class InterventionId { TIME_BAR, HAPTIC_PULSE, TINT_FADE,
                            OPEN_PAUSE, WIND_DOWN, STOPPING_POINT, SOFT_LANDING }
data class InterventionDecision(val id: InterventionId, val variantId: String, val params: Map<String, Double>)
data class SessionContext(val pkg: String, val sessionStart: Instant, val inputs: FrictionInputs)
class InterventionPolicy(config: AppConfig, bandit: VariantSelector, prompts: PromptCatalog) {
  fun onOpen(ctx: SessionContext): List<InterventionDecision>
  fun onTick(ctx: SessionContext): List<InterventionDecision>   // called ~every second while in a target app
  fun onDismissed(id: InterventionId, ctx: SessionContext): List<InterventionDecision> // OPEN_PAUSE, STOPPING_POINT
}

data class BanditArm(val interventionId: InterventionId, val variantId: String, val alpha: Int, val beta: Int)
data class BanditState(val arms: List<BanditArm>, val recent: Map<InterventionId, List<String>>) // recent: oldest first
class VariantSelector(config: BanditConfig, random: kotlin.random.Random) {  // Thompson sampling, Beta(1,1) at start
  fun pick(id: InterventionId, variants: List<String>): String     // records the pick as shown
  fun reward(id: InterventionId, variant: String, helped: Boolean)  // rating or dismissal
  fun export(): BanditState                                        // for Room
  fun restore(state: BanditState)
}
object CatalogParser { fun prompts(json); fun suggestions(json); fun quests(json); fun categories(json) }

data class DayUsage(val date: LocalDate, val appMinutes: Map<String, Int>,
                    val activeIntervals: List<Pair<Instant, Instant>>)  // screen interactive / any foreground
fun DayUsage.minutesIn(packages: Set<String>): Int
interface GoalMetric { val type: String; fun isMet(day: DayUsage, history: List<DayUsage>, params: JsonObject): Boolean }
class GoalMetricRegistry(metrics: List<GoalMetric>) {          // bad params or an unknown category throw IllegalArgumentException
  fun get(type: String): GoalMetric                            // unknown type: IllegalArgumentException naming the known ones
  companion object { fun create(categories: CategoryCatalog, clock: Clock): GoalMetricRegistry }
}

class ForgivingProgress(config: ProgressConfig, clock: Clock) {  // today is never judged; no streaks
  fun goodDaysThisMonth(days: List<DayUsage>, targetPackages: Set<String>): Int    // pass from a week before the 1st
  fun weeklyTrend(days: List<DayUsage>, targetPackages: Set<String>): WeeklyTrend? // null: too few days
  fun weeklyGain(days: List<DayUsage>, targetPackages: Set<String>, weekStart: LocalDate): Int? // for submit_weekly_gain
}
data class WeeklyTrend(val direction: TrendDirection /* LESS, SAME, MORE */, val halfHours: Int)
object WeeklyGain { fun halfHours(thisWeekMinutes: Int, lastWeekMinutes: Int): Int }  // rounding only

data class SuggestionDone(val suggestionId: String, val at: Instant, val id: Long = 0)
data class QuestStatus(val questId: String, val weekStart: LocalDate, val count: Int, val target: Int) { val completed: Boolean }
class QuestRules(clock: Clock) {
  fun weekStart(): LocalDate                                   // Monday, clock zone
  fun progress(quests: List<Quest>, done: List<SuggestionDone>, opens: List<OpenEvent>): List<QuestStatus>
}

data class Insight(val ruleId: String, val strength: Double, val args: Map<String, Int>)  // strength 0..1, no text
data class WeekData(val days: List<DayUsage>, val previousDays: List<DayUsage>,   // already cut to the target apps
                    val sessions: List<Session>, val opens: List<OpenEvent>, val zone: ZoneId)
interface InsightRule { val id: String; fun evaluate(data: WeekData): Insight? }  // register in InsightRuleRegistry
class WeeklyReflection(config: AppConfig, clock: Clock, catalog: InsightCatalog) {
  // Reflection(insights: at most insights.maxCount, strongest first; experiment: one from insights.json)
  fun build(days: List<DayUsage>, sessions: List<Session>, opens: List<OpenEvent>,
            targetPackages: Set<String>): Reflection   // pass at least 14 days; today is left out
}
object PlanSchedule { fun week(installDate: LocalDate, today: LocalDate): Int; fun rampMultiplier(week: Int, c: PlanConfig): Double
                      fun isObservation(week: Int, c: PlanConfig): Boolean }
data class ZoneKey(val day: DayOfWeek, val hour: Int, val pkg: String)   // ZoneKey.of(pkg, at, zone)
object DangerZones {
  fun compute(opens: List<OpenEvent>, sessions: List<Session>, config: ZonesConfig, zone: ZoneId): Set<ZoneKey>
}
```

**Demo time.** `AppContainer.clock` is always a `DemoClock`, which is the real time until demo mode starts.
Android's usage event timestamps are real time, so sensing has to pass them through `DemoClock.toClockTime`
before they reach the engine or Room (#13).

**Sessions and friction.** A break shorter than `session.gapSeconds` does not end a session and counts
toward its length. Sessions are recorded per app and never overlap, but the friction timer keeps running across
target apps. Event times come from the injected `Clock`, and sensing sends `AppClosed` on screen off.
`FrictionModel.level` is `weights.session × min(minutes / friction.sessionFullMinutes, 1) +
weights.opens × min(opensToday / friction.opensFull, 1) + weights.dangerZone` (only in a danger zone),
clamped to 0..1.

**Interventions.** A decision with `TIME_BAR` or `TINT_FADE` is a layer: it is returned on
every tick while it should be on. Every other decision is returned once and is shown when it arrives.

| Intervention | When | Params |
|---|---|---|
| `TIME_BAR` | every tick, also in the observation week | `minutes`, `progress` (0..1 toward the stopping point) |
| `HAPTIC_PULSE` | every `haptic.intervalMinutes`, also in the observation week | `pulse` |
| `TINT_FADE` | from `fade.startMinutes`; `fade.maxAlpha` × fade progress × level | `alpha` |
| `OPEN_PAUSE` | on every open; `openPause.seconds` interpolated by level | `seconds` |
| `WIND_DOWN` | once, `windDown.leadMinutes` before the stopping point | `minutesLeft` |
| `STOPPING_POINT` | once, at `stoppingPoint.minutes`, minus `stoppingPoint.dangerZoneEarlyMinutes` in a danger zone | `minutes` |
| `SOFT_LANDING` | after every dismissed open pause, and once per session after the stopping point | |

Within a session the stopping point only moves earlier: leaving a danger zone doesn't move it back.
"Once" is per session, identified by `SessionContext.sessionStart`, and is kept in memory. An intervention
without prompts in the catalog has the `variantId` `default`.

**Variants.** `pick` leaves out up to `bandit.noveltyWindow` recently shown variants, but always keeps at
least two eligible so that ratings still matter (with only two variants they alternate). The app can
rebuild `recent` from `InterventionShow`.

**Catalogs** (`assets/catalog/`, wording only through string keys):
`prompts.json` `{id, intervention, textKey}` (the `id` is the bandit's variant id; soft landing texts take the
suggestion as `%1$s`) · `suggestions.json` `{id, titleKey, nextKey, hobbies?}` (`hobbies` holds onboarding hobby ids;
`SuggestionOrder` lists a matching suggestion first) · `quests.json`
`{id, titleKey, suggestionIds?, openOutcome?, weeklyTarget}` (at least one of the two) · `categories.json`
`{id, packages}`.

**Quests** count steps in the current week (Monday to Sunday, local time): each suggestion in `suggestionIds`
marked done, and each open that ended with `openOutcome` (`let_it_go` counts `DISMISSED`, "I don't need this
now"). The count stops at `weeklyTarget`, and every week starts again at 0. The Quests screen records a
suggestion at most once per local day, and saves the computed counts to `QuestProgress` while it is open.

**Forgiving progress.** A good day has no time in the target apps, or less than the average of the seven days
before it (at least `progress.minHistoryDays` of them with data). "Good days this month" counts them from the 1st
to yesterday; a day in between that isn't good doesn't reset anything. The weekly trend compares the seven
full days before today with the seven before those (daily average of the days with data × 7, at least
`progress.minDaysPerWeek` days each) and reports the difference rounded to half-hours (`SAME` when it rounds to
0). `WeeklyGain.halfHours` rounds the minutes gained the same way (nearest half-hour, a quarter-hour rounds up)
and gives 0 for a week with more time. Submit `ForgivingProgress.weeklyGain`, which uses the same scaled weeks,
so the group sum agrees with each person's own trend.

**Weekly insights.** This week is the seven full days before today, last week the seven before those. The
rules are the hour with the longest sessions, the weekday with the most opens, and less time per day than
last week (a worse week says nothing). Small differences and ties are left out (`insights.min*`). The
experiment follows the strongest insight, or is a general one, and rotates on Mondays. It can also change
on another day when the strongest insight does, so save the one the person tries. The app renders text from
`ruleId` + `args` and from the experiment's `textKey`.

**Danger zones** are weekday × hour × app buckets in local time. A bucket's size is its session time (a session
that crosses an hour is split). The result keeps the buckets at or above `zones.minPercentile` of all used ones,
and at most `zones.topN` of those. Opens only break ties, and running sessions are not counted.

**The 8-week model.** `week = floor(daysSinceInstall / 7) + 1`. Week 1 (`plan.observationDays`) shows
only the time bar and haptics. From week 2 to week `plan.weeks` (8) the friction multiplier ramps
linearly from `plan.rampStart` to 1.0, so habits get the roughly 66 days they need to form. After
week 8 the multiplier stays at 1.0 and the plan says "step one done". The final level is
`FrictionModel.level × rampMultiplier`. It sets the pause length and the tint's strength. There are no
per-intervention thresholds: only the observation week holds interventions back.

**Goal metric types (v1):**

| `metric_type` | Params | Met when |
|---|---|---|
| `app_max_minutes` | `{ "package": "com.instagram.android", "maxMinutes": 60 }` | minutes for that app ≤ max |
| `category_max_minutes` | `{ "category": "social", "maxMinutes": 180 }` | the category's total ≤ max (categories in `catalog/categories.json`) |
| `curfew` | `{ "from": "23:00", "to": "05:00" }` | no active interval overlaps the window |
| `improve_vs_last_week` | `{ "category": "social", "weeklyMinutes": 30 }` | today ≤ the average of the previous 7 days − weeklyMinutes / 7 (days with data; none = not met) |

A curfew that crosses midnight is checked inside the calendar day, in the clock's zone: 00:00 to `to` and `from`
to 24:00. So a day is final right after its midnight, and the early hours of a night count for the next day.
`DayUsage.activeIntervals` must hold every interval that overlaps the day, including one that started the
evening before.

## Sensing (#13)
- **Flow:** the service reads resume events. `TargetEvents` (over `ForegroundTracker`) turns them into
  `AppOpened`/`AppClosed` for the targets in `SettingsStore`, and `UsageMonitor` passes them to `SessionTracker`,
  then saves every changed session and each open (outcome `IGNORED` until #15 sets it) through `LocalRepository`.
- **Times:** live opens and sessions are stamped with the injected `Clock` when they are detected (about 1 s late),
  so the faster demo clock works. Only the `UsageStatsManager` query range uses `AppContainer.wallClock`.
  Backfilled history keeps the events' own (wall-clock) times.
- **Opens:** every entry into a target is an open, including a direct switch from one target to another and a
  return within `session.gapSeconds` (the session itself resumes).
- **`SensingEvent`** (for #16): `Opened(context, openId)`, `Tick(context)` on every poll while a target is in front
  (about every `poll.activeMs`), and `Closed(pkg, at)`. The `SessionContext` holds the friction timer, the decayed
  opens since local midnight, the plan week (`PlanSchedule.week` from the install date, week 1 without one) and
  whether now is in a danger zone. The flow is hot and drops the oldest events when a collector falls 64 behind.
- **Danger zones** come from the last `zones.historyDays` days, on start and at each day rollover.
- **Start** (each time the service starts; safe to repeat): close orphaned running sessions (end = the first
  screen off or other app after their start in the usage events, else now), import the history once
  (`Settings.historyImported`: `queryEvents` from 0, replayed by `HistoryReplay` with the targets of that moment,
  saved in one transaction that skips opens already saved), roll over, then pick up a target already in front
  (the newest resume of the last day). The import waits until onboarding is done (install date set), so it
  uses the chosen targets even when a reboot starts the service mid-onboarding. Monitor calls finish even when the poll is cancelled
  (`NonCancellable`), so Room and the in-memory state agree.
- **Locked days** (ADR 0007): `AccessGate` saves the first locked day, and the next monitor start turns the locked
  period into `Settings.unmonitored`. Those days get no `DailySummary`, so they are "no data", never good days.
- **Day rollover** is checked on every poll. It writes a `DailySummary` (`DailySummaries.build`) for each finished
  day after the newest saved one (or from the install date or oldest session, whichever is first), and reloads danger zones and today's opens.
- **Boot:** `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) starts the service when usage access is
  granted. Every poll, callback and start step is caught and logged; release builds log only the exception type.
- **Config** comes from `AppContainer.config` (see "Configuration & env vars").

## Sensing findings (spike #3)
- **Latency:** opens are detected after 0.14 to 0.6 s and exits after 0.72 to 0.75 s on a Galaxy S24+
  (SM-S926B, Android 17, One UI 9). On an API 37 emulator, opens take 0.1 to 1.1 s. The time is the poll
  interval (1.5 s while idle) plus the time the system takes to write the event.
- **Samsung:** Samsung freezes the app's process in the background while no foreground service runs. Once
  the service starts, polling worked through the whole test with no battery settings changed. Long runs
  may still need "Never sleeping apps" (#13 checks this).
- **Screen off:** the service listens for `ACTION_SCREEN_OFF`/`ON` (runtime receiver) and stops polling
  while the screen is off. The first poll after the screen comes back on covers the whole gap, and the
  tracker resets, so the next resume counts as a fresh open.
- **Late events:** the system can write an event with a timestamp before a query that already ran. Each
  query re-reads `poll.queryOverlapMs`, and `EventWindow` drops events it already returned.
- **Touch-through:** Android 12+ only passes touches through an untrusted overlay whose **window**
  `LayoutParams.alpha` is ≤ 0.8. The tint's strength comes from the window alpha, not the colour alpha.
- **Hidden overlays:** some system screens (Settings, permission dialogs) hide non-system overlays, so the
  tint isn't visible there. That's expected.
- **Insets:** on Android 11+ a `MATCH_PARENT` overlay doesn't cover the navigation bar, so `OverlayManager`
  sets `fitInsetsTypes(0)` and the short-edges cutout mode.
- **One window, fixed alpha:** the ambient window stays at alpha 0.8 and each layer sets its own view alpha
  (the tint's is `alpha / 0.8`), so the tint's visible strength equals the decision's `alpha`, capped at 0.8.
  Opacities of one app's overlay windows add up, so there is a single `OverlayManager` per process
  (`AppContainer.overlay`), shared by the service and the Debug screen.
- **Android 14+:** `startForeground` passes `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, and the manifest declares
  `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. A service that isn't exported can only be started from the app, so
  `adb shell am start-foreground-service` fails. Use the Debug screen.

## Cards (#15)
- `CardController.show(decision, pkg)` maps an `InterventionDecision` through `CardMapper` (the prompt from
  `prompts.json`, a pause length from `params["seconds"]` or `openPause.minSeconds`) and adds a touchable,
  non-focusable overlay window: the breath pause covers the screen, the wind-down chip sits at the top, the stopping
  point and soft landing at the bottom, so the app around them stays usable. One window per kind; a new one replaces
  it. Without the overlay permission it shows nothing and returns false.
- Swipe to close (#73, `cards/SwipeToClose.kt`): the wind-down chip swipes off left, right or up
  (`Modifier.swipeToClose`); the stopping point and soft landing drag down (`Modifier.dragDownToClose`, a nested-scroll
  connection so the sheet's own scroll keeps working). Past 35% of the card or on a fling it leaves, otherwise it
  springs back (`SwipeDismiss`). A swipe calls the same `CardActions.onClose` as the close button, so it is recorded
  as `dismissed` and the soft landing still follows.
- A `ComposeView` in a service window needs a lifecycle: `OverlayLifecycleOwner` gives it a `LifecycleOwner` and a
  `SavedStateRegistryOwner`. `CardViewModel` is a plain class (a service has no `ViewModelStoreOwner`).
- Writes go through `CardRecorder` (`RoomCardRecorder` → `LocalRepository`): the `InterventionShow` when the card is
  on screen, its rating ("This helped" / "Annoying", tap again to clear), `dismissed` when the card is closed (close,
  "Not now", the stopping point's OK) or "I don't need this now" is tapped, the outcome of the pause's open
  (`show(decision, openId)` updates the `OpenEvent` sensing saved: `DISMISSED` for "I don't need this now",
  `INTENTIONAL` for "Open anyway"; leaving without a choice keeps `IGNORED`) and `SuggestionDone` when a soft landing
  is accepted.
- "I don't need this now" opens the home screen (the overlay permission allows a background start). The soft
  landing's suggestion comes from `SuggestionPicker` (seeded `Random`).
- `CardController.onOutcome` reports `(interventionId, variantId, helped)` once per show: the first rating
  (`HELPED` = helped) or "I don't need this now" (helped), whichever comes first. `onDismissed(id)` reports a card
  that ended with `CardExit.WENT_HOME` or `DISMISSED` (not "Open anyway" or "I'll do it"). `show` must run on the main
  thread and never throws; it returns false when nothing was shown.

## Intervention wiring (#16)
- `UsageMonitorService` restores the bandit (`BanditStore.restore`), subscribes `InterventionCoordinator` to
  `UsageMonitor.events` on the main thread, and only then calls `monitor.start()`, so a target already in front is seen.
- `InterventionCoordinator` (`overlay/`) is thin glue: `Opened` → `policy.onOpen` (cards left from before are
  hidden first; the pause gets the `openId`), `Tick` → `policy.onTick` (the ambient decisions go to
  `OverlayManager.render` on every tick, cards are shown when they come), `Closed` → ambient cleared and every card
  but the soft landing hidden. `CardController.onDismissed` → `policy.onDismissed` with the latest context, whose
  answer (the soft landing) is shown. It renders through `InterventionSurface` (`AndroidInterventionSurface` in the
  app, a fake in tests).
- Every shown intervention is an `InterventionShow`: cards record their own; the coordinator records each ambient
  layer (time bar, tint) once per session (`sessionStart`) and each haptic pulse.
- `BanditStore` keeps `VariantSelector` in Room: `restore` loads the `BanditArm`s (Room's `Double` counts rounded to
  the engine's `Int`) and rebuilds `recent` from `InterventionShow`, oldest first; each `CardOutcome` calls `reward`
  and upserts that arm. Writes run in a scope that logs failures and never throws.

## Free period, Plus and referrals (planned)
Read [ADR 0007](decisions/0007-free-period-plus-and-referrals.md) first (it supersedes the gift parts of ADR 0006). The
plan PR is `docs/plus-pivot-plan`.

**Clemi the clementine** (built in #75, #76, #78). The mascot is `Clemi` (`ui/components/Clemi.kt`), with growth stages
0..4 drawn from the same 64 × 64 viewbox. It's only visual: there is no harvest. It ripens at plan week 4 with 20 good
days, which is also the rule that qualifies an invited friend. The mouth goes by art stage (after `clemiArtStage`) from sad (0 and 1) to flat (2) and a
soft smile (3), and the ripe stage (4) follows the mood (`clemiLook` in `ClemiLook.kt`). Clemi is a clementine, but the
code, packages and config keys still say mandarin (`MandarinGrowth`, `MandarinCard`, `ui/mandarin/`, `mandarin.*`), so
open PRs don't clash (#106).
```kotlin
data class MandarinState(
    val stage: Int,               // 0..lastStage, already max(stored, computed)
    val goodDays: Int,            // good days since install, today excluded
    val goodDaysToNext: Int?,     // null when ripe or when only the plan week holds it back
    val nextStageWeek: Int?,      // the plan week that allows the next stage, once the good days are there
    val grew: Boolean,            // computed stage > storedMaxStage: play the animation, then save
    val ripe: Boolean             // at the last stage
)
object MandarinGrowth { fun state(goodDays: Int, planWeek: Int, storedMaxStage: Int, c: MandarinConfig): MandarinState }
```
- Computed stage = `min(the highest i with goodDays ≥ stageGoodDays[i], the highest i with planWeek ≥ stageMinWeek[i])`,
  with `stageGoodDays` [0,3,7,13,20] and `stageMinWeek` [1,1,2,3,4]. Good days use
  `ForgivingProgress.goodDays(days, targets, installDate, today)`. The lists must be the same length, ascending and start
  at 0 and week 1, or `ConfigOverrides` keeps both.
- **It never shrinks:** `SettingsStore.mandarinMaxStage` keeps the highest stage shown (demo mode has its own value,
  reset by every demo start and restored by `stopDemo`).
- The Today card (`ui/mandarin/MandarinCard.kt`) shows the stage and "N more good days" or "opens in week N", and an
  **Invite a friend** link at every stage, from day 1 (the invite screen). There is no harvest. `GiftKind`, `GiftRules`, `GiftConfig` and `gift.*` are
  removed.
- **Ripe card (#84).** When the clementine is ripe, the Today card also shows **Share my ripe Clemi**. `RipeCard.kt` draws a
  1080 × 1080 card (Clemi, "My clementine is ripe", the app name) into an `ImageBitmap` with `CanvasDrawScope` and the shared
  `drawClemiMascot`, writes it to the single cache file `cache/share/clemi-ripe.png` and opens an `ACTION_SEND image/png`
  chooser. The file goes through the `androidx.core` `FileProvider` (`${applicationId}.fileprovider`, not exported,
  `res/xml/file_paths.xml` with only `share/`), so there is no new permission and nothing is sent to the server. The card
  text is only words from `strings.xml`: never usage numbers, apps, minutes, the referral code or a link.

**Access rule** (built in #98; `engine/access/`, pure):
```kotlin
enum class AccessReason { FREE, BONUS, PLUS, LOCKED }
data class AccessState(val allowed: Boolean, val reason: AccessReason, val freeDaysLeft: Int)  // days incl. bonus
object Access {
    fun state(installDate: LocalDate, today: LocalDate, bonusDays: Int, plusUntil: Instant?, now: Instant,
              c: AccessConfig): AccessState
}
data class AccessConfig(val freeDays: Int = 28)          // access.freeDays
data class ReferralConfig(val bonusDays: Int = 7)        // referral.bonusDays (the server stores its own copy)
```
- `freeDaysLeft` counts the free and bonus days still left, today included, also while Plus is active. It is never below 0.
- Allowed while `days since install < freeDays + bonusDays` (day 0 is the install day, so days 0..27 are free) or while
  `plusUntil > now`. `reason` is `PLUS` when Plus is active, `FREE` inside the 28 days, `BONUS` inside the bonus days,
  else `LOCKED`.
- `installDate` and `today` use the app clock (the demo clock in demo mode); `plusUntil` is real time and is compared
  with the wall clock, like `PlusRepository` does today.

**Access gate** (`app/.../access/AccessGate.kt`): `state: Flow<AccessState>` from `SettingsStore` (install date and the
cached `plusUntil` and `bonusDays`) and the clock, re-checked every minute and whenever settings change. Before
onboarding stores an install date the app is allowed. Demo mode leaves the Plus and referral cache as it is. The gate
is in `AppContainer.accessGate`. It is applied (#83) through the small functions in `access/EntryGates.kt` at:
- `AppRoot`: `READY` and allowed shows the app; `READY` and locked shows only the **paywall** (`ui/plus/`): the Plus
  screen, the invite screen and, in demo mode or after the 5 version taps, the demo controls.
- `UsageMonitorService`: when the gate locks it clears the overlay (`OverlayManager.clear()`, also any card) and stops
  itself, which stops `FriendsListener` too. It doesn't start while locked.
- `BootReceiver` doesn't start the service while locked; `GoalSyncWorker` skips goal sync while locked.
- Buying Plus or earning a bonus week writes the cache, the gate opens, and the app starts the monitor again.

**Plus and referral contract** (`data/remote/PlusRepository.kt`, `data/remote/model/Plus.kt`, built in #100):
```kotlin
enum class PlusSource { DEMO, GIFT }                     // GIFT only for old 0005 rows
enum class PlusPlan(val id: String) { MONTHLY("monthly"), YEARLY("yearly"), ORGANISATION("organisation") }
data class ReferralSummary(val invited: Int, val qualified: Int, val bonusDays: Int)
data class AccessInfo(val plus: PlusStatus, val referrals: ReferralSummary)
interface PlusRepository {
    val status: StateFlow<PlusStatus>
    suspend fun refresh(): Result<AccessInfo>                       // my_access(); writes the phone's cache
    suspend fun demoSubscribe(plan: PlusPlan): Result<PlusStatus>   // no payment; writes the cache
    suspend fun myReferralCode(): Result<String>                    // the same code every time
    suspend fun useReferralCode(code: String): Result<Unit>         // onboarding only; own_code, already_invited, invalid_code
    suspend fun reportQualified(): Result<Unit>                     // safe to call again
}
```
- `SettingsStore` caches `plusUntil`, `bonusDays`, `inviteCodeUsed` (so onboarding doesn't send it twice) and
  `qualificationReported`. `refresh()` runs on every app start and when the paywall opens; a failure keeps the cache.
- `createGift`, `redeemGift`, `myGifts`, `GiftCode`, `GiftKind` and `GIFT_NOT_FOUND` are gone. `ALREADY_REDEEMED` became
  `ALREADY_INVITED`; `OWN_CODE` has new text. `invalid_code` from `use_referral_code` becomes `INVITE_NOT_FOUND` (the
  group message would talk about a group invite).
- `SupabasePlusRepository` takes the `SettingsStore` and writes the cache itself, after a call that succeeded:
  `refresh()` writes `plusUntil` and `bonusDays`, `demoSubscribe` the end date, `useReferralCode` `inviteCodeUsed` (also
  on `already_invited`, the server already has an inviter), `reportQualified` `qualificationReported`. A failed call
  writes nothing. `FakePlusRepository` does the same when given a `SettingsStore`.

**Qualification report** (`sync/`, built in #102): `ReferralReporter` works out the clementine like the Today screen (good days since
install, plan week, stored max stage). When it's ripe, an invite code was used and nothing was reported yet, it calls
`reportQualified()` and saves `qualificationReported`. It runs on app start, from `GoalSyncWorker` and when Today shows
a ripe clementine. It and Today share `mandarin/CurrentMandarin.kt`, and it also reports in demo mode. It runs **even while the gate is locked**, so a friend who becomes ripe on their last free day is still
counted. A failure retries on the next run.

**Screens and routes:**
- `plus` (Plus screen, built in #79, `ui/plus/PlusScreen.kt` + `PlusViewModel`): three plans from `plus.*` with their
  period (Plus €3.99/month, €29.99/year with "save 37%", Organisation €2 per user per year), one
  **"Start Plus (demo, no payment)"** button per plan (`demoSubscribe(plan)`, one at a time), a line that no payment is
  taken, "You have Plus until <date>" (cached `plusUntil`, wall-clock zone) or "N free days left" (`AccessGate`, bonus
  included), and an **Invite a friend** link. No card, billing or payment fields. "Save N%" is worked out from the two
  prices (engine `plus/savePercent`: first number in each string, rounded down, hidden when there is none or no saving). The screen
  refreshes on open; offline or on a network error it shows a Plus-specific line and the buttons stay usable. The
  paywall shows the same screen (`PlusRoute(key = "paywall")`), with its invite link going to the paywall's invite page.
- `invite` (replaces `gifts`, built in #80), open from day 1 and reachable from the clementine card, the Plus screen and the
  paywall: your code, **Share** through the `ACTION_SEND` sheet with
  `clemio://invite/{code}`, and "N friends joined, M qualified, +X days earned". Never who. `InviteRoute` (used by the
  graph and by the paywall) connects the screen to `InviteViewModel`, which reads
  `myReferralCode()` and `refresh()` together each time the screen comes to the front; a failed refresh keeps what was
  shown, and only a missing code is an error (with a retry; `OFFLINE` has its own invite text).
- Onboarding (#80) has an optional "Have an invite code?" card on the last step, the only place to enter a code. An
  **Apply** button calls `useReferralCode` and shows the result under the field (`own_code`, `already_invited`,
  `invalid_code` and offline are messages that never block the step); a code that was typed but not applied is sent
  once, in the background, when the person taps Go. `already_invited` counts as done (the server has an inviter). The
  link `clemio://invite/{code}` (replaces `gift/{code}`) fills the field during onboarding without moving the person
  off their step: `MainActivity` hands the launching link and new links to `AppRoot`, which gives an invite code to
  `OnboardingViewModel.onInviteLink` and consumes that link (other links wait for the graph). The typed code and the
  link already used are kept in the `SavedStateHandle`. Opened after onboarding, the link shows a short "invite codes
  are entered when you start" message above the normal invite screen.

**Demo week jump** (#81, changed in #101). The buttons are **Week 1 / 3 / 4 / 5**. `jumpToWeek(n)` sets the demo install
date to `today - 7 × (n - 1)` and seeds the `n - 1` weeks before today **and the week before install**, so the first days
can be judged. Week 4 shows a ripe clementine (at least 20 of 21 days good) and week 5 shows the paywall unless Plus or
bonus weeks are cached. The last 7 days keep the evening danger zone and the 18:00 insight. Each older week is flat:
every day has the same total, 125 minutes for the week before the last one and 5 more per week further back, so every
day since install is below the average of the 7 before it. With the default config: week 1 → stage 0, week 3 → stage 3 (14 good
days), week 4 → ripe (21), week 5 → `LOCKED`. After a jump the reflection's second insight is the drop since last
week (47 minutes a day) instead of the most opened day. "Load sample data again" still gives week 3 with 7 days.

## Data model

### Local (Room, never leaves the device)
`OpenEvent(id, pkg, at, outcome: DISMISSED|INTENTIONAL|IGNORED)`, `Session(id, pkg, start, end)`,
`InterventionShow(id, interventionId, variantId, at, dismissed, rating: HELPED|ANNOYING|null)`,
`BanditArm(interventionId, variantId, alpha, beta)`, `SuggestionDone(id, suggestionId, at)`,
`QuestProgress(questId, weekStart, count)`, `DailySummary(date, appMinutesJson, intentionalOpens, totalOpens)`.
`DataStore` holds the install date, target packages, chosen hobby, demo mode (with its start time and the real
install date), the user's overrides of config values and the experiment being tried this week, and (planned) the
clementine's highest stage reached, `mandarinMaxStage`, with a separate demo value.

- Code: entities and DAOs in `data/local/db/`, the app-side types the engine has no type for yet in
  `data/local/model/`, and explicit mappers in `data/local/Mappers.kt` (no TypeConverters). Times are epoch millis
  from the injected `Clock`, dates are `toEpochDay()`, enums are stored by name. A row whose intervention id is no
  longer in `InterventionId` is skipped on read.
- `LocalRepository` is the only door to Room and speaks engine types. Time ranges are half-open. `saveSession`
  upserts by `(pkg, start)` (unique index). `sessionsBetween` returns the sessions that overlap the range, running
  ones included.
- `DayUsage` for a date comes from the day's sessions through the engine's `DayUsages.forDate`: sessions are cut
  at local midnight, a running session counts up to now, minutes are rounded down, and the active intervals are the
  cut sessions. `DailySummary` is stored separately for open counts. A past day counts as recorded only if it
  has sessions or a `DailySummary` (the Today screen leaves other days out of good days and the trend), so
  sensing saves a summary for every monitored day, from the install date (or the oldest session) on, days without
  target app use and missed rollovers included. A session left running (null end) after the process died would
  count up to now on every day since, so sensing closes orphaned sessions on start.
  `observeDayUsage` re-emits on session writes only.
- `SettingsStore` (Preferences DataStore) exposes `settings: Flow<Settings>` (including `historyImported`, the goal sync's
  `hiddenNameDay`, `submittedResults` and `submittedGains`). Target packages fall back to
  `targets.defaultPackages`. Config overrides are stored as a JSON object in the `ConfigOverrides.merge` format.
- The schema is version 1 with `fallbackToDestructiveMigration()`: a schema change wipes local history until real
  migrations are added.

### Remote (Supabase Postgres)
```
profiles(id uuid pk = auth.uid, display_name text, created_at)
app_config(key text pk, value jsonb)                                  -- e.g. group.maxMembers = 6
groups(id uuid pk, name text, emoji text, invite_code text unique, created_by uuid, created_at)
group_members(group_id, user_id, joined_at, pk(group_id, user_id))
goal_templates(id text pk, metric_type text, params jsonb, title_key text,
               default_duration_days int, default_required_days int, success_rule text, active bool)
group_goals(id uuid pk, group_id, template_id, params jsonb, start_date date,
            duration_days int, required_days int, success_rule text, status text)  -- active|succeeded|ended
daily_results(goal_id, user_id, day date, met bool, show_name bool, pk(goal_id, user_id, day))
weekly_gains(group_id, user_id, week_start date, half_hours int, pk(...))  -- no SELECT policy
feed_events(id bigserial, group_id, type text, actor_id uuid null, payload jsonb, created_at)
reactions(event_id, user_id, kind text check in ('clap','fire','strong'), pk(event_id, user_id, kind))
encouragements(id bigserial, group_id, from_user, to_user, template_key text, created_at)
-- 0005_plus_gifts.sql (#77, ADR 0006)
plus_entitlements(user_id uuid pk = auth.uid, plus_until timestamptz, source text check in ('demo','gift'), updated_at)
-- 0006_referrals.sql (#100, ADR 0007): gift_codes and its RPCs are dropped
referral_codes(user_id uuid pk = auth.uid, code text unique, created_at)
referrals(invitee_id uuid pk, inviter_id uuid, joined_at, qualified_at timestamptz null, bonus_days int null,
          check (invitee_id <> inviter_id), check ((qualified_at is null) = (bonus_days is null)))
```
**`success_rule` values:**
- `all_members_same_day`: a day counts when every member met the goal that day. This is the
  default and drives "4/7 days". Only members who had joined by that day (`joined_at::date`) count, so
  someone joining mid-goal doesn't undo days already counted.
- `each_member_n_days`: each member must reach `required_days` on their own. `daysDone` is the slowest
  member's count.
- A new rule is a new `WHEN` branch in `goal_days_done` (`0004_goals_feed.sql`). A goal with an unknown rule
  still gets `goal_met` events, but no progress.

**Privacy rules (enforced by schema and RLS):**
- No minutes, package names or diagnosis ever reach the server.
- Members can read only their own groups' rows.
- `daily_results` is readable only by the user it belongs to, not by other members, so a missed day
  stays private. Group progress reaches the phones through feed events.
- `daily_results` and `weekly_gains` can be inserted or updated only by the user they belong to.
  `daily_results` is written directly by the app, only for goals of the user's groups and only for
  days inside the goal's window; `weekly_gains` only through the `submit_weekly_gain` RPC.
- Clients never write `groups`, `group_members`, `group_goals` or `feed_events` directly. RPCs and
  triggers do. Policies use the `security definer` helper `is_member(group_id)`.
- `weekly_gains` has no SELECT policy. The only sum that leaves the database is the one frozen in the
  week's `weekly_recap`, taken once at least `recap.minMembers` members submitted; `group_weekly_gain`
  returns that same number. A live sum could be differenced to get one person's gain.
- `start_goal` overrides only a template's numeric params, so no free text or app name chosen by a user
  reaches the group.
- A missed day never creates a feed event.
- `plus_entitlements`: a user selects only their own row. Clients write it only through `demo_subscribe`.
- `referral_codes` and `referrals` have RLS on, no policy and no grant: the app reads only `my_referral_code()` and
  `my_access()`, which give counts, never who. They hold no usage, good days or stage; `qualified_at` says only that the
  friend reached a ripe clementine (ADR 0007).
- When `show_name = false`, the feed event's `actor_id` is null and the app shows "Someone in the
  group…".

## API contracts (Supabase)
| Call | Kind | Contract |
|---|---|---|
| Sign in | `auth.signInAnonymously()` | Then upsert `profiles.display_name` |
| `create_group(name, emoji)` | RPC → `groups` row | Creates the group, adds the caller as a member, writes `member_joined` and generates a 6-character `invite_code` with no look-alike characters (`ABCDEFGHJKMNPQRSTUVWXYZ23456789`). Raises `invalid_name` (blank or over 40) and `invalid_emoji` (over 16). |
| `join_group(code)` | RPC → `group_id` | Code is case-insensitive and whitespace is ignored. Raises `invalid_code`, and `group_full` when members ≥ `app_config.group.maxMembers`. Idempotent for an existing member (no new event); otherwise writes `member_joined`. |
| `leave_group(group_id)` | RPC | Removes the caller; deletes the group when nobody is left. No-op for a non-member. No feed event. |
| `start_goal(group_id, template_id, params?, duration?, required?)` | RPC → `group_goals` row | Member only. Starts today (server date) from an active template. `params` may override only the template's numeric keys, as whole numbers 1..1440 (text such as a package, category or curfew time always comes from the template); `duration` (1..56) and `required` default to the template's (`required` capped at `duration`). At most `goals.maxActivePerGroup` active goals; goals whose window has passed are set to `ended` first, so a missed goal frees its slot. Writes `goal_started {templateId, durationDays, daysNeeded}`. Raises `not_member`, `invalid_template`, `invalid_params`, `invalid_duration`, `invalid_required`, `too_many_goals`. |
| Submit day | upsert `daily_results` | A day after tomorrow (server date) raises `invalid_day`, as does an update that moves a row to another goal, user or day. A met day stays met (a later `met = false` is ignored). Trigger, only when `met` turns true: a `goal_met {templateId, day}` event (null actor when `show_name = false`). Then, for an active goal, it recounts by `success_rule`; a count above the last announced one writes `group_progress {daysDone, daysNeeded}`, and reaching `required_days` sets `status = succeeded` and writes `goal_completed`. A miss or a repeated result writes nothing. |
| `submit_weekly_gain(group_id, week_start, half_hours)` | RPC | Member only. Upserts the caller's own row. `week_start` must be a Monday, `half_hours` 0..336. Raises `not_member`, `invalid_week`, `invalid_half_hours`. |
| `group_weekly_gain(group_id, week_start)` | RPC → `int \| null` | Member only. The half-hours frozen in that week's `weekly_recap`, or null until it is posted. Later submissions don't change it. |
| `post_weekly_recap(group_id, week_start)` | RPC → `boolean`, idempotent | Writes `weekly_recap {weekStart, hoursGained}` (half-hours / 2, e.g. 4.5) once per group and week, but only once the week is over (`week_start + 7 <=` server date) and at least `recap.minMembers` members submitted, so the first phone can't post its own gain as the group's. Returns false until then, true once the recap exists. Any member's app calls it on Monday after submitting. |
| Feed | select `feed_events` + `reactions` | Realtime INSERT on `feed_events` filtered by `group_id`, and INSERT on `reactions` with no filter (it has no `group_id`; RLS limits it to your groups). Don't subscribe to reaction DELETEs: Realtime doesn't apply RLS to them. |
| Encourage | insert `encouragements(group_id, to_user, template_key)` (`from_user` defaults to `auth.uid()`) | Realtime on `encouragements` filtered by `to_user = auth.uid()` → local notification |
| `my_plus()` | RPC → rows `(plus_until, source)` | The caller's own row; no row for a person who never had Plus (the app reads that as Free). |
| `demo_subscribe(plan_id)` | RPC → `plus_until` | **No payment.** From 0006: `plan_id` is `monthly` (`plus.days`, 30), `yearly` or `organisation` (`plus.yearlyDays`, 365); in the demo organisation gives only the caller Plus. Adds the days to `greatest(now(), plus_until)`, `source = 'demo'`. Raises `invalid_plan`. (0005's `plus` value is no longer accepted.) |
| `my_access()` | RPC → `{plus_until, source, invited, qualified, bonus_days}` | The caller's Plus row (nulls without one), how many people used their code, how many qualified, and the sum of their stored `bonus_days`. |
| `my_referral_code()` | RPC → `code` | Creates the caller's code on the first call (invite-code alphabet and length), then returns the same one. |
| `use_referral_code(code)` | RPC → void | Case-insensitive, whitespace ignored. Sets the caller's inviter once. Raises `already_invited` (checked first, whatever the code), `invalid_code`, `own_code`. |
| `report_referral_qualified()` | RPC → void | For the caller's own `referrals` row: sets `qualified_at = now()` and `bonus_days = app_config referral.bonusDays (7)` once; later calls and callers with no inviter do nothing. The server trusts the app (ADR 0007). |

**Feed event types:** `member_joined`, `goal_started`, `goal_met`, `group_progress`,
`goal_completed`, `weekly_recap`. The payload holds only template and goal keys, the day and counts (goal
events always carry `goalId` and `templateId`). The app renders text from the string templates in `FeedRenderers`.

**RPC errors:** raised with SQLSTATE `P0001` and a stable code as the message (`not_authenticated`,
`invalid_name`, `invalid_emoji`, `invalid_code`, `group_full`, `not_member`, `invalid_template`, `invalid_params`,
`invalid_duration`, `invalid_required`, `too_many_goals`, `invalid_day`, `invalid_week`, `invalid_half_hours`,
`invalid_plan`, `own_code`, `already_invited`), which PostgREST
passes to the app to map to a friendly string.

**Dates:** `start_goal` uses the server's date (UTC) and late joiners are compared by `joined_at::date` (UTC),
while `daily_results.day` is the phone's local date, so these can differ by a day around midnight.

## Remote repositories
Screens, view models and the worker use these three classes and never touch supabase-kt. They live in
`app/.../data/remote/` (wire shapes in `dto/`, app types in `model/`, mapping in `RemoteMappers.kt`), are wired in
`AppContainer` and return `kotlin.Result` whose failure is a `RemoteError`. With no Supabase config every call fails with
`OFFLINE`.

```kotlin
class GroupRepository {
  suspend fun createGroup(name: String, emoji: String?): Result<Group>
  suspend fun joinGroup(code: String): Result<String>                // the group id; the server ignores case and spaces
  suspend fun leaveGroup(groupId: String): Result<Unit>
  suspend fun myGroups(): Result<List<Group>>                         // newest first
  suspend fun members(groupId: String): Result<List<Member>>          // oldest first; displayName is null until set
}
class GoalRepository {
  suspend fun templates(): Result<List<GoalTemplate>>                 // active ones; params are catalog data
  suspend fun startGoal(groupId, templateId, params: Map<String, Int>? = null, durationDays: Int? = null, requiredDays: Int? = null): Result<Goal>
  suspend fun activeGoals(groupId: String? = null): Result<List<Goal>> // status active; use Goal.lastDay, metricType null = template off
  suspend fun activeAndReachedGoals(groupId): Result<List<Goal>>       // active or succeeded, for the group screen
  suspend fun goalProgress(groupId): Result<Map<String, Int>>          // days counted per goal id, from the feed's progress events
  suspend fun submitDailyResult(goalId, day: LocalDate, met: Boolean, showName: Boolean): Result<Unit>
  suspend fun submitWeeklyGain(groupId, weekStart: LocalDate, halfHours: Int): Result<Unit>
  suspend fun groupWeeklyGain(groupId, weekStart: LocalDate): Result<Int?>   // null until the recap is posted
  suspend fun postWeeklyRecap(groupId, weekStart: LocalDate): Result<Boolean>
}
class FeedRepository {
  fun feed(groupId: String, limit: Int = 50): Flow<Result<List<FeedItem>>>   // newest first, with reaction counts
  fun refresh()                                                              // reads every open feed again (retry)
  suspend fun react(eventId: Long, kind: ReactionKind): Result<Unit>         // clap | fire | strong; twice is fine
  suspend fun unreact(eventId: Long, kind: ReactionKind): Result<Unit>
  suspend fun encourage(groupId, toUserId: String, templateKey: String): Result<Unit> // a string key, never free text
}
```

- **Errors.** The stable `P0001` message of an RPC becomes a `RemoteError.Kind`, through one map in `RemoteError.kt`:
  `group_full` → `GROUP_FULL`, `invalid_code` → `INVALID_CODE`, `not_member` → `NOT_MEMBER`, `too_many_goals` →
  `TOO_MANY_GOALS`, `invalid_template` / `invalid_params` / `invalid_duration` / `invalid_required` → `INVALID_GOAL`,
  `invalid_name` / `invalid_emoji` → `INVALID_GROUP`, `invalid_plan` → `INVALID_PLUS`, `own_code` →
  `OWN_CODE`, `already_invited` → `ALREADY_INVITED` (replaced `invalid_kind` and `already_redeemed`), `not_authenticated` → `AUTH`. A referral's `invalid_code` becomes `INVITE_NOT_FOUND` in `PlusRepository`. Each kind has a friendly string
  (`error_remote_*`). Other failures keep `NETWORK`, `AUTH` (401) or `SERVER`; `invalid_day`, `invalid_week` and
  `invalid_half_hours` are the caller's bugs and stay `SERVER`. To add a code, add it to that map and a string.
- **The feed flow.** It emits a `Result` after the first read and again on every live change: a new event, a reaction on an
  event that is on screen, a reconnect, the caller's own `react` / `unreact`, and `refresh()`. A failed read is a failure and
  the flow stays open, so the next change or a `refresh()` can recover. Live changes come from a `FeedChangeSource`
  (`RealtimeFeedChangeSource`: INSERT on `feed_events` filtered by `group_id` and INSERT on `reactions`, never DELETE; it
  reports every join of the channel, so a reconnect reads again). The feed signs in before the socket joins. If that
  connection fails, the feed keeps working without live updates until it is collected again. Reactions removed by other people show on the next
  read. Each `FeedItem` has counts per `ReactionKind` and the kinds the signed-in user gave, never other users' ids.
- **Privacy.** About the person, the DTOs the app sends (`DailyResultDto`, `ReactionDto`, `EncouragementDto`,
  `SubmitWeeklyGainArgs`, `WeekArgs` and the group RPC arguments) hold only ids, a day, `met`, `show_name`, rounded
  half-hours, a reaction kind and a string key. The one value a group chooses is the numeric target of a new goal:
  `startGoal(params: Map<String, Int>?)` sends whole numbers (such as `maxMinutes`) that override the template's, which
  the server accepts only for numeric keys the template has. It is a number the group agreed on, not a measurement, and
  no text can be sent. `OutgoingDtoPrivacyTest` pins the field names, so a new field fails the test until it is reviewed.
  `GoalTemplate.params` and `Goal.params` are catalog data read from the server (a package or a threshold the team set,
  or a number the group chose): the device evaluates them with `GoalMetricRegistry`, and nothing like them is read from
  the person's usage or sent back.
- **Goals and time.** `activeGoals` returns every goal with status `active`, including one whose window has passed but that
  the server has not marked `ended` yet (only `start_goal` does that). The last day of a goal still has to be evaluated
  after midnight, so callers decide with `Goal.lastDay` and `day in goal`.

## Daily goal evaluation (#21)
- **Who runs it.** `GoalSyncScheduler.schedule` (from `AppContainer.startGoalSync()` on every app start, only when Supabase
  is configured) plans a unique 24 h periodic `GoalSyncWorker` whose first run is the next local midnight plus
  `goals.evaluateDelayMinutes` (10, so sensing has saved the day), and one unique run right away for days a sleeping
  or offline phone missed. Both need a network. The worker returns `retry` only for a `NETWORK` error, does nothing in
  demo mode (the demo clock is faster than WorkManager) and never throws.
- **What a run does** (`GoalEvaluator.run`, one run at a time):
  1. `activeGoals()`. A goal with no `metricType` (template off), an unknown type or params that can't be read is
     skipped and only its metric type is logged.
  2. For each goal, every day of its window (`Goal.contains`, so the last day is still sent after the window ended) from
     its start to yesterday that was not sent yet: build `DayUsage` and the days before it from Room (`recordedDays`:
     sessions or a daily summary), ask `GoalMetricRegistry.get(type).isMet`, and `submitDailyResult(goalId, day, met,
     showName)`. `showName` is false only for the day in `Settings.hiddenNameDay`. A finished day with no data is not
     reported (the service may not have run) and is tried again on the next run.
  3. The week before the current one (Monday to Sunday): for each group not done for that week,
     `ForgivingProgress.weeklyGain` is sent with `submitWeeklyGain` (nothing when either week has too little data), then
     `postWeeklyRecap`. A group is done only once the recap call answers `true`; `false` (the week isn't over in the
     server's UTC date yet, or fewer than `recap.minMembers` members sent a gain) is asked again on the next run, and the
     gain, an upsert, goes with it.
  A lost connection or sign-in ends the run: what was sent stays sent and the rest is tried next time. Another refusal
  (`SyncReport.failedGoals`) skips that goal or group and the run goes on.
  A day with no usage has no sessions and gets its `DailySummary` only when sensing rolls the day over (on a poll or
  when the monitor starts), so such a day may be sent one run later than the others.
- **What is remembered.** `Settings.submittedResults` (`goalId|epochDay`) and `Settings.submittedGains`
  (`groupId|epochDay of the week`) are written after the server accepted a result, so a day is sent once and an
  existing `show_name` is never rewritten. Entries of goals and groups that are gone are dropped on each run.
- **Hide my name.** `SettingsStore.setHiddenNameDay(day)` stores the one day whose result is sent without a name. The
  switch for it comes with the group screens (#27).
- **Demo mode.** The worker does nothing and the evaluator remembers nothing while demo mode is on, because the demo
  clock runs ahead of the real days and the real results must still go out afterwards.
- **Demo action.** Settings, Demo section: **Evaluate today now** runs the same code with `includeToday = true`. Today is
  judged although it isn't over (no sessions yet counts as no time in the apps) and is not remembered, so the real result
  is still sent after midnight; the server keeps a day that was met. The line below the button shows how many results
  were sent, or the friendly error. Days the demo clock moved past the server's date are refused by the server.
- **Privacy.** The evaluator's only outputs are the `GoalSyncRemote` calls: ids, a day, `met`, `show_name`, a week start
  and rounded half-hours. `GoalEvaluatorTest` checks that no package name or minute count reaches them.

## Group screens
`ui/groups/` reads and writes through `GroupsData`, a small interface over the group, goal and profile repositories
(tests use a fake).

- **Screens.** The Group tab shows `GroupStartScreen` (join with a code, or start a group with a name and icon) until
  the person is in a group, then `GroupHomeScreen` for the newest group, with a switcher when there are several. The
  home shows the shared goals, members, "Hide my name today" and the feed. `GroupGoalScreen` (`group/{id}/goal`) picks
  a template, its length (1 or 2 weeks) and the good days needed, passed to `start_goal`.
- **Feed.** `ui/feed/FeedViewModel` loads the feed, follows Realtime and sends reactions and Encourage (the fixed
  `keep_going` key, once per member). `FeedRenderers` turns each event type into a string template; a hidden or
  departed actor is "Someone in the group", and an unknown type is skipped.
- **Name.** The first create or join asks for the person's name and emoji, saved together in
  `profiles.display_name` ("🦊 Ana"), and only when there is no name yet.
- **Invite.** The group screen shares `clemio://join/{code}` and the code itself. A link only fills in the code:
  joining always takes a tap.
- **Goals.** `GoalThreshold.kt` maps each metric type to what the screen says about it: a new metric type adds one
  entry there and a string. A reached goal stays until
  its window is over, and a goal already running isn't offered again. Goal days are compared with the real clock in
  UTC, because their dates come from the server.

## Friend notifications
- **What notifies.** An `encouragements` row addressed to me, and a `reactions` row by someone else on one of my own
  feed events (`actor_id = me`). `RealtimeFriendChangeSource` listens to INSERT on `encouragements` filtered by
  `to_user` and INSERT on `reactions` (no filter, never DELETE). `FriendsRepository` looks up the reacted event
  (`id, group_id, actor_id`) and drops it unless it is mine. A reaction on an event with a hidden name (null actor)
  can't be attributed, so it doesn't notify.
- **Text.** The title is the group's emoji and name (read once per connection, "Your group" when it can't be read);
  the body never names the friend: "A friend sent you: Keep going!" or "A friend reacted 👏 to your update."
  `EncouragementTemplate` maps each `template_key` to a string (`keep_going`, `proud_of_you`, `you_got_this`,
  `take_a_breath`); the Encourage button (#27) sends one of these keys. An unknown key gets a generic text. To add one,
  add an entry and a string.
- **Ids.** One notification per Encourage row; reactions share one per feed event, which a new reaction updates
  without sounding again. No notification without `POST_NOTIFICATIONS`.
- **Channel.** `friends_alerts` is high importance, so a notice pops up on screen. It replaces the old default-
  importance `friends` channel (deleted on first use), because a channel's importance can't change once it exists.
- **Reconnects.** Once joined, supabase-kt reconnects the socket and rejoins the channel by itself after a network
  loss. The source fails when sign-in fails or the first join takes longer than `friends.joinTimeoutSeconds` (20, a
  join the server refuses never ends otherwise); `FriendsListener` then waits `friends.reconnectDelaySeconds` (30)
  and listens again. Without a Supabase config it
  returns at once. Failures are caught and only their type is logged. Changes that happen while the phone is
  offline are not replayed (they show in the feed).

## Directory layout
```
.
├── .claude/                 # agent harness (skills, hooks, config)
├── .github/                 # issue & PR templates
├── docs/                    # this documentation
├── scripts/gradle.mjs       # cross-platform Gradle wrapper launcher (gradlew vs gradlew.bat)
├── settings.gradle.kts, build.gradle.kts, gradle.properties, gradlew(.bat)
├── gradle/libs.versions.toml  # every library, plugin and SDK version
├── .editorconfig            # ktlint settings
├── engine/                  # pure Kotlin/JVM module: no Android imports
│   └── src/{main,test}/kotlin/app/unscroll/engine/
│       ├── config/ model/ time/ friction/ plan/ zones/ bandit/ interventions/
│       └── goals/ insights/ catalog/ quests/ progress/ mandarin/ (planned)
├── app/                     # Android application module (package app.unscroll)
│   └── src/main/
│       ├── java/app/unscroll/
│       │   ├── UnscrollApp.kt, AppContainer.kt      # manual DI
│       │   ├── config/ sensing/ overlay/ sync/ notifications/ demo/
│       │   ├── data/local/ data/remote/
│       │   └── ui/{theme,nav,components,onboarding,today,quests,reflection,groups,feed,settings}/
│       │       ├── mandarin/ plus/ invite/         # plus/ also holds the paywall (planned); plus/ is a placeholder until #79
│       │       └── planned: access/ (AccessGate)
│       ├── assets/config/defaults.json
│       └── assets/catalog/{prompts,suggestions,quests,categories,insights}.json
└── supabase/
    ├── migrations/NNNN_*.sql  # schema, RLS, triggers, RPCs
    ├── seed.sql               # goal_templates, app_config
    ├── tests/*.sql            # manual checks for the SQL editor (RLS, group RPCs, goals feed); clean up after themselves
    └── README.md              # how to apply (dashboard SQL editor or `supabase db push`)
```

## Default config (`assets/config/defaults.json`)
```json
{
  "targets.defaultPackages": ["com.instagram.android", "com.zhiliaoapp.musically"],
  "poll.activeMs": 1000, "poll.idleMs": 1500, "poll.queryOverlapMs": 2000,
  "session.gapSeconds": 60,
  "friction.opensHalfLifeMinutes": 180,
  "friction.weights": { "session": 0.6, "opens": 0.25, "dangerZone": 0.15 },
  "friction.sessionFullMinutes": 30, "friction.opensFull": 10,
  "fade.startMinutes": 15, "fade.endMinutes": 30, "fade.maxAlpha": 0.55,
  "haptic.intervalMinutes": 10,
  "openPause.seconds": [3, 8],
  "stoppingPoint.minutes": 25, "stoppingPoint.dangerZoneEarlyMinutes": 5, "windDown.leadMinutes": 2,
  "bandit.noveltyWindow": 3,
  "plan.weeks": 8, "plan.observationDays": 7, "plan.rampStart": 0.2,
  "zones.topN": 5, "zones.minPercentile": 0.75, "zones.historyDays": 28,
  "group.maxMembers": 6, "goals.maxActivePerGroup": 2, "goals.evaluateDelayMinutes": 10,
  "recap.minMembers": 3,
  "insights.maxCount": 2, "insights.minSessionsPerHour": 2, "insights.minOpens": 5,
  "insights.minExtraOpens": 2, "insights.minExtraMinutes": 5,
  "insights.minDaysPerWeek": 3, "insights.minImprovementMinutes": 5,
  "progress.minHistoryDays": 3, "progress.minDaysPerWeek": 3,
  "friends.reconnectDelaySeconds": 30, "friends.joinTimeoutSeconds": 20,
  "demo.timeScale": 60
}
```
Keys of the extension (ADR 0007):
```json
{
  "mandarin.stageGoodDays": [0, 3, 7, 13, 20], "mandarin.stageMinWeek": [1, 1, 2, 3, 4],
  "access.freeDays": 28, "referral.bonusDays": 7,
  "plus.price": "€3.99", "plus.yearlyPrice": "€29.99", "plus.orgPricePerMember": "€2.00",
  "plus.days": 30, "plus.yearlyDays": 365
}
```
`plus.price` is per month, `plus.yearlyPrice` per year and `plus.orgPricePerMember` per user per year. The server reads
`plus.days`, `plus.yearlyDays` and `referral.bonusDays` from `app_config` (with the same defaults), so seed them there
too if you change them.

## Configuration & env vars
**Config layers (#30).** `defaults.json` < cached `app_config` < the user's overrides (`SettingsStore`).
`AppContainer.baseConfig` is the first two, `AppContainer.config` all three. Both are built once per process.
On every launch `AppContainer.startSession()` fetches `app_config` in the background and replaces the cache
(`filesDir/app_config.json`), so remote changes apply on the next launch. A failed fetch, or no Supabase, keeps
the cached copy. Screens that edit overrides merge them over `baseConfig`. `demo.timeScale` and the
`SettingsStore` default targets are read from `baseConfig`. After changing `demo.timeScale` remotely, reseed
demo mode.

They're read at build time and turned into `BuildConfig` fields: the environment variable wins, then
`local.properties` (git-ignored), else an empty string (the build still succeeds). `.env` files are
not read by the build. Never commit real values.

| Variable | Used by | Description |
|---|---|---|
| `SUPABASE_URL` | app (`data/remote`) | Project URL, `https://<ref>.supabase.co` |
| `SUPABASE_ANON_KEY` | app (`data/remote`) | Public anon key (RLS protects the data) |

## Permissions
`PACKAGE_USAGE_STATS` (granted by the user in Settings), `SYSTEM_ALERT_WINDOW`,
`FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`,
`INTERNET`. The app never changes system display settings, so there is no `WRITE_SECURE_SETTINGS` (dropped in #74,
see ADR 0002).
`android:allowBackup="false"`.

## Running locally
- Needs JDK 17 (Gradle doesn't download one; JDK 21+ won't run Gradle 8.9) and the Android SDK.
  AGP downloads platform 35 by itself if it's missing. Set
  `ANDROID_HOME`, or `sdk.dir=<path>` in `local.properties`.
- Toolchain: Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21 (KSP 2.0.21-1.0.28), Compose BOM 2024.10.01, Room 2.6.1,
  DataStore 1.1.1, WorkManager 2.9.1; minSdk 26, compileSdk and targetSdk 35. supabase-kt 3.0.2 with Ktor 3.0.1 (OkHttp engine,
  because Realtime needs WebSockets). Auth lifecycle callbacks are off, so the session stays loaded in the background
  for the monitor service; `AuthRepository.ensureSignedIn` refreshes an expired token.
    3.0.3 and later are built with Kotlin 2.1, so bump Kotlin first if you upgrade it. App unit tests that need
  Android (Room) run on Robolectric 4.14.1. The first run downloads its Android jar.
- Commands are in `.claude/harness.config.json` and all go through `node scripts/gradle.mjs <tasks>`: format `spotlessApply`, lint
  `spotlessCheck lintDebug`, typecheck `:engine:compileKotlin :app:compileDebugKotlin`, test
  `:engine:test :app:testDebugUnitTest`, build `assembleDebug`, dev `installDebug`.
- Run it: open the project in Android Studio and run `app` on a device or emulator (API 26+), or
  use `node scripts/gradle.mjs installDebug`.
- Supabase: create a project, apply `supabase/migrations/*` and then `supabase/seed.sql`, turn on
  **Anonymous sign-ins**, and put the URL and key in `local.properties`.
- Windows: if Gradle fails with `Unable to establish loopback connection`, your temp path has a space or an
  8.3 short name. Set `JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/Users/Public/gradle-tmp` (any folder
  path without spaces).
- Sensing: install the debug build and open **Clemio Debug**. Grant the three permissions, tap
  Start monitor, then open a target app and watch `adb logcat -s UsageMonitor`. After `adb reboot` the
  notification comes back by itself once the phone is unlocked. On an emulator you can grant
  them faster with `adb shell appops set app.unscroll GET_USAGE_STATS allow`, the same for
  `SYSTEM_ALERT_WINDOW`, and `adb shell pm grant app.unscroll android.permission.POST_NOTIFICATIONS`.
- Overlay layers (#14): in **Clemio Debug**, under Overlay layers, each tint button raises the tint by 0.2
  up to 0.8 and then turns it off. The time bar button fills a quarter at a time, and Haptic pulse vibrates
  once. Check that touches pass through to the screen below. Clear all layers, leaving the screen and stopping
  the monitor while a target app is open each remove the layers.
- Friend notifications (#22), two devices A and B in the same group, both with notifications allowed and the
  monitor running: from A, insert an encouragement to B (Encourage button once #27 lands, or
  `insert into encouragements (group_id, from_user, to_user, template_key) values ('<group>', '<A>', '<B>', 'keep_going')`
  in the SQL editor). B shows "A friend sent you: Keep going!" titled with the group. B reacts to one of A's feed events;
  A gets one notification, and a second reaction updates it silently. Tapping opens the group screen. Turn on
  airplane mode on B for a minute, turn it off, wait up to 30 s, send again: it arrives. Then reboot B, do not open the
  app (the boot receiver restarts the monitor), wait a minute and send again: it arrives too. A build without
  `SUPABASE_URL` runs with no notifications and no crash.
- Demo: grant usage access and overlay permission, then
  open Settings, tap the version label 5 times and tap **Turn on demo mode**. This deletes the usage history on
  the phone and sets the plan to week 3. The **Week 1 / 3 / 4 / 5** buttons jump to another week, with that many weeks
  of history: week 1 shows a small clementine, week 3 a grown one, week 4 a ripe one and week 5 is locked (the paywall,
  #83), unless Plus or bonus weeks are cached. One demo day is 24 real minutes, so tap **Load sample data again** (or a
  week button) right before presenting: the plan reaches the next week after about 3 hours (after **Week 4** that is
  the locked week 5), and the seeded danger zone lasts only two demo days.
- Goal sync check (#21): with Supabase configured and a group goal running, turn on demo mode, tap **Evaluate today now**
  in the Demo section and read "Goal results sent: N". The `daily_results` row for today (`met`, `show_name`) is in
  Supabase and the feed shows the goal event. After `adb shell am force-stop app.unscroll` and a start, a run for missed
  days is queued (`adb logcat -s GoalSync`).
- Demo script, with the exact taps, the reset and what to show when Supabase is unreachable: [README](../README.md#demo).
- Demo mode manual check: the Demo section appears on the fifth tap; after enabling it offers **Load sample data
  again** and **Turn off demo mode**, and it is still there after a force stop. Turning it off brings back the
  old install date and the real clock.
