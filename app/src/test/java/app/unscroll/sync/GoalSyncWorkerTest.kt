package app.unscroll.sync

import app.unscroll.data.remote.RemoteError
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class GoalSyncWorkerTest {
    @Test
    fun onlyALostConnectionAsksWorkManagerToTryAgain() {
        assertTrue(shouldRetry(RemoteError(RemoteError.Kind.NETWORK)))

        assertFalse(shouldRetry(null))
        RemoteError.Kind.entries.filter { it != RemoteError.Kind.NETWORK }.forEach {
            assertFalse(shouldRetry(RemoteError(it)), it.name)
        }
    }
}
