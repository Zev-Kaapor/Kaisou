package com.kaisou.app.features.notifications.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.features.notifications.data.NotificationCount
import com.kaisou.app.features.notifications.data.NotificationPage
import com.kaisou.app.features.notifications.data.NotificationRepository
import com.kaisou.app.features.notifications.data.NotificationUi
import com.kaisou.app.features.settings.data.AdultContent

// What one section has so far: the notifications that came, whether there are more and whether a page is coming
data class NotificationFeed(
    val items: List<NotificationUi> = emptyList(),
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val page: Int = 0
)

// What the screen shows: the section that is open, what each section has, and what is new
data class NotificationsUi(
    val tab: NotificationTab = NotificationTab.All,
    val feeds: Map<NotificationTab, NotificationFeed> = emptyMap(),
    // How many were not seen when the screen opened, which the ones at the top of the whole list are
    val unreadAtOpen: Int = 0,
    val readAll: Boolean = false,
    val marking: Boolean = false
) {
    val feed: NotificationFeed get() = feeds[tab] ?: NotificationFeed()

    // When the first one that was already seen happened, null while the list does not reach it
    private val seenAt: Long? get() = feeds[NotificationTab.All]?.items?.filter { AdultContent.allows(it.adult) }?.getOrNull(unreadAtOpen)?.createdAt

    // Whether a notification came after what the user had seen, which holds in every section as it is a matter of time
    fun isNew(item: NotificationUi): Boolean = !readAll && unreadAtOpen > 0 && (seenAt?.let { item.createdAt > it } ?: true)
}

// Asks for the notifications a page at a time, each section by itself, and tells AniList when the user saw them all
class NotificationsViewModel(application: Application) : AndroidViewModel(application), Reloadable {
    private val repository = NotificationRepository()
    private val mutableState = MutableStateFlow(NotificationsUi(unreadAtOpen = NotificationCount.unread.value ?: 0))
    val state: StateFlow<NotificationsUi> = mutableState.asStateFlow()

    // The pages of a section come one at a time
    private val pages = Mutex()

    init {
        loadMore()
    }

    // Opens a section, asking for its first page when it has none yet
    fun openTab(tab: NotificationTab) {
        if (tab == mutableState.value.tab) return
        mutableState.update { it.copy(tab = tab) }
        loadMore()
    }

    // Asks for the first page again and puts only what is different over what the screen has: the new ones on top, the rest left alone
    override suspend fun reload() {
        val tab = mutableState.value.tab

        // The first page of the whole list decides which ones are new, so it comes too when another section is open
        val tabs = listOf(tab, NotificationTab.All).distinct()
        val answers = tabs.mapNotNull { section -> repository.page(section.kinds, 1)?.let { section to it } }
        if (answers.isEmpty()) return
        mutableState.update { state ->
            state.copy(feeds = answers.fold(state.feeds) { feeds, (section, first) -> feeds + (section to merged(feeds[section], first)) })
        }

        // The count of what the user can see follows the answer, and what came on top of the list is marked as new
        repository.unreadCount()?.let { count ->
            NotificationCount.set(count)
            mutableState.update { if (it.unreadAtOpen == count) it else it.copy(unreadAtOpen = count, readAll = it.readAll && count == 0) }
        }
    }

    // What a section has once its first page came again: the same feed when nothing is new, else the new ones in front of the old
    private fun merged(old: NotificationFeed?, first: NotificationPage): NotificationFeed {
        if (old == null || old.items.isEmpty()) return NotificationFeed(first.items, first.hasMore, page = 1)
        val items = (first.items + old.items).distinctBy { it.id }
        return if (items == old.items) old else old.copy(items = items, failed = false)
    }

    // Asks for the next page of the section that is open, when there is one and none is being asked
    fun loadMore() {
        val state = mutableState.value
        val tab = state.tab
        val feed = state.feed
        if (feed.loading || !feed.hasMore) return
        update(tab) { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            pages.withLock {
                val now = mutableState.value.feeds[tab] ?: NotificationFeed()
                if (!now.hasMore) return@withLock

                // The first page shows as the phone has it while it is asked
                if (now.page == 0) repository.page(tab.kinds, 1, copy = true)?.let { copy -> update(tab) { it.copy(items = copy.items) } }
                val next = repository.page(tab.kinds, now.page + 1)
                update(tab) { current ->
                    if (next == null) current.copy(loading = false, failed = true)
                    else current.copy(
                        items = ((if (current.page == 0) emptyList() else current.items) + next.items).distinctBy { it.id }.let { merged -> if (merged == current.items) current.items else merged },
                        hasMore = next.hasMore,
                        loading = false,
                        page = current.page + 1
                    )
                }
            }
        }
    }

    // Tells AniList that everything was seen, which zeroes the bell and the marks of what is new
    fun markAllRead() {
        if (mutableState.value.marking) return
        mutableState.update { it.copy(marking = true) }
        viewModelScope.launch {
            val application = getApplication<Application>()
            if (repository.markAllRead()) {
                NotificationCount.set(0)
                mutableState.update { it.copy(readAll = true, marking = false) }
                Toasts.show(application.getString(R.string.notif_marked))
            } else {
                mutableState.update { it.copy(marking = false) }
                Toasts.show(application.getString(R.string.notif_mark_failed), isError = true)
            }
        }
    }

    // Changes what one section has
    private fun update(tab: NotificationTab, change: (NotificationFeed) -> NotificationFeed) {
        mutableState.update { state -> state.copy(feeds = state.feeds + (tab to change(state.feeds[tab] ?: NotificationFeed()))) }
    }
}
