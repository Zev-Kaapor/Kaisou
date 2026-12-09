package com.kaisou.app.features.search.ui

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
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.SearchKindArg
import com.kaisou.app.core.navigation.SearchWordsArg
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.search.data.SearchKind
import com.kaisou.app.features.search.data.SearchRepository
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.data.UserStudio

// What the whole list of one kind shows: what came, whether there is more, and whether a page is coming
data class SearchListUi(
    val cards: List<CardUi> = emptyList(),
    val users: List<UserPerson> = emptyList(),
    val people: List<TitlePerson> = emptyList(),
    val studios: List<UserStudio> = emptyList(),
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false
) {
    val isEmpty: Boolean get() = cards.isEmpty() && users.isEmpty() && people.isEmpty() && studios.isEmpty()
}

// Asks for the results of one kind of a search a page at a time, the next one when the list gets to its end
class SearchListViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application) {
    val kind: SearchKind = SearchKind.of(savedStateHandle[SearchKindArg])
    val words: String = savedStateHandle[SearchWordsArg] ?: ""
    private val repository = SearchRepository(application)
    private val mutableState = MutableStateFlow(SearchListUi())
    val state: StateFlow<SearchListUi> = mutableState.asStateFlow()
    private var page = 0

    // Where the list was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch {
            val next = repository.page(kind, words, page + 1)
            if (next == null) {
                mutableState.update { it.copy(loading = false, failed = true) }
                return@launch
            }
            page++
            mutableState.update { before ->
                before.copy(
                    cards = (before.cards + next.cards).distinctBy { it.anilistId },
                    users = (before.users + next.users).distinctBy { it.id },
                    people = (before.people + next.people).distinctBy { it.url },
                    studios = (before.studios + next.studios).distinctBy { it.ref.id },
                    hasMore = next.hasMore,
                    loading = false
                )
            }
        }
    }
}
