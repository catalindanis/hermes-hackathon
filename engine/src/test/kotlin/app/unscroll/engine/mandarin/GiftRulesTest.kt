package app.unscroll.engine.mandarin

import app.unscroll.engine.config.GiftConfig
import kotlin.test.assertEquals
import org.junit.Test

class GiftRulesTest {
    private val config = GiftConfig()

    @Test
    fun stagesUnlockTheGifts() {
        assertEquals(emptySet(), GiftRules.unlocked(1, config))
        assertEquals(setOf(GiftKind.WEEK), GiftRules.unlocked(2, config))
        assertEquals(setOf(GiftKind.WEEK, GiftKind.MONTH), GiftRules.unlocked(4, config))
    }

    @Test
    fun daysComeFromTheConfig() {
        val custom = GiftConfig(weekDays = 10, monthDays = 31)

        assertEquals(10, GiftRules.days(GiftKind.WEEK, custom))
        assertEquals(31, GiftRules.days(GiftKind.MONTH, custom))
    }
}
