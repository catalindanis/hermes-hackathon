package app.unscroll.demo

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.model.DailySummary
import app.unscroll.data.local.model.SuggestionDone
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.model.DayUsages
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import app.unscroll.engine.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Writes believable weeks: the full days before today. The data is fixed, so every demo looks the same.
 * The last seven days are always the same. Older weeks repeat them with extra minutes during the day, so that every
 * day of an older week has the same total, [OLDER_WEEK_MINUTES] and [OLDER_WEEK_STEP] more per week further back.
 * Time goes down, so every day after the oldest seeded week is below the average of the seven before it: a good
 * day. The oldest week has no older one to be judged against; a week jump puts it before install. Evenings are heaviest, with the longest sessions
 * after 18:00 on today's and tomorrow's weekday, so the evening is a danger zone on the day of seeding and the next
 * one. A demo day is short, so reseed right before
 * presenting.
 */
class DemoSeeder(
    private val repository: LocalRepository,
    private val clock: Clock,
    private val defaultTargets: List<String> = AppConfig().targets.defaultPackages
) {
    /** The install date that puts the plan in [week] on [today]. */
    fun installDate(today: LocalDate, week: Int = DEMO_PLAN_WEEK): LocalDate = today.minusWeeks(week - 1L)

    /**
     * Adds [weeks] weeks of history; it doesn't delete what is there. Without a target app it uses the default
     * ones.
     */
    suspend fun seed(today: LocalDate, targetPackages: Set<String>, weeks: Int = 1) {
        val apps = targetPackages.ifEmpty { defaultTargets.toSet() }.sorted()
        val main = apps.first()
        val other = apps.getOrElse(1) { main }

        for (daysAgo in 1..weeks * DAYS.size) {
            // DAYS runs from 7 days ago to yesterday, and an older day copies the one with the same weekday.
            val day = DAYS[DAYS.lastIndex - (daysAgo - 1) % DAYS.size]
            val weeksBack = (daysAgo - 1) / DAYS.size
            val date = today.minusDays(daysAgo.toLong())
            val base = sessionsOf(day, date, main, other)
            val extra = if (weeksBack == 0) 0 else olderWeekMinutes(weeksBack) - minutesOf(base)
            check(extra >= 0) { "OLDER_WEEK_MINUTES must be above every day of the last week" }
            val sessions = base + extraSessions(extra, date, main)
            val opens = sessions.map { (session, outcome) -> OpenEvent(session.pkg, session.start, outcome) } +
                day.dismissedAt.map { OpenEvent(main, at(date, it), OpenOutcome.DISMISSED) }

            sessions.forEach { repository.saveSession(it.first) }
            opens.forEach { repository.recordOpen(it) }
            if (weeksBack == 0) {
                day.suggestions.forEach { (time, id) ->
                    repository.recordSuggestionDone(SuggestionDone(id, at(date, time)))
                }
            }
            repository.saveDailySummary(
                DailySummary(
                    date = date,
                    appMinutes = DayUsages.forDate(date, sessions.map { it.first }, clock.zone, clock.now()).appMinutes,
                    intentionalOpens = opens.count { it.outcome == OpenOutcome.INTENTIONAL },
                    totalOpens = opens.size
                )
            )
        }
    }

    private fun sessionsOf(day: Day, date: LocalDate, main: String, other: String): List<Pair<Session, OpenOutcome>> {
        fun session(pkg: String, time: LocalTime, minutes: Int, outcome: OpenOutcome): Pair<Session, OpenOutcome> {
            val start = at(date, time)
            return Session(pkg, start, start.plusSeconds(minutes * 60L)) to outcome
        }
        return listOfNotNull(
            session(other, t(12, 30), 8, OpenOutcome.IGNORED),
            session(main, t(18, 5), day.eveningMinutes, OpenOutcome.INTENTIONAL),
            day.secondEveningMinutes?.let { session(main, t(19, 10), it, OpenOutcome.IGNORED) },
            session(other, t(21, 30), 14, OpenOutcome.INTENTIONAL),
            session(main, t(22, 30), 10, OpenOutcome.IGNORED)
        )
    }

    /**
     * [minutes] of extra use, split into short sessions over the morning and afternoon so that no hour comes close to
     * the evening's.
     */
    private fun extraSessions(minutes: Int, date: LocalDate, pkg: String): List<Pair<Session, OpenOutcome>> {
        return EXTRA_TIMES.mapIndexedNotNull { i, time ->
            val share = minutes / EXTRA_TIMES.size + if (i < minutes % EXTRA_TIMES.size) 1 else 0
            if (share == 0) return@mapIndexedNotNull null
            val start = at(date, time)
            Session(pkg, start, start.plusSeconds(share * 60L)) to OpenOutcome.IGNORED
        }
    }

    private fun minutesOf(sessions: List<Pair<Session, OpenOutcome>>): Int =
        sessions.sumOf { (session, _) -> Duration.between(session.start, checkNotNull(session.end)).toMinutes() }
            .toInt()

    private fun at(date: LocalDate, time: LocalTime): Instant = date.atTime(time).atZone(clock.zone).toInstant()

    private class Day(
        val daysAgo: Int,
        val eveningMinutes: Int,
        val secondEveningMinutes: Int?,
        /** Opens that ended with "I don't need this now". */
        val dismissedAt: List<LocalTime>,
        /** When a suggestion was marked done, and its id in `catalog/suggestions.json`. */
        val suggestions: List<Pair<LocalTime, String>>
    )

    private companion object {
        const val DEMO_PLAN_WEEK = 3

        /** The daily minutes of the week before the last one; above the heaviest day of the last week. */
        const val OLDER_WEEK_MINUTES = 125
        const val OLDER_WEEK_STEP = 5

        /** The daily minutes of a week [weeksBack] weeks before the last one (1 = the week just before it). */
        fun olderWeekMinutes(weeksBack: Int): Int = OLDER_WEEK_MINUTES + OLDER_WEEK_STEP * (weeksBack - 1)

        fun t(hour: Int, minute: Int = 0): LocalTime = LocalTime.of(hour, minute)

        val EXTRA_TIMES = listOf(t(7), t(9), t(11), t(14), t(15))

        val DAYS = listOf(
            Day(7, 52, 35, listOf(t(9, 15), t(16)), listOf(t(16, 2) to "water")),
            Day(6, 48, 34, listOf(t(10, 40), t(17, 20)), listOf(t(17, 22) to "stretch")),
            Day(5, 40, null, listOf(t(11, 5), t(15, 45)), listOf(t(15, 47) to "walk")),
            Day(4, 30, null, listOf(t(14, 10)), listOf(t(14, 12) to "text_friend")),
            // The most opened day, so the reflection has one to name.
            Day(
                3,
                32,
                null,
                listOf(t(8, 30), t(9, 50), t(11, 20), t(14, 35), t(16, 25), t(20, 15)),
                listOf(t(8, 32) to "water", t(16, 27) to "book_page")
            ),
            Day(2, 26, null, listOf(t(13, 15), t(17)), listOf(t(17, 3) to "hobby_step")),
            Day(1, 28, null, listOf(t(9, 40), t(16, 50)), listOf(t(9, 42) to "water", t(16, 52) to "stretch"))
        )
    }
}
