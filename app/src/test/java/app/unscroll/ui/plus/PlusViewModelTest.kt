package app.unscroll.ui.plus

import app.unscroll.data.remote.FakePlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.PlusPlan
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import app.unscroll.engine.config.PlusConfig
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlusViewModelTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val clock = FakeClock(Instant.parse("2026-12-13T10:00:00Z"), zone)
    private val repository = FakePlusRepository(clock)
    private val access = MutableStateFlow(AccessState(allowed = true, reason = AccessReason.FREE, freeDaysLeft = 12))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(config: PlusConfig = PlusConfig(), repository: FakePlusRepository = this.repository) =
        PlusViewModel(repository, access, repository.status.map { it.until }, config, zone)

    @Test
    fun theThreePlansComeFromTheConfigWithTheYearlySaving() = runTest {
        val config = PlusConfig(price = "4 lei", orgPricePerMember = "9 lei", yearlyPrice = "40 lei")

        val offers = viewModel(config).uiState.value.offers

        assertEquals(
            listOf(
                PlanOffer(PlusPlan.MONTHLY, "4 lei"),
                PlanOffer(PlusPlan.YEARLY, "40 lei", savePercent = 16),
                PlanOffer(PlusPlan.ORGANISATION, "9 lei")
            ),
            offers
        )
        assertEquals(37, viewModel().uiState.value.offers[1].savePercent)
    }

    @Test
    fun eachPlanStartsItsOwnDemoSubscription() = runTest {
        val viewModel = viewModel()

        viewModel.onSubscribe(PlusPlan.MONTHLY)
        assertEquals(Instant.parse("2027-01-12T10:00:00Z"), repository.status.value.until)
        viewModel.onSubscribe(PlusPlan.YEARLY)
        assertEquals(Instant.parse("2028-01-12T10:00:00Z"), repository.status.value.until)
        viewModel.onSubscribe(PlusPlan.ORGANISATION)
        assertEquals(Instant.parse("2029-01-11T10:00:00Z"), repository.status.value.until)

        assertEquals(listOf(PlusPlan.MONTHLY, PlusPlan.YEARLY, PlusPlan.ORGANISATION), repository.subscribedPlans)
        assertNull(viewModel.uiState.value.subscribing)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun withPlusItShowsTheEndDateInTheLocalZone() = runTest {
        // 23:30 UTC is already the next day in Bucharest.
        val lateRepository = FakePlusRepository(FakeClock(Instant.parse("2026-12-13T23:30:00Z"), zone))
        val viewModel = viewModel(repository = lateRepository)

        viewModel.onSubscribe(PlusPlan.MONTHLY)
        access.value = AccessState(allowed = true, reason = AccessReason.PLUS, freeDaysLeft = 12)

        assertEquals(Instant.parse("2027-01-12T23:30:00Z"), lateRepository.status.value.until)
        assertEquals(AccessLine.PlusUntil(LocalDate.of(2027, 1, 13)), viewModel.uiState.value.access)
    }

    @Test
    fun withoutPlusItShowsTheFreeDaysLeftBonusIncludedThenThatTheyAreOver() = runTest {
        val viewModel = viewModel()
        assertEquals(AccessLine.FreeDaysLeft(12), viewModel.uiState.value.access)

        access.value = AccessState(allowed = true, reason = AccessReason.BONUS, freeDaysLeft = 5)
        assertEquals(AccessLine.FreeDaysLeft(5), viewModel.uiState.value.access)

        access.value = AccessState(allowed = false, reason = AccessReason.LOCKED, freeDaysLeft = 0)
        assertEquals(AccessLine.FreeDaysOver, viewModel.uiState.value.access)
    }

    @Test
    fun offlineTheScreenSaysSoAndThePlansStayUsable() = runTest {
        repository.offline = true

        val viewModel = viewModel()
        viewModel.refresh()
        assertTrue(viewModel.uiState.value.offline, "the refresh on open failed")

        viewModel.onSubscribe(PlusPlan.YEARLY)

        val state = viewModel.uiState.value
        assertEquals(RemoteError.Kind.OFFLINE, state.error?.kind)
        assertTrue(state.offline)
        assertNull(state.subscribing, "the buttons are enabled again")
        assertEquals(3, state.offers.size)
        assertNull(repository.status.value.until)
    }

    @Test
    fun aSubscriptionThatWorksClearsTheOfflineMessage() = runTest {
        repository.offline = true
        val viewModel = viewModel()
        viewModel.refresh()
        repository.offline = false

        viewModel.onSubscribe(PlusPlan.MONTHLY)

        assertFalse(viewModel.uiState.value.offline)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun aRefreshThatWorksAgainClearsTheOfflineMessage() = runTest {
        repository.offline = true
        val viewModel = viewModel()
        viewModel.refresh()
        repository.offline = false

        viewModel.refresh()

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun anotherErrorIsNotCalledOffline() = runTest {
        val state = PlusUiState(offers = emptyList(), error = RemoteError(RemoteError.Kind.INVALID_PLUS))

        assertFalse(state.offline)
    }
}
