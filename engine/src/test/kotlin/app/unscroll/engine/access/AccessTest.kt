package app.unscroll.engine.access

import app.unscroll.engine.config.AccessConfig
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class AccessTest {
    private val install = LocalDate.of(2026, 11, 1)
    private val now = Instant.parse("2026-12-13T12:00:00Z")

    private fun state(
        day: Long,
        bonusDays: Int = 0,
        plusUntil: Instant? = null,
        config: AccessConfig = AccessConfig()
    ) = Access.state(install, install.plusDays(day), bonusDays, plusUntil, now, config)

    private fun free(left: Int) = AccessState(allowed = true, AccessReason.FREE, left)

    private fun bonus(left: Int) = AccessState(allowed = true, AccessReason.BONUS, left)

    private val locked = AccessState(allowed = false, AccessReason.LOCKED, freeDaysLeft = 0)

    @Test
    fun theInstallDayAndDay27AreFree() {
        assertEquals(free(28), state(day = 0))
        assertEquals(free(1), state(day = 27))
    }

    @Test
    fun day28IsLockedWithoutBonusOrPlus() {
        assertEquals(locked, state(day = 28))
    }

    @Test
    fun bonusDaysFollowTheFreeDays() {
        assertEquals(free(8), state(day = 27, bonusDays = 7))
        assertEquals(bonus(7), state(day = 28, bonusDays = 7))
        assertEquals(bonus(1), state(day = 34, bonusDays = 7))
        assertEquals(locked, state(day = 35, bonusDays = 7))
    }

    @Test
    fun plusAllowsAfterTheFreeDays() {
        val plus = now.plusSeconds(1)

        assertEquals(AccessState(true, AccessReason.PLUS, 0), state(day = 40, plusUntil = plus))
        assertEquals(AccessState(true, AccessReason.PLUS, 28), state(day = 0, plusUntil = plus))
    }

    @Test
    fun expiredPlusDoesNotAllow() {
        assertEquals(locked, state(day = 28, plusUntil = now))
        assertEquals(locked, state(day = 28, plusUntil = now.minusSeconds(1)))
        assertEquals(free(28), state(day = 0, plusUntil = now.minusSeconds(1)))
    }

    @Test
    fun theLockStartsAfterTheFreeDaysOrWhenPlusEnded() {
        val config = AccessConfig()
        assertEquals(install.plusDays(28), Access.firstLockedDay(install, 0, null, config))
        assertEquals(install.plusDays(35), Access.firstLockedDay(install, 7, null, config))
        assertEquals(install.plusDays(28), Access.firstLockedDay(install, 0, install.plusDays(3), config))
        assertEquals(install.plusDays(60), Access.firstLockedDay(install, 0, install.plusDays(60), config))
    }

    @Test
    fun theFreeDaysComeFromTheConfig() {
        assertEquals(locked, state(day = 7, config = AccessConfig(freeDays = 7)))
    }
}
