package app.unscroll.ui.feed

import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.RemoteError
import app.unscroll.data.remote.model.FeedItem
import app.unscroll.data.remote.model.ReactionKind
import app.unscroll.data.remote.model.ReactionSummary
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeFeedData : FeedData {
    val results = MutableStateFlow<Result<List<FeedItem>>?>(null)
    val calls = mutableListOf<String>()
    var failWrites: RemoteError.Kind? = null

    override fun feed(groupId: String) = results.filterNotNull()

    override fun refresh() {
        calls += "refresh"
    }

    private fun write(call: String): Result<Unit> {
        calls += call
        return failWrites?.let { Result.failure(RemoteError(it)) } ?: Result.success(Unit)
    }

    override suspend fun react(eventId: Long, kind: ReactionKind) = write("react:$eventId:${kind.wire}")

    override suspend fun unreact(eventId: Long, kind: ReactionKind) = write("unreact:$eventId:${kind.wire}")

    override suspend fun encourage(groupId: String, toUserId: String, templateKey: String) =
        write("encourage:$groupId:$toUserId:$templateKey")
}

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    private val zone = ZoneId.of("Europe/Bucharest")
    private val today = LocalDate.of(2026, 12, 12)
    private val clock = FakeClock(today.atTime(20, 0).atZone(zone).toInstant(), zone)
    private val data = FakeFeedData()
    private val dataStore = InMemoryDataStore()
    private val settings = SettingsStore(dataStore, defaultTargets = emptySet())

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = FeedViewModel("group", data, settings, clock)

    private fun item(id: Long, mine: Set<ReactionKind> = emptySet()) = FeedItem(
        id,
        "group",
        "member_joined",
        "ana",
        JsonObject(emptyMap()),
        Instant.EPOCH,
        ReactionSummary(mine.associateWith { 1 }, mine)
    )

    @Test
    fun showsTheFeedAndKeepsItWhenAReadFails() = runTest {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        data.results.value = Result.success(listOf(item(2), item(1)))
        data.results.value = Result.failure(RemoteError(RemoteError.Kind.NETWORK))

        val state = viewModel.uiState.value
        assertEquals(listOf(2L, 1L), state.items.map { it.id })
        assertEquals(RemoteError.Kind.NETWORK, state.loadError?.kind)
    }

    @Test
    fun aReactionTogglesTheOwnOne() = runTest {
        val viewModel = viewModel()

        viewModel.toggleReaction(item(1), ReactionKind.CLAP)
        viewModel.toggleReaction(item(1, mine = setOf(ReactionKind.FIRE)), ReactionKind.FIRE)

        assertEquals(listOf("react:1:clap", "unreact:1:fire"), data.calls)
    }

    @Test
    fun encourageSendsTheFriendlyKeyOncePerMember() = runTest {
        val viewModel = viewModel()

        viewModel.encourage("ana")
        viewModel.encourage("ana")

        assertEquals(listOf("encourage:group:ana:keep_going"), data.calls)
        assertEquals(setOf("ana"), viewModel.uiState.value.encouraged)
    }

    @Test
    fun aFailedEncourageCanBeTriedAgain() = runTest {
        val viewModel = viewModel()
        data.failWrites = RemoteError.Kind.NETWORK

        viewModel.encourage("ana")
        assertEquals(RemoteError.Kind.NETWORK, viewModel.uiState.value.actionError?.kind)

        data.failWrites = null
        viewModel.encourage("ana")
        assertNull(viewModel.uiState.value.actionError)
        assertEquals(setOf("ana"), viewModel.uiState.value.encouraged)
    }

    @Test
    fun hideMyNameIsStoredForTodayOnly() = runTest {
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.hideNameToday)

        viewModel.setHideNameToday(true)
        assertEquals(today, settings.settings.first().hiddenNameDay)
        assertTrue(viewModel.uiState.value.hideNameToday)

        viewModel.setHideNameToday(false)
        assertNull(settings.settings.first().hiddenNameDay)
        assertFalse(viewModel.uiState.value.hideNameToday)
    }

    @Test
    fun yesterdaysHiddenNameIsNotHiddenToday() = runTest {
        settings.setHiddenNameDay(today.minusDays(1))

        assertFalse(viewModel().uiState.value.hideNameToday)
    }

    @Test
    fun aFailedSaveOfHideMyNameIsReported() = runTest {
        val viewModel = viewModel()
        dataStore.failWrites = true

        viewModel.setHideNameToday(true)

        assertTrue(viewModel.uiState.value.hideNameFailed)
        assertFalse(viewModel.uiState.value.hideNameToday)
    }
}
