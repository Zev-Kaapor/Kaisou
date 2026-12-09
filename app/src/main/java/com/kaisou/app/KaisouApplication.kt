package com.kaisou.app

// Android framework
import android.app.Application
import androidx.core.content.edit
// Project resources
import com.kaisou.app.core.alerts.ReleaseAlerts
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniStatus
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.language.TagOrderPreference
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.net.Gates
import com.kaisou.app.features.home.data.HiddenOnHome
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.HomeLayout
import com.kaisou.app.features.notifications.data.NotificationStore
import com.kaisou.app.features.search.data.SearchHistory
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.settings.data.UpdateStore
import com.kaisou.app.features.user.data.ListPreference
// Coroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
// Java files and math
import java.io.File

// Where the spending of the limit of AniList is kept and how long it counts
private const val GatesFile = "kaisou_gates"
private const val SentKey = "anilist_sent"
private const val LastMinuteMillis = 60_000L

// Sets up what has to be there before any screen
class KaisouApplication : Application() {
    // Starts what the whole app needs before the first screen opens
    override fun onCreate() {
        super.onCreate()
        AppStore.init(File(cacheDir, "store"))
        UpdateStore.init(this)
        ReleaseAlerts.init(this)
        TagOrderPreference.init(this)
        ListPreference.init(this)
        HiddenOnHome.init(this)
        HomeLayout.init(this)
        HomeFreshness.init(this)
        AdultContent.init(this)
        AniStatus.init(this)
        NotificationStore.init(this)
        SearchHistory.init(this)

        // What the app spent of the limit in the last minute is kept, so opening the app again right away remembers it
        val gates = getSharedPreferences(GatesFile, MODE_PRIVATE)
        val now = System.currentTimeMillis()
        Gates.AniList.restore(
            gates.getString(SentKey, null).orEmpty().split(',').mapNotNull { part ->
                val (at, cost) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                (at.toLongOrNull() ?: return@mapNotNull null) to (cost.toIntOrNull() ?: return@mapNotNull null)
            }.filter { now - it.first < LastMinuteMillis }
        )
        Gates.AniList.onSent = { sent -> gates.edit { putString(SentKey, sent.joinToString(",") { "${it.first}:${it.second}" }) } }

        // When AniList asks the app to rest, the island stays and counts down, since pages would otherwise just seem stuck
        Gates.AniList.onRest = { until ->
            Toasts.hold(getString(R.string.rate_limit_title), until, isError = true) { seconds ->
                resources.getQuantityString(R.plurals.rate_limit_wait, seconds, seconds)
            }
        }

        // While AniList is down the island stays and counts down to the next try, and it says when AniList is back
        val title = getString(R.string.anilist_down_title)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val client = AniListClient()
            var wasDown = false
            AniStatus.down.collectLatest { down ->
                if (!down) {
                    if (wasDown) {
                        Toasts.held.value?.takeIf { it.message == title }?.let { Toasts.release(it.id) }
                        Toasts.show(getString(R.string.anilist_back), icon = KaisouIcons.Check)
                    }
                    wasDown = false
                    return@collectLatest
                }
                wasDown = true
                while (true) {
                    Toasts.hold(title, System.currentTimeMillis() + AniStatus.ProbeMillis, isError = true) { seconds ->
                        resources.getQuantityString(R.plurals.anilist_down_retry, seconds, seconds)
                    }
                    delay(AniStatus.ProbeMillis)
                    client.ping()
                }
            }
        }
    }
}
