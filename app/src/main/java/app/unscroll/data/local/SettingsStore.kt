package app.unscroll.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/** The person's settings. They stay on the phone. A null [installDate] means onboarding is not done. */
data class UserSettings(
    val installDate: LocalDate? = null,
    val targetPackages: Set<String> = emptySet(),
    val hobbyId: String? = null
)

/** #7 adds the rest of the settings (demo mode, config overrides) here. */
interface SettingsStore {
    val settings: Flow<UserSettings>

    /**
     * Saves the choices made in onboarding. The install date marks onboarding as done; a date that is
     * already stored is kept, so the 8-week plan never restarts.
     *
     * @throws IOException if they could not be written.
     */
    suspend fun saveOnboarding(installDate: LocalDate, targetPackages: Set<String>, hobbyId: String?)
}

class DataStoreSettingsStore(private val dataStore: DataStore<Preferences>) : SettingsStore {
    override val settings: Flow<UserSettings> = dataStore.data
        // A failed read must not crash the app or end the flow: later writes still have to arrive. After a
        // few tries the empty settings go out, so the app does not stay on a blank screen.
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == READ_TRIES_BEFORE_DEFAULTS) emit(emptyPreferences())
            delay(READ_RETRY_DELAY_MS)
            true
        }
        .map { preferences ->
            UserSettings(
                installDate = preferences[INSTALL_DATE]?.toDateOrNull(),
                targetPackages = preferences[TARGET_PACKAGES].orEmpty(),
                hobbyId = preferences[HOBBY_ID]
            )
        }

    override suspend fun saveOnboarding(installDate: LocalDate, targetPackages: Set<String>, hobbyId: String?) {
        dataStore.edit { preferences ->
            if (preferences[INSTALL_DATE]?.toDateOrNull() == null) {
                preferences[INSTALL_DATE] = installDate.toString()
            }
            preferences[TARGET_PACKAGES] = targetPackages
            if (hobbyId == null) preferences.remove(HOBBY_ID) else preferences[HOBBY_ID] = hobbyId
        }
    }

    private fun String.toDateOrNull(): LocalDate? = try {
        LocalDate.parse(this)
    } catch (e: DateTimeParseException) {
        null
    }

    private companion object {
        const val READ_TRIES_BEFORE_DEFAULTS = 3L
        const val READ_RETRY_DELAY_MS = 500L

        val INSTALL_DATE = stringPreferencesKey("install_date")
        val TARGET_PACKAGES = stringSetPreferencesKey("target_packages")
        val HOBBY_ID = stringPreferencesKey("hobby_id")
    }
}
