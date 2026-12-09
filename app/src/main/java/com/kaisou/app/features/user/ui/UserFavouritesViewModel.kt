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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.navigation.UserFavouritesEditArg
import com.kaisou.app.core.navigation.UserFavouritesKindArg
import com.kaisou.app.core.navigation.UserNameArg
import com.kaisou.app.core.rating.MangaAgeRepository
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.user.data.FavouriteChanges
import com.kaisou.app.features.user.data.FavouriteKind
import com.kaisou.app.features.user.data.UserRepository
import com.kaisou.app.features.user.data.UserStudio

// What the page of all the favourites of one kind shows: what came, whether there is more, whether a page is coming and the editing
data class UserFavouritesUi(
    val cards: List<CardUi> = emptyList(),
    val people: List<TitlePerson> = emptyList(),
    val studios: List<UserStudio> = emptyList(),
    val hasMore: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false,
    // Being edited, still bringing the whole list before it can be, with something moved or taken out, and being sent to AniList
    val editing: Boolean = false,
    val preparing: Boolean = false,
    val changed: Boolean = false,
    val saving: Boolean = false
) {
    val isEmpty: Boolean get() = cards.isEmpty() && people.isEmpty() && studios.isEmpty()
}

// What names an item of the list, the same for the grid and for the editing, which find the items by it
internal fun CardUi.favouriteKey(): String = "title-$anilistId"
internal fun TitlePerson.favouriteKey(): String = url
internal fun UserStudio.favouriteKey(): String = "studio-${ref.id}"

// The list with the item of one key put where the item of another key is, null when either is not there or they are the same
private fun <T> List<T>.reordered(key: (T) -> String, from: String, to: String): List<T>? {
    val start = indexOfFirst { key(it) == from }
    val end = indexOfFirst { key(it) == to }
    if (start < 0 || end < 0 || start == end) return null
    return toMutableList().also { it.add(end, it.removeAt(start)) }
}

// Asks for the favourites of one kind of a person a page at a time, the next one when the list gets to its end
class UserFavouritesViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val name: String = checkNotNull(savedStateHandle[UserNameArg])
    val kind: FavouriteKind = FavouriteKind.of(savedStateHandle[UserFavouritesKindArg])
    private val repository = UserRepository(application)
    private val mutableState = MutableStateFlow(UserFavouritesUi())
    val state: StateFlow<UserFavouritesUi> = mutableState.asStateFlow()
    private var page = 0

    // Only the list of the user can be edited, and the pages come one at a time
    val canEdit: Boolean = AniListSession.viewer?.name.equals(name, ignoreCase = true)
    private val pages = Mutex()

    // How the list was before the editing, which it goes back to when the editing is dropped
    private var original: UserFavouritesUi? = null

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
        if (canEdit && savedStateHandle.get<Boolean>(UserFavouritesEditArg) == true) startEditing()
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    override suspend fun reload() {
        if (mutableState.value.loading || mutableState.value.editing) return
        val first = repository.favourites(name, kind, 1) ?: return
        page = 1
        mutableState.update { it.copy(cards = first.cards, people = first.people, studios = first.studios, hasMore = first.hasMore, failed = false) }
    }

    // Opens the editing, which needs the whole list, so every page is brought first and the editing starts when they are all there
    fun startEditing() {
        if (!canEdit || mutableState.value.editing) return
        mutableState.update { it.copy(editing = true, preparing = true, changed = false) }
        viewModelScope.launch {
            while (mutableState.value.hasMore && !mutableState.value.failed) fetchNext()
            if (mutableState.value.failed) {
                mutableState.update { it.copy(editing = false, preparing = false, failed = false) }
                Toasts.show(getApplication<Application>().getString(R.string.favourites_edit_failed), isError = true)
                return@launch
            }
            original = mutableState.value
            mutableState.update { it.copy(preparing = false) }
        }
    }

    // Puts the item that was held where the one it was dropped on is, in the whole list, so what the filter hides keeps its place
    fun move(from: String, to: String) {
        mutableState.update { state ->
            state.cards.reordered({ it.favouriteKey() }, from, to)?.let { return@update state.copy(cards = it, changed = true) }
            state.people.reordered({ it.favouriteKey() }, from, to)?.let { return@update state.copy(people = it, changed = true) }
            state.studios.reordered({ it.favouriteKey() }, from, to)?.let { return@update state.copy(studios = it, changed = true) }
            state
        }
    }

    // Takes an item out of the list, which is only sent to AniList when the editing is confirmed
    fun remove(key: String) {
        mutableState.update { state ->
            state.copy(
                cards = state.cards.filterNot { it.favouriteKey() == key },
                people = state.people.filterNot { it.favouriteKey() == key },
                studios = state.studios.filterNot { it.favouriteKey() == key },
                changed = true
            )
        }
    }

    // Leaves the editing with what was moved and taken out thrown away
    fun cancelEditing() {
        if (mutableState.value.saving) return
        val before = original
        mutableState.update { state ->
            if (before == null) state.copy(editing = false, preparing = false, changed = false)
            else state.copy(cards = before.cards, people = before.people, studios = before.studios, editing = false, preparing = false, changed = false)
        }
    }

    // Confirms the editing: what was taken out and the new order go to AniList in one question, and it ends when AniList takes them
    fun finishEditing() {
        val now = mutableState.value
        val before = original
        if (now.saving || now.preparing) return
        if (!now.changed || before == null) {
            mutableState.update { it.copy(editing = false, changed = false) }
            return
        }
        mutableState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val kept = idsOf(now)
            val first = idsOf(before)
            val removed = first?.filterNot { it in kept.orEmpty() }.orEmpty()

            // The order is only sent when the ones that stayed are not in the order they were in
            val order = kept?.takeIf { it != first?.filter { id -> id in it } }
            val saved = kept != null && first != null && ((removed.isEmpty() && order == null) || repository.saveFavourites(kind, removed, order))
            val application = getApplication<Application>()
            if (!saved) {
                mutableState.update { it.copy(saving = false) }
                Toasts.show(application.getString(R.string.favourites_save_failed), isError = true)
                return@launch
            }

            // What was kept of the page of the user and of this list is old now, and the page is told to show the new one
            FavouriteChanges.announce(application, kind)
            original = null
            mutableState.update { it.copy(editing = false, saving = false, changed = false) }
            Toasts.show(application.getString(R.string.favourites_saved))
        }
    }

    // The numbers of AniList of the items on the list, in the order they are in, null when one of them has no page to take it from
    private fun idsOf(state: UserFavouritesUi): List<Int>? = when (kind) {
        FavouriteKind.Anime, FavouriteKind.Manga -> state.cards.map { it.anilistId }
        FavouriteKind.Characters, FavouriteKind.Staff -> state.people.map { it.ref?.id }.let { ids -> if (null in ids) null else ids.filterNotNull() }
        FavouriteKind.Studios -> state.studios.map { it.ref.id }
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        viewModelScope.launch { fetchNext() }
    }

    // Brings the next page, one at a time, and nothing when the list is already whole
    private suspend fun fetchNext() = pages.withLock {
        if (!mutableState.value.hasMore) {
            mutableState.update { it.copy(loading = false) }
            return@withLock
        }
        mutableState.update { it.copy(loading = true, failed = false) }
        run {
            // The first page shows as the phone has it while it is asked
            if (page == 0) repository.favourites(name, kind, 1, copy = true)?.let { copy -> mutableState.update { it.copy(cards = copy.cards, people = copy.people, studios = copy.studios) } }
            val next = repository.favourites(name, kind, page + 1)
            val before = mutableState.value
            mutableState.value = if (next == null) {
                before.copy(loading = false, failed = true)
            } else {
                val shown = if (page == 0) UserFavouritesUi() else before
                page++

                // The manga of the page are said all at once, so their ages come in one question and the cards find them ready
                next.cards.filter { it.rating.manga }.map { it.rating.anilistId }.takeIf { it.isNotEmpty() }?.let(MangaAgeRepository::prefetch)
                before.copy(
                    cards = (shown.cards + next.cards).distinctBy { it.anilistId },
                    people = (shown.people + next.people).distinctBy { it.url },
                    studios = (shown.studios + next.studios).distinctBy { it.ref.id },
                    hasMore = next.hasMore,
                    loading = false
                )
            }
        }
    }
}
