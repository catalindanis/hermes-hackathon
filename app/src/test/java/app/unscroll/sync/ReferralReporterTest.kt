package app.unscroll.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.unscroll.data.local.FakeUsageHistory
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.local.model.DailySummary
import app.unscroll.data.remote.FakePlusRepository
import app.unscroll.data.remote.FakePlusServer
import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.time.FakeClock
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val APP = "com.instagram.android"

class ReferralReporterTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Day 27 after install: the last free day, in plan week 4. */
    private val today = LocalDate.of(2026, 3, 28)
    private val installDate = today.minusDays(27)
    private val clock = FakeClock(today.atTime(20, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
    private val history = FakeUsageHistory()
    private val server = FakePlusServer()

    /** No time in the target app since a week before install, so every day since install is good. */
    private fun recordGoodDays() {
        history.summaries.value = (-7L..26L).map {
            DailySummary(installDate.plusDays(it), mapOf(APP to 0), intentionalOpens = 0, totalOpens = 0)
        }
    }

    private suspend fun TestScope.store(): SettingsStore {
        val store = SettingsStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "s.preferences_pb") },
            setOf(APP)
        )
        store.setInstallDate(installDate)
        return store
    }

    private fun friend(store: SettingsStore) = FakePlusRepository(clock, "friend", server, store)

    private suspend fun useInviteCode(plus: FakePlusRepository) {
        val code = FakePlusRepository(clock, "inviter", server).myReferralCode().getOrThrow()
        plus.useReferralCode(code).getOrThrow()
    }

    private fun reporter(plus: FakePlusRepository, store: SettingsStore) =
        ReferralReporter(plus, history, store.settings, clock, AppConfig())

    private fun qualified() = server.referrals.getValue("friend").qualified

    @Test
    fun anUnripeMandarinIsNotReported() = runTest {
        val store = store()
        val plus = friend(store)
        useInviteCode(plus)

        assertNull(reporter(plus, store).report())

        assertFalse(qualified())
        assertFalse(store.settings.first().qualificationReported)
    }

    @Test
    fun aRipeMandarinWithoutAnInviteCodeIsNotReported() = runTest {
        recordGoodDays()
        val store = store()
        val plus = friend(store)
        // The server has an inviter, but this phone never saw a code.
        useInviteCode(FakePlusRepository(clock, "friend", server))

        reporter(plus, store).report()

        assertFalse(qualified())
        assertFalse(store.settings.first().qualificationReported)
    }

    @Test
    fun aRipeInvitedMandarinIsReportedAndSaved() = runTest {
        recordGoodDays()
        val store = store()
        val plus = friend(store)
        useInviteCode(plus)

        assertNull(reporter(plus, store).report())

        assertTrue(qualified())
        assertTrue(store.settings.first().qualificationReported)
    }

    @Test
    fun aFriendRipeOnTheLastFreeDayIsStillReportedTheNextDay() = runTest {
        recordGoodDays()
        val store = store()
        val plus = friend(store)
        useInviteCode(plus)
        // Day 28: the free days are used up, and nothing was recorded since.
        clock.advance(Duration.ofDays(1))

        reporter(plus, store).report()

        assertTrue(qualified())
    }

    @Test
    fun aSavedReportIsNotSentAgain() = runTest {
        recordGoodDays()
        val store = store()
        val plus = friend(store)
        useInviteCode(plus)
        store.setQualificationReported()
        // Any call would fail now.
        plus.offline = true

        assertNull(reporter(plus, store).report())

        assertFalse(qualified())
    }

    @Test
    fun aFailedReportSavesNothingAndTheNextRunRetries() = runTest {
        recordGoodDays()
        val store = store()
        val plus = friend(store)
        useInviteCode(plus)
        val reporter = reporter(plus, store)

        plus.offline = true
        assertEquals(RemoteError.Kind.OFFLINE, reporter.report()?.kind)
        assertFalse(store.settings.first().qualificationReported)

        plus.offline = false
        assertNull(reporter.report())
        assertTrue(qualified())
        assertTrue(store.settings.first().qualificationReported)
    }
}
