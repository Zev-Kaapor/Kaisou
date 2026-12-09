package com.kaisou.app.features.search.ui

// Android framework and lifecycle
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
// Coroutines
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.features.search.data.SearchHistory
import com.kaisou.app.features.search.data.SearchKind
import com.kaisou.app.features.search.data.SearchPage
import com.kaisou.app.features.search.data.SearchRepository

// What one kind has in the search: whether it is being asked, what came, and whether it failed
data class SearchSection(val page: SearchPage? = null, val loading: Boolean = false, val failed: Boolean = false)

// What the search shows: the words of the last search and what each kind has, which is asked only when its block comes on the screen
data class SearchUi(val asked: String = "", val sections: Map<SearchKind, SearchSection> = emptyMap()) {
    val started: Boolean get() = asked.isNotEmpty()

    // True when every kind was asked and none found anything
    val allEmpty: Boolean get() = SearchKind.entries.all { sections[it]?.page?.isEmpty == true }
}

// The search: the words in the field, which stay while the user opens a result and comes back, and the kinds asked one at a time
class SearchViewModel(application: Application) : AndroidViewModel(application), Reloadable {
    private val repository = SearchRepository(application)

    // The words in the field, which are only asked when the user sends them
    var words by mutableStateOf("")
    private val mutableState = MutableStateFlow(SearchUi())
    val state: StateFlow<SearchUi> = mutableState.asStateFlow()

    // Starts a search with the words in the field and nothing else: each kind asks for itself when it is on the screen, one point each
    fun submit() {
        val text = words.trim()
        if (text.isEmpty()) return
        SearchHistory.add(text)
        mutableState.value = SearchUi(asked = text)
    }

    // Searches the words of the history, which are put in the field too
    fun searchFor(text: String) {
        words = text
        submit()
    }

    // Asks for a kind when it was not asked, is not being asked and did not fail, so a block that fails does not ask again by itself
    fun ensure(kind: SearchKind) {
        val now = mutableState.value
        val section = now.sections[kind]
        if (!now.started || section?.page != null || section?.loading == true || section?.failed == true) return
        val asked = now.asked
        update(asked, kind) { SearchSection(loading = true) }
        viewModelScope.launch {
            val page = repository.section(kind, asked)
            update(asked, kind) { SearchSection(page = page, failed = page == null) }
        }
    }

    // Asks again for the kinds on the screen, which keep what they show until the answer comes, a copy that is still young answering with no ask
    override suspend fun reload() {
        val now = mutableState.value
        if (!now.started) return
        val asked = now.asked
        coroutineScope {
            now.sections.filterValues { it.page != null }.keys.map { kind ->
                async {
                    repository.section(kind, asked)?.let { page -> update(asked, kind) { SearchSection(page = page) } }
                }
            }.awaitAll()
        }
    }

    // Asks again for a kind that failed
    fun retry(kind: SearchKind) {
        val asked = mutableState.value.asked
        update(asked, kind) { SearchSection() }
        ensure(kind)
    }

    // Empties the field and forgets what was found, back to the start
    fun clear() {
        words = ""
        mutableState.value = SearchUi()
    }

    // Changes what a kind has, only while the search it was asked for is still the one on the screen
    private fun update(asked: String, kind: SearchKind, change: (SearchSection) -> SearchSection) {
        mutableState.update { state ->
            if (state.asked != asked) state else state.copy(sections = state.sections + (kind to change(state.sections[kind] ?: SearchSection())))
        }
    }
}
