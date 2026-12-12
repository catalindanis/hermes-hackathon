package app.unscroll.ui.groups

import app.unscroll.data.remote.RemoteError
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
class GroupEntryViewModelTest {
    private val data = FakeGroupsData()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun theFirstCreateAsksForANameAndSavesItWithTheEmojiBeforeTheGroup() = runTest {
        val viewModel = GroupEntryViewModel(EntryMode.CREATE, data)
        assertTrue(viewModel.uiState.value.needsProfile)

        viewModel.onGroupNameChange("Night Owls")
        viewModel.onGroupEmojiChange("🌙")
        assertFalse(viewModel.uiState.value.canSubmit, "the person's name is still missing")
        viewModel.onPersonNameChange("  Ana ")
        viewModel.onPersonEmojiChange("🐼")
        viewModel.submit()

        assertEquals(listOf("setDisplayName:🐼 Ana", "createGroup:Night Owls:🌙"), data.calls)
        assertEquals("new", viewModel.uiState.value.enteredGroupId)
    }

    @Test
    fun aPersonWithANameIsNotAskedAgain() = runTest {
        data.name = "🦊 Ana"
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data)
        assertFalse(viewModel.uiState.value.needsProfile)

        viewModel.onCodeChange("abc 234")
        viewModel.submit()

        assertEquals(listOf("joinGroup:ABC234"), data.calls)
        assertEquals("joined", viewModel.uiState.value.enteredGroupId)
    }

    @Test
    fun aLinkFillsInTheCodeButDoesNotJoinByItself() = runTest {
        data.name = "🦊 Ana"
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data, initialCode = "abc234")

        assertEquals("ABC234", viewModel.uiState.value.code)
        assertTrue(data.calls.isEmpty())
    }

    @Test
    fun aPastedInviteLinkIsReducedToItsCode() = runTest {
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data)

        viewModel.onCodeChange(" unscroll://join/abc234\n")

        assertEquals("ABC234", viewModel.uiState.value.code)
    }

    @Test
    fun aFullGroupAndAWrongCodeAreReportedAndCanBeCorrected() = runTest {
        data.name = "🦊 Ana"
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data, initialCode = "ABC234")

        for (kind in listOf(RemoteError.Kind.GROUP_FULL, RemoteError.Kind.INVALID_CODE)) {
            data.failures["joinGroup"] = kind
            viewModel.submit()
            assertEquals(kind, viewModel.uiState.value.error?.kind)
            assertNull(viewModel.uiState.value.enteredGroupId)
            assertTrue(viewModel.uiState.value.canSubmit)
        }

        viewModel.onCodeChange("XYZ789")
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun aNameThatCannotBeSavedStopsBeforeTheGroup() = runTest {
        data.failures["setDisplayName"] = RemoteError.Kind.NETWORK
        val viewModel = GroupEntryViewModel(EntryMode.CREATE, data)
        viewModel.onGroupNameChange("Night Owls")
        viewModel.onPersonNameChange("Ana")

        viewModel.submit()

        assertEquals(1, data.calls.size)
        assertEquals(RemoteError.Kind.NETWORK, viewModel.uiState.value.error?.kind)
    }

    @Test
    fun aDoubleTapCreatesOneGroup() = runTest {
        data.name = "🦊 Ana"
        data.writeGate = CompletableDeferred()
        val viewModel = GroupEntryViewModel(EntryMode.CREATE, data)
        viewModel.onGroupNameChange("Night Owls")

        viewModel.submit()
        viewModel.submit()
        data.writeGate?.complete(Unit)

        assertEquals(1, data.calls.size)
    }

    @Test
    fun anUnreadableProfileBlocksSubmittingUntilTheRetry() = runTest {
        data.failures["displayName"] = RemoteError.Kind.NETWORK
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data, initialCode = "ABC234")
        assertTrue(viewModel.uiState.value.profileFailed)
        assertFalse(viewModel.uiState.value.canSubmit)

        data.failures.clear()
        data.name = "🦊 Ana"
        viewModel.loadProfile()

        assertFalse(viewModel.uiState.value.profileFailed)
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun oneScreenCanCreateOrJoin() = runTest {
        data.name = "🦊 Ana"
        val viewModel = GroupEntryViewModel(EntryMode.JOIN, data)
        viewModel.onGroupNameChange("Night Owls")
        assertTrue(viewModel.uiState.value.canCreate)
        assertFalse(viewModel.uiState.value.canJoin, "no code yet")

        viewModel.create()

        assertEquals(listOf("createGroup:Night Owls:🦉"), data.calls)
        assertEquals(EntryMode.CREATE, viewModel.uiState.value.mode)
        assertEquals("new", viewModel.uiState.value.enteredGroupId)
    }

    @Test
    fun joinFromTheSameScreenUsesTheCode() = runTest {
        data.name = "🦊 Ana"
        val viewModel = GroupEntryViewModel(EntryMode.CREATE, data)
        viewModel.onCodeChange("abc234")

        viewModel.join()

        assertEquals(listOf("joinGroup:ABC234"), data.calls)
    }

    @Test
    fun longNamesAreCutWithoutSplittingAnEmoji() = runTest {
        val viewModel = GroupEntryViewModel(EntryMode.CREATE, data)

        viewModel.onPersonNameChange("a".repeat(29) + "🦊🦊")
        viewModel.onGroupNameChange("b".repeat(60))

        assertEquals("a".repeat(29), viewModel.uiState.value.personName)
        assertEquals(40, viewModel.uiState.value.groupName.length)
    }
}
