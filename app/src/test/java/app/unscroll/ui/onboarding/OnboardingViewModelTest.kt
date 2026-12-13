package app.unscroll.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import app.unscroll.R
import app.unscroll.data.local.InMemoryDataStore
import app.unscroll.data.local.SettingsStore
import app.unscroll.data.remote.FakePlusRepository
import app.unscroll.data.remote.FakePlusServer
import app.unscroll.data.remote.PlusRepository
import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.time.FakeClock
import app.unscroll.ui.invite.inviteMessageRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dataStore = InMemoryDataStore()
    private val store = SettingsStore(dataStore, defaultTargets = setOf("a.b", "c.d"))

    // 23:30 UTC is already the next day two hours east.
    private val clock = FakeClock(Instant.parse("2026-03-02T23:30:00Z"), ZoneId.of("UTC+02:00"))
    private var permissions = PermissionState(usageAccess = false, overlay = false, notifications = false)

    // One server for this phone and a friend's phone. This phone is "me"; the friend "ana" shares an invite code.
    private val server = FakePlusServer()
    private val plus = CountingPlus(FakePlusRepository(clock, userId = "me", server = server, settings = store))
    private val friend = FakePlusRepository(clock, userId = "ana", server = server)

    /** Counts how many times a code was sent, to check that it is sent once. */
    private class CountingPlus(private val inner: FakePlusRepository) : PlusRepository by inner {
        var codesSent = 0

        /** When set, a send waits here, like a slow network. */
        var hold: CompletableDeferred<Unit>? = null

        var offline: Boolean
            get() = inner.offline
            set(value) {
                inner.offline = value
            }

        override suspend fun useReferralCode(code: String): Result<Unit> {
            codesSent++
            hold?.await()
            return inner.useReferralCode(code)
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        OnboardingViewModel(listOf("a.b", "c.d"), store, clock, plus, { permissions }, savedState)

    /** The code of the friend, who must have made one to be found. */
    private fun friendsCode() = runBlocking { friend.myReferralCode().getOrThrow() }

    private fun kindOfError(viewModel: OnboardingViewModel) = viewModel.uiState.value.invite.error?.kind

    private fun saved() = runBlocking { store.settings.first() }

    @Test
    fun goesThroughTheStepsAndBack() {
        val viewModel = viewModel()
        fun step() = viewModel.uiState.value.step

        assertEquals(OnboardingStep.PROMISE, step())
        viewModel.back()
        assertEquals(OnboardingStep.PROMISE, step())
        val forward = mutableListOf<OnboardingStep>()
        repeat(OnboardingStep.entries.size) {
            viewModel.next()
            forward += step()
        }
        assertEquals(
            listOf(
                OnboardingStep.PERMISSIONS,
                OnboardingStep.APPS,
                OnboardingStep.HOBBY,
                OnboardingStep.DONE,
                OnboardingStep.DONE
            ),
            forward
        )
        viewModel.back()
        assertEquals(OnboardingStep.HOBBY, step())
    }

    @Test
    fun aStepNameFromAnOlderVersionStartsAgain() {
        val savedState = SavedStateHandle(mapOf("step" to "DEFAULTS"))

        assertEquals(OnboardingStep.PROMISE, viewModel(savedState).uiState.value.step)
    }

    @Test
    fun keepsTheStepAcrossProcessDeath() {
        val savedState = SavedStateHandle()
        viewModel(savedState).next()

        assertEquals(OnboardingStep.PERMISSIONS, viewModel(savedState).uiState.value.step)
    }

    @Test
    fun readsPermissionsAgainWhenAsked() {
        val viewModel = viewModel()
        assertFalse(viewModel.uiState.value.permissions.allGranted)

        permissions = PermissionState(usageAccess = true, overlay = true, notifications = true)
        viewModel.refreshPermissions()

        assertTrue(viewModel.uiState.value.permissions.allGranted)
    }

    @Test
    fun finishesWithDefaultsWhenEverythingIsSkipped() {
        val viewModel = viewModel()
        viewModel.next()
        viewModel.next()

        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertEquals(setOf("a.b", "c.d"), saved().targetPackages)
        assertNull(saved().hobby)
    }

    @Test
    fun savesTheChosenAppsAndHobby() {
        val viewModel = viewModel()
        viewModel.setTargetSelected("a.b", false)
        viewModel.chooseHobby(Hobby.DRAWING)

        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertEquals(setOf("c.d"), saved().targetPackages)
        assertEquals("drawing", saved().hobby)
    }

    @Test
    fun choosingTheSameHobbyAgainClearsIt() {
        val viewModel = viewModel()

        viewModel.chooseHobby(Hobby.MUSIC)
        viewModel.chooseHobby(Hobby.COOKING)
        assertEquals(Hobby.COOKING, viewModel.uiState.value.hobby)

        viewModel.chooseHobby(Hobby.COOKING)
        assertNull(viewModel.uiState.value.hobby)
    }

    @Test
    fun untickingEveryAppSavesNoApps() {
        val viewModel = viewModel()
        viewModel.setTargetSelected("a.b", false)
        viewModel.setTargetSelected("c.d", false)

        viewModel.finish()

        // Not the defaults the store falls back to when nothing was chosen.
        assertEquals(emptySet(), saved().targetPackages)
    }

    @Test
    fun savesOnlyOnce() {
        val viewModel = viewModel()

        viewModel.finish()
        val writes = dataStore.writes
        viewModel.finish()

        assertEquals(writes, dataStore.writes)
    }

    @Test
    fun aFailedSaveCanBeTriedAgain() {
        val viewModel = viewModel()
        dataStore.failWrites = true
        viewModel.finish()
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.isSaving)

        assertNull(saved().installDate)

        dataStore.failWrites = false
        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun aFriendsCodeIsSavedAndTheFriendSeesOneJoined() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(" ${friendsCode().lowercase()} ")
        viewModel.applyInviteCode()

        assertTrue(viewModel.uiState.value.invite.applied)
        assertNull(viewModel.uiState.value.invite.error)
        assertTrue(saved().inviteCodeUsed)
        assertEquals(1, runBlocking { friend.refresh().getOrThrow() }.referrals.invited)
    }

    @Test
    fun messyInputIsReducedToTheCode() {
        val viewModel = viewModel()

        viewModel.onInviteCodeChange("  clemio://invite/ab c-234 ")

        assertEquals("ABC234", viewModel.uiState.value.invite.code)
    }

    @Test
    fun aCodeThatDoesNotExistGivesAMessageAndOnboardingCanFinish() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange("ZZZZZZ")
        viewModel.applyInviteCode()

        assertEquals(RemoteError.Kind.INVITE_NOT_FOUND, kindOfError(viewModel))
        assertFalse(viewModel.uiState.value.invite.applied)
        assertFalse(saved().inviteCodeUsed)

        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
    }

    @Test
    fun editingTheCodeClearsTheMessageAndAllowsAnotherTry() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange("ZZZZZZ")
        viewModel.applyInviteCode()
        assertEquals(RemoteError.Kind.INVITE_NOT_FOUND, kindOfError(viewModel))

        viewModel.onInviteCodeChange(friendsCode())
        assertNull(viewModel.uiState.value.invite.error)
        viewModel.applyInviteCode()

        assertTrue(viewModel.uiState.value.invite.applied)
    }

    @Test
    fun theOwnCodeGivesAMessage() {
        val viewModel = viewModel()
        val own = runBlocking { plus.myReferralCode().getOrThrow() }

        viewModel.onInviteCodeChange(own)
        viewModel.applyInviteCode()

        assertEquals(RemoteError.Kind.OWN_CODE, kindOfError(viewModel))
        assertFalse(viewModel.uiState.value.invite.applied)
    }

    @Test
    fun anAccountThatWasAlreadyInvitedGetsAMessageAndTheFieldIsDone() {
        val code = friendsCode()
        // The server already has an inviter for this account (the app data was cleared, say).
        server.referrals["me"] = FakePlusServer.Referral(inviter = "ana")
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(code)

        viewModel.applyInviteCode()

        assertEquals(RemoteError.Kind.ALREADY_INVITED, kindOfError(viewModel))
        assertTrue(viewModel.uiState.value.invite.applied, "there is nothing left to enter")
        assertTrue(saved().inviteCodeUsed)
    }

    @Test
    fun offlineGivesAnInviteMessageAndAnotherTryWorksLater() {
        val code = friendsCode()
        plus.offline = true
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(code)
        viewModel.applyInviteCode()

        assertEquals(RemoteError.Kind.OFFLINE, kindOfError(viewModel))
        assertEquals(R.string.invite_error_offline, viewModel.uiState.value.invite.error?.inviteMessageRes)
        assertEquals(code, viewModel.uiState.value.invite.code, "the typed code stays")
        assertFalse(saved().inviteCodeUsed)

        plus.offline = false
        viewModel.applyInviteCode()

        assertTrue(viewModel.uiState.value.invite.applied)
    }

    @Test
    fun aLinkFillsTheFieldOnceAndLeavesTheStepAlone() {
        val viewModel = viewModel()
        viewModel.next()

        viewModel.onInviteLink("abc234")

        assertEquals("ABC234", viewModel.uiState.value.invite.code)
        assertEquals(OnboardingStep.PERMISSIONS, viewModel.uiState.value.step)
        assertEquals(0, plus.codesSent, "a link never sends by itself")

        // The person clears the field; the same link opened again must not bring the code back.
        viewModel.onInviteCodeChange("")
        viewModel.onInviteLink("ABC234")
        assertEquals("", viewModel.uiState.value.invite.code)

        viewModel.onInviteLink("XYZ789")
        assertEquals("XYZ789", viewModel.uiState.value.invite.code)
    }

    @Test
    fun theTypedCodeAndTheLinkSurviveProcessDeath() {
        val savedState = SavedStateHandle()
        viewModel(savedState).onInviteLink("abc234")

        val again = viewModel(savedState)
        assertEquals("ABC234", again.uiState.value.invite.code)
        again.onInviteLink("abc234")
        again.onInviteCodeChange("")
        again.onInviteLink("abc234")
        assertEquals("", again.uiState.value.invite.code)
    }

    @Test
    fun aTypedCodeThatWasNotAppliedIsSentOnceWhenTheyTapGo() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(friendsCode())

        viewModel.finish()

        assertEquals(1, plus.codesSent)
        assertTrue(saved().inviteCodeUsed)
        assertEquals(1, runBlocking { friend.refresh().getOrThrow() }.referrals.invited)
    }

    @Test
    fun aFailedSendOnGoNeverBlocksOnboardingAndNothingIsSentAgain() {
        plus.offline = true
        val viewModel = viewModel()
        viewModel.onInviteCodeChange("ABC234")
        dataStore.failWrites = true
        viewModel.finish()
        assertTrue(viewModel.uiState.value.saveFailed)

        dataStore.failWrites = false
        viewModel.finish()

        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
        assertEquals(1, plus.codesSent)
    }

    @Test
    fun aSlowSendOnGoDoesNotHoldUpOnboarding() {
        val gate = CompletableDeferred<Unit>()
        plus.hold = gate
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(friendsCode())

        viewModel.finish()

        assertEquals(1, plus.codesSent)
        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate, "saved while the send is still pending")
        gate.complete(Unit)
        assertTrue(saved().inviteCodeUsed)
    }

    @Test
    fun aCodeTheServerRefusedIsNotSentAgainOnGo() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange("ZZZZZZ")
        viewModel.applyInviteCode()
        assertEquals(1, plus.codesSent)

        viewModel.finish()

        assertEquals(1, plus.codesSent)
        assertEquals(LocalDate.of(2026, 3, 3), saved().installDate)
    }

    @Test
    fun aCodeThatFailedOfflineIsTriedOnceMoreOnGo() {
        val code = friendsCode()
        plus.offline = true
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(code)
        viewModel.applyInviteCode()
        plus.offline = false

        viewModel.finish()

        assertEquals(2, plus.codesSent)
        assertTrue(saved().inviteCodeUsed)
    }

    @Test
    fun anAppliedCodeIsNotSentAgainOnGo() {
        val viewModel = viewModel()
        viewModel.onInviteCodeChange(friendsCode())
        viewModel.applyInviteCode()

        viewModel.finish()

        assertEquals(1, plus.codesSent)
    }

    @Test
    fun finishingWithoutACodeSendsNothing() {
        viewModel().finish()

        assertEquals(0, plus.codesSent)
    }

    @Test
    fun aCodeUsedEarlierShowsAsDoneAndIsNotSentAgain() {
        runBlocking { store.setInviteCodeUsed() }
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.invite.applied)
        viewModel.finish()

        assertEquals(0, plus.codesSent)
    }
}
