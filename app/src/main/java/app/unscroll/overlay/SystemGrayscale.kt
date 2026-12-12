package app.unscroll.overlay

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log

/** The secure settings the daltonizer uses. An interface so the restore logic can be tested on the JVM. */
interface SecureSettings {
    /** True when `WRITE_SECURE_SETTINGS` was granted over adb. */
    val canWrite: Boolean

    fun get(key: String): String?

    fun put(key: String, value: String)
}

/** The values found before grayscale was turned on. Persisted, so a killed process can still restore them. */
data class SavedDaltonizer(val enabled: String?, val mode: String?)

interface GrayscaleStore {
    fun load(): SavedDaltonizer?

    fun save(saved: SavedDaltonizer)

    fun clear()
}

/**
 * True grayscale through the system monochrome daltonizer (ADR 0002). Does nothing unless `WRITE_SECURE_SETTINGS`
 * was granted. The previous values are saved before the first change and always written back by [restore].
 * Call [restore] when the overlay is created too: it undoes a grayscale left on by a killed process.
 */
class SystemGrayscale(private val settings: SecureSettings, private val store: GrayscaleStore) {
    val isOn: Boolean get() = store.load() != null

    val isAllowed: Boolean get() = settings.canWrite

    /** Turns grayscale on. Returns false when it isn't allowed. */
    fun enable(): Boolean {
        if (isOn) return true
        if (!settings.canWrite) return false
        return try {
            store.save(SavedDaltonizer(settings.get(KEY_ENABLED), settings.get(KEY_MODE)))
            settings.put(KEY_MODE, MODE_MONOCHROMACY)
            settings.put(KEY_ENABLED, "1")
            true
        } catch (e: RuntimeException) {
            // SecurityException if the grant was revoked meanwhile. Undo what was written.
            Log.w(TAG, "Could not turn on grayscale", e)
            restore()
            false
        }
    }

    /** Writes back the values saved by [enable]. Safe to call any number of times. */
    fun restore() {
        val saved = store.load() ?: return
        try {
            // A setting that was never set reads as null: the daltonizer was off. A missing mode is left as it is,
            // since it has no effect while the daltonizer is off.
            settings.put(KEY_ENABLED, saved.enabled ?: "0")
            saved.mode?.let { settings.put(KEY_MODE, it) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not restore the display colours", e)
        } finally {
            store.clear()
        }
    }

    companion object {
        private const val TAG = "SystemGrayscale"
        const val KEY_ENABLED = "accessibility_display_daltonizer_enabled"
        const val KEY_MODE = "accessibility_display_daltonizer"

        /** `AccessibilityManager.DALTONIZER_SIMULATE_MONOCHROMACY`. */
        const val MODE_MONOCHROMACY = "0"

        fun create(context: Context): SystemGrayscale =
            SystemGrayscale(AndroidSecureSettings(context), PrefsGrayscaleStore(context))
    }
}

private class AndroidSecureSettings(private val context: Context) : SecureSettings {
    private val resolver: ContentResolver = context.contentResolver

    override val canWrite: Boolean
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    override fun get(key: String): String? = Settings.Secure.getString(resolver, key)

    override fun put(key: String, value: String) {
        Settings.Secure.putString(resolver, key, value)
    }
}

private class PrefsGrayscaleStore(context: Context) : GrayscaleStore {
    private val prefs = context.getSharedPreferences("system_grayscale", Context.MODE_PRIVATE)

    override fun load(): SavedDaltonizer? = if (prefs.getBoolean(KEY_ACTIVE, false)) {
        SavedDaltonizer(prefs.getString(KEY_ENABLED, null), prefs.getString(KEY_MODE, null))
    } else {
        null
    }

    override fun save(saved: SavedDaltonizer) {
        // commit, not apply: the values must be on disk before the display changes, in case the process dies.
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_ENABLED, saved.enabled)
            .putString(KEY_MODE, saved.mode)
            .commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object {
        const val KEY_ACTIVE = "active"
        const val KEY_ENABLED = "enabled"
        const val KEY_MODE = "mode"
    }
}
