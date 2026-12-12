package app.unscroll.ui.groups

import app.unscroll.data.remote.RemoteError
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
class GroupsViewModelTest {
    private val data = FakeGroupsData()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun listsMyGroupsAfterRefresh() = runTest {
        data.groups += group("g1")
        val viewModel = GroupsViewModel(data)
        assertTrue(viewModel.uiState.value.isLoading)

        viewModel.refresh()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf("g1"), state.groups.map { it.id })
        assertNull(state.error)
        assertTrue(state.canEnter)
    }

    @Test
    fun aFailedRefreshKeepsTheGroupsAndARetryClearsTheError() = runTest {
        data.groups += group("g1")
        val viewModel = GroupsViewModel(data)
        viewModel.refresh()

        data.failures["myGroups"] = RemoteError.Kind.NETWORK
        viewModel.refresh()
        assertEquals(RemoteError.Kind.NETWORK, viewModel.uiState.value.error?.kind)
        assertEquals(1, viewModel.uiState.value.groups.size)

        data.failures.clear()
        viewModel.refresh()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun offlineOffersNeitherCreateNorJoin() = runTest {
        data.failures["myGroups"] = RemoteError.Kind.OFFLINE
        val viewModel = GroupsViewModel(data)

        viewModel.refresh()

        assertFalse(viewModel.uiState.value.canEnter)
        assertEquals(RemoteError.Kind.OFFLINE, viewModel.uiState.value.error?.kind)
    }
}
