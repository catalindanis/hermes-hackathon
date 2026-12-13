package app.unscroll.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import app.unscroll.AppContainer
import app.unscroll.UnscrollApp
import app.unscroll.access.whileAllowed
import app.unscroll.data.remote.RemoteError
import app.unscroll.engine.access.AccessState
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Only a lost connection is worth trying again soon: the other failures wait for the next midnight or start. */
internal fun shouldRetry(error: RemoteError?): Boolean = error?.kind == RemoteError.Kind.NETWORK

/**
 * The worker's order. The referral report comes first and ignores the access gate (a friend ripe on their last free
 * day still counts); the goal [sync] runs only with an open gate (ADR 0007). A lost connection in either asks for
 * another try.
 */
internal suspend fun reportThenSync(
    report: suspend () -> RemoteError?,
    access: () -> Flow<AccessState>,
    sync: suspend () -> ListenableWorker.Result,
    logFailure: (Exception) -> Unit = {}
): ListenableWorker.Result {
    val reportError = report()
    val synced = try {
        whileAllowed(access(), locked = ListenableWorker.Result.success()) { sync() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFailure(e)
        ListenableWorker.Result.success()
    }
    return if (shouldRetry(reportError)) ListenableWorker.Result.retry() else synced
}

/**
 * Runs [ReferralReporter] and [GoalEvaluator] in the background. Only a lost connection asks WorkManager to try
 * again: any other failure waits for the next midnight or the next start, and nothing here may crash the app.
 */
class GoalSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as UnscrollApp).container
        return reportThenSync(
            report = { container.referralReporter.report() },
            access = { container.accessGate.state },
            sync = { syncGoals(container) },
            logFailure = { Log.w(TAG, "Goal sync failed: ${it::class.java.simpleName}") }
        )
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
