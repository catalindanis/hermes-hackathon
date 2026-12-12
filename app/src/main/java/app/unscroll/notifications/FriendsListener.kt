package app.unscroll.notifications

import app.unscroll.data.remote.model.FriendNotice
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow

/** Shows a friend notice. A seam so [FriendsListener] can be tested without Android. */
fun interface FriendsNotifier {
    fun show(notice: FriendNotice)
}

/**
 * Keeps listening for friend notices while the foreground service runs (ADR 0003: no FCM) and shows each one.
 * When the connection fails (offline, signed out, no network, a join that timed out) or ends, it waits
 * [reconnectDelay] and listens again. Without a Supabase config it returns at once. It never throws, except to be
 * cancelled.
 */
class FriendsListener(
    private val isConfigured: () -> Boolean,
    private val notices: () -> Flow<FriendNotice>,
    private val notifier: FriendsNotifier,
    private val reconnectDelay: Duration,
    private val logFailure: (String, Throwable) -> Unit
) {
    suspend fun run() {
        if (!isConfigured()) return
        while (true) {
            try {
                notices().collect { notice ->
                    try {
                        notifier.show(notice)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logFailure("Friend notification failed", e)
                    }
                }
            } catch (e: Exception) {
                // Rethrow only our own cancellation; one from inside the connection is a failure like any other.
                if (e is CancellationException) currentCoroutineContext().ensureActive()
                logFailure("Friend listener failed", e)
            }
            delay(reconnectDelay)
        }
    }
}
