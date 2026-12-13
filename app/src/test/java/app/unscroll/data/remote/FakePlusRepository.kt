package app.unscroll.data.remote

import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.model.AccessInfo
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.engine.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The server two [FakePlusRepository] can share, so one "phone" can use the other's code. It follows the rules of
 * `0006_referrals.sql`; the day counts are the `app_config` values (`plus.days`, `plus.yearlyDays`,
 * `referral.bonusDays`).
 */
class FakePlusServer(var planDays: Int = 30, var yearlyDays: Int = 365, var bonusDays: Int = 7) {
    class Entitlement(val until: Instant, val source: PlusSource)

    /** The `referrals` row of one invited person. [bonusDays] is frozen when the friend qualifies. */
    class Referral(val inviter: String, var bonusDays: Int? = null) {
        val qualified: Boolean get() = bonusDays != null
    }

    val entitlements = mutableMapOf<String, Entitlement>()

    /** User id to referral code. */
    val codes = mutableMapOf<String, String>()

    /** Invitee id to the referral. One inviter per person. */
    val referrals = mutableMapOf<String, Referral>()
}

/**
 * A [PlusRepository] for tests of the Plus screen (#79), invites (#80), the qualification report (#102) and anything that
 * reads [status]. It needs no Supabase and applies the same rules as the server: one inviter per person, never
 * yourself, a report counts once, a subscription extends from the later of now and the current end date. Like the real
 * repository it writes the phone's cache to [settings] after each successful call. Set [offline] to make every call fail
 * with `OFFLINE`, the way a build without Supabase does (the status and the cache stay what they were).
 */
class FakePlusRepository(
    private val clock: Clock,
    private val userId: String = "me",
    private val server: FakePlusServer = FakePlusServer(),
    settings: SettingsStore? = null
) : PlusRepository {
    var offline = false

    /** Every plan [demoSubscribe] was called with, in order, also the calls that failed. */
    val subscribedPlans = mutableListOf<PlusPlan>()

    private val cache = settings?.let(::PlusCache)
    private val current = MutableStateFlow(PlusStatus.FREE)

    override val status: StateFlow<PlusStatus> = current.asStateFlow()

    override suspend fun refresh(): Result<AccessInfo> = call { readAccess() }.onSuccess {
        current.value = it.plus
        cache?.save(it)
    }

    override suspend fun demoSubscribe(plan: PlusPlan): Result<PlusStatus> = call {
        extend(if (plan == PlusPlan.MONTHLY) server.planDays else server.yearlyDays)
    }.also { subscribedPlans += plan }.onSuccess {
        current.value = it
        cache?.save(it)
    }

    override suspend fun myReferralCode(): Result<String> = call {
        server.codes.getOrPut(userId) { "FAKE%02d".format(server.codes.size + 1) }
    }

    override suspend fun useReferralCode(code: String): Result<Unit> = call {
        if (userId in server.referrals) throw RemoteError(RemoteError.Kind.ALREADY_INVITED)
        val clean = code.filterNot(Char::isWhitespace).uppercase()
        val inviter = server.codes.entries.firstOrNull { it.value == clean }?.key
            ?: throw RemoteError(RemoteError.Kind.INVITE_NOT_FOUND)
        if (inviter == userId) throw RemoteError(RemoteError.Kind.OWN_CODE)
        server.referrals[userId] = FakePlusServer.Referral(inviter)
    }.also { result ->
        val kind = (result.exceptionOrNull() as? RemoteError)?.kind
        if (result.isSuccess || kind == RemoteError.Kind.ALREADY_INVITED) cache?.inviteCodeUsed()
    }

    override suspend fun reportQualified(): Result<Unit> = call {
        val referral = server.referrals[userId]
        if (referral != null && !referral.qualified) referral.bonusDays = server.bonusDays
    }.onSuccess { cache?.qualificationReported() }

    private fun readAccess(): AccessInfo {
        val row = server.entitlements[userId]
        val plus = if (row == null) PlusStatus.FREE else plusStatus(row.until, row.source, clock.now())
        val mine = server.referrals.values.filter { it.inviter == userId }
        val referrals = ReferralSummary(
            invited = mine.size,
            qualified = mine.count { it.qualified },
            bonusDays = mine.sumOf { it.bonusDays ?: 0 }
        )
        return AccessInfo(plus, referrals)
    }

    /** Adds [days] to the later of now and the current end date, as `greatest(now(), plus_until) + days` does. */
    private fun extend(days: Int): PlusStatus {
        val now = clock.now()
        val from = server.entitlements[userId]?.until?.takeIf { it.isAfter(now) } ?: now
        server.entitlements[userId] = FakePlusServer.Entitlement(
            from.plus(Duration.ofDays(days.toLong())),
            PlusSource.DEMO
        )
        return readAccess().plus
    }

    private fun <T> call(block: () -> T): Result<T> {
        if (offline) return Result.failure(RemoteError(RemoteError.Kind.OFFLINE))
        return try {
            Result.success(block())
        } catch (e: RemoteError) {
            Result.failure(e)
        }
    }
}
