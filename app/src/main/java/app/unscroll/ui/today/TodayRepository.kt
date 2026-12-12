package app.unscroll.ui.today

import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** What the Today screen reads. Everything stays on the phone. */
interface TodayRepository {
    /** Sessions that overlap the range, running ones included. */
    fun sessions(from: Instant, to: Instant): Flow<List<Session>>

    /** Opens from [from] up to, but not including, [to]. */
    fun opens(from: Instant, to: Instant): Flow<List<OpenEvent>>

    /** Both dates inclusive. */
    fun dailySummaries(from: LocalDate, to: LocalDate): Flow<List<DailySummary>>
}

class LocalTodayRepository(private val local: LocalRepository) : TodayRepository {
    override fun sessions(from: Instant, to: Instant) = local.observeSessionsBetween(from, to)

    override fun opens(from: Instant, to: Instant) = local.observeOpensBetween(from, to)

    override fun dailySummaries(from: LocalDate, to: LocalDate) = local.observeDailySummaries(from, to)
}
