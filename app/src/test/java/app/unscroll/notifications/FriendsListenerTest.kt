package app.unscroll.notifications

import app.unscroll.data.remote.model.FriendNotice
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FriendsListenerTest {
    private val group = FriendNotice.GroupRef("g1", "Night Owls", null)
    private fun notice(id: Long) = FriendNotice.Encouraged(id, group, "keep_going")

    private class Recorder : FriendsNotifier {
        val shown = mutableListOf<FriendNotice>()
        override fun show(notice: FriendNotice) {
            shown += notice
        }
    }

    private fun listener(
        notices: () -> Flow<FriendNotice>,
        notifier: FriendsNotifier = Recorder(),
        configured: Boolean = true,
        failures: MutableList<String> = mutableListOf()
    ) = FriendsListener(
        isConfigured = { configured },
        notices = notices,
        notifier = notifier,
        reconnectDelay = 30.seconds,
        logFailure = { message, _ -> failures += message }
    )

    @Test
    fun returnsAtOnceWhenNotConfigured() = runTest {
        var listened = 0

        listener({
            listened++
            flowOf()
        }, configured = false).run()

        assertEquals(0, listened)
    }

    @Test
    fun showsEveryNotice() = runTest {
        val recorder = Recorder()
        val job = launch { listener({ flowOf(notice(1), notice(2)) }, recorder).run() }
        runCurrent()

        assertEquals(listOf<FriendNotice>(notice(1), notice(2)), recorder.shown)
        job.cancel()
    }

    @Test
    fun listensAgainAfterAFailureOrALostConnection() = runTest {
        var connections = 0
        val failures = mutableListOf<String>()
        val recorder = Recorder()
        val notices = {
            connections++
            when (connections) {
                1 -> flow<FriendNotice> { throw IOException("no network") }
                2 -> flowOf() // joined, then the connection was lost
                else -> flowOf(notice(connections.toLong()))
            }
        }
        val job = launch { listener(notices, recorder, failures = failures).run() }

        runCurrent()
        assertEquals(1, connections)
        assertEquals(listOf("Friend listener failed"), failures)

        advanceTimeBy(29.seconds)
        runCurrent()
        assertEquals(1, connections) // waits the configured delay first

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(2, connections)

        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(3, connections)
        assertEquals(listOf<FriendNotice>(notice(3)), recorder.shown)
        job.cancel()
    }

    @Test
    fun aCancellationFromInsideTheConnectionIsRetriedLikeAFailure() = runTest {
        var connections = 0
        val failures = mutableListOf<String>()
        val notices = {
            connections++
            if (connections ==
                1
            ) {
                flow<FriendNotice> { throw CancellationException("library scope ended") }
            } else {
                flowOf()
            }
        }
        val job = launch { listener(notices, failures = failures).run() }

        runCurrent()
        advanceTimeBy(30.seconds)
        runCurrent()

        assertEquals(2, connections)
        assertEquals("Friend listener failed", failures.first())
        job.cancel()
    }

    @Test
    fun aNotifierFailureDoesNotStopTheListener() = runTest {
        val failures = mutableListOf<String>()
        val shown = mutableListOf<Long>()
        val notifier = FriendsNotifier { notice ->
            val id = (notice as FriendNotice.Encouraged).id
            if (id == 1L) throw IllegalStateException("no channel")
            shown += id
        }
        val job = launch { listener({ flowOf(notice(1), notice(2)) }, notifier, failures = failures).run() }
        runCurrent()

        assertEquals(listOf(2L), shown)
        assertEquals(listOf("Friend notification failed"), failures)
        job.cancel()
    }
}
