package app.unscroll.data.remote

import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.dto.AccessRowDto
import app.unscroll.data.remote.dto.PlanArgs
import app.unscroll.data.remote.dto.UseReferralArgs
import app.unscroll.data.remote.model.AccessInfo
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.data.remote.model.PlusSource
import app.unscroll.data.remote.model.PlusStatus
import app.unscroll.engine.time.Clock
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import java.io.IOException
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Plus and referrals (ADR 0007): server rows written only by the RPCs of `0005_plus_gifts.sql` and `0006_referrals.sql`.
 * There is no payment of any kind: [demoSubscribe] is a demo button. Every call returns a [Result] whose failure is a
 * [RemoteError].
 *
 * The phone keeps a copy of what the access rule needs (the Plus end date, the bonus days, whether an invite code was
 * used and whether the qualification was reported) in `SettingsStore`, so a person who paid isn't locked out offline.
 * A successful call writes it; a failed call leaves it as it was.
 */
interface PlusRepository {
    /**
     * The last known status: [PlusStatus.FREE] offline, without Supabase and before the first [refresh]. A failed call
     * leaves it as it was, so a network blip does not take Plus away.
     */
    val status: StateFlow<PlusStatus>

    /**
     * Reads the Plus status and the referral counts (`my_access`), publishes the status on [status] and writes the
     * phone's cache (end date and bonus days). A person who never had Plus is [PlusStatus.FREE].
     */
    suspend fun refresh(): Result<AccessInfo>

    /** Demo only, no payment. Adds the plan's days to the current end date and writes the cache. */
    suspend fun demoSubscribe(plan: PlusPlan): Result<PlusStatus>

    /** This person's referral code, created on the first call; the same code every time. */
    suspend fun myReferralCode(): Result<String>

    /**
     * Uses a friend's [code] (any case, spaces ignored). Onboarding only, once. Fails with `OWN_CODE`, `ALREADY_INVITED`
     * or `INVITE_NOT_FOUND`. Saves `inviteCodeUsed` on success, and also on `ALREADY_INVITED` (the server already has an
     * inviter, so there is nothing left to send).
     */
    suspend fun useReferralCode(code: String): Result<Unit>

    /** Tells the server this person's mandarin is ripe, so the inviter earns a week. Safe to call again. Saves `qualificationReported`. */
    suspend fun reportQualified(): Result<Unit>
}

/** [PlusRepository] over the RPCs `my_access`, `demo_subscribe`, `my_referral_code`, `use_referral_code`, `report_referral_qualified`. */
class SupabasePlusRepository(
    provider: SupabaseProvider,
    auth: AuthRepository,
    private val clock: Clock,
    settings: SettingsStore
) : PlusRepository {
    private val remote = RemoteSession(provider, auth)
    private val cache = PlusCache(settings)
    private val current = MutableStateFlow(PlusStatus.FREE)

    // One call that publishes the status at a time, so a slow refresh can't land after a subscribe that started later
    // and put an older status back (in the flow and in the cache).
    private val publishing = Mutex()

    override val status: StateFlow<PlusStatus> = current.asStateFlow()

    override suspend fun refresh(): Result<AccessInfo> = publishing.withLock {
        remote.run { client, _ ->
            client.postgrest.rpc("my_access").decodeList<AccessRowDto>().firstOrNull().toAccessInfo(clock.now())
        }.onSuccess {
            current.value = it.plus
            cache.save(it)
        }
    }

    override suspend fun demoSubscribe(plan: PlusPlan): Result<PlusStatus> = publishing.withLock {
        remote.run { client, _ ->
            val until = client.postgrest.rpc("demo_subscribe", PlanArgs(plan.id)).decodeAs<String>()
            plusStatus(OffsetDateTime.parse(until).toInstant(), PlusSource.DEMO, clock.now())
        }.onSuccess {
            current.value = it
            cache.save(it)
        }
    }

    // The three referral calls below never publish [status], so they run outside the `publishing` lock on purpose.
    override suspend fun myReferralCode(): Result<String> = remote.run { client, _ ->
        client.postgrest.rpc("my_referral_code").decodeAs<String>()
    }

    override suspend fun useReferralCode(code: String): Result<Unit> = remote.run { client, _ ->
        client.postgrest.rpc("use_referral_code", UseReferralArgs(code))
        Unit
    }.inviteNotFound().also { result ->
        val kind = (result.exceptionOrNull() as? RemoteError)?.kind
        if (result.isSuccess || kind == RemoteError.Kind.ALREADY_INVITED) cache.inviteCodeUsed()
    }

    override suspend fun reportQualified(): Result<Unit> = remote.run { client, _ ->
        client.postgrest.rpc("report_referral_qualified")
        Unit
    }.onSuccess { cache.qualificationReported() }

    /** `invalid_code` means "no group has this invite code" in the group flow. For a referral it gets its own message. */
    private fun <T> Result<T>.inviteNotFound(): Result<T> {
        val error = exceptionOrNull() as? RemoteError
        return if (error?.kind == RemoteError.Kind.INVALID_CODE) {
            Result.failure(RemoteError(RemoteError.Kind.INVITE_NOT_FOUND, error))
        } else {
            this
        }
    }
}

/**
 * Writes the phone's copy of the access facts (ADR 0007) after a call that succeeded on the server. A write that fails
 * (a full disk) is swallowed: the server already did its part, and the next [PlusRepository.refresh] writes it again.
 * Used by [SupabasePlusRepository] and by the test fake, so both write the same things.
 */
internal class PlusCache(private val settings: SettingsStore) {
    suspend fun save(info: AccessInfo) = write {
        settings.setPlusUntil(info.plus.until)
        settings.setBonusDays(info.referrals.bonusDays)
    }

    /** After a subscribe: the end date only, the bonus days are not part of its answer. */
    suspend fun save(plus: PlusStatus) = write { settings.setPlusUntil(plus.until) }

    suspend fun inviteCodeUsed() = write { settings.setInviteCodeUsed() }

    suspend fun qualificationReported() = write { settings.setQualificationReported() }

    private suspend fun write(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
            // Kept as it was; see the class comment.
        }
    }
}
