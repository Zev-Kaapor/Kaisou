package com.kaisou.app.features.shelf.ui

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
import com.kaisou.app.core.navigation.ShelfKeyArg
import com.kaisou.app.features.explore.data.CardPage
import com.kaisou.app.features.home.data.CardShape
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.shelf.data.ShelfFeeds
import com.kaisou.app.features.shelf.data.ShelfTargets

// What the whole shelf shows: its titles in the shape of its cards, whether there are more, and whether a page is coming
data class ShelfPageUi(
    val cards: List<CardUi> = emptyList(),
    val shape: CardShape = CardShape.Poster,
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false
)

// Shows all of a shelf: first what the Home showed of it, then the rest a page at a time, the next when the list gets to its end
class ShelfPageViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val target = ShelfTargets.resolve(savedStateHandle[ShelfKeyArg])
    private val feeds = ShelfFeeds(application)
    private val first = target?.kept?.cards.orEmpty()
    private var page = 0

    // The words of its name, none when the shelf is unknown
    val titleRes: Int? = target?.titleRes
    private val mutableState = MutableStateFlow(ShelfPageUi(first, target?.shape ?: CardShape.Poster, hasMore = target?.source != null))
    val state: StateFlow<ShelfPageUi> = mutableState.asStateFlow()

    // Where the list was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val source = target?.source ?: return
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        val starting = page == 0
        val showOld = { old: CardPage -> showFirst(old.cards) }
        viewModelScope.launch {
            // The first page shows an old copy at once when there is one, and the answer is put over it, changing nothing when it is the same
            val next = feeds.page(source, page + 1, fresh = false, early = showOld.takeIf { starting })
            if (next == null) {
                mutableState.update { it.copy(loading = false, failed = true) }
                return@launch
            }
            page += next.pages
            mutableState.update { before ->
                val cards = if (starting) first + next.cards else before.cards + next.cards
                before.copy(cards = cards.distinctBy { it.anilistId }, hasMore = next.hasMore, loading = false)
            }
        }
    }

    // Puts the titles of an old copy of the first page after what the Home showed
    private fun showFirst(old: List<CardUi>) {
        mutableState.update { it.copy(cards = (first + old).distinctBy { card -> card.anilistId }) }
    }

    // Asks again for the first page, keeping what is on the screen until it comes, and then the list starts over from it
    override suspend fun reload() {
        val source = target?.source ?: return
        val next = feeds.page(source, 1, fresh = true) ?: return
        page = next.pages
        mutableState.update { it.copy(cards = (first + next.cards).distinctBy { card -> card.anilistId }, hasMore = next.hasMore, loading = false, failed = false) }
    }
}
