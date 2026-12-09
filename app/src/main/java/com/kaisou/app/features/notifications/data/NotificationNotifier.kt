package com.kaisou.app.features.notifications.data

// Android context, permissions and notifications
import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
// Project resources
import com.kaisou.app.MainActivity
import com.kaisou.app.R
import com.kaisou.app.core.navigation.NotificationsRoute
import com.kaisou.app.core.navigation.activityRoute
import com.kaisou.app.core.navigation.profileRoute
import com.kaisou.app.core.navigation.titleRoute
import com.kaisou.app.core.navigation.userRoute

// Tells the user about the news of AniList with notifications of the phone, one for each kind of news, with a channel of its own
object NotificationNotifier {
    // The first number the notifications use, each kind adding its place, and how many lines the list of a group shows at most
    private const val FirstId = 3001
    private const val MaxLines = 5

    // One notification for each kind that has news: the sentence when there is one and the list of them when there are more
    // The permission is checked by canPost before anything is shown
    @SuppressLint("MissingPermission")
    fun post(context: Context, news: List<NotificationUi>) {
        if (news.isEmpty() || !canPost(context)) return
        val manager = NotificationManagerCompat.from(context)

        NotificationCategory.entries.forEach { category ->
            val group = news.filter { it.kind.category == category }
            if (group.isEmpty()) return@forEach

            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(channelOf(category), NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(context.getString(nameOf(category))).build()
            )
            val sentences = group.map { context.getString(it.kind.text, *it.sentenceArgs()) }
            val single = group.size == 1
            val title = if (single) context.getString(R.string.app_name) else context.resources.getQuantityString(R.plurals.notif_many, group.size, group.size)
            val id = FirstId + category.ordinal

            val builder = NotificationCompat.Builder(context, channelOf(category))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(sentences.first())
                .setContentIntent(opens(context, id, if (single) destination(group.first()) else NotificationsRoute))
                .setCategory(if (category == NotificationCategory.Activity) NotificationCompat.CATEGORY_SOCIAL else NotificationCompat.CATEGORY_EVENT)
                .setAutoCancel(true)
            if (!single) builder.setStyle(NotificationCompat.InboxStyle().setBigContentTitle(title).also { style -> sentences.take(MaxLines).forEach(style::addLine) })
            manager.notify(id, builder.build())
        }
    }

    // Android 13 and newer need the permission, without it the news only show inside the app
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // The tap opens the app at the place of the news: the activity, the title, the person, and the notifications when it is the forum
    private fun destination(item: NotificationUi): String = when {
        item.threadId != null -> NotificationsRoute
        item.activityId != null -> activityRoute(item.activityId)
        item.mediaId != null -> titleRoute(item.mediaId)
        item.person != null -> profileRoute(item.person.kind.path, item.person.id)
        item.userName != null -> userRoute(item.userName)
        else -> NotificationsRoute
    }

    // What opens when the notification is touched, the place going with it for the app to go there
    private fun opens(context: Context, requestCode: Int, route: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(NotificationLaunch.ExtraRoute, route)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    // The channel of each kind, so the user can silence one from the settings of the phone without turning off the others
    private fun channelOf(category: NotificationCategory): String = when (category) {
        NotificationCategory.Activity -> "news_activity"
        NotificationCategory.Airing -> "news_airing"
        NotificationCategory.Titles -> "news_titles"
    }

    // The name of the channel, the one the settings of the app give the kind
    @StringRes
    private fun nameOf(category: NotificationCategory): Int = when (category) {
        NotificationCategory.Activity -> R.string.notif_settings_activity
        NotificationCategory.Airing -> R.string.notif_settings_airing
        NotificationCategory.Titles -> R.string.notif_settings_titles
    }
}
