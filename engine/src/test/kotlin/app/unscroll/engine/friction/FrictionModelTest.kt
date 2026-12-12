package app.unscroll.engine.friction

import app.unscroll.engine.config.FrictionConfig
import app.unscroll.engine.config.FrictionWeights
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class FrictionModelTest {
    private val config = FrictionConfig()

    private fun level(
        minutes: Double = 0.0,
        opens: Double = 0.0,
        inDangerZone: Boolean = false,
        c: FrictionConfig = config
    ) = FrictionModel.level(FrictionInputs(minutes, opens, planWeek = 5, inDangerZone = inDangerZone), c)

    @Test
    fun weighsEachPart() {
        assertEquals(0.3, level(minutes = 15.0), absoluteTolerance = 1e-9)
        assertEquals(0.125, level(opens = 5.0), absoluteTolerance = 1e-9)
        assertEquals(0.15, level(inDangerZone = true), absoluteTolerance = 1e-9)
    }

    @Test
    fun staysBetweenZeroAndOne() {
        val heavy = FrictionConfig(weights = FrictionWeights(session = 2.0, opens = 2.0, dangerZone = 2.0))

        assertEquals(0.0, level())
        assertEquals(0.0, level(minutes = -5.0, opens = -1.0))
        assertEquals(1.0, level(minutes = 500.0, opens = 500.0, inDangerZone = true), absoluteTolerance = 1e-9)
        assertEquals(1.0, level(minutes = 500.0, opens = 500.0, inDangerZone = true, c = heavy))
    }

    @Test
    fun neverDropsAsMinutesOrOpensGrow() {
        val byMinutes = (0..60).map { level(minutes = it.toDouble(), opens = 3.0) }
        val byOpens = (0..30).map { level(minutes = 10.0, opens = it.toDouble()) }

        assertTrue(byMinutes.zipWithNext().all { (less, more) -> more >= less })
        assertTrue(byOpens.zipWithNext().all { (less, more) -> more >= less })
    }
}
