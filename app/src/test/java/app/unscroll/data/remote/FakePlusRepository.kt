package app.unscroll.data.remote

import app.unscroll.data.remote.model.GiftCode
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.engine.mandarin.GiftKind
import app.unscroll.engine.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The server two [FakePlusRepository] can share, so one "phone" can redeem the other's code. It follows the rules of
 * `0005_plus_gifts.sql`; the day counts are the `app_config` values (`gift.weekDays`, `gift.monthDays`, `plus.days`).
 */
class FakePlusServer(var weekDays: Int = 7, var monthDays: Int = 30, var planDays: Int = 30) {
    class Entitlement(val until: Instant, val source: PlusSource)

    class Gift(
        val code: String,
        val kind: GiftKind,
        val days: Int,
        val createdBy: String,
        var redeemedBy: String? = null
    )

    val entitlements = mutableMapOf<String, Entitlement>()
    val gifts = mutableListOf<Gift>()

    fun days(kind: GiftKind): Int = when (kind) {
        GiftKind.WEEK -> weekDays
        GiftKind.MONTH -> monthDays
    }
}

/**
 * A [PlusRepository] for tests of the Plus screen (#79), gifts (#80) and anything that reads [status]. It needs no
 * Supabase and applies the same rules as the server: a code works once, your own code is refused, a redeem or a demo
 * subscription extends from the later of now and the current end date. Set [offline] to make every call fail with
 * `OFFLINE`, the way a build without Supabase does (the status stays what it was).
 */
class FakePlusRepository(
    private val clock: Clock,
    private val userId: String = "me",
    private val server: FakePlusServer = FakePlusServer()
) : PlusRepository {
    var offline = false

    private val current = MutableStateFlow(PlusStatus.FREE)

    override val status: StateFlow<PlusStatus> = current.asStateFlow()

    override suspend fun refresh(): Result<PlusStatus> = call { readStatus() }

    override suspend fun demoSubscribe(planId: String): Result<PlusStatus> = call {
        if (planId !in PLANS) throw RemoteError(RemoteError.Kind.INVALID_PLUS)
        extend(server.planDays, PlusSource.DEMO)
    }

    override suspend fun createGift(kind: GiftKind): Result<GiftCode> = call {
        val gift = server.gifts.firstOrNull { it.createdBy == userId && it.kind == kind }
            ?: FakePlusServer.Gift(
                code = "FAKE%02d".format(server.gifts.size + 1),
                kind = kind,
                days = server.days(kind),
                createdBy = userId
            ).also { server.gifts += it }
        gift.toCode()
    }

    override suspend fun redeemGift(code: String): Result<PlusStatus> = call {
        val clean = code.filterNot(Char::isWhitespace).uppercase()
        val gift = server.gifts.firstOrNull { it.code == clean } ?: throw RemoteError(RemoteError.Kind.GIFT_NOT_FOUND)
        if (gift.createdBy == userId) throw RemoteError(RemoteError.Kind.OWN_CODE)
        if (gift.redeemedBy != null) throw RemoteError(RemoteError.Kind.ALREADY_REDEEMED)
        gift.redeemedBy = userId
        extend(gift.days, PlusSource.GIFT)
    }

    override suspend fun myGifts(): Result<List<GiftCode>> = call {
        server.gifts.filter { it.createdBy == userId }.map { it.toCode() }
    }

    private fun FakePlusServer.Gift.toCode() = GiftCode(code, kind, days, redeemed = redeemedBy != null)

    private fun readStatus(): PlusStatus {
        val row = server.entitlements[userId]
        return if (row == null) PlusStatus.FREE else plusStatus(row.until, row.source, clock.now())
    }

    /** Adds [days] to the later of now and the current end date, as `greatest(now(), plus_until) + days` does. */
    private fun extend(days: Int, source: PlusSource): PlusStatus {
        val now = clock.now()
        val from = server.entitlements[userId]?.until?.takeIf { it.isAfter(now) } ?: now
        server.entitlements[userId] = FakePlusServer.Entitlement(from.plus(Duration.ofDays(days.toLong())), source)
        return readStatus()
    }

    private fun <T> call(block: () -> T): Result<T> {
        if (offline) return Result.failure(RemoteError(RemoteError.Kind.OFFLINE))
        val result = try {
            Result.success(block())
        } catch (e: RemoteError) {
            Result.failure(e)
        }
        (result.getOrNull() as? PlusStatus)?.let { current.value = it }
        return result
    }

    private companion object {
        val PLANS = setOf("plus", "organisation")
    }
}
