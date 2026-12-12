package app.unscroll.engine.insights

/** The day of the week with the most opens. */
class MostOpenedDayRule(private val minOpens: Int) : InsightRule {
    override val id = ID

    override fun evaluate(data: WeekData): Insight? {
        if (data.opens.size < minOpens) return null
        val opensByDate = data.opens.groupingBy { it.at.atZone(data.zone).toLocalDate() }.eachCount()
        // Days with data and no opens count too: they are what the peak stands out from.
        val observedDays = (data.days.map { it.date } + opensByDate.keys).toSet().size
        // Sorted, so that a tie goes to the earliest date.
        val peak = opensByDate.toSortedMap().maxByOrNull { it.value } ?: return null

        val strength = 1 - data.opens.size.toDouble() / observedDays / peak.value
        return if (strength > 0) Insight(id, strength, mapOf(ARG_DAY_OF_WEEK to peak.key.dayOfWeek.value)) else null
    }

    companion object {
        const val ID = "most_opened_day"

        /** ISO day of the week: 1 is Monday, 7 is Sunday. */
        const val ARG_DAY_OF_WEEK = "dayOfWeek"
    }
}
