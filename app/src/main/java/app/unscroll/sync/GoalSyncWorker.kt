package app.unscroll.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.unscroll.AppContainer
import app.unscroll.UnscrollApp
import app.unscroll.access.whileAllowed
import app.unscroll.data.remote.RemoteError
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/** Only a lost connection is worth trying again soon: the other failures wait for the next midnight or start. */
internal fun shouldRetry(error: RemoteError?): Boolean = error?.kind == RemoteError.Kind.NETWORK

/**
 * Runs [GoalEvaluator] in the background. Only a lost connection asks WorkManager to try again: any other failure
 * waits for the next midnight or the next start, and nothing here may crash the app.
 */
class GoalSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as UnscrollApp).container
        return try {
            // A locked gate stops the goal sync (ADR 0007). The referral report (#102) must run before this.
            whileAllowed(container.accessGate.state, locked = Result.success()) { syncGoals(container) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Goal sync failed: ${e::class.java.simpleName}")
            Result.success()
        }
    }

    private suspend fun syncGoals(container: AppContainer): Result {
        // Demo mode runs on a faster clock: the demo action sends the results instead.
        if (container.settingsStore.settings.first().demoMode) return Result.success()

        val error = container.goalEvaluator.run().error
        // Only the error kind: a message or a cause could hold ids.
        if (error != null) Log.w(TAG, "Goal sync stopped: ${error.kind}")
        return if (shouldRetry(error)) Result.retry() else Result.success()
    }

    private companion object {
        const val TAG = "GoalSync"
    }
}
