package app.unscroll.sync

import androidx.work.ListenableWorker.Result
import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.access.AccessReason
import app.unscroll.engine.access.AccessState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class GoalSyncWorkerTest {
    private val locked = flowOf(AccessState(allowed = false, AccessReason.LOCKED, freeDaysLeft = 0))

    @Test
    fun aLockedGateStillReportsButDoesNotSync() = runTest {
        val calls = mutableListOf<String>()

        val result = reportThenSync(
            report = {
                calls += "report"
                null
            },
            access = { locked },
            sync = {
                calls += "sync"
                Result.success()
            }
        )

        assertEquals(listOf("report"), calls)
        assertEquals(Result.success(), result)
    }

    @Test
    fun aReportThatLostTheConnectionAsksForAnotherTry() = runTest {
        val result = reportThenSync(
            report = { RemoteError(RemoteError.Kind.NETWORK) },
            access = { locked },
            sync = { Result.success() }
        )

        assertEquals(Result.retry(), result)
    }

    @Test
    fun onlyALostConnectionAsksWorkManagerToTryAgain() {
        assertTrue(shouldRetry(RemoteError(RemoteError.Kind.NETWORK)))

        assertFalse(shouldRetry(null))
        RemoteError.Kind.entries.filter { it != RemoteError.Kind.NETWORK }.forEach {
            assertFalse(shouldRetry(RemoteError(it)), it.name)
        }
    }
}
