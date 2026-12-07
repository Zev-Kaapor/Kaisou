package com.kaisou.app.features.user.ui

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
import com.kaisou.app.core.navigation.UserPeopleIdArg
import com.kaisou.app.core.navigation.UserPeopleKindArg
import com.kaisou.app.features.user.data.PeopleKind
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.data.UserRepository

// What the list of people shows: the ones that came, whether there are more, and whether a page is being asked or failed
data class UserPeopleUi(val people: List<UserPerson> = emptyList(), val hasMore: Boolean = true, val loading: Boolean = false, val failed: Boolean = false)

// The people a person follows or is followed by, a page at a time
class UserPeopleViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[UserPeopleIdArg])
    val kind: PeopleKind = PeopleKind.of(savedStateHandle[UserPeopleKindArg])
    private val repository = UserRepository(application)
    private val mutableState = MutableStateFlow(UserPeopleUi())
    val state: StateFlow<UserPeopleUi> = mutableState.asStateFlow()
    private var page = 0

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    override suspend fun reload() {
        if (mutableState.value.loading) return
        val first = repository.people(id, kind, 1) ?: return
        page = 1
        mutableState.update { it.copy(people = first.people, hasMore = first.hasMore, failed = false) }
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch {
            // The first page shows as the phone has it while it is asked
            if (page == 0) repository.people(id, kind, 1, copy = true)?.let { copy -> mutableState.update { it.copy(people = copy.people) } }
            val next = repository.people(id, kind, page + 1)
            mutableState.update {
                if (next == null) {
                    it.copy(loading = false, failed = true)
                } else {
                    val shown = if (page == 0) emptyList() else it.people
                    page++
                    it.copy(people = (shown + next.people).distinctBy { person -> person.id }, hasMore = next.hasMore, loading = false)
                }
            }
        }
    }
}
