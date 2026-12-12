package app.unscroll.ui.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.Group
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.config.ConfigOverrides
import app.unscroll.sync.SyncReport
import app.unscroll.ui.onboarding.TargetChoice
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

private const val STEP_MINUTES = 5

/** A timing the person can change. [key] is its `ConfigOverrides` key, [limits] what the screen offers. */
enum class Timing(val key: String, private val limits: IntRange) {
    FADE_START("fade.startMinutes", 5..60),
    FADE_END("fade.endMinutes", 10..90),
    STOPPING_POINT("stoppingPoint.minutes", 10..90),
    HAPTIC_INTERVAL("haptic.intervalMinutes", 5..30);

    fun minutesIn(config: AppConfig): Int = when (this) {
        FADE_START -> config.fade.startMinutes
        FADE_END -> config.fade.endMinutes
        STOPPING_POINT -> config.stoppingPoint.minutes
        HAPTIC_INTERVAL -> config.haptic.intervalMinutes
    }

    /**
     * The value one step [up] or down, held within the limits, or null when it can't move that way. A value
     * from outside the limits (a remote default) moves back into them. The fade must start before it is
     * complete.
     */
    fun stepped(config: AppConfig, up: Boolean): Int? {
        val current = minutesIn(config)
        val allowed = when (this) {
            FADE_START -> limits.first..minOf(limits.last, config.fade.endMinutes - STEP_MINUTES)
            FADE_END -> maxOf(limits.first, config.fade.startMinutes + STEP_MINUTES)..limits.last
            else -> limits
        }
        if (allowed.isEmpty()) return null
        val next = (current + if (up) STEP_MINUTES else -STEP_MINUTES).coerceIn(allowed)
        return next.takeIf { if (up) it > current else it < current }
    }
}

data class TimingValue(val timing: Timing, val minutes: Int, val canDecrease: Boolean, val canIncrease: Boolean)

/** What the last "Evaluate today now" did. */
sealed interface Evaluation {
    /** [results] goal results were sent. */
    data class Sent(val results: Int) : Evaluation

    data object NothingToSend : Evaluation

    /** The server could not be reached or refused. [messageRes] is the friendly text of the error. */
    data class Failed(@StringRes val messageRes: Int) : Evaluation
}

/** What the last "Set up Night Owls" did. */
sealed interface DemoGroup {
    /** The group is on the server: a second phone joins with [inviteCode]. */
    data class Ready(val inviteCode: String) : DemoGroup

    data class Failed(@StringRes val messageRes: Int) : DemoGroup
}

data class SettingsUiState(
    val isLoading: Boolean = true,
    val targets: List<TargetChoice> = emptyList(),
    val timings: List<TimingValue> = emptyList(),
    /** A change to the target apps or the timings was not saved. */
    val saveFailed: Boolean = false,
    /** The Demo section is hidden until the version label is tapped, or while demo mode is on. */
    val showDemo: Boolean = false,
    val demoMode: Boolean = false,
    val busy: Boolean = false,
    /** A demo action did not work. */
    val failed: Boolean = false,
    /** The outcome of the last "Evaluate today now", or null before it was used. */
    val evaluation: Evaluation? = null,
    /** The outcome of the last "Set up Night Owls", or null before it was used. */
    val demoGroup: DemoGroup? = null
)

class SettingsViewModel(
    private val settings: SettingsStore,
    private val baseConfig: AppConfig,
    private val enableDemo: suspend () -> Unit,
    private val disableDemo: suspend () -> Unit,
    /** Reloads the demo with the plan in the given week. */
    private val jumpToDemoWeek: suspend (Int) -> Unit,
    /** Sends today's goal results now (#21), as the daily job would after midnight. */
    private val evaluateToday: suspend () -> SyncReport,
    /** Creates or finds the demo's group and goal. A failure carries a [RemoteError]. */
    private val setUpDemoGroup: suspend () -> Result<Group>,
    private val logFailure: (Exception) -> Unit = {}
) : ViewModel() {
    private data class Local(
        val versionTaps: Int = 0,
        val busy: Boolean = false,
        val failed: Boolean = false,
        val saveFailed: Boolean = false,
        val evaluation: Evaluation? = null,
        val demoGroup: DemoGroup? = null
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<SettingsUiState> =
        combine(settings.settings, local) { saved, screen ->
            val config = ConfigOverrides.merge(baseConfig, saved.configOverrides)
            SettingsUiState(
                isLoading = false,
                targets = baseConfig.targets.defaultPackages.distinct().map {
                    TargetChoice(it, selected = it in saved.targetPackages)
                },
                timings = Timing.entries.map {
                    TimingValue(
                        timing = it,
                        minutes = it.minutesIn(config),
                        canDecrease = it.stepped(config, up = false) != null,
                        canIncrease = it.stepped(config, up = true) != null
                    )
                },
                saveFailed = screen.saveFailed,
                showDemo = saved.demoMode || screen.versionTaps >= TAPS_TO_SHOW_DEMO,
                demoMode = saved.demoMode,
                busy = screen.busy,
                failed = screen.failed,
                evaluation = screen.evaluation,
                demoGroup = screen.demoGroup
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState())

    fun setTargetSelected(packageName: String, selected: Boolean) = save {
        settings.updateTargetPackages { if (selected) it + packageName else it - packageName }
    }

    /** Moves [timing] one step and keeps it as the person's own config value. */
    fun changeTiming(timing: Timing, up: Boolean) = save {
        settings.updateConfigOverrides { overrides ->
            val next = timing.stepped(ConfigOverrides.merge(baseConfig, overrides), up)
            if (next == null) overrides else overrides + (timing.key to JsonPrimitive(next))
        }
    }

    fun onVersionTap() = local.update { it.copy(versionTaps = it.versionTaps + 1) }

    /** Turns demo mode on, or loads the sample data again when it is already on. */
    fun onEnableDemo() = runDemoAction(enableDemo)

    fun onDisableDemo() = runDemoAction(disableDemo)

    fun onJumpToWeek(week: Int) = runDemoAction { jumpToDemoWeek(week) }

    /** Evaluates the group goals for today and sends the answers now, so the demo doesn't wait for midnight. */
    fun onEvaluateToday() = runDemoAction {
        local.update { it.copy(evaluation = null) }
        val report = evaluateToday()
        val evaluation = when {
            report.error != null -> Evaluation.Failed(report.error.messageRes)
            report.resultsSent > 0 -> Evaluation.Sent(report.resultsSent)
            else -> Evaluation.NothingToSend
        }
        local.update { it.copy(evaluation = evaluation) }
    }

    fun onSetUpDemoGroup() = runDemoAction {
        local.update { it.copy(demoGroup = null) }
        val result = setUpDemoGroup()
        val demoGroup = result.fold(
            onSuccess = { DemoGroup.Ready(it.inviteCode) },
            onFailure = { DemoGroup.Failed((it as? RemoteError ?: RemoteError(RemoteError.Kind.SERVER)).messageRes) }
        )
        local.update { it.copy(demoGroup = demoGroup) }
    }

    private fun save(write: suspend () -> Unit) {
        local.update { it.copy(saveFailed = false) }
        viewModelScope.launch {
            try {
                write()
            } catch (e: IOException) {
                local.update { it.copy(saveFailed = true) }
            }
        }
    }

    private fun runDemoAction(action: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, failed = false) }
        viewModelScope.launch {
            val failed = try {
                action()
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Storage errors come as different types; the screen only asks to try again.
                logFailure(e)
                true
            }
            local.update { it.copy(busy = false, failed = failed) }
        }
    }

    private companion object {
        const val TAPS_TO_SHOW_DEMO = 5
    }
}
