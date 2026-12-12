package app.unscroll.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SettingsStoreFailureTest {
    /** In memory, and the first [failures] reads throw. */
    private class FlakyDataStore(var failures: Int = 0) : DataStore<Preferences> {
        private val stored = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = flow {
            if (failures > 0) {
                failures--
                throw IOException("read failed")
            }
            emitAll(stored)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(stored.value).also { stored.value = it }
    }

    private val date = LocalDate.of(2026, 3, 2)
    private val saved = UserSettings(date, setOf("a.b"), "music")

    private suspend fun storeWithData(dataStore: FlakyDataStore) =
        DataStoreSettingsStore(dataStore).also { it.saveOnboarding(date, setOf("a.b"), "music") }

    @Test
    fun aBriefReadFailureDoesNotLookLikeAFirstRun() = runTest {
        val dataStore = FlakyDataStore()
        val store = storeWithData(dataStore)
        dataStore.failures = 1

        assertEquals(saved, store.settings.first())
    }

    @Test
    fun aLongerFailureGivesDefaultsAndThenTheStoredSettings() = runTest {
        val dataStore = FlakyDataStore()
        val store = storeWithData(dataStore)
        dataStore.failures = 5

        assertEquals(listOf(UserSettings(), saved), store.settings.take(2).toList())
    }

    @Test
    fun savingAgainKeepsTheFirstInstallDate() = runTest {
        val store = storeWithData(FlakyDataStore())

        store.saveOnboarding(date.plusDays(30), setOf("c.d"), hobbyId = null)

        assertEquals(UserSettings(date, setOf("c.d")), store.settings.first())
    }
}
