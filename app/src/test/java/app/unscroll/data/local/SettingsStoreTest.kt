package app.unscroll.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        store.setDemoMode(true)
        store.setHistoryImported(true)
        store.setConfigOverrides(mapOf("fade.maxAlpha" to JsonPrimitive(0.4), "plan.weeks" to JsonPrimitive(6)))

        val settings = store.settings.first()

        assertEquals(
            Settings(
                installDate = LocalDate.of(2026, 12, 1),
                targetPackages = setOf("a", "b"),
                hobby = "guitar",
                demoMode = true,
                historyImported = true,
                configOverrides = mapOf("fade.maxAlpha" to JsonPrimitive(0.4), "plan.weeks" to JsonPrimitive(6))
            ),
            settings
        )
    }

    @Test
    fun ensureInstallDateKeepsTheFirstOne() = runTest {
        val store = store()

        assertEquals(LocalDate.of(2026, 12, 1), store.ensureInstallDate(LocalDate.of(2026, 12, 1)))
        assertEquals(LocalDate.of(2026, 12, 1), store.ensureInstallDate(LocalDate.of(2026, 12, 9)))
    }

    @Test
    fun clearingTheHobbyRemovesIt() = runTest {
        val store = store()
        store.setHobby("chess")
        store.setHobby(null)

        assertNull(store.settings.first().hobby)
    }
}
