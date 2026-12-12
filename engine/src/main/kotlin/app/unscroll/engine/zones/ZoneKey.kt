package app.unscroll.engine.zones

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** One hour of one weekday in one app, in local time. [hour] is 0..23. */
data class ZoneKey(val day: DayOfWeek, val hour: Int, val pkg: String) {
    companion object {
        /** The bucket of [pkg] that contains [at]. */
        fun of(pkg: String, at: Instant, zone: ZoneId): ZoneKey {
            val local = at.atZone(zone)
            return ZoneKey(local.dayOfWeek, local.hour, pkg)
        }
    }
}
