package com.kaisou.app.core.designsystem.components

// Android clock
import android.os.SystemClock
// Compose layouts
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
// Material 3 components
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Modifier
// Lifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
// Java collections
import java.util.WeakHashMap
// Coroutines
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.anilist.AniStatus
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.core.net.Gates
import com.kaisou.app.features.home.data.HomeFreshness

// A page that can ask again for what it shows, keeping what it has on the screen until the new one comes, or for good if it fails
interface Reloadable {
    // Asks again for what the page shows
    suspend fun reload()
}

// The pause between two pulls that ask AniList, so pulling again and again does not spend its limit
class PullPause {
    private var askedAt: Long? = null

    // Whether this pull may ask, which starts the pause over
    fun take(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (askedAt?.let { now - it < PauseMillis } == true) return false
        askedAt = now
        return true
    }

    // How long the pause lasts and how long the sign of a pull that asks nothing stays
    companion object {
        private const val PauseMillis = 10_000L
        const val ShownMillis = 600L
    }
}

// When each page was last asked, so coming back to one that got old asks it again
private object PageAges {
    private val askedAt = WeakHashMap<Reloadable, Long>()

    // How long since the page was asked, a page seen for the first time counting as just asked
    @Synchronized
    fun of(page: Reloadable, now: Long): Long = now - askedAt.getOrPut(page) { now }

    // Notes that the page was asked now
    @Synchronized
    fun touch(page: Reloadable, now: Long) {
        askedAt[page] = now
    }
}

// The pause between two quiet asks of any page, so coming back to many pages in a row does not use up the limit of AniList
private object QuietPause {
    private var askedAt: Long? = null
    private const val PauseMillis = 15_000L

    // Whether a quiet ask may go now, which starts the pause over
    @Synchronized
    fun take(now: Long): Boolean {
        if (askedAt?.let { now - it < PauseMillis } == true) return false
        askedAt = now
        return true
    }
}

// Wraps a page so pulling it down asks again for each of its parts, and coming back asks quietly when it got old
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullReload(vararg pages: Reloadable, content: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    var reloading by remember { mutableStateOf(false) }
    val pause = remember { PullPause() }

    // Coming back asks again with no sign for the parts older than the Home time, unless AniList is down or resting
    val lifecycleOwner = LocalLifecycleOwner.current
    val returning by HomeFreshness.returning.collectAsState()
    LaunchedEffect(lifecycleOwner, returning) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val now = SystemClock.elapsedRealtime()
            val old = pages.filter { PageAges.of(it, now) >= returning.resumeMillis }
            if (old.isEmpty() || reloading || AniStatus.down.value || Gates.AniList.resting || !QuietPause.take(now)) return@repeatOnLifecycle
            old.forEach { PageAges.touch(it, now) }
            coroutineScope { old.map { async { it.reload() } }.awaitAll() }
        }
    }

    PullToRefreshBox(
        isRefreshing = reloading,
        onRefresh = {
            reloading = true
            scope.launch {
                try {
                    if (pause.take()) {
                        TimedCache.forgetAll()
                        val now = SystemClock.elapsedRealtime()
                        pages.forEach { PageAges.touch(it, now) }
                        coroutineScope { pages.map { async { it.reload() } }.awaitAll() }
                    } else {
                        delay(PullPause.ShownMillis)
                    }
                } finally {
                    reloading = false
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        content = content
    )
}
