package app.unscroll.engine.config

import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class ConfigOverridesTest {
    private fun overrides(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private val base = AppConfig(group = GroupConfig(maxMembers = 4))

    @Test
    fun overridesOnlyTheGivenKeys() {
        val merged = ConfigOverrides.merge(base, overrides("""{ "fade.maxAlpha": 0.4, "openPause.seconds": [1, 2] }"""))

        assertEquals(
            base.copy(fade = FadeConfig(maxAlpha = 0.4), openPause = OpenPauseConfig(minSeconds = 1, maxSeconds = 2)),
            merged
        )
    }

    @Test
    fun theGoalEvaluationDelayCanBeOverriddenButNotMadeNegative() {
        assertEquals(
            30,
            ConfigOverrides.merge(
                base,
                overrides("""{ "goals.evaluateDelayMinutes": 30 }""")
            ).goals.evaluateDelayMinutes
        )
        assertEquals(
            base.goals.evaluateDelayMinutes,
            ConfigOverrides.merge(
                base,
                overrides("""{ "goals.evaluateDelayMinutes": -1 }""")
            ).goals.evaluateDelayMinutes
        )
    }

    @Test
    fun overridesTheFriendsReconnectDelay() {
        val merged = ConfigOverrides.merge(
            base,
            overrides("""{ "friends.reconnectDelaySeconds": 5, "friends.joinTimeoutSeconds": 7 }""")
        )

        assertEquals(FriendsConfig(reconnectDelaySeconds = 5, joinTimeoutSeconds = 7), merged.friends)
    }

    @Test
    fun partialWeightsKeepTheOtherWeights() {
        val merged = ConfigOverrides.merge(base, overrides("""{ "friction.weights": { "opens": 0.5 } }"""))

        assertEquals(FrictionWeights(opens = 0.5), merged.friction.weights)
    }

    @Test
    fun wrongTypesKeepTheBaseValue() {
        val merged =
            ConfigOverrides.merge(
                base,
                overrides(
                    """
                    {
                      "group.maxMembers": "9",
                      "plan.weeks": 2.5,
                      "fade.maxAlpha": null,
                      "openPause.seconds": [3],
                      "targets.defaultPackages": ["a", 1],
                      "friction.weights": 1
                    }
                    """
                )
            )

        assertEquals(base, merged)
    }

    @Test
    fun outOfRangeValuesKeepTheBaseValue() {
        val merged =
            ConfigOverrides.merge(
                base,
                overrides(
                    """
                    {
                      "fade.maxAlpha": 5,
                      "plan.rampStart": -1,
                      "zones.topN": -1,
                      "zones.minPercentile": 1.5,
                      "zones.historyDays": 0,
                      "openPause.seconds": [8, 3],
                      "friction.opensHalfLifeMinutes": 0,
                      "friction.sessionFullMinutes": 0,
                      "friction.opensFull": 0,
                      "friction.weights": { "session": -0.5, "opens": Infinity, "dangerZone": NaN },
                      "progress.minHistoryDays": 0,
                      "progress.minDaysPerWeek": 0,
                      "friends.reconnectDelaySeconds": 0,
                      "friends.joinTimeoutSeconds": 0,
                      "demo.timeScale": 0
                    }
                    """
                )
            )

        assertEquals(base, merged)
    }

    @Test
    fun invertedFadeRangeKeepsBothBaseValues() {
        val merged = ConfigOverrides.merge(base, overrides("""{ "fade.startMinutes": 40 }"""))

        assertEquals(base.fade, merged.fade)
    }

    @Test
    fun doesNotChangeTheBase() {
        val merged = ConfigOverrides.merge(base, overrides("""{ "group.maxMembers": 8 }"""))

        assertEquals(8, merged.group.maxMembers)
        assertEquals(4, base.group.maxMembers)
    }

    @Test
    fun overridesTheMandarinAccessAndPlusKeys() {
        val merged = ConfigOverrides.merge(
            base,
            overrides(
                """
                {
                  "mandarin.stageGoodDays": [0, 1, 2], "mandarin.stageMinWeek": [1, 1, 2],
                  "access.freeDays": 14, "referral.bonusDays": 0, "plus.price": "4 lei", "plus.days": 14,
                  "plus.yearlyPrice": "40 lei", "plus.yearlyDays": 360
                }
                """
            )
        )

        assertEquals(MandarinConfig(listOf(0, 1, 2), listOf(1, 1, 2)), merged.mandarin)
        assertEquals(AccessConfig(freeDays = 14), merged.access)
        assertEquals(ReferralConfig(bonusDays = 0), merged.referral)
        assertEquals(PlusConfig(price = "4 lei", days = 14, yearlyPrice = "40 lei", yearlyDays = 360), merged.plus)
    }

    @Test
    fun badStageListsKeepBothBaseValues() {
        val bad = listOf(
            """{ "mandarin.stageGoodDays": [0, 4] }""",
            """{ "mandarin.stageGoodDays": [0, 9, 4, 18, 28] }""",
            """{ "mandarin.stageGoodDays": [1, 4, 10, 18, 28] }""",
            """{ "mandarin.stageMinWeek": [2, 2, 4, 6, 8] }""",
            """{ "mandarin.stageGoodDays": [], "mandarin.stageMinWeek": [] }""",
            """{ "mandarin.stageGoodDays": [0, "4", 10, 18, 28] }"""
        )

        bad.forEach { assertEquals(base.mandarin, ConfigOverrides.merge(base, overrides(it)).mandarin, it) }
    }

    @Test
    fun badAccessAndPlusValuesKeepTheBase() {
        val merged = ConfigOverrides.merge(
            base,
            overrides(
                """
                { "access.freeDays": 0, "referral.bonusDays": -1, "plus.price": " ",
                  "plus.orgPricePerMember": 2, "plus.days": 0, "plus.yearlyPrice": 30, "plus.yearlyDays": 0 }
                """
            )
        )

        assertEquals(base, merged)
    }

    @Test
    fun aNegativeDangerZoneLeadKeepsTheBase() {
        val config = AppConfigParser.parse("""{ "stoppingPoint.dangerZoneEarlyMinutes": -1 }""")

        assertEquals(AppConfig(), config)
    }
}
