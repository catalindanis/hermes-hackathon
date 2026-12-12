package app.unscroll.engine.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Lays flat, dotted config keys (the `defaults.json` and `app_config` format) over a base config.
 * Unknown keys are ignored. A value of the wrong type or out of range keeps the base value, so one bad
 * remote row cannot break the app. A pair that ends up inverted (fade start/end) keeps both base values.
 */
object ConfigOverrides {
    private val FRACTION = 0.0..1.0
    private val NOT_NEGATIVE = 0.0..Double.MAX_VALUE

    fun merge(base: AppConfig, overrides: Map<String, JsonElement>): AppConfig {
        fun int(key: String, current: Int, min: Int) = overrides[key].asInt()?.takeIf { it >= min } ?: current

        fun fraction(key: String, current: Double) = overrides[key].asDouble()?.takeIf { it in FRACTION } ?: current

        val weights = overrides["friction.weights"] as? JsonObject

        fun weight(name: String, current: Double) =
            weights?.get(name).asDouble()?.takeIf { it in NOT_NEGATIVE } ?: current

        val pause = overrides["openPause.seconds"].asIntPair()?.takeIf { it.first >= 0 && it.first <= it.second }
        val fade = base.fade.copy(
            startMinutes = int("fade.startMinutes", base.fade.startMinutes, min = 0),
            endMinutes = int("fade.endMinutes", base.fade.endMinutes, min = 1),
            maxAlpha = fraction("fade.maxAlpha", base.fade.maxAlpha)
        )

        fun text(key: String, current: String) = overrides[key].asText() ?: current

        val mandarin = base.mandarin.copy(
            stageGoodDays = overrides["mandarin.stageGoodDays"].asIntList() ?: base.mandarin.stageGoodDays,
            stageMinWeek = overrides["mandarin.stageMinWeek"].asIntList() ?: base.mandarin.stageMinWeek
        )

        // copy() rather than constructors: a field missing here then keeps the base value.
        return base.copy(
            targets = base.targets.copy(
                defaultPackages = overrides["targets.defaultPackages"].asStringList()?.takeIf { it.isNotEmpty() }
                    ?: base.targets.defaultPackages
            ),
            poll = base.poll.copy(
                activeMs = int("poll.activeMs", base.poll.activeMs, min = 100),
                idleMs = int("poll.idleMs", base.poll.idleMs, min = 100),
                queryOverlapMs = int("poll.queryOverlapMs", base.poll.queryOverlapMs, min = 0)
            ),
            session = base.session.copy(gapSeconds = int("session.gapSeconds", base.session.gapSeconds, min = 0)),
            friction = base.friction.copy(
                opensHalfLifeMinutes =
                int("friction.opensHalfLifeMinutes", base.friction.opensHalfLifeMinutes, min = 1),
                weights = base.friction.weights.copy(
                    session = weight("session", base.friction.weights.session),
                    opens = weight("opens", base.friction.weights.opens),
                    dangerZone = weight("dangerZone", base.friction.weights.dangerZone)
                ),
                sessionFullMinutes =
                int("friction.sessionFullMinutes", base.friction.sessionFullMinutes, min = 1),
                opensFull = int("friction.opensFull", base.friction.opensFull, min = 1)
            ),
            fade = if (fade.startMinutes < fade.endMinutes) {
                fade
            } else {
                fade.copy(startMinutes = base.fade.startMinutes, endMinutes = base.fade.endMinutes)
            },
            haptic = base.haptic.copy(
                intervalMinutes = int("haptic.intervalMinutes", base.haptic.intervalMinutes, min = 1)
            ),
            openPause = base.openPause.copy(
                minSeconds = pause?.first ?: base.openPause.minSeconds,
                maxSeconds = pause?.second ?: base.openPause.maxSeconds
            ),
            stoppingPoint = base.stoppingPoint.copy(
                minutes = int("stoppingPoint.minutes", base.stoppingPoint.minutes, min = 1),
                dangerZoneEarlyMinutes =
                int("stoppingPoint.dangerZoneEarlyMinutes", base.stoppingPoint.dangerZoneEarlyMinutes, min = 0)
            ),
            windDown = base.windDown.copy(
                leadMinutes = int("windDown.leadMinutes", base.windDown.leadMinutes, min = 0)
            ),
            bandit = base.bandit.copy(noveltyWindow = int("bandit.noveltyWindow", base.bandit.noveltyWindow, min = 0)),
            plan = base.plan.copy(
                weeks = int("plan.weeks", base.plan.weeks, min = 1),
                observationDays = int("plan.observationDays", base.plan.observationDays, min = 0),
                rampStart = fraction("plan.rampStart", base.plan.rampStart)
            ),
            zones = base.zones.copy(
                topN = int("zones.topN", base.zones.topN, min = 0),
                minPercentile = fraction("zones.minPercentile", base.zones.minPercentile),
                historyDays = int("zones.historyDays", base.zones.historyDays, min = 1)
            ),
            group = base.group.copy(maxMembers = int("group.maxMembers", base.group.maxMembers, min = 1)),
            goals = base.goals.copy(
                maxActivePerGroup = int("goals.maxActivePerGroup", base.goals.maxActivePerGroup, min = 0),
                evaluateDelayMinutes = int("goals.evaluateDelayMinutes", base.goals.evaluateDelayMinutes, min = 0)
            ),
            recap = base.recap.copy(minMembers = int("recap.minMembers", base.recap.minMembers, min = 1)),
            insights = base.insights.copy(
                maxCount = int("insights.maxCount", base.insights.maxCount, min = 1),
                minSessionsPerHour = int("insights.minSessionsPerHour", base.insights.minSessionsPerHour, min = 1),
                minOpens = int("insights.minOpens", base.insights.minOpens, min = 1),
                minExtraOpens = int("insights.minExtraOpens", base.insights.minExtraOpens, min = 0),
                minExtraMinutes = int("insights.minExtraMinutes", base.insights.minExtraMinutes, min = 0),
                minDaysPerWeek = int("insights.minDaysPerWeek", base.insights.minDaysPerWeek, min = 1),
                minImprovementMinutes =
                int("insights.minImprovementMinutes", base.insights.minImprovementMinutes, min = 0)
            ),
            progress = base.progress.copy(
                minHistoryDays = int("progress.minHistoryDays", base.progress.minHistoryDays, min = 1),
                minDaysPerWeek = int("progress.minDaysPerWeek", base.progress.minDaysPerWeek, min = 1)
            ),
            friends = base.friends.copy(
                reconnectDelaySeconds = int(
                    "friends.reconnectDelaySeconds",
                    base.friends.reconnectDelaySeconds,
                    min = 1
                ),
                joinTimeoutSeconds = int("friends.joinTimeoutSeconds", base.friends.joinTimeoutSeconds, min = 1)
            ),
            demo = base.demo.copy(timeScale = int("demo.timeScale", base.demo.timeScale, min = 1)),
            mandarin = if (mandarin.isValid()) mandarin else base.mandarin,
            plus = base.plus.copy(
                price = text("plus.price", base.plus.price),
                orgPricePerMember = text("plus.orgPricePerMember", base.plus.orgPricePerMember),
                days = int("plus.days", base.plus.days, min = 1),
                yearlyPrice = text("plus.yearlyPrice", base.plus.yearlyPrice),
                yearlyDays = int("plus.yearlyDays", base.plus.yearlyDays, min = 1)
            ),
            access = base.access.copy(freeDays = int("access.freeDays", base.access.freeDays, min = 1)),
            referral = base.referral.copy(bonusDays = int("referral.bonusDays", base.referral.bonusDays, min = 0))
        )
    }

    private fun MandarinConfig.isValid(): Boolean = stageGoodDays.size == stageMinWeek.size &&
        stageGoodDays.firstOrNull() == 0 &&
        stageMinWeek.firstOrNull() == 1 &&
        stageGoodDays == stageGoodDays.sorted() &&
        stageMinWeek == stageMinWeek.sorted()

    private fun JsonElement?.asText(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonElement?.asIntList(): List<Int>? {
        val array = this as? JsonArray ?: return null
        val ints = array.mapNotNull { it.asInt() }
        return ints.takeIf { it.size == array.size }
    }

    /** JSON strings such as `"5"` don't count as numbers. */
    private fun JsonElement?.asNumber(): JsonPrimitive? = (this as? JsonPrimitive)?.takeUnless { it.isString }

    private fun JsonElement?.asInt(): Int? = asNumber()?.intOrNull

    private fun JsonElement?.asDouble(): Double? = asNumber()?.doubleOrNull?.takeIf { it.isFinite() }

    private fun JsonElement?.asStringList(): List<String>? {
        val array = this as? JsonArray ?: return null
        val strings = array.mapNotNull { element -> (element as? JsonPrimitive)?.takeIf { it.isString }?.content }
        return strings.takeIf { it.size == array.size }
    }

    private fun JsonElement?.asIntPair(): Pair<Int, Int>? {
        val array = this as? JsonArray ?: return null
        if (array.size != 2) return null
        val first = array[0].asInt() ?: return null
        val second = array[1].asInt() ?: return null
        return first to second
    }
}
