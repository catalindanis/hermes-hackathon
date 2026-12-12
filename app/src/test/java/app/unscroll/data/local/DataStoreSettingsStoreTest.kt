package app.unscroll.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Runs [block] on a new store over the same file, as a new app process would. */
    private fun <T> withStore(block: suspend (SettingsStore) -> T): T = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val file = File(folder.root, "settings.preferences_pb")
        val result = block(DataStoreSettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file }))
        scope.coroutineContext.job.cancelAndJoin()
        result
    }

    @Test
    fun startsWithNoInstallDate() {
        assertEquals(UserSettings(), withStore { it.settings.first() })
    }

    // One write per file: on a Windows JVM, DataStore cannot replace an existing file (Android can).
    @Test
    fun keepsTheOnboardingChoices() {
        val date = LocalDate.of(2026, 3, 2)

        withStore { it.saveOnboarding(date, setOf("a.b", "c.d"), "music") }

        assertEquals(UserSettings(date, setOf("a.b", "c.d"), "music"), withStore { it.settings.first() })
    }

    @Test
    fun keepsAnEmptyChoice() {
        val date = LocalDate.of(2026, 3, 2)

        withStore { it.saveOnboarding(date, emptySet(), hobbyId = null) }

        assertEquals(UserSettings(date), withStore { it.settings.first() })
    }
}
