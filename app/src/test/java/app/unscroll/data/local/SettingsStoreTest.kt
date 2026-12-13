package app.unscroll.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val defaults = setOf("com.instagram.android")

    private fun TestScope.store() = SettingsStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "settings.preferences_pb") },
        defaults
    )

    @Test
    fun startsWithDefaults() = runTest {
        val settings = store().settings.first()

        assertNull(settings.installDate)
        assertEquals(defaults, settings.targetPackages)
        assertNull(settings.hobby)
        assertFalse(settings.demoMode)
        assertFalse(settings.historyImported)
        assertEquals(emptyMap(), settings.configOverrides)
    }

    @Test
    fun savesEveryValue() = runTest {
        val store = store()
        store.setInstallDate(LocalDate.of(2026, 12, 1))
        store.setTargetPackages(setOf("a", "b"))
        store.setHobby("guitar")
        store.startDemo(Instant.ofEpochMilli(5_000), LocalDate.of(2026, 12, 1))
        store.setHistoryImported(true)
        store.setConfigOverrides(mapOf("fade.maxAlpha" to JsonPrimitive(0.4), "plan.weeks" to JsonPrimitive(6)))

        val settings = store.settings.first()

        assertEquals(
            Settings(
                installDate = LocalDate.of(2026, 12, 1),
                targetPackages = setOf("a", "b"),
                hobby = "guitar",
                demoMode = true,
                configOverrides = mapOf("fade.maxAlpha" to JsonPrimitive(0.4), "plan.weeks" to JsonPrimitive(6)),
                demoStartedAt = Instant.ofEpochMilli(5_000),
                historyImported = true
            ),
            settings
        )
    }

    @Test
    fun savesThePlusAndReferralCache() = runTest {
        val store = store()
        val empty = store.settings.first()
        assertNull(empty.plusUntil)
        assertEquals(0, empty.bonusDays)
        assertFalse(empty.inviteCodeUsed)
        assertFalse(empty.qualificationReported)

        store.setPlusUntil(Instant.ofEpochMilli(9_000))
        store.setBonusDays(14)
        store.setInviteCodeUsed()
        store.setQualificationReported()

        val saved = store.settings.first()
        assertEquals(Instant.ofEpochMilli(9_000), saved.plusUntil)
        assertEquals(14, saved.bonusDays)
        assertTrue(saved.inviteCodeUsed)
        assertTrue(saved.qualificationReported)

        store.setPlusUntil(null)
        assertNull(store.settings.first().plusUntil)
    }

    @Test
    fun theDemoKeepsThePlusAndReferralCache() = runTest {
        val store = store()
        store.setPlusUntil(Instant.ofEpochMilli(9_000))
        store.setBonusDays(7)

        store.startDemo(Instant.ofEpochMilli(1_000), LocalDate.of(2026, 10, 1))
        store.stopDemo()

        assertEquals(Instant.ofEpochMilli(9_000), store.settings.first().plusUntil)
        assertEquals(7, store.settings.first().bonusDays)
    }

    @Test
    fun aLockedPeriodBecomesUnmonitoredDaysUntilDemoReplacesTheHistory() = runTest {
        val store = store()
        val install = LocalDate.of(2026, 11, 1)
        store.setInstallDate(install)

        store.markLocked(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 10, 1)) // worked out for another install date
        assertNull(store.settings.first().lockedSince)

        store.markLocked(LocalDate.of(2026, 11, 29), install)
        store.markLocked(LocalDate.of(2026, 12, 5), install)
        assertEquals(LocalDate.of(2026, 11, 29), store.settings.first().lockedSince)

        store.endLockedPeriod(LocalDate.of(2026, 12, 6))
        store.endLockedPeriod(LocalDate.of(2026, 12, 9))
        assertNull(store.settings.first().lockedSince)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 29)..LocalDate.of(2026, 12, 6)),
            store.settings.first().unmonitored
        )

        store.startDemo(Instant.ofEpochMilli(1_000), LocalDate.of(2026, 10, 1))
        assertEquals(emptyList(), store.settings.first().unmonitored)
    }

    @Test
    fun theGoalSyncStateStartsEmpty() = runTest {
        val settings = store().settings.first()

        assertNull(settings.hiddenNameDay)
        assertEquals(emptySet(), settings.submittedResults)
        assertEquals(emptySet(), settings.submittedGains)
    }

    @Test
    fun savesTheHiddenNameDayAndClearsIt() = runTest {
        val store = store()

        store.setHiddenNameDay(LocalDate.of(2026, 12, 15))
        assertEquals(LocalDate.of(2026, 12, 15), store.settings.first().hiddenNameDay)

        store.setHiddenNameDay(null)
        assertNull(store.settings.first().hiddenNameDay)
    }

    @Test
    fun updatesTheSubmittedResultsAndGainsFromTheirCurrentValue() = runTest {
        val store = store()

        store.updateSubmittedResults { it + "goal-1|20000" }
        store.updateSubmittedResults { it + "goal-1|20001" }
        store.updateSubmittedGains { it + "group-1|20000" }
        store.updateSubmittedGains { it - "group-1|20000" + "group-2|20007" }

        val settings = store.settings.first()
        assertEquals(setOf("goal-1|20000", "goal-1|20001"), settings.submittedResults)
        assertEquals(setOf("group-2|20007"), settings.submittedGains)
    }

    @Test
    fun ensureInstallDateKeepsTheFirstOne() = runTest {
        val store = store()

        assertEquals(LocalDate.of(2026, 12, 1), store.ensureInstallDate(LocalDate.of(2026, 12, 1)))
        assertEquals(LocalDate.of(2026, 12, 1), store.ensureInstallDate(LocalDate.of(2026, 12, 9)))
    }

    @Test
    fun stoppingTheDemoPutsTheRealInstallDateBack() = runTest {
        val store = store()
        store.setInstallDate(LocalDate.of(2026, 11, 1))
        store.startDemo(Instant.ofEpochMilli(1_000), LocalDate.of(2026, 11, 26))
        // A reseed must not take the demo date for the real one.
        store.startDemo(Instant.ofEpochMilli(2_000), LocalDate.of(2026, 11, 27))

        store.stopDemo()
        store.stopDemo()

        val settings = store.settings.first()
        assertEquals(LocalDate.of(2026, 11, 1), settings.installDate)
        assertFalse(settings.demoMode)
        assertNull(settings.demoStartedAt)
    }

    @Test
    fun keepsTheHighestMandarinStage() = runTest {
        val store = store()
        assertEquals(0, store.settings.first().mandarinMaxStage)

        store.raiseMandarinMaxStage(3, demoMode = false)
        store.raiseMandarinMaxStage(1, demoMode = false)

        assertEquals(3, store.settings.first().mandarinMaxStage)
    }

    @Test
    fun theDemoHasItsOwnMandarinAndTheRealOneComesBack() = runTest {
        val store = store()
        store.raiseMandarinMaxStage(2, demoMode = false)

        store.startDemo(Instant.ofEpochMilli(1_000), LocalDate.of(2026, 10, 1))
        assertEquals(0, store.settings.first().mandarinMaxStage)
        store.raiseMandarinMaxStage(4, demoMode = true)
        // A week jump starts the demo's mandarin again.
        store.startDemo(Instant.ofEpochMilli(2_000), LocalDate.of(2026, 11, 1))
        assertEquals(0, store.settings.first().mandarinMaxStage)
        store.raiseMandarinMaxStage(1, demoMode = true)

        store.stopDemo()

        assertEquals(2, store.settings.first().mandarinMaxStage)
    }

    @Test
    fun aStageFromTheOtherModeIsIgnored() = runTest {
        val store = store()
        store.startDemo(Instant.ofEpochMilli(1_000), LocalDate.of(2026, 10, 1))
        store.stopDemo()

        store.raiseMandarinMaxStage(4, demoMode = true)

        assertEquals(0, store.settings.first().mandarinMaxStage)
    }

    @Test
    fun clearingTheHobbyRemovesIt() = runTest {
        val store = store()
        store.setHobby("chess")
        store.setHobby(null)

        assertNull(store.settings.first().hobby)
    }
}
