package com.kaisou.app.features.title.ui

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
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.title.data.ReviewSummaries
import com.kaisou.app.features.title.data.TitleRepository
import com.kaisou.app.features.title.data.TitleReview

// What the page of all the reviews shows: the reviews that came, whether there are more, and whether a page is coming
data class ReviewsUi(val reviews: List<TitleReview> = emptyList(), val hasMore: Boolean = true, val loading: Boolean = false, val failed: Boolean = false)

// Asks for the reviews of a title a page at a time, the most useful first as AniList does, the next page when the list gets to its end
class ReviewsViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[TitleIdArg])
    private val repository = TitleRepository(application)
    private val mutableState = MutableStateFlow(ReviewsUi())
    val state: StateFlow<ReviewsUi> = mutableState.asStateFlow()
    private var page = 0

    // Writing the review of the user, which asks for the list again when it is saved
    val writer = ReviewWriter(application, viewModelScope, repository, id) { reload() }

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    override suspend fun reload() {
        if (mutableState.value.loading) return
        val first = repository.reviewsPage(id, 1) ?: return
        page = 1
        mutableState.update { it.copy(reviews = ReviewSummaries.translated(first.reviews), hasMore = first.hasMore, failed = false) }
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch {
            // The first page shows as the phone has it while it is asked
            if (page == 0) repository.reviewsPage(id, 1, copy = true)?.let { copy -> ReviewSummaries.translated(copy.reviews).let { shown -> mutableState.update { it.copy(reviews = shown) } } }
            val next = repository.reviewsPage(id, page + 1)
            val before = mutableState.value
            mutableState.value = if (next == null) {
                before.copy(loading = false, failed = true)
            } else {
                val shown = if (page == 0) emptyList() else before.reviews
                page++
                before.copy(reviews = (shown + next.reviews).distinctBy { it.id }, hasMore = next.hasMore, loading = false)
            }

            // The summaries show as they were written and come in the language of the app a moment after
            if (next != null) {
                val translated = ReviewSummaries.translated(next.reviews).associateBy { it.id }
                mutableState.update { state -> state.copy(reviews = state.reviews.map { translated[it.id] ?: it }) }
            }
        }
    }
}
