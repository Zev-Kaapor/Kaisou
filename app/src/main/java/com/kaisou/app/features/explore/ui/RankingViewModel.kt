package com.kaisou.app.features.explore.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.RankingKindArg
import com.kaisou.app.features.explore.data.ExploreRanking
import com.kaisou.app.features.explore.data.RankKind
import com.kaisou.app.features.explore.data.RankedUi

// What the whole ranking shows: the titles that came, whether there are more, and whether a page is coming
data class RankingUi(
    val titles: List<RankedUi> = emptyList(),
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false
)

// Asks for the ranking a page at a time, the next one when the list gets to its end, with no limit as AniList has none
class RankingViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    val kind: RankKind = RankKind.of(savedStateHandle[RankingKindArg])
    private val repository = ExploreRanking(application)
    private val mutableState = MutableStateFlow(RankingUi())
    val state: StateFlow<RankingUi> = mutableState.asStateFlow()
    private var page = 0

    // Where the list was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks again for the first page, keeping what is on the screen until it comes, and then the ranking starts over from it
    override suspend fun reload() {
        val first = repository.page(kind, 1, fresh = true) ?: return
        page = 1
        mutableState.update { it.copy(titles = first.titles, hasMore = first.hasMore, loading = false, failed = false) }
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch {
            val next = repository.page(kind, page + 1)
            if (next == null) {
                mutableState.update { it.copy(loading = false, failed = true) }
                return@launch
            }
            page++
            mutableState.update { before -> before.copy(titles = (before.titles + next.titles).distinctBy { it.anilistId }, hasMore = next.hasMore, loading = false) }
        }
    }
}
