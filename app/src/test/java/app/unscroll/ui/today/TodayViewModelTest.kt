package app.unscroll.ui.today

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun startsLoadingThenFollowsTheSource() = runTest {
        val source = MutableSharedFlow<TodayUiState>()
        val viewModel = TodayViewModel(source)

        viewModel.uiState.test {
            assertEquals(TodayUiState(isLoading = true), awaitItem())
            source.emit(TodayUiState(isLoading = false))
            assertEquals(TodayUiState(isLoading = false), awaitItem())
        }
    }
}
