package app.unscroll.engine.mandarin

import app.unscroll.engine.config.GiftConfig

/** A gift of Plus. The server knows each by its lowercase name. */
enum class GiftKind { WEEK, MONTH }

/** Which gifts a mandarin stage unlocks and how long each one lasts. */
object GiftRules {
    fun unlocked(stage: Int, c: GiftConfig): Set<GiftKind> =
        GiftKind.entries.filter { stage >= stageFor(it, c) }.toSet()

    fun stageFor(kind: GiftKind, c: GiftConfig): Int = when (kind) {
        GiftKind.WEEK -> c.weekStage
        GiftKind.MONTH -> c.monthStage
    }

    fun days(kind: GiftKind, c: GiftConfig): Int = when (kind) {
        GiftKind.WEEK -> c.weekDays
        GiftKind.MONTH -> c.monthDays
    }
}
