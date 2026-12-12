package app.unscroll.engine.config

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class AppConfigParserTest {
    private val defaultsJson = checkNotNull(javaClass.getResource("/config/defaults.json")).readText()

    @Test
    fun parsesDocumentedValues() {
        val config = AppConfigParser.parse(defaultsJson)

        assertEquals(listOf("com.instagram.android", "com.zhiliaoapp.musically"), config.targets.defaultPackages)
        assertEquals(0.25, config.friction.weights.opens)
        assertEquals(0.55, config.fade.maxAlpha)
        assertEquals(3, config.openPause.minSeconds)
        assertEquals(8, config.openPause.maxSeconds)
        assertEquals(6, config.group.maxMembers)
        assertEquals(60, config.demo.timeScale)
    }

    @Test
    fun kotlinDefaultsMatchTheJson() {
        assertEquals(AppConfig(), AppConfigParser.parse(defaultsJson))
    }

    @Test
    fun testCopyMatchesTheAppAsset() {
        // Gradle runs tests with the module folder as the working directory.
        val asset = File("../app/src/main/assets/config/defaults.json").readText()

        assertEquals(asset.lines(), defaultsJson.lines())
    }

    @Test
    fun everyKeyReachesItsOwnField() {
        val config = AppConfigParser.parse(
            """
            {
              "targets.defaultPackages": ["a.b"],
              "poll.activeMs": 401, "poll.idleMs": 402, "poll.queryOverlapMs": 403,
              "session.gapSeconds": 11,
              "friction.opensHalfLifeMinutes": 12,
              "friction.weights": { "session": 0.1, "opens": 0.2, "dangerZone": 0.3 },
              "friction.sessionFullMinutes": 27, "friction.opensFull": 28,
              "fade.startMinutes": 13, "fade.endMinutes": 14, "fade.maxAlpha": 0.4,
              "haptic.intervalMinutes": 15,
              "openPause.seconds": [16, 17],
              "stoppingPoint.minutes": 18, "windDown.leadMinutes": 19,
              "stoppingPoint.dangerZoneEarlyMinutes": 34,
              "bandit.noveltyWindow": 20,
              "plan.weeks": 21, "plan.observationDays": 22, "plan.rampStart": 0.5,
              "zones.topN": 29, "zones.minPercentile": 0.6, "zones.historyDays": 36,
              "group.maxMembers": 23, "goals.maxActivePerGroup": 24, "goals.evaluateDelayMinutes": 37,
              "recap.minMembers": 25,
              "insights.maxCount": 27, "insights.minSessionsPerHour": 28, "insights.minOpens": 29,
              "insights.minDaysPerWeek": 30, "insights.minImprovementMinutes": 31,
              "insights.minExtraOpens": 32, "insights.minExtraMinutes": 33,
              "progress.minHistoryDays": 34, "progress.minDaysPerWeek": 35,
              "demo.timeScale": 26,
              "mandarin.stageGoodDays": [0, 2, 3], "mandarin.stageMinWeek": [1, 3, 4],
              "access.freeDays": 38, "referral.bonusDays": 39, "plus.yearlyPrice": "c", "plus.yearlyDays": 41,
              "plus.price": "a", "plus.orgPricePerMember": "b", "plus.days": 40
            }
            """
        )

        val expected = AppConfig(
            targets = TargetsConfig(listOf("a.b")),
            poll = PollConfig(401, 402, 403),
            session = SessionConfig(11),
            friction = FrictionConfig(12, FrictionWeights(0.1, 0.2, 0.3), 27, 28),
            fade = FadeConfig(13, 14, 0.4),
            haptic = HapticConfig(15),
            openPause = OpenPauseConfig(16, 17),
            stoppingPoint = StoppingPointConfig(18, 34),
            windDown = WindDownConfig(19),
            bandit = BanditConfig(20),
            plan = PlanConfig(21, 22, 0.5),
            zones = ZonesConfig(29, 0.6, 36),
            group = GroupConfig(23),
            goals = GoalsConfig(24, 37),
            recap = RecapConfig(25),
            insights = InsightsConfig(
                maxCount = 27,
                minSessionsPerHour = 28,
                minOpens = 29,
                minDaysPerWeek = 30,
                minImprovementMinutes = 31,
                minExtraOpens = 32,
                minExtraMinutes = 33
            ),
            progress = ProgressConfig(minHistoryDays = 34, minDaysPerWeek = 35),
            demo = DemoConfig(26),
            mandarin = MandarinConfig(listOf(0, 2, 3), listOf(1, 3, 4)),
            access = AccessConfig(38),
            referral = ReferralConfig(39),
            plus = PlusConfig("a", "b", 40, "c", 41)
        )
        assertEquals(expected, config)
    }

    @Test
    fun missingKeysFallBackToDefaults() {
        val config = AppConfigParser.parse("""{ "plan.weeks": 4 }""")

        assertEquals(AppConfig(plan = PlanConfig(weeks = 4)), config)
    }

    @Test
    fun unknownKeysAreIgnored() {
        assertEquals(AppConfig(), AppConfigParser.parse("""{ "not.a.key": true }"""))
    }

    @Test
    fun rejectsTextThatIsNotAJsonObject() {
        assertFailsWith<IllegalArgumentException> { AppConfigParser.parse("[1, 2]") }
        assertFailsWith<IllegalArgumentException> { AppConfigParser.parse("not json {") }
    }
}
