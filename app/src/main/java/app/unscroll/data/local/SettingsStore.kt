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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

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
     * Saves the choices made in onboarding. The install date marks onboarding as done.
     *
     * @throws IOException if they could not be written.
     */
    suspend fun saveOnboarding(installDate: LocalDate, targetPackages: Set<String>, hobbyId: String?)
}

class DataStoreSettingsStore(private val dataStore: DataStore<Preferences>) : SettingsStore {
    override val settings: Flow<UserSettings> = dataStore.data
        // A file that can't be read must not crash the app on every start.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { preferences ->
            UserSettings(
                installDate = preferences[INSTALL_DATE]?.toDateOrNull(),
                targetPackages = preferences[TARGET_PACKAGES].orEmpty(),
                hobbyId = preferences[HOBBY_ID]
            )
        }

    override suspend fun saveOnboarding(installDate: LocalDate, targetPackages: Set<String>, hobbyId: String?) {
        dataStore.edit { preferences ->
            preferences[INSTALL_DATE] = installDate.toString()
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
        val INSTALL_DATE = stringPreferencesKey("install_date")
        val TARGET_PACKAGES = stringSetPreferencesKey("target_packages")
        val HOBBY_ID = stringPreferencesKey("hobby_id")
    }
}
