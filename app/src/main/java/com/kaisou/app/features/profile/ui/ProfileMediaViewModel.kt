package com.kaisou.app.features.profile.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Reactive flows
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.ProfileKindArg
import com.kaisou.app.core.navigation.ProfileTabArg
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.profile.data.MediaSort
import com.kaisou.app.features.profile.data.MediaTab
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileMediaItem
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.profile.data.ProfileRepository

// What the page of all the titles of a person shows: the titles, the filters, whether there are more and whether a page is coming
data class ProfileMediaUi(
    val items: List<ProfileMediaItem> = emptyList(),
    val tab: MediaTab = MediaTab.Anime,
    val onList: Boolean = false,
    val sort: MediaSort = MediaSort.Newest,
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false,
    // Set after too many pages in a row with nothing to show, so no more is asked until the user wants it
    val paused: Boolean = false,
    // Counts the times the list started again, so the grid knows to go back to its top
    val restarts: Int = 0
)

// Asks for the titles of a character, a person of the staff or a studio a page at a time, again from the start when a filter changes
class ProfileMediaViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    val ref = ProfileRef(ProfileKind.of(savedStateHandle[ProfileKindArg]), checkNotNull(savedStateHandle[TitleIdArg]))
    private val repository = ProfileRepository(application)

    // The titles start from the newest, by year, in the tab the page was opened on
    private val mutableState = MutableStateFlow(ProfileMediaUi(tab = MediaTab.of(savedStateHandle[ProfileTabArg])))
    val state: StateFlow<ProfileMediaUi> = mutableState.asStateFlow()
    private var page = 0
    private var job: Job? = null

    // How many pages in a row brought nothing the choice about adult content lets in
    private var dry = 0

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Chooses a tab and starts again
    fun chooseTab(tab: MediaTab) = restart(mutableState.value.copy(tab = tab))

    // Chooses whether to show only the user's list and starts again
    fun chooseOnList(onList: Boolean) = restart(mutableState.value.copy(onList = onList))

    // Chooses a sort and starts again
    fun chooseSort(sort: MediaSort) = restart(mutableState.value.copy(sort = sort))

    // A filter changed: what came is thrown away and the list starts again
    private fun restart(next: ProfileMediaUi) {
        job?.cancel()
        page = 0
        dry = 0
        scroll.index = 0
        scroll.offset = 0
        mutableState.value = next.copy(items = emptyList(), hasMore = true, loading = false, failed = false, paused = false, restarts = next.restarts + 1)
        loadMore()
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    override suspend fun reload() {
        if (mutableState.value.loading) return
        val now = mutableState.value
        val first = repository.mediaPage(ref, 1, now.tab, now.onList, now.sort) ?: return
        page = 1
        mutableState.update { it.copy(items = first.items, hasMore = first.hasMore, failed = false) }
    }

    // Goes on looking after a pause, with the same patience as before
    fun searchFurther() {
        dry = 0
        mutableState.update { it.copy(paused = false) }
        loadMore()
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        job = viewModelScope.launch {
            // The first page shows as the phone has it while it is asked
            if (page == 0) repository.mediaPage(ref, 1, now.tab, now.onList, now.sort, copy = true)?.let { copy -> mutableState.update { it.copy(items = copy.items) } }
            val next = repository.mediaPage(ref, page + 1, now.tab, now.onList, now.sort)
            val before = mutableState.value
            mutableState.value = if (next == null) {
                before.copy(loading = false, failed = true)
            } else {
                val shown = if (page == 0) emptyList() else before.items
                page++
                dry = if (next.items.any { AdultContent.allows(it.adult) }) 0 else dry + 1
                before.copy(items = (shown + next.items).distinctBy { it.key }, hasMore = next.hasMore, loading = false, paused = dry >= AdultContent.DryPages)
            }
        }
    }}
