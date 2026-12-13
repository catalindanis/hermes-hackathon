package app.unscroll.ui.plus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.data.remote.toRemoteError
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.PlusConfig
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One plan on the Plus screen: its config [price] and, for the year, how much it saves against twelve months. */
data class PlanOffer(val plan: PlusPlan, val price: String, val savePercent: Int? = null)

/** The line about the person's access, from the access gate (ADR 0007). */
sealed interface AccessLine {
    data class PlusUntil(val date: LocalDate) : AccessLine

    /** Free and bonus days still left, today included. */
    data class FreeDaysLeft(val days: Int) : AccessLine

    data object FreeDaysOver : AccessLine
}

data class PlusUiState(
    val offers: List<PlanOffer>,
    /** Null until the access gate has answered. */
    val access: AccessLine? = null,
    /** The plan whose demo subscription is running, if any. */
    val subscribing: PlusPlan? = null,
    val error: RemoteError? = null
) {
    /** Plus can't reach the server: the screen says so in its own words instead of the generic error. */
    val offline: Boolean get() = error?.kind == RemoteError.Kind.OFFLINE || error?.kind == RemoteError.Kind.NETWORK
}

/**
 * The Plus screen (#79): three plans from [config], a demo subscription per plan (no payment of any kind) and the
 * person's access. [access] is the access gate's state, [plusUntil] the cached Plus end date (real time, shown as a
 * date in [zone]). A failed call keeps the plans usable and shows the error.
 */
class PlusViewModel(
    private val repository: PlusRepository,
    access: Flow<AccessState>,
    plusUntil: Flow<Instant?>,
    config: PlusConfig,
    private val zone: ZoneId
) : ViewModel() {
    private val state = MutableStateFlow(PlusUiState(offers = offersOf(config)))
    val uiState: StateFlow<PlusUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(access, plusUntil, ::lineOf).collect { line -> state.update { it.copy(access = line) } }
        }
        refresh()
    }

    /** Reads the server's Plus and bonus days into the cache; the gate and so the access line follow. */
    fun refresh() {
        viewModelScope.launch {
            repository.refresh().onFailure { error -> state.update { it.copy(error = error.toRemoteError()) } }
        }
    }

    /** Demo only: starts [plan] without any payment. One at a time. */
    fun onSubscribe(plan: PlusPlan) {
        if (state.value.subscribing != null) return
        state.update { it.copy(subscribing = plan, error = null) }
        viewModelScope.launch {
            val result = repository.demoSubscribe(plan)
            state.update { it.copy(subscribing = null, error = result.exceptionOrNull()?.toRemoteError()) }
        }
    }

    private fun lineOf(access: AccessState, plusUntil: Instant?): AccessLine {
        val until = plusUntil?.atZone(zone)?.toLocalDate()
        return when {
            access.reason == AccessReason.PLUS && until != null -> AccessLine.PlusUntil(until)
            access.freeDaysLeft > 0 -> AccessLine.FreeDaysLeft(access.freeDaysLeft)
            else -> AccessLine.FreeDaysOver
        }
    }

    private companion object {
        fun offersOf(config: PlusConfig) = listOf(
            PlanOffer(PlusPlan.MONTHLY, config.price),
            PlanOffer(PlusPlan.YEARLY, config.yearlyPrice, savePercent(config.price, config.yearlyPrice)),
            PlanOffer(PlusPlan.ORGANISATION, config.orgPricePerMember)
        )
    }
}
