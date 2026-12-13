package app.unscroll.data.remote.model

import java.time.Instant

/** How the signed-in person got their Plus. The server stores `demo`, or `gift` on rows from before referrals (0005). */
enum class PlusSource { DEMO, GIFT }

/** A plan of `demo_subscribe`. [id] is what the server calls it. There is no payment of any kind. */
enum class PlusPlan(val id: String) {
    MONTHLY("monthly"),
    YEARLY("yearly"),
    ORGANISATION("organisation")
}

/**
 * Whether the person has Plus. [active] is `until > now` when it was read, so a screen that stays open past [until]
 * should ask the repository to refresh. [until] and [source] are null for [FREE].
 */
data class PlusStatus(val active: Boolean, val until: Instant?, val source: PlusSource?) {
    companion object {
        /** No Plus: offline, no Supabase, before the first refresh, or a person who never had it. */
        val FREE = PlusStatus(active = false, until = null, source = null)
    }
}

/**
 * What the signed-in person's referral code did: how many friends used it ([invited]), how many of them reached a ripe
 * mandarin ([qualified]) and the free days that earned ([bonusDays]). Never who.
 */
data class ReferralSummary(val invited: Int, val qualified: Int, val bonusDays: Int) {
    companion object {
        val NONE = ReferralSummary(invited = 0, qualified = 0, bonusDays = 0)
    }
}

/** The answer of `my_access()`: the person's Plus and their referrals. */
data class AccessInfo(val plus: PlusStatus, val referrals: ReferralSummary)
