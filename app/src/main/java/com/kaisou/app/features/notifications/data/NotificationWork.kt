package com.kaisou.app.features.notifications.data

// Android context
import android.content.Context
// Background work
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
// Project resources
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.settings.data.AdultContent

// Name of the work
private const val WorkName = "notifications_check"

// The look at the notifications in the background, telling the user what came since the last time unless they saw it in the app
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // The work can start with the app closed, in a process that nobody opened the session in
        AniListSession.init(applicationContext)
        val settings = NotificationStore.settings.value
        if (!settings.enabled || AniListSession.token == null) return Result.success()

        // When AniList does not answer or the limit has no room, the look is left for the next time
        val latest = NotificationRepository().latest() ?: return Result.success()
        NotificationCount.set(latest.visibleUnread)
        val newest = latest.items.maxOfOrNull { it.createdAt } ?: return Result.success()

        // The first look only marks where things are, so nothing old is told as if it were new
        val seen = NotificationStore.seen
        NotificationStore.seen = newest
        if (seen == 0L) return Result.success()

        // Only what is newer than the last look and still not seen in the app, of the kinds the user wants and the titles they allow
        val news = latest.items.take(latest.unread)
            .filter { it.createdAt > seen && settings.allows(it.kind.category) && AdultContent.allows(it.adult) }
        NotificationNotifier.post(applicationContext, news)
        return Result.success()
    }
}

// Puts the look to run at the pace the user chose while there is a connection, or takes it away when the news are off
object NotificationWork {
    // The first time after the app opens keeps the look that exists, so opening never delays it, a change of the settings replaces it
    fun apply(context: Context, enabled: Boolean, minutes: Long, keepExisting: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(WorkName)
            return
        }

        val request = PeriodicWorkRequestBuilder<NotificationWorker>(minutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(WorkName, if (keepExisting) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    // Does the look once, right away, with the same rules as the others
    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<NotificationWorker>().build())
    }

    // Takes the look away and forgets where it was, for when the user signs out
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WorkName)
        NotificationStore.seen = 0L
    }
}
