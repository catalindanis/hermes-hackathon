package app.unscroll.engine.insights

/** The day of the week with the most opens. */
class MostOpenedDayRule(private val minOpens: Int, private val minExtraOpens: Int) : InsightRule {
    override val id = ID

    override fun evaluate(data: WeekData): Insight? {
        if (data.opens.size < minOpens) return null
        val opensByDate = data.opens.groupingBy { it.at.atZone(data.zone).toLocalDate() }.eachCount()
        // Days with data and no opens count too: they are what the peak stands out from.
        val observedDays = (data.days.map { it.date } + opensByDate.keys).toSet().size
        val peak = opensByDate.maxByOrNull { it.value } ?: return null
        // With a tie, no day is the most-opened one.
        if (opensByDate.values.count { it == peak.value } > 1) return null
        val average = data.opens.size.toDouble() / observedDays
        val extraOpens = peak.value - average
        if (extraOpens <= 0 || extraOpens < minExtraOpens) return null

        return Insight(id, 1 - average / peak.value, mapOf(ARG_DAY_OF_WEEK to peak.key.dayOfWeek.value))
    }

    companion object {
        const val ID = "most_opened_day"

        /** ISO day of the week: 1 is Monday, 7 is Sunday. */
        const val ARG_DAY_OF_WEEK = "dayOfWeek"
    }
}
