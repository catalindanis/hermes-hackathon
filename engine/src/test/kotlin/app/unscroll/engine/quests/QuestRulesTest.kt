package app.unscroll.engine.quests

import app.unscroll.engine.catalog.Quest
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.SuggestionDone
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class QuestRulesTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val monday = LocalDate.of(2026, 12, 7)
    private val clock = FakeClock(at(monday.plusDays(3), hour = 12), zone)
    private val rules = QuestRules(clock)

    private val move = Quest("move", "k", suggestionIds = listOf("stretch", "walk"), weeklyTarget = 3)
    private val letItGo = Quest("let_it_go", "k", openOutcome = OpenOutcome.DISMISSED, weeklyTarget = 3)

    private fun at(date: LocalDate, hour: Int): Instant = date.atTime(hour, 0).atZone(zone).toInstant()

    private fun done(id: String, date: LocalDate, hour: Int = 10) = SuggestionDone(id, at(date, hour))

    private fun open(outcome: OpenOutcome, date: LocalDate, hour: Int = 10) = OpenEvent(APP, at(date, hour), outcome)

    @Test
    fun theWeekStartsOnMondayInTheClockZone() {
        assertEquals(monday, rules.weekStart())

        clock.set(at(monday, hour = 0).plusSeconds(60))
        assertEquals(monday, rules.weekStart())
    }

    @Test
    fun countsTheQuestsSuggestions() {
        val done = listOf(done("stretch", monday), done("walk", monday.plusDays(1)), done("water", monday))

        val status = rules.progress(listOf(move), done, emptyList()).single()

        assertEquals(QuestStatus("move", monday, count = 2, target = 3), status)
        assertFalse(status.completed)
    }

    @Test
    fun countsOpensWithTheQuestsOutcome() {
        val opens = listOf(
            open(OpenOutcome.DISMISSED, monday),
            open(OpenOutcome.DISMISSED, monday.plusDays(2)),
            open(OpenOutcome.INTENTIONAL, monday),
            open(OpenOutcome.IGNORED, monday)
        )

        val status = rules.progress(listOf(letItGo, move), emptyList(), opens)

        assertEquals(listOf(2, 0), status.map { it.count })
    }

    @Test
    fun lastWeekDoesNotCount() {
        val sundayNight = done("walk", monday.minusDays(1), hour = 23)
        val lastMondayOpen = open(OpenOutcome.DISMISSED, monday.minusDays(7))

        val status = rules.progress(listOf(move, letItGo), listOf(sundayNight), listOf(lastMondayOpen))

        assertEquals(listOf(0, 0), status.map { it.count })
    }

    @Test
    fun theCountStopsAtTheTarget() {
        val opens = List(5) { open(OpenOutcome.DISMISSED, monday, hour = 8 + it) }

        val status = rules.progress(listOf(letItGo), emptyList(), opens).single()

        assertEquals(3, status.count)
        assertTrue(status.completed)
    }

    private companion object {
        const val APP = "com.instagram.android"
    }
}
