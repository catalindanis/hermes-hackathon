package app.unscroll.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.data.remote.model.ReactionKind
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidFriendsNotifierTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val group = FriendNotice.GroupRef("g1", "Night Owls", "🦉")

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `friend notices use a high importance channel and replace the old one`() {
        manager.createNotificationChannel(
            NotificationChannel(
                AndroidFriendsNotifier.LEGACY_CHANNEL_ID,
                "Friends",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        AndroidFriendsNotifier(app).show(FriendNotice.Encouraged(7, group, "keep_going"))

        val channel = manager.getNotificationChannel(AndroidFriendsNotifier.CHANNEL_ID)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNull(manager.getNotificationChannel(AndroidFriendsNotifier.LEGACY_CHANNEL_ID))
        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(AndroidFriendsNotifier.CHANNEL_ID, notification.channelId)
        @Suppress("DEPRECATION")
        assertEquals(NotificationCompat.PRIORITY_HIGH, notification.priority)
    }

    @Test
    fun `a new reaction on the same event updates one notification without alerting again`() {
        val notifier = AndroidFriendsNotifier(app)

        notifier.show(FriendNotice.Reacted(3, group, ReactionKind.FIRE))
        val first = shadowOf(manager).allNotifications.single().extras.getString(Notification.EXTRA_TEXT)
        notifier.show(FriendNotice.Reacted(3, group, ReactionKind.entries.first { it != ReactionKind.FIRE }))

        val notification = shadowOf(manager).allNotifications.single()
        assertNotEquals(first, notification.extras.getString(Notification.EXTRA_TEXT))
        assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }
}
