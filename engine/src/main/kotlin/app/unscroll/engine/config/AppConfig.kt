package app.unscroll.engine.config

/**
 * Every tunable value. The defaults here must match `assets/config/defaults.json` in the app (a test checks it).
 */
data class AppConfig(
    val targets: TargetsConfig = TargetsConfig(),
    val poll: PollConfig = PollConfig(),
    val session: SessionConfig = SessionConfig(),
    val friction: FrictionConfig = FrictionConfig(),
    val fade: FadeConfig = FadeConfig(),
    val haptic: HapticConfig = HapticConfig(),
    val openPause: OpenPauseConfig = OpenPauseConfig(),
    val stoppingPoint: StoppingPointConfig = StoppingPointConfig(),
    val windDown: WindDownConfig = WindDownConfig(),
    val bandit: BanditConfig = BanditConfig(),
    val plan: PlanConfig = PlanConfig(),
    val zones: ZonesConfig = ZonesConfig(),
    val group: GroupConfig = GroupConfig(),
    val goals: GoalsConfig = GoalsConfig(),
    val recap: RecapConfig = RecapConfig(),
    val insights: InsightsConfig = InsightsConfig(),
    val progress: ProgressConfig = ProgressConfig(),
    val friends: FriendsConfig = FriendsConfig(),
    val demo: DemoConfig = DemoConfig(),
    val mandarin: MandarinConfig = MandarinConfig(),
    val plus: PlusConfig = PlusConfig(),
    val access: AccessConfig = AccessConfig(),
    val referral: ReferralConfig = ReferralConfig()
)

data class TargetsConfig(
    val defaultPackages: List<String> = listOf("com.instagram.android", "com.zhiliaoapp.musically")
)

/**
 * Usage polling: [activeMs] while a target app is in front, [idleMs] otherwise (this sets how fast an open is
 * detected), and [queryOverlapMs] re-read before the previous query to catch events the system wrote late.
 */
data class PollConfig(val activeMs: Int = 1000, val idleMs: Int = 1500, val queryOverlapMs: Int = 2000)

data class SessionConfig(val gapSeconds: Int = 60)

data class FrictionConfig(
    val opensHalfLifeMinutes: Int = 180,
    val weights: FrictionWeights = FrictionWeights(),
    val sessionFullMinutes: Int = 30,
    val opensFull: Int = 10
)

data class FrictionWeights(val session: Double = 0.6, val opens: Double = 0.25, val dangerZone: Double = 0.15)

data class FadeConfig(val startMinutes: Int = 15, val endMinutes: Int = 30, val maxAlpha: Double = 0.55)

data class HapticConfig(val intervalMinutes: Int = 10)

data class OpenPauseConfig(val minSeconds: Int = 3, val maxSeconds: Int = 8)

data class StoppingPointConfig(val minutes: Int = 25, val dangerZoneEarlyMinutes: Int = 5)

data class WindDownConfig(val leadMinutes: Int = 2)

data class BanditConfig(val noveltyWindow: Int = 3)

data class PlanConfig(val weeks: Int = 8, val observationDays: Int = 7, val rampStart: Double = 0.2)

/** [historyDays]: how many past days of sessions and opens the danger zones are computed from. */
data class ZonesConfig(val topN: Int = 5, val minPercentile: Double = 0.75, val historyDays: Int = 28)

data class GroupConfig(val maxMembers: Int = 6)

/** [evaluateDelayMinutes]: how long after local midnight the daily goal evaluation runs, so sensing has saved the day. */
data class GoalsConfig(val maxActivePerGroup: Int = 2, val evaluateDelayMinutes: Int = 10)

data class RecapConfig(val minMembers: Int = 3)

data class InsightsConfig(
    val maxCount: Int = 2,
    val minSessionsPerHour: Int = 2,
    val minOpens: Int = 5,
    /** How far above the average the busiest day or the longest hour has to be to stand out. */
    val minExtraOpens: Int = 2,
    val minExtraMinutes: Int = 5,
    val minDaysPerWeek: Int = 3,
    val minImprovementMinutes: Int = 5
)

/**
 * Forgiving progress. A day needs [minHistoryDays] days of data in the week before it to be judged a good day,
 * and the weekly trend needs [minDaysPerWeek] days of data in each week.
 */
data class ProgressConfig(val minHistoryDays: Int = 3, val minDaysPerWeek: Int = 3)

/** Friend notifications: how long a join may take, and how long to wait before listening again after a failure. */
data class FriendsConfig(val reconnectDelaySeconds: Int = 30, val joinTimeoutSeconds: Int = 20)

data class DemoConfig(val timeScale: Int = 60)

/**
 * What each mandarin stage needs: at least `stageGoodDays[i]` good days since install and plan week
 * `stageMinWeek[i]`. Both lists have one entry per stage, start at 0 good days and week 1, and never go down.
 */
data class MandarinConfig(
    val stageGoodDays: List<Int> = listOf(0, 3, 7, 13, 20),
    val stageMinWeek: List<Int> = listOf(1, 1, 2, 3, 4)
)

/**
 * Prices are only shown (no payment is taken). [price] is per month, [yearlyPrice] per year and [orgPricePerMember]
 * per user per year; [days] and [yearlyDays] are what one demo purchase gives.
 */
data class PlusConfig(
    val price: String = "€3.99",
    val orgPricePerMember: String = "€2.00",
    val days: Int = 30,
    val yearlyPrice: String = "€29.99",
    val yearlyDays: Int = 365
)

/** [freeDays]: how long the app works without Plus, counted from the install date (ADR 0007). */
data class AccessConfig(val freeDays: Int = 28)

/** [bonusDays]: what one qualified friend earns. The server keeps its own copy. */
data class ReferralConfig(val bonusDays: Int = 7)
