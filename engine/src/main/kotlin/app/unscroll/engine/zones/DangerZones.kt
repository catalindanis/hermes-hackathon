package app.unscroll.engine.zones

import app.unscroll.engine.config.ZonesConfig
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** The times and apps where the person usually scrolls the most. */
object DangerZones {
    /**
     * Returns the weekday × hour × app buckets with the most session time: those at or above the
     * `zones.minPercentile` of all used buckets (nearest rank), and at most `zones.topN` of them. [opens] only
     * decide between buckets with equal time. Running sessions are not counted. The caller picks how much
     * history to pass.
     */
    fun compute(opens: List<OpenEvent>, sessions: List<Session>, config: ZonesConfig, zone: ZoneId): Set<ZoneKey> {
        val millis = millisPerBucket(sessions, zone)
        if (millis.isEmpty()) return emptySet()

        val sorted = millis.values.sorted()
        val rank = ceil(config.minPercentile * sorted.size).toInt().coerceIn(1, sorted.size)
        val threshold = sorted[rank - 1]
        val openCounts = opens.groupingBy { ZoneKey.of(it.pkg, it.at, zone) }.eachCount()

        return millis.filterValues { it >= threshold }
            .keys
            .sortedWith(
                compareByDescending<ZoneKey> { millis.getValue(it) }
                    .thenByDescending { openCounts[it] ?: 0 }
                    .thenBy { it.day }
                    .thenBy { it.hour }
                    .thenBy { it.pkg }
            )
            .take(config.topN)
            .toSet()
    }

    /** Session time per bucket. A session that crosses an hour is split between the hours. */
    private fun millisPerBucket(sessions: List<Session>, zone: ZoneId): Map<ZoneKey, Long> {
        val millis = mutableMapOf<ZoneKey, Long>()
        for (session in sessions) {
            val end = session.end ?: continue
            var from = session.start
            while (from < end) {
                val to = minOf(end, nextHour(from, zone))
                millis.merge(ZoneKey.of(session.pkg, from, zone), Duration.between(from, to).toMillis(), Long::plus)
                from = to
            }
        }
        return millis
    }

    /**
     * When the local clock next shows a full hour, always later than [at]. It adds the rest of the hour to [at]
     * because truncating the local time can go back past [at] around a half-hour clock change.
     */
    private fun nextHour(at: Instant, zone: ZoneId): Instant {
        val time = at.atZone(zone).toLocalTime()
        val intoHour = Duration.between(time.truncatedTo(ChronoUnit.HOURS), time)
        return at.plus(Duration.ofHours(1).minus(intoHour))
    }
}
