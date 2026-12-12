package app.unscroll.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

data class Settings(
    /** Null until onboarding sets it. */
    val installDate: LocalDate?,
    val targetPackages: Set<String>,
    val hobby: String?,
    val demoMode: Boolean,
    /** The person's own config values, in the flat-key format of `ConfigOverrides.merge`. */
    val configOverrides: Map<String, JsonElement>,
    /** True once the first-run usage history backfill has been saved. */
    val historyImported: Boolean = false
)

/** Small on-device settings. [defaultTargets] is used until the person picks their own target apps. */
class SettingsStore(private val dataStore: DataStore<Preferences>, private val defaultTargets: Set<String>) {
    // A read error gives the defaults, so the foreground service never crashes on settings.
    val settings: Flow<Settings> = dataStore.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }.map { prefs ->
        Settings(
            installDate = prefs[INSTALL_DATE]?.let(LocalDate::ofEpochDay),
            targetPackages = prefs[TARGET_PACKAGES] ?: defaultTargets,
            hobby = prefs[HOBBY],
            demoMode = prefs[DEMO_MODE] ?: false,
            configOverrides = prefs[CONFIG_OVERRIDES]?.let(::parseOverrides).orEmpty(),
            historyImported = prefs[HISTORY_IMPORTED] ?: false
        )
    }

    suspend fun setInstallDate(date: LocalDate) {
        dataStore.edit { it[INSTALL_DATE] = date.toEpochDay() }
    }

    /** Sets the install date to [today] if none is saved yet, and returns the saved one. */
    suspend fun ensureInstallDate(today: LocalDate): LocalDate {
        dataStore.edit { if (it[INSTALL_DATE] == null) it[INSTALL_DATE] = today.toEpochDay() }
        return checkNotNull(settings.first().installDate)
    }

    suspend fun setTargetPackages(packages: Set<String>) {
        dataStore.edit { it[TARGET_PACKAGES] = packages }
    }

    suspend fun setHobby(hobby: String?) {
        dataStore.edit { if (hobby == null) it.remove(HOBBY) else it[HOBBY] = hobby }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        dataStore.edit { it[DEMO_MODE] = enabled }
    }

    suspend fun setHistoryImported(imported: Boolean) {
        dataStore.edit { it[HISTORY_IMPORTED] = imported }
    }

    suspend fun setConfigOverrides(overrides: Map<String, JsonElement>) {
        dataStore.edit { it[CONFIG_OVERRIDES] = JsonObject(overrides).toString() }
    }

    private companion object {
        val INSTALL_DATE = longPreferencesKey("install_date")
        val TARGET_PACKAGES = stringSetPreferencesKey("target_packages")
        val HOBBY = stringPreferencesKey("hobby")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val CONFIG_OVERRIDES = stringPreferencesKey("config_overrides")
        val HISTORY_IMPORTED = booleanPreferencesKey("history_imported")

        /** A broken value is dropped rather than breaking the app. */
        fun parseOverrides(json: String): Map<String, JsonElement> =
            runCatching { Json.parseToJsonElement(json).jsonObject }.getOrDefault(emptyMap())
    }
}
