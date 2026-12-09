package com.kaisou.app.features.notifications.data

// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// How many notifications the user has not seen, on the bell: it comes with the login, the Home asks it again and the screen zeroes it
object NotificationCount {
    private val mutableUnread = MutableStateFlow<Int?>(null)

    // The count, null while it is not known and the bell shows what the login brought
    val unread: StateFlow<Int?> = mutableUnread.asStateFlow()

    // Keeps the count that AniList gave
    fun set(count: Int) {
        mutableUnread.value = count.coerceAtLeast(0)
    }
}
