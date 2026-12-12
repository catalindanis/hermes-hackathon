package app.unscroll.engine.insights

import java.time.Duration

/** The hour of the day where sessions that start in it last longest on average. */
class LongestScrollTimeRule(private val minSessionsPerHour: Int, private val minExtraMinutes: Int) : InsightRule {
    override val id = ID

    override fun evaluate(data: WeekData): Insight? {
        val lengthsByHour = data.sessions.mapNotNull { session ->
            val end = session.end ?: return@mapNotNull null
            val millis = Duration.between(session.start, end).toMillis()
            if (millis > 0) session.start.atZone(data.zone).hour to millis else null
        }
        val overallAverage = lengthsByHour.map { it.second }.average()
        // Sorted, so that a tie goes to the earliest hour.
        val peak = lengthsByHour.groupBy({ it.first }, { it.second })
            .filterValues { it.size >= minSessionsPerHour }
            .mapValues { it.value.average() }
            .toSortedMap()
            .maxByOrNull { it.value }
            ?: return null

        val extraMillis = peak.value - overallAverage
        if (extraMillis <= 0 || extraMillis < Duration.ofMinutes(minExtraMinutes.toLong()).toMillis()) return null

        return Insight(id, 1 - overallAverage / peak.value, mapOf(ARG_HOUR to peak.key))
    }

    companion object {
        const val ID = "longest_scroll_time"

        /** 0..23, in the person's time zone. */
        const val ARG_HOUR = "hour"
    }
}
