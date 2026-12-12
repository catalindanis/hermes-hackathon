package app.unscroll.data.remote

import app.unscroll.data.remote.dto.GiftCodeDto
import app.unscroll.data.remote.dto.GiftKindArgs
import app.unscroll.data.remote.dto.PlanArgs
import app.unscroll.data.remote.dto.PlusRowDto
import app.unscroll.data.remote.dto.RedeemGiftArgs
import app.unscroll.data.remote.model.GiftCode
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.engine.mandarin.GiftKind
import app.unscroll.engine.time.Clock
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one answer to "has Plus" (ADR 0006): a server row written only by the RPCs of `0005_plus_gifts.sql`. There is no
 * payment of any kind: [demoSubscribe] is a demo button and [redeemGift] uses a friend's code. Every call returns a
 * [Result] whose failure is a [RemoteError].
 *
 * Nothing that exists today may check [PlusStatus.active] until the team decides what Plus adds.
 */
interface PlusRepository {
    /**
     * The last known status: [PlusStatus.FREE] offline, without Supabase and before the first [refresh]. A failed call
     * leaves it as it was, so a network blip does not take Plus away.
     */
    val status: StateFlow<PlusStatus>

    /** Reads the status from the server and publishes it on [status]. A person who never had Plus is [PlusStatus.FREE]. */
    suspend fun refresh(): Result<PlusStatus>

    /** Demo only, no payment. [planId] is `plus` or `organisation`. Adds the configured days to the current end date. */
    suspend fun demoSubscribe(planId: String): Result<PlusStatus>

    /** Creates this person's gift code of [kind]. A second call returns the same code. The phone decides if it is unlocked. */
    suspend fun createGift(kind: GiftKind): Result<GiftCode>

    /** Redeems a friend's [code] (any case, spaces ignored). Fails with `OWN_CODE`, `ALREADY_REDEEMED` or `GIFT_NOT_FOUND`. */
    suspend fun redeemGift(code: String): Result<PlusStatus>

    /** The codes this person created, with whether each was used (never by whom). */
    suspend fun myGifts(): Result<List<GiftCode>>
}

/** [PlusRepository] over the RPCs `my_plus`, `demo_subscribe`, `create_gift_code`, `redeem_gift_code`, `my_gift_codes`. */
class SupabasePlusRepository(provider: SupabaseProvider, auth: AuthRepository, private val clock: Clock) :
    PlusRepository {
    private val remote = RemoteSession(provider, auth)
    private val current = MutableStateFlow(PlusStatus.FREE)

    // One call that publishes the status at a time, so a slow refresh can't land after a subscribe or redeem that
    // started later and put an older status back.
    private val publishing = Mutex()

    override val status: StateFlow<PlusStatus> = current.asStateFlow()

    override suspend fun refresh(): Result<PlusStatus> = publishing.withLock {
        remote.run { client, _ ->
            client.postgrest.rpc("my_plus").decodeList<PlusRowDto>().firstOrNull().toStatus(clock.now())
        }.publish()
    }

    override suspend fun demoSubscribe(planId: String): Result<PlusStatus> = publishing.withLock {
        remote.run { client, _ ->
            val until = client.postgrest.rpc("demo_subscribe", PlanArgs(planId)).decodeAs<String>()
            plusStatus(OffsetDateTime.parse(until).toInstant(), PlusSource.DEMO, clock.now())
        }.publish()
    }

    override suspend fun createGift(kind: GiftKind): Result<GiftCode> = remote.run { client, _ ->
        val created = client.postgrest.rpc("create_gift_code", GiftKindArgs(kind.serverValue())).decodeAs<GiftCodeDto>()
        // The create call does not say whether a friend already used this (same) code, so ask for the real state.
        val mine = client.postgrest.rpc("my_gift_codes").decodeList<GiftCodeDto>()
        val row = mine.firstOrNull { it.code == created.code } ?: created
        checkNotNull(row.toDomain()) { "the server returned a gift kind this app does not know" }
    }

    override suspend fun redeemGift(code: String): Result<PlusStatus> = publishing.withLock {
        remote.run { client, _ ->
            val until = client.postgrest.rpc("redeem_gift_code", RedeemGiftArgs(code)).decodeAs<String>()
            plusStatus(OffsetDateTime.parse(until).toInstant(), PlusSource.GIFT, clock.now())
        }.giftNotFound().publish()
    }

    override suspend fun myGifts(): Result<List<GiftCode>> = remote.run { client, _ ->
        client.postgrest.rpc("my_gift_codes").decodeList<GiftCodeDto>().mapNotNull { it.toDomain() }
    }

    private fun Result<PlusStatus>.publish(): Result<PlusStatus> = onSuccess { current.value = it }

    /** `invalid_code` means "no group has this invite code" in the group flow. For a gift it gets its own message. */
    private fun <T> Result<T>.giftNotFound(): Result<T> {
        val error = exceptionOrNull() as? RemoteError
        return if (error?.kind == RemoteError.Kind.INVALID_CODE) {
            Result.failure(RemoteError(RemoteError.Kind.GIFT_NOT_FOUND, error))
        } else {
            this
        }
    }
}
