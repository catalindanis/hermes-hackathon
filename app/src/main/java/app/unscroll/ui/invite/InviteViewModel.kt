package app.unscroll.ui.invite

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.unscroll.AppContainer
import app.unscroll.R
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.data.remote.toRemoteError
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the invite screen shows. [code] is null until it was read once; then a failed read is an [error] with a retry.
 * [referrals] is null until the counts were read once; they never say who joined (ADR 0007).
 */
data class InviteUiState(
    val isLoading: Boolean = true,
    val code: String? = null,
    val referrals: ReferralSummary? = null,
    val error: RemoteError? = null
)

/** The person's referral code and what it earned. A failed refresh keeps what was already shown. */
class InviteViewModel(private val plus: PlusRepository) : ViewModel() {
    private val state = MutableStateFlow(InviteUiState())
    val uiState: StateFlow<InviteUiState> = state.asStateFlow()

    private var loading: Job? = null

    /** Reads the code and the counts. Also the retry, and what runs each time the screen comes back to the front. */
    fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            state.update { it.copy(isLoading = true, error = null) }
            val code = async { plus.myReferralCode() }
            val access = async { plus.refresh() }
            val codeResult = code.await()
            val accessResult = access.await()
            state.update {
                val shownCode = codeResult.getOrNull() ?: it.code
                InviteUiState(
                    isLoading = false,
                    code = shownCode,
                    referrals = accessResult.getOrNull()?.referrals ?: it.referrals,
                    // The counts are a bonus: only a missing code is an error.
                    error = if (shownCode == null) codeResult.exceptionOrNull()?.toRemoteError() else null
                )
            }
        }
    }
}

/** The text for a failure of an invite call. `OFFLINE` would otherwise talk about groups. */
@get:StringRes
internal val RemoteError.inviteMessageRes: Int
    get() = if (kind == RemoteError.Kind.OFFLINE) R.string.invite_error_offline else messageRes

fun inviteViewModelFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
    initializer { InviteViewModel(container.plusRepository) }
}
