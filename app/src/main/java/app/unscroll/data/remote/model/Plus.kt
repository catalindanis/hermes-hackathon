package app.unscroll.data.remote.model

import app.unscroll.engine.mandarin.GiftKind
import java.time.Instant

/** How the signed-in person got their Plus. The server stores `demo` or `gift`. */
enum class PlusSource { DEMO, GIFT }

/**
 * Whether the person has Plus. [active] is `until > now` when it was read, so a screen that stays open past [until]
 * should ask the repository to refresh. [until] and [source] are null for [FREE].
 *
 * Nothing that exists today may check [active] until the team decides what Plus adds (ADR 0006).
 */
data class PlusStatus(val active: Boolean, val until: Instant?, val source: PlusSource?) {
    companion object {
        /** No Plus: offline, no Supabase, before the first refresh, or a person who never had it. */
        val FREE = PlusStatus(active = false, until = null, source = null)
    }
}

/** A gift code the signed-in person created. [redeemed] is whether a friend used it; who is never known. */
data class GiftCode(val code: String, val kind: GiftKind, val days: Int, val redeemed: Boolean)
