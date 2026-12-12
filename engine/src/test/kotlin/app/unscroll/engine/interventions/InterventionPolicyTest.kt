package app.unscroll.engine.interventions

import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.catalog.CatalogParser
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.friction.FrictionInputs
import app.unscroll.engine.friction.SessionTracker
import app.unscroll.engine.interventions.InterventionId.HAPTIC_PULSE
import app.unscroll.engine.interventions.InterventionId.OPEN_PAUSE
import app.unscroll.engine.interventions.InterventionId.SOFT_LANDING
import app.unscroll.engine.interventions.InterventionId.STOPPING_POINT
import app.unscroll.engine.interventions.InterventionId.SYSTEM_GRAYSCALE
import app.unscroll.engine.interventions.InterventionId.TIME_BAR
import app.unscroll.engine.interventions.InterventionId.TINT_FADE
import app.unscroll.engine.interventions.InterventionId.WIND_DOWN
import app.unscroll.engine.model.AppOpened
import app.unscroll.engine.time.FakeClock
import java.io.File
import java.time.Duration
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

class InterventionPolicyTest {
    private val config = AppConfig()
    private val prompts =
        CatalogParser.prompts(File("../app/src/main/assets/catalog/prompts.json").readText())

    private fun policy() = InterventionPolicy(config, VariantSelector(config.bandit, Random(7)), prompts)

    private class Tick(val second: Int, val decisions: List<InterventionDecision>)

    /** One open and then a tick every second for 35 minutes, with inputs from a real [SessionTracker]. */
    private fun simulate(week: Int, dangerZone: Boolean = false): Pair<List<InterventionDecision>, List<Tick>> {
        val clock = FakeClock()
        val tracker = SessionTracker(config.session, clock)
        val policy = policy()
        tracker.onEvent(AppOpened(PKG, clock.now()))

        fun context() = SessionContext(
            PKG,
            checkNotNull(tracker.currentStart),
            FrictionInputs(tracker.sessionMinutes(), opensToday = 5.0, planWeek = week, inDangerZone = dangerZone)
        )

        val opened = policy.onOpen(context())
        val ticks = (1..SESSION_SECONDS).map { second ->
            clock.advance(Duration.ofSeconds(1))
            Tick(second, policy.onTick(context()))
        }
        return opened to ticks
    }

    /** The seconds at which [id] was returned. */
    private fun List<Tick>.seconds(id: InterventionId) = filter { t -> t.decisions.any { it.id == id } }
        .map { it.second }

    private fun List<Tick>.param(id: InterventionId, second: Int, name: String) =
        this[second - 1].decisions.single { it.id == id }.params.getValue(name)

    private data class Expected(val week: Int, val dangerZone: Boolean, val cueSeconds: Map<InterventionId, List<Int>>)

    @Test
    fun simulatedSessionShowsEachCueOnSchedule() {
        val everyTick = (1..SESSION_SECONDS).toList()
        val pulses = listOf(600, 1200, 1800)
        val table = listOf(
            Expected(1, false, mapOf(TIME_BAR to everyTick, HAPTIC_PULSE to pulses)),
            Expected(
                5,
                false,
                mapOf(
                    TIME_BAR to everyTick,
                    HAPTIC_PULSE to pulses,
                    TINT_FADE to (901..SESSION_SECONDS).toList(),
                    SYSTEM_GRAYSCALE to (1800..SESSION_SECONDS).toList(),
                    WIND_DOWN to listOf(23 * 60),
                    STOPPING_POINT to listOf(25 * 60)
                )
            ),
            Expected(
                5,
                true,
                mapOf(
                    TIME_BAR to everyTick,
                    HAPTIC_PULSE to pulses,
                    TINT_FADE to (901..SESSION_SECONDS).toList(),
                    SYSTEM_GRAYSCALE to (1800..SESSION_SECONDS).toList(),
                    WIND_DOWN to listOf(18 * 60),
                    STOPPING_POINT to listOf(20 * 60)
                )
            )
        )

        table.forEach { row ->
            val (_, ticks) = simulate(row.week, row.dangerZone)
            InterventionId.entries.forEach { id ->
                assertEquals(row.cueSeconds[id].orEmpty(), ticks.seconds(id), "$id in week ${row.week}")
            }
        }
    }

    @Test
    fun noOpenPauseInTheObservationWeek() {
        assertEquals(emptyList(), simulate(week = 1).first)
    }

    @Test
    fun openPauseSecondsFollowTheLevel() {
        // Level = (0.6 × minutes/30 + 0.25 × opens/10 + 0.15 in a danger zone) × the week's ramp.
        val table = listOf(
            Triple(2, inputs(), 3.0),
            Triple(5, inputs(minutes = 30.0, opens = 10.0), 6.0),
            Triple(8, inputs(minutes = 30.0, opens = 10.0, dangerZone = true), 8.0),
            Triple(8, inputs(opens = 8.0), 4.0)
        )

        table.forEach { (week, inputs, seconds) ->
            val context = context(inputs.copy(planWeek = week))
            val pause = policy().onOpen(context).single()

            assertEquals(OPEN_PAUSE, pause.id)
            assertEquals(seconds, pause.params["seconds"], "week $week, $inputs")
        }
    }

    @Test
    fun tintAlphaRampsWithTimeAndLevel() {
        val (_, ticks) = simulate(week = 8)
        // Opens 5 add 0.125 to the level; the session part is full from minute 30.
        val halfway = ticks.param(TINT_FADE, second = 1350, name = "alpha")
        val full = ticks.param(TINT_FADE, second = 1800, name = "alpha")

        assertEquals(0.55 * 0.5 * (0.6 * 0.75 + 0.125), halfway, 1e-9)
        assertEquals(0.55 * (0.6 + 0.125), full, 1e-9)
    }

    @Test
    fun timeBarFillsUntilTheStoppingPoint() {
        val (_, ticks) = simulate(week = 5)

        assertEquals(0.5, ticks.param(TIME_BAR, second = 750, name = "progress"), 1e-9)
        assertEquals(1.0, ticks.param(TIME_BAR, second = SESSION_SECONDS, name = "progress"))
    }

    @Test
    fun decisionsCarryTheVariant() {
        val (opened, ticks) = simulate(week = 5)

        assertTrue(opened.single().variantId in prompts.variantIds(OPEN_PAUSE))
        (opened + ticks.flatMap { it.decisions }).forEach {
            val variants = prompts.variantIds(it.id).ifEmpty { listOf(InterventionPolicy.DEFAULT_VARIANT) }
            assertTrue(it.variantId in variants, "${it.id}: ${it.variantId}")
        }
    }

    @Test
    fun eachOpenInASessionGetsANewPauseVariant() {
        val policy = policy()
        val context = context(inputs())

        val first = policy.onOpen(context).single().variantId
        val second = policy.onOpen(context).single().variantId

        assertNotEquals(first, second)
    }

    @Test
    fun softLandingFollowsEveryDismissedPause() {
        val policy = policy()
        val context = context(inputs())

        val landings = List(2) { policy.onDismissed(OPEN_PAUSE, context).single() }

        assertEquals(listOf(SOFT_LANDING, SOFT_LANDING), landings.map { it.id })
        assertNotEquals(landings[0].variantId, landings[1].variantId)
    }

    @Test
    fun softLandingFollowsTheStoppingPointOncePerSession() {
        val policy = policy()
        val context = context(inputs(minutes = 26.0))

        assertEquals(SOFT_LANDING, policy.onDismissed(STOPPING_POINT, context).single().id)
        assertEquals(emptyList(), policy.onDismissed(STOPPING_POINT, context))
        assertEquals(emptyList(), policy.onDismissed(WIND_DOWN, context))
    }

    @Test
    fun aNewSessionShowsTheCardsAgain() {
        val policy = policy()
        val first = context(inputs(minutes = 26.0))
        val next = first.copy(sessionStart = first.sessionStart.plusSeconds(3600))
        fun cards(context: SessionContext) = policy.onTick(context).map { it.id }.filter { it == STOPPING_POINT }

        assertEquals(listOf(STOPPING_POINT), cards(first))
        assertEquals(emptyList(), cards(first))
        assertEquals(listOf(STOPPING_POINT), cards(next))
    }

    @Test
    fun aLateTickSkipsTheWindDownAndOldPulses() {
        val decisions = policy().onTick(context(inputs(minutes = 31.0)))

        assertEquals(emptyList(), decisions.filter { it.id == WIND_DOWN })
        assertEquals(listOf(3.0), decisions.filter { it.id == HAPTIC_PULSE }.map { it.params["pulse"] })
    }

    @Test
    fun leavingADangerZoneKeepsTheEarlierStoppingPoint() {
        val policy = policy()
        fun cards(minutes: Double, dangerZone: Boolean) =
            policy.onTick(context(inputs(minutes, dangerZone = dangerZone))).map { it.id }
                .filter { it == WIND_DOWN || it == STOPPING_POINT }

        assertEquals(listOf(WIND_DOWN), cards(18.0, dangerZone = true))
        assertEquals(listOf(STOPPING_POINT), cards(20.0, dangerZone = false))
    }

    @Test
    fun noSoftLandingInTheObservationWeek() {
        val context = context(inputs().copy(planWeek = 1))

        assertEquals(emptyList(), policy().onDismissed(OPEN_PAUSE, context))
    }

    private fun inputs(minutes: Double = 0.0, opens: Double = 0.0, dangerZone: Boolean = false) =
        FrictionInputs(minutes, opens, planWeek = 5, inDangerZone = dangerZone)

    private fun context(inputs: FrictionInputs) = SessionContext(PKG, FakeClock().now(), inputs)

    private companion object {
        const val PKG = "com.instagram.android"
        const val SESSION_SECONDS = 35 * 60
    }
}
