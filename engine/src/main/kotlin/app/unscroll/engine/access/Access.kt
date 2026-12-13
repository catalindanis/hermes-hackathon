package app.unscroll.engine.access

import app.unscroll.engine.config.AccessConfig
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class AccessReason { FREE, BONUS, PLUS, LOCKED }

/** @property freeDaysLeft free and bonus days still left, today included; 0 once they are used up. */
data class AccessState(val allowed: Boolean, val reason: AccessReason, val freeDaysLeft: Int)

/** The one rule for "may the app work?" (ADR 0007). */
object Access {
    /** The first day the app was locked: after the free and bonus days, or when Plus ended if that was later. */
    fun firstLockedDay(installDate: LocalDate, bonusDays: Int, plusEnd: LocalDate?, c: AccessConfig): LocalDate {
        val afterFree = installDate.plusDays((c.freeDays + bonusDays).toLong())
        return if (plusEnd != null && plusEnd > afterFree) plusEnd else afterFree
    }

    /**
     * [installDate] and [today] come from the app clock; [plusUntil] is the server's real time, so [now] must be the
     * wall clock. The install day is day 0.
     */
    fun state(
        installDate: LocalDate,
        today: LocalDate,
        bonusDays: Int,
        plusUntil: Instant?,
        now: Instant,
        c: AccessConfig
    ): AccessState {
        val day = ChronoUnit.DAYS.between(installDate, today)
        val freeDaysLeft = (c.freeDays + bonusDays - day).coerceAtLeast(0).toInt()
        val reason = when {
            plusUntil != null && plusUntil > now -> AccessReason.PLUS
            day < c.freeDays -> AccessReason.FREE
            freeDaysLeft > 0 -> AccessReason.BONUS
            else -> AccessReason.LOCKED
        }
        return AccessState(reason != AccessReason.LOCKED, reason, freeDaysLeft)
    }
}
