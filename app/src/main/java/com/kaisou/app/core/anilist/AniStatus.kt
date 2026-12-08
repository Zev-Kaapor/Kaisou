package com.kaisou.app.core.anilist

// Android connectivity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Whether AniList is out of the air: it keeps failing on its side while the phone has a connection, until it answers again
object AniStatus {
    private val mutableDown = MutableStateFlow(false)
    val down: StateFlow<Boolean> = mutableDown.asStateFlow()

    // How many failures in a row, and how to tell whether the phone itself is connected
    private var misses = 0
    @Volatile
    private var isOnline: () -> Boolean = { true }

    // Learns how to tell whether the phone is connected, so its own lack of a connection is never blamed on AniList
    fun init(context: Context) {
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        isOnline = { manager?.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true }
    }

    // AniList answered, whatever the answer was, so it is up
    @Synchronized
    fun answered() {
        misses = 0
        mutableDown.value = false
    }

    // AniList failed on its side or could not be reached, and a few failures in a row with the phone connected mean it is down
    @Synchronized
    fun missed() {
        if (!isOnline()) return
        misses++
        if (misses >= MissesToBeDown) mutableDown.value = true
    }

    // How many failures in a row tell that AniList is down, and how long to wait between two questions asking if it is back
    private const val MissesToBeDown = 2
    const val ProbeMillis = 30_000L
}
