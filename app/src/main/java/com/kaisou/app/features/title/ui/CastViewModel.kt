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
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.CastKindArg
import com.kaisou.app.core.navigation.CastStaff
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.title.data.TitleRepository

// What the page of all the characters or staff shows: the people that came, whether there are more, and whether a page is coming
data class CastUi(val people: List<TitlePerson> = emptyList(), val hasMore: Boolean = true, val loading: Boolean = false, val failed: Boolean = false)

// Asks for the characters or the staff of a title a page at a time, the next one when the list gets to its end
class CastViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[TitleIdArg])
    val staff: Boolean = savedStateHandle.get<String>(CastKindArg) == CastStaff
    private val repository = TitleRepository(application)
    private val mutableState = MutableStateFlow(CastUi())
    val state: StateFlow<CastUi> = mutableState.asStateFlow()
    private var page = 0

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    override suspend fun reload() {
        if (mutableState.value.loading) return
        val first = repository.castPage(id, staff, 1) ?: return
        page = 1
        mutableState.value = mutableState.value.copy(people = first.people, hasMore = first.hasMore, failed = false)
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch {
            // The first page shows as the phone has it while it is asked
            if (page == 0) repository.castPage(id, staff, 1, copy = true)?.let { copy -> mutableState.value = mutableState.value.copy(people = copy.people) }
            val next = repository.castPage(id, staff, page + 1)
            val before = mutableState.value
            mutableState.value = if (next == null) {
                before.copy(loading = false, failed = true)
            } else {
                val shown = if (page == 0) emptyList() else before.people
                page++
                before.copy(people = (shown + next.people).distinctBy { it.url }, hasMore = next.hasMore, loading = false)
            }
        }
    }
}
