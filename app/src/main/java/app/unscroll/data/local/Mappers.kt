package app.unscroll.data.local

import app.unscroll.data.local.db.BanditArmEntity
import app.unscroll.data.local.db.DailySummaryEntity
import app.unscroll.data.local.db.InterventionShowEntity
import app.unscroll.data.local.db.OpenEventEntity
import app.unscroll.data.local.db.QuestProgressEntity
import app.unscroll.data.local.db.SessionEntity
import app.unscroll.data.local.db.SuggestionDoneEntity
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// Rows whose intervention id no longer exists in the enum map to null and are skipped by the repository.
// An unknown open outcome reads as IGNORED, so the open itself still counts.

private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    name?.let { value -> enumValues<T>().firstOrNull { it.name == value } }

fun OpenEvent.toEntity() = OpenEventEntity(id = id, pkg = pkg, at = at.toEpochMilli(), outcome = outcome.name)

fun OpenEventEntity.toDomain() = OpenEvent(
    pkg = pkg,
    at = Instant.ofEpochMilli(at),
    outcome = enumOrNull<OpenOutcome>(outcome) ?: OpenOutcome.IGNORED,
    id = id
)

fun Session.toEntity() = SessionEntity(id = id, pkg = pkg, startAt = start.toEpochMilli(), endAt = end?.toEpochMilli())

fun SessionEntity.toDomain() =
    Session(pkg = pkg, start = Instant.ofEpochMilli(startAt), end = endAt?.let(Instant::ofEpochMilli), id = id)

fun InterventionShow.toEntity() = InterventionShowEntity(
    id = id,
    interventionId = interventionId.name,
    variantId = variantId,
    at = at.toEpochMilli(),
    dismissed = dismissed,
    rating = rating?.name
)

fun InterventionShowEntity.toDomain(): InterventionShow? {
    val intervention = enumOrNull<InterventionId>(interventionId) ?: return null
    return InterventionShow(
        interventionId = intervention,
        variantId = variantId,
        at = Instant.ofEpochMilli(at),
        dismissed = dismissed,
        rating = enumOrNull<InterventionRating>(rating),
        id = id
    )
}

fun BanditArm.toEntity() = BanditArmEntity(interventionId.name, variantId, alpha, beta)

fun BanditArmEntity.toDomain(): BanditArm? =
    enumOrNull<InterventionId>(interventionId)?.let { BanditArm(it, variantId, alpha, beta) }

fun SuggestionDone.toEntity() = SuggestionDoneEntity(id = id, suggestionId = suggestionId, at = at.toEpochMilli())

fun SuggestionDoneEntity.toDomain() = SuggestionDone(suggestionId, Instant.ofEpochMilli(at), id)

fun QuestProgress.toEntity() = QuestProgressEntity(questId, weekStart.toEpochDay(), count)

fun QuestProgressEntity.toDomain() = QuestProgress(questId, LocalDate.ofEpochDay(weekStart), count)

fun DailySummary.toEntity() = DailySummaryEntity(
    date = date.toEpochDay(),
    appMinutesJson = Json.encodeToString(appMinutes),
    intentionalOpens = intentionalOpens,
    totalOpens = totalOpens
)

fun DailySummaryEntity.toDomain() = DailySummary(
    date = LocalDate.ofEpochDay(date),
    appMinutes = runCatching { Json.decodeFromString<Map<String, Int>>(appMinutesJson) }.getOrDefault(emptyMap()),
    intentionalOpens = intentionalOpens,
    totalOpens = totalOpens
)
