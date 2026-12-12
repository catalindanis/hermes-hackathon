package app.unscroll.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.unscroll.MainActivity
import app.unscroll.R
import app.unscroll.data.remote.model.FriendNotice
import app.unscroll.sensing.Permissions
import app.unscroll.ui.nav.Routes

/**
 * Local notifications on the "Friends" channel. Tapping one opens the group. Without the notification permission
 * it shows nothing. An Encourage is one notification per row; reactions share one per feed event, which a new
 * reaction updates without sounding again. The channel is high importance so a notice pops up on screen.
 */
class AndroidFriendsNotifier(private val context: Context) : FriendsNotifier {
    private val channelCreated by lazy {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.friends_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.friends_channel_description) }
        val manager = context.getSystemService(NotificationManager::class.java)
        // A channel's importance can't change once it exists, so the old default-importance channel is replaced.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        manager.createNotificationChannel(channel)
    }

    // The permission is checked just before notify().
    @SuppressLint("MissingPermission")
    override fun show(notice: FriendNotice) {
        if (!Permissions.hasPostNotifications(context)) return
        channelCreated
        val message = FriendMessages.of(notice)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand_orange))
            .setContentTitle(resolve(message.title))
            .setContentText(resolve(message.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openGroup(notice.group.id))
            // The lock screen shows only a neutral line, never the group.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(context.getColor(R.color.brand_orange))
                    .setContentTitle(context.getString(R.string.friends_public_text))
                    .build()
            )
            .build()
        NotificationManagerCompat.from(context).notify(tag(notice), id(notice), notification)
    }

    private fun openGroup(groupId: String): PendingIntent {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(Routes.groupDeepLink(groupId)),
            context,
            MainActivity::class.java
        )
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            groupId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun resolve(text: Text): String {
        val args = text.args.map { if (it is Text) resolve(it) else it }.toTypedArray()
        return context.getString(text.res, *args)
    }

    internal companion object {
        const val CHANNEL_ID = "friends_alerts"
        const val LEGACY_CHANNEL_ID = "friends"

        // The tag keeps the two kinds apart, so a row id and an event id never replace each other.
        private fun tag(notice: FriendNotice): String = when (notice) {
            is FriendNotice.Encouraged -> "encourage"
            is FriendNotice.Reacted -> "reaction"
        }

        private fun id(notice: FriendNotice): Int = when (notice) {
            is FriendNotice.Encouraged -> notice.id.toInt()
            is FriendNotice.Reacted -> notice.eventId.toInt()
        }
    }
}
