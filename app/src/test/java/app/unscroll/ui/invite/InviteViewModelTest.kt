package app.unscroll.ui.invite

import app.unscroll.R
import app.unscroll.data.remote.FakePlusRepository
import app.unscroll.data.remote.FakePlusServer
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.ReferralSummary
import app.unscroll.engine.time.FakeClock
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InviteViewModelTest {
    private val clock = FakeClock(Instant.parse("2026-03-02T10:00:00Z"))
    private val server = FakePlusServer(bonusDays = 7)
    private val mine = FakePlusRepository(clock, userId = "me", server = server)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = InviteViewModel(mine).also { it.refresh() }

    @Test
    fun showsMyCodeWithNoFriendsYet() = runTest {
        val viewModel = viewModel()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNotNull(state.code)
        assertEquals(ReferralSummary.NONE, state.referrals)
        assertNull(state.error)
    }

    @Test
    fun theCodeIsTheSameEveryTime() = runTest {
        val viewModel = viewModel()
        val first = viewModel.uiState.value.code

        viewModel.refresh()

        assertEquals(first, viewModel.uiState.value.code)
    }

    @Test
    fun countsAFriendWhoUsedTheCodeAndThenQualified() = runTest {
        val viewModel = viewModel()
        val code = checkNotNull(viewModel.uiState.value.code)
        val friend = FakePlusRepository(clock, userId = "ben", server = server)

        friend.useReferralCode(code)
        viewModel.refresh()
        assertEquals(ReferralSummary(invited = 1, qualified = 0, bonusDays = 0), viewModel.uiState.value.referrals)

        friend.reportQualified()
        viewModel.refresh()
        assertEquals(ReferralSummary(invited = 1, qualified = 1, bonusDays = 7), viewModel.uiState.value.referrals)
    }

    @Test
    fun offlineIsAnErrorWithTheInviteTextAndRetryWorksOnceBack() = runTest {
        mine.offline = true
        val viewModel = viewModel()

        val failed = viewModel.uiState.value
        assertNull(failed.code)
        assertEquals(RemoteError.Kind.OFFLINE, failed.error?.kind)
        assertEquals(R.string.invite_error_offline, failed.error?.inviteMessageRes)
        assertFalse(failed.isLoading)

        mine.offline = false
        viewModel.refresh()

        assertNotNull(viewModel.uiState.value.code)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun otherFailuresKeepTheirOwnMessage() {
        val error = RemoteError(RemoteError.Kind.NETWORK)

        assertEquals(R.string.error_remote_network, error.inviteMessageRes)
    }

    @Test
    fun aSecondRefreshWhileOneIsRunningIsIgnoredAndTheNextOneWorks() = runTest {
        val gate = CompletableDeferred<Unit>()
        val slow = SlowPlus(mine, gate)
        val viewModel = InviteViewModel(slow)

        viewModel.refresh()
        viewModel.refresh()
        assertEquals(1, slow.codeReads)
        assertTrue(viewModel.uiState.value.isLoading)

        gate.complete(Unit)
        assertFalse(viewModel.uiState.value.isLoading)
        viewModel.refresh()
        assertEquals(2, slow.codeReads)
    }

    /** Reading the code waits for [gate] (a slow network) and counts the reads. */
    private class SlowPlus(private val inner: FakePlusRepository, private val gate: CompletableDeferred<Unit>) :
        PlusRepository by inner {
        var codeReads = 0

        override suspend fun myReferralCode(): Result<String> {
            codeReads++
            gate.await()
            return inner.myReferralCode()
        }
    }

    @Test
    fun aFailedRefreshKeepsTheCodeAndTheCountsAlreadyShown() = runTest {
        val viewModel = viewModel()
        FakePlusRepository(clock, userId = "ben", server = server)
            .useReferralCode(checkNotNull(viewModel.uiState.value.code))
        viewModel.refresh()
        val before = viewModel.uiState.value

        mine.offline = true
        viewModel.refresh()

        assertEquals(before, viewModel.uiState.value)
    }
}
