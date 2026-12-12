package app.unscroll.ui.today

import app.unscroll.data.local.model.DailySummary
import app.unscroll.engine.model.OpenEvent
import app.unscroll.engine.model.Session
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Gives back only what falls in the asked range, as the database does. */
class FakeTodayRepository : TodayRepository {
    val sessions = MutableStateFlow(emptyList<Session>())
    val opens = MutableStateFlow(emptyList<OpenEvent>())
    val summaries = MutableStateFlow(emptyList<DailySummary>())
    var failReads = false

    override fun sessions(from: Instant, to: Instant): Flow<List<Session>> = sessions.map { all ->
        if (failReads) throw IOException("database unavailable")
        all.filter { it.start < to && (it.end ?: to) > from }
    }

    override fun opens(from: Instant, to: Instant): Flow<List<OpenEvent>> =
        opens.map { all -> all.filter { it.at >= from && it.at < to } }

    override fun dailySummaries(from: LocalDate, to: LocalDate): Flow<List<DailySummary>> =
        summaries.map { all -> all.filter { it.date >= from && it.date <= to } }
}
