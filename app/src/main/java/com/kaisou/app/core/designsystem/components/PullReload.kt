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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Modifier
// Coroutines
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.cache.TimedCache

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

// Wraps a page so pulling it down forgets what was kept in memory and asks again for what each of its parts shows
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullReload(vararg pages: Reloadable, content: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    var reloading by remember { mutableStateOf(false) }
    val pause = remember { PullPause() }

    PullToRefreshBox(
        isRefreshing = reloading,
        onRefresh = {
            reloading = true
            scope.launch {
                try {
                    if (pause.take()) {
                        TimedCache.forgetAll()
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
