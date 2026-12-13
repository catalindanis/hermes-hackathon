package app.unscroll.access

import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntryGatesTest {
    private val open = AccessState(allowed = true, AccessReason.FREE, freeDaysLeft = 28)
    private val locked = AccessState(allowed = false, AccessReason.LOCKED, freeDaysLeft = 0)

    private suspend fun bootStarts(access: AccessState, usageAccess: Boolean = true): Int {
        var starts = 0
        startAfterBoot(MutableStateFlow(access), usageAccess) { starts++ }
        return starts
    }

    @Test
    fun bootStartsTheMonitorOnlyWithAnOpenGateAndUsageAccess() = runTest {
        assertEquals(1, bootStarts(open))
        assertEquals(0, bootStarts(locked))
        assertEquals(0, bootStarts(open, usageAccess = false))
    }

    @Test
    fun backgroundWorkIsSkippedWhileLocked() = runTest {
        var runs = 0

        suspend fun work(access: AccessState) = whileAllowed(MutableStateFlow(access), locked = "skipped") {
            runs++
            "ran"
        }

        assertEquals("ran", work(open))
        assertEquals("skipped", work(locked))
        assertEquals(1, runs)
    }

    @Test
    fun theServiceDoesNotStartWhileLocked() = runTest {
        val calls = mutableListOf<String>()

        runUntilLocked(MutableStateFlow(locked), run = { calls += "run" }, lock = { calls += "lock" })

        assertEquals(listOf("lock"), calls)
    }

    @Test
    fun theServiceRunsUntilTheGateLocks() = runTest {
        val access = MutableStateFlow(open)
        val calls = mutableListOf<String>()
        backgroundScope.launch { runUntilLocked(access, run = { calls += "run" }, lock = { calls += "lock" }) }
        runCurrent()

        access.value = open.copy(freeDaysLeft = 1)
        runCurrent()
        assertEquals(listOf("run"), calls)

        access.value = locked
        runCurrent()
        assertEquals(listOf("run", "lock"), calls)
    }
}
