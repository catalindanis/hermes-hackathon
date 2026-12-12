package app.unscroll.engine.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Lays flat, dotted config keys (the `defaults.json` and `app_config` format) over a base config.
 * Unknown keys are ignored. A value of the wrong type keeps the base value, so one bad remote row
 * cannot break the app.
 */
object ConfigOverrides {
    fun merge(base: AppConfig, overrides: Map<String, JsonElement>): AppConfig {
        fun int(key: String, current: Int) = overrides[key].asInt() ?: current

        fun double(key: String, current: Double) = overrides[key].asDouble() ?: current

        val weights = overrides["friction.weights"] as? JsonObject
        val pause = overrides["openPause.seconds"].asIntPair()

        return AppConfig(
            targets = TargetsConfig(
                defaultPackages = overrides["targets.defaultPackages"].asStringList() ?: base.targets.defaultPackages
            ),
            session = SessionConfig(gapSeconds = int("session.gapSeconds", base.session.gapSeconds)),
            friction = FrictionConfig(
                opensHalfLifeMinutes =
                int("friction.opensHalfLifeMinutes", base.friction.opensHalfLifeMinutes),
                weights = FrictionWeights(
                    session = weights?.get("session").asDouble() ?: base.friction.weights.session,
                    opens = weights?.get("opens").asDouble() ?: base.friction.weights.opens,
                    dangerZone = weights?.get("dangerZone").asDouble() ?: base.friction.weights.dangerZone
                )
            ),
            fade = FadeConfig(
                startMinutes = int("fade.startMinutes", base.fade.startMinutes),
                endMinutes = int("fade.endMinutes", base.fade.endMinutes),
                maxAlpha = double("fade.maxAlpha", base.fade.maxAlpha)
            ),
            haptic = HapticConfig(intervalMinutes = int("haptic.intervalMinutes", base.haptic.intervalMinutes)),
            openPause = OpenPauseConfig(
                minSeconds = pause?.first ?: base.openPause.minSeconds,
                maxSeconds = pause?.second ?: base.openPause.maxSeconds
            ),
            stoppingPoint = StoppingPointConfig(minutes = int("stoppingPoint.minutes", base.stoppingPoint.minutes)),
            windDown = WindDownConfig(leadMinutes = int("windDown.leadMinutes", base.windDown.leadMinutes)),
            bandit = BanditConfig(noveltyWindow = int("bandit.noveltyWindow", base.bandit.noveltyWindow)),
            plan = PlanConfig(
                weeks = int("plan.weeks", base.plan.weeks),
                observationDays = int("plan.observationDays", base.plan.observationDays),
                rampStart = double("plan.rampStart", base.plan.rampStart)
            ),
            group = GroupConfig(maxMembers = int("group.maxMembers", base.group.maxMembers)),
            goals = GoalsConfig(maxActivePerGroup = int("goals.maxActivePerGroup", base.goals.maxActivePerGroup)),
            recap = RecapConfig(minMembers = int("recap.minMembers", base.recap.minMembers)),
            demo = DemoConfig(timeScale = int("demo.timeScale", base.demo.timeScale))
        )
    }

    /** JSON strings such as `"5"` don't count as numbers. */
    private fun JsonElement?.asNumber(): JsonPrimitive? = (this as? JsonPrimitive)?.takeUnless { it.isString }

    private fun JsonElement?.asInt(): Int? = asNumber()?.intOrNull

    private fun JsonElement?.asDouble(): Double? = asNumber()?.doubleOrNull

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
