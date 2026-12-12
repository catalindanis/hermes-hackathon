package app.unscroll.data.local

import app.unscroll.data.local.db.BanditArmEntity
import app.unscroll.data.local.db.DailySummaryEntity
import app.unscroll.data.local.db.InterventionShowEntity
import app.unscroll.data.local.db.OpenEventEntity
import app.unscroll.data.local.model.BanditArm
import app.unscroll.data.local.model.DailySummary
import app.unscroll.data.local.model.InterventionRating
import app.unscroll.data.local.model.InterventionShow
import app.unscroll.data.local.model.QuestProgress
import app.unscroll.data.local.model.SuggestionDone
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.OpenOutcome
import app.unscroll.engine.model.Session
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class MappersTest {
    private val at = Instant.ofEpochMilli(1_765_000_000_123)

    @Test
    fun openEventRoundTripsAsEpochMillis() {
        val event = OpenEvent("com.instagram.android", at, OpenOutcome.INTENTIONAL, id = 7)

        val entity = event.toEntity()

        assertEquals(OpenEventEntity(7, "com.instagram.android", 1_765_000_000_123, "INTENTIONAL"), entity)
        assertEquals(event, entity.toDomain())
    }

    @Test
    fun sessionRoundTripsWithAndWithoutEnd() {
        val running = Session("a", at, null, id = 3)
        val ended = Session("a", at, at.plusSeconds(90))

        assertEquals(running, running.toEntity().toDomain())
        assertEquals(ended, ended.toEntity().toDomain())
        assertNull(running.toEntity().endAt)
    }

    @Test
    fun interventionShowRoundTripsAndDropsUnknownIntervention() {
        val show = InterventionShow(InterventionId.WIND_DOWN, "v2", at, dismissed = true, InterventionRating.HELPED, 4)

        assertEquals(show, show.toEntity().toDomain())
        assertNull(InterventionShowEntity(1, "REMOVED_ONE", "v1", 0, false, null).toDomain())
    }

    @Test
    fun banditArmRoundTripsAndDropsUnknownIntervention() {
        val arm = BanditArm(InterventionId.OPEN_PAUSE, "breath", alpha = 3.0, beta = 1.5)

        assertEquals(arm, arm.toEntity().toDomain())
        assertNull(BanditArmEntity("REMOVED_ONE", "v", 1.0, 1.0).toDomain())
    }

    @Test
    fun datesRoundTripAsEpochDay() {
        val progress = QuestProgress("walk", LocalDate.of(2026, 12, 7), count = 2)
        val summary = DailySummary(LocalDate.of(2026, 12, 10), mapOf("a" to 42, "b" to 5), 3, 9)

        assertEquals(LocalDate.of(2026, 12, 7).toEpochDay(), progress.toEntity().weekStart)
        assertEquals(progress, progress.toEntity().toDomain())
        assertEquals(summary, summary.toEntity().toDomain())
    }

    @Test
    fun suggestionDoneRoundTrips() {
        val done = SuggestionDone("stretch", at, id = 9)

        assertEquals(done, done.toEntity().toDomain())
    }

    @Test
    fun brokenAppMinutesJsonBecomesEmpty() {
        val entity = DailySummaryEntity(date = 0, appMinutesJson = "not json", intentionalOpens = 1, totalOpens = 2)

        assertEquals(emptyMap(), entity.toDomain().appMinutes)
    }
}
