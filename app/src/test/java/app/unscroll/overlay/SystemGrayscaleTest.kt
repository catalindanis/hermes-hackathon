package app.unscroll.overlay

import app.unscroll.overlay.SystemGrayscale.Companion.KEY_ENABLED
import app.unscroll.overlay.SystemGrayscale.Companion.KEY_MODE
import app.unscroll.overlay.SystemGrayscale.Companion.MODE_MONOCHROMACY
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric only for `android.util.Log`; the settings and the store are fakes. */
@RunWith(RobolectricTestRunner::class)
class SystemGrayscaleTest {
    private class FakeSettings(var canWriteNow: Boolean = true, initial: Map<String, String> = emptyMap()) :
        SecureSettings {
        val values = initial.toMutableMap()
        var writes = 0
        var failWrites = false

        override val canWrite: Boolean get() = canWriteNow

        override fun get(key: String): String? = values[key]

        override fun put(key: String, value: String) {
            if (failWrites) throw SecurityException("revoked")
            writes++
            values[key] = value
        }
    }

    private class FakeStore : GrayscaleStore {
        var saved: SavedDaltonizer? = null

        override fun load() = saved

        override fun save(saved: SavedDaltonizer) {
            this.saved = saved
        }

        override fun clear() {
            saved = null
        }
    }

    private val store = FakeStore()

    @Test
    fun withoutGrantNothingIsWritten() {
        val settings = FakeSettings(canWriteNow = false)
        val grayscale = SystemGrayscale(settings, store)
        assertFalse(grayscale.enable())
        assertEquals(0, settings.writes)
        assertNull(store.saved)
    }

    @Test
    fun enableTurnsOnMonochromeAndRestoreWritesBackPreviousValues() {
        val settings = FakeSettings(initial = mapOf(KEY_ENABLED to "1", KEY_MODE to "12"))
        val grayscale = SystemGrayscale(settings, store)

        assertTrue(grayscale.enable())
        assertEquals("1", settings.values[KEY_ENABLED])
        assertEquals(MODE_MONOCHROMACY, settings.values[KEY_MODE])

        grayscale.restore()
        assertEquals("1", settings.values[KEY_ENABLED])
        assertEquals("12", settings.values[KEY_MODE])
        assertFalse(grayscale.isOn)
    }

    @Test
    fun neverSetValuesRestoreToOff() {
        val settings = FakeSettings()
        val grayscale = SystemGrayscale(settings, store)
        grayscale.enable()
        grayscale.restore()
        assertEquals("0", settings.values[KEY_ENABLED])
    }

    @Test
    fun enablingTwiceKeepsTheOriginalValues() {
        val settings = FakeSettings(initial = mapOf(KEY_ENABLED to "0", KEY_MODE to "11"))
        val grayscale = SystemGrayscale(settings, store)
        grayscale.enable()
        val writes = settings.writes
        grayscale.enable()
        assertEquals(writes, settings.writes)
        grayscale.restore()
        assertEquals("0", settings.values[KEY_ENABLED])
        assertEquals("11", settings.values[KEY_MODE])
    }

    @Test
    fun aNewInstanceRestoresWhatAKilledProcessLeftOn() {
        val settings = FakeSettings(initial = mapOf(KEY_ENABLED to "0", KEY_MODE to "11"))
        SystemGrayscale(settings, store).enable()

        // The process dies; the next overlay creates a fresh instance over the same persisted store.
        SystemGrayscale(settings, store).restore()
        assertEquals("0", settings.values[KEY_ENABLED])
        assertEquals("11", settings.values[KEY_MODE])
        assertNull(store.saved)
    }

    @Test
    fun restoreWithoutEnableDoesNothing() {
        val settings = FakeSettings(initial = mapOf(KEY_ENABLED to "1"))
        SystemGrayscale(settings, store).restore()
        assertEquals(0, settings.writes)
    }

    @Test
    fun revokedGrantDoesNotThrow() {
        val settings = FakeSettings()
        val grayscale = SystemGrayscale(settings, store)
        settings.failWrites = true
        assertFalse(grayscale.enable())
        assertNull(store.saved)
    }
}
