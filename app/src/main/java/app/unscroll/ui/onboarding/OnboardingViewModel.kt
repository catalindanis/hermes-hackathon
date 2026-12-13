package app.unscroll.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.toRemoteError
import app.unscroll.engine.time.Clock
import app.unscroll.ui.groups.cleanCode
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The screens, in order: welcome, the two switches, the apps, a hobby, and the plan. */
enum class OnboardingStep { PROMISE, PERMISSIONS, APPS, HOBBY, DONE }

data class PermissionState(val usageAccess: Boolean, val overlay: Boolean, val notifications: Boolean) {
    val allGranted: Boolean get() = usageAccess && overlay && notifications

    /** The two the cues need. Notifications are optional. */
    val needed: Boolean get() = usageAccess && overlay
}

data class TargetChoice(val packageName: String, val selected: Boolean)

/**
 * The optional "Have an invite code?" field of the last step. [applied] is true once the server has an inviter for this
 * person (the code was accepted, or `already_invited`); [error] is what to tell the person, and never blocks the step.
 */
data class InviteCodeState(
    val code: String = "",
    val applying: Boolean = false,
    val applied: Boolean = false,
    val error: RemoteError? = null
) {
    val canApply: Boolean get() = code.isNotBlank() && !applying && !applied
}

data class OnboardingUiState(
    val step: OnboardingStep,
    val permissions: PermissionState,
    val targets: List<TargetChoice>,
    val hobby: Hobby? = null,
    val invite: InviteCodeState = InviteCodeState(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false
) {
    val selectedApps: Int get() = targets.count { it.selected }
}

class OnboardingViewModel(
    defaultTargets: List<String>,
    private val settings: SettingsStore,
    private val clock: Clock,
    /** Where an invite code is used. Entering one is possible only here, once (ADR 0007). */
    private val plus: PlusRepository,
    private val readPermissions: () -> PermissionState,
    /** Keeps the step and the typed code if Android ends the process while the person is in a settings screen. */
    private val savedState: SavedStateHandle = SavedStateHandle()
) : ViewModel() {
    private val state = MutableStateFlow(
        OnboardingUiState(
            // A name from an older version of the app (or none) starts at the beginning.
            step = OnboardingStep.entries.firstOrNull { it.name == savedState.get<String>(KEY_STEP) }
                ?: OnboardingStep.PROMISE,
            permissions = readPermissions(),
            targets = defaultTargets.distinct().map { TargetChoice(it, selected = true) },
            invite = InviteCodeState(code = savedState.get<String>(KEY_CODE).orEmpty())
        )
    )
    val uiState: StateFlow<OnboardingUiState> = state.asStateFlow()

    // The typed code is sent on finish only once, even if saving the install date failed and Go is tapped again.
    private var sentOnFinish = false

    init {
        // A code used before (the app was closed after Apply) is not asked for again.
        viewModelScope.launch {
            if (settings.settings.first().inviteCodeUsed) setInvite { it.copy(applied = true) }
        }
    }

    /** Also how a step is skipped: the screens decide what they ask for first; nothing here is required. */
    fun next() = moveBy(1)

    fun back() = moveBy(-1)

    private fun moveBy(offset: Int) {
        val steps = OnboardingStep.entries
        val step = steps[(state.value.step.ordinal + offset).coerceIn(steps.indices)]
        savedState[KEY_STEP] = step.name
        state.update { it.copy(step = step) }
    }

    /** Call when the app comes back to the front: permissions are granted outside it. */
    fun refreshPermissions() = state.update { it.copy(permissions = readPermissions()) }

    fun setTargetSelected(packageName: String, selected: Boolean) = state.update { current ->
        current.copy(
            targets = current.targets.map {
                if (it.packageName == packageName) it.copy(selected = selected) else it
            }
        )
    }

    /** Choosing the selected hobby again clears it. */
    fun chooseHobby(hobby: Hobby) = state.update { it.copy(hobby = hobby.takeIf { _ -> it.hobby != hobby }) }

    /** Typing in the field. Messy input (spaces, lower case, a pasted link) is reduced to the code. */
    fun onInviteCodeChange(raw: String) {
        val invite = state.value.invite
        if (invite.applied || invite.applying) return
        val code = cleanCode(raw)
        savedState[KEY_CODE] = code
        setInvite { it.copy(code = code, error = null) }
    }

    /**
     * An invite link opened the app: fills the field, but only once per code (so a code the person cleared stays
     * cleared) and without moving them off their step. It never sends anything by itself.
     */
    fun onInviteLink(code: String) {
        val clean = cleanCode(code)
        if (clean.isEmpty() || savedState.get<String>(KEY_LINK_CODE) == clean) return
        savedState[KEY_LINK_CODE] = clean
        onInviteCodeChange(clean)
    }

    /** Sends the typed code. A refusal is a message under the field; the person can go on without a code. */
    fun applyInviteCode() {
        val invite = state.value.invite
        if (!invite.canApply) return
        setInvite { it.copy(applying = true, error = null) }
        viewModelScope.launch {
            plus.useReferralCode(invite.code).fold(
                onSuccess = { setInvite { it.copy(applying = false, applied = true) } },
                onFailure = { failure ->
                    val error = failure.toRemoteError()
                    // The server already has an inviter for this person, so there is nothing left to enter.
                    val done = error.kind == RemoteError.Kind.ALREADY_INVITED
                    setInvite { it.copy(applying = false, applied = done, error = error) }
                }
            )
        }
    }

    private fun setInvite(change: (InviteCodeState) -> InviteCodeState) =
        state.update { it.copy(invite = change(it.invite)) }

    /** Saves the choices. The app leaves onboarding once the install date is stored. */
    fun finish() {
        val current = state.value
        if (current.isSaving) return
        state.update { it.copy(isSaving = true, saveFailed = false) }

        val invite = current.invite
        // A code the server already refused is not sent again; a failure that may pass (offline, network) is.
        val refused = invite.error?.kind in REFUSED_KINDS
        if (invite.code.isNotBlank() && !invite.applied && !invite.applying && !refused && !sentOnFinish) {
            sentOnFinish = true
            // Best effort: nobody is left to show a refusal to, and it must not hold up the person (or fail them).
            viewModelScope.launch { plus.useReferralCode(invite.code) }
        }

        viewModelScope.launch {
            try {
                settings.setTargetPackages(current.targets.filter { it.selected }.map { it.packageName }.toSet())
                settings.setHobby(current.hobby?.id)
                // Last, because the install date is what marks onboarding as done.
                settings.ensureInstallDate(clock.now().atZone(clock.zone).toLocalDate())
            } catch (e: IOException) {
                state.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    private companion object {
        const val KEY_STEP = "step"
        const val KEY_CODE = "inviteCode"
        const val KEY_LINK_CODE = "inviteLinkCode"
        val REFUSED_KINDS = setOf(RemoteError.Kind.INVITE_NOT_FOUND, RemoteError.Kind.OWN_CODE)
    }
}
