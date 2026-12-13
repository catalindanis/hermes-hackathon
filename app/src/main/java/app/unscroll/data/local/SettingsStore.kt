package app.unscroll.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The experiment the person chose to try, and the Monday of that week. */
data class TriedExperiment(val id: String, val weekStart: LocalDate)

data class Settings(
    /** Null until onboarding sets it. */
    val installDate: LocalDate?,
    val targetPackages: Set<String>,
    val hobby: String?,
    val demoMode: Boolean,
    /** The person's own config values, in the flat-key format of `ConfigOverrides.merge`. */
    val configOverrides: Map<String, JsonElement>,
    /** The real time demo mode was turned on, which the demo clock counts from. */
    val demoStartedAt: Instant? = null,
    /** True once the first-run usage history backfill has been saved. */
    val historyImported: Boolean = false,
    val triedExperiment: TriedExperiment? = null,
    /** The one day whose goal result is sent without the person's name ("hide my name today"). Null = no day. */
    val hiddenNameDay: LocalDate? = null,
    /** One entry per daily goal result already sent, so a day is sent once. The evaluator owns the format. */
    val submittedResults: Set<String> = emptySet(),
    /** One entry per group and week whose weekly gain pass is done. The evaluator owns the format. */
    val submittedGains: Set<String> = emptySet(),
    /** The highest mandarin stage shown so far. Demo mode has its own value. */
    val mandarinMaxStage: Int = 0,
    /** A copy of the server's Plus end date (real time), so Plus works offline. Null without Plus. */
    val plusUntil: Instant? = null,
    /** A copy of the free days earned by referrals. */
    val bonusDays: Int = 0,
    /** True once a friend's invite code was accepted, so onboarding doesn't send it twice. */
    val inviteCodeUsed: Boolean = false,
    /** True once the server was told that this person's mandarin is ripe. */
    val qualificationReported: Boolean = false,
    /** The first locked day of a locked period that hasn't ended. Null while the app may work. */
    val lockedSince: LocalDate? = null,
    /** The days of ended locked periods. Nothing was watched, so they have no data rather than no usage. */
    val unmonitored: List<ClosedRange<LocalDate>> = emptyList()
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
            demoStartedAt = prefs[DEMO_STARTED_AT]?.let(Instant::ofEpochMilli),
            historyImported = prefs[HISTORY_IMPORTED] ?: false,
            triedExperiment = triedExperiment(prefs),
            hiddenNameDay = prefs[HIDDEN_NAME_DAY]?.let(LocalDate::ofEpochDay),
            submittedResults = prefs[SUBMITTED_RESULTS] ?: emptySet(),
            submittedGains = prefs[SUBMITTED_GAINS] ?: emptySet(),
            mandarinMaxStage = prefs[MANDARIN_MAX_STAGE] ?: 0,
            plusUntil = prefs[PLUS_UNTIL]?.let(Instant::ofEpochMilli),
            bonusDays = prefs[BONUS_DAYS] ?: 0,
            inviteCodeUsed = prefs[INVITE_CODE_USED] ?: false,
            qualificationReported = prefs[QUALIFICATION_REPORTED] ?: false,
            lockedSince = prefs[LOCKED_SINCE]?.let(LocalDate::ofEpochDay),
            unmonitored = prefs[UNMONITORED].orEmpty().mapNotNull(::parseRange)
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

    /** Changes the saved target apps in one step, so quick taps don't overwrite each other. */
    suspend fun updateTargetPackages(transform: (Set<String>) -> Set<String>) {
        dataStore.edit { it[TARGET_PACKAGES] = transform(it[TARGET_PACKAGES] ?: defaultTargets) }
    }

    suspend fun setHobby(hobby: String?) {
        dataStore.edit { if (hobby == null) it.remove(HOBBY) else it[HOBBY] = hobby }
    }

    /**
     * Keeps [stage] if it is the highest shown so far. [demoMode] is the mode the stage was worked out in: after a
     * switch, a late write is ignored, so a demo stage never reaches the real mandarin.
     */
    suspend fun raiseMandarinMaxStage(stage: Int, demoMode: Boolean) {
        dataStore.edit {
            if ((it[DEMO_MODE] ?: false) != demoMode) return@edit
            it[MANDARIN_MAX_STAGE] = maxOf(stage, it[MANDARIN_MAX_STAGE] ?: 0)
        }
    }

    /**
     * Turns demo mode on with its own [installDate] and a new mandarin, keeping the real ones for [stopDemo].
     */
    suspend fun startDemo(startedAt: Instant, installDate: LocalDate) {
        dataStore.edit { prefs ->
            if (prefs[DEMO_MODE] != true) {
                val real = prefs[INSTALL_DATE]
                if (real == null) prefs.remove(REAL_INSTALL_DATE) else prefs[REAL_INSTALL_DATE] = real
                prefs[REAL_MANDARIN_MAX_STAGE] = prefs[MANDARIN_MAX_STAGE] ?: 0
            }
            prefs.remove(MANDARIN_MAX_STAGE)
            // Both belong to the history, which every demo start replaces.
            prefs.remove(LOCKED_SINCE)
            prefs.remove(UNMONITORED)
            prefs[DEMO_MODE] = true
            prefs[DEMO_STARTED_AT] = startedAt.toEpochMilli()
            prefs[INSTALL_DATE] = installDate.toEpochDay()
        }
    }

    /** Turns demo mode off and puts the real install date and mandarin back. Does nothing outside demo mode. */
    suspend fun stopDemo() {
        dataStore.edit { prefs ->
            if (prefs[DEMO_MODE] != true) return@edit
            val real = prefs[REAL_INSTALL_DATE]
            if (real == null) prefs.remove(INSTALL_DATE) else prefs[INSTALL_DATE] = real
            prefs.remove(REAL_INSTALL_DATE)
            prefs[MANDARIN_MAX_STAGE] = prefs[REAL_MANDARIN_MAX_STAGE] ?: 0
            prefs.remove(REAL_MANDARIN_MAX_STAGE)
            prefs.remove(DEMO_STARTED_AT)
            prefs.remove(LOCKED_SINCE)
            prefs.remove(UNMONITORED)
            prefs[DEMO_MODE] = false
        }
    }

    suspend fun setHistoryImported(imported: Boolean) {
        dataStore.edit { it[HISTORY_IMPORTED] = imported }
    }

    suspend fun setConfigOverrides(overrides: Map<String, JsonElement>) {
        dataStore.edit { it[CONFIG_OVERRIDES] = JsonObject(overrides).toString() }
    }

    /** Like [updateTargetPackages], for the person's own config values. */
    suspend fun updateConfigOverrides(transform: (Map<String, JsonElement>) -> Map<String, JsonElement>) {
        dataStore.edit {
            val current = it[CONFIG_OVERRIDES]?.let(::parseOverrides).orEmpty()
            it[CONFIG_OVERRIDES] = JsonObject(transform(current)).toString()
        }
    }

    suspend fun setTriedExperiment(experiment: TriedExperiment) {
        dataStore.edit {
            it[EXPERIMENT_ID] = experiment.id
            it[EXPERIMENT_WEEK] = experiment.weekStart.toEpochDay()
        }
    }

    /** Hides the person's name on the goal result of [day], or shows it again for every day when null. */
    suspend fun setHiddenNameDay(day: LocalDate?) {
        dataStore.edit { if (day == null) it.remove(HIDDEN_NAME_DAY) else it[HIDDEN_NAME_DAY] = day.toEpochDay() }
    }

    /** Changes the sent daily results in one step, so a pass that ends early can't overwrite another one. */
    suspend fun updateSubmittedResults(transform: (Set<String>) -> Set<String>) {
        dataStore.edit { it[SUBMITTED_RESULTS] = transform(it[SUBMITTED_RESULTS] ?: emptySet()) }
    }

    /** Like [updateSubmittedResults], for the weekly gains. */
    suspend fun updateSubmittedGains(transform: (Set<String>) -> Set<String>) {
        dataStore.edit { it[SUBMITTED_GAINS] = transform(it[SUBMITTED_GAINS] ?: emptySet()) }
    }

    // Plus and referrals belong to the account, not to the plan: demo mode leaves them as they are.

    /** Null removes the cached Plus end date. */
    suspend fun setPlusUntil(until: Instant?) {
        dataStore.edit { if (until == null) it.remove(PLUS_UNTIL) else it[PLUS_UNTIL] = until.toEpochMilli() }
    }

    suspend fun setBonusDays(days: Int) {
        dataStore.edit { it[BONUS_DAYS] = days }
    }

    suspend fun setInviteCodeUsed() {
        dataStore.edit { it[INVITE_CODE_USED] = true }
    }

    suspend fun setQualificationReported() {
        dataStore.edit { it[QUALIFICATION_REPORTED] = true }
    }

    /**
     * Remembers that the app has been locked since [since], unless it already knows. Ignored when [installDate] is no
     * longer the saved one: the answer was worked out before demo mode changed it.
     */
    suspend fun markLocked(since: LocalDate, installDate: LocalDate) {
        dataStore.edit {
            if (it[INSTALL_DATE] == installDate.toEpochDay() && it[LOCKED_SINCE] == null) {
                it[LOCKED_SINCE] = since.toEpochDay()
            }
        }
    }

    /** The app may work again on [today]: the days of the locked period, [today] included, count as unmonitored. */
    suspend fun endLockedPeriod(today: LocalDate) {
        dataStore.edit {
            val since = it[LOCKED_SINCE] ?: return@edit
            it[UNMONITORED] = it[UNMONITORED].orEmpty() + "$since:${today.toEpochDay()}"
            it.remove(LOCKED_SINCE)
        }
    }

    private fun parseRange(value: String): ClosedRange<LocalDate>? {
        val (from, to) = value.split(':').mapNotNull(String::toLongOrNull).takeIf { it.size == 2 } ?: return null
        return LocalDate.ofEpochDay(from)..LocalDate.ofEpochDay(to)
    }

    private fun triedExperiment(prefs: Preferences): TriedExperiment? {
        val id = prefs[EXPERIMENT_ID] ?: return null
        val week = prefs[EXPERIMENT_WEEK] ?: return null
        return TriedExperiment(id, LocalDate.ofEpochDay(week))
    }

    private companion object {
        val INSTALL_DATE = longPreferencesKey("install_date")
        val TARGET_PACKAGES = stringSetPreferencesKey("target_packages")
        val HOBBY = stringPreferencesKey("hobby")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val DEMO_STARTED_AT = longPreferencesKey("demo_started_at")
        val REAL_INSTALL_DATE = longPreferencesKey("real_install_date")
        val CONFIG_OVERRIDES = stringPreferencesKey("config_overrides")
        val HISTORY_IMPORTED = booleanPreferencesKey("history_imported")
        val EXPERIMENT_ID = stringPreferencesKey("experiment_id")
        val EXPERIMENT_WEEK = longPreferencesKey("experiment_week")
        val HIDDEN_NAME_DAY = longPreferencesKey("hidden_name_day")
        val SUBMITTED_RESULTS = stringSetPreferencesKey("submitted_results")
        val SUBMITTED_GAINS = stringSetPreferencesKey("submitted_gains")
        val MANDARIN_MAX_STAGE = intPreferencesKey("mandarin_max_stage")
        val REAL_MANDARIN_MAX_STAGE = intPreferencesKey("real_mandarin_max_stage")
        val PLUS_UNTIL = longPreferencesKey("plus_until")
        val BONUS_DAYS = intPreferencesKey("bonus_days")
        val INVITE_CODE_USED = booleanPreferencesKey("invite_code_used")
        val QUALIFICATION_REPORTED = booleanPreferencesKey("qualification_reported")
        val LOCKED_SINCE = longPreferencesKey("locked_since")
        val UNMONITORED = stringSetPreferencesKey("unmonitored_days")

        /** A broken value is dropped rather than breaking the app. */
        fun parseOverrides(json: String): Map<String, JsonElement> =
            runCatching { Json.parseToJsonElement(json).jsonObject }.getOrDefault(emptyMap())
    }
}
