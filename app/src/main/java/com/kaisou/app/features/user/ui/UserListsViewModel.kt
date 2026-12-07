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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.navigation.UserNameArg
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.user.data.UserListSection
import com.kaisou.app.features.user.data.UserListStore

// The lists of anime and of manga of a person, as the section of the lists shows them, each as it was asked
data class UserListsUi(val anime: Load<List<UserListSection>> = Load.Idle, val manga: Load<List<UserListSection>> = Load.Idle)

// Asks for the lists of a person the first time the section is shown, the anime and the manga in one question
class UserListsViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    val name: String = checkNotNull(savedStateHandle[UserNameArg])
    private val mutableState = MutableStateFlow(UserListsUi())
    val state: StateFlow<UserListsUi> = mutableState.asStateFlow()

    init {
        // The choice about adult content changes which titles are on the lists, so the ones that were asked for are asked again
        viewModelScope.launch {
            AdultContent.mode.drop(1).collect {
                val now = mutableState.value
                if (now.anime is Load.Done) load(manga = false)
                if (now.manga is Load.Done) load(manga = true)
            }
        }
    }

    // Asks for the lists that were not asked yet, or that failed the last time
    fun ensureLoaded() {
        val now = mutableState.value
        if (now.anime is Load.Idle || now.anime is Load.Failed) load(manga = false)
        if (now.manga is Load.Idle || now.manga is Load.Failed) load(manga = true)
    }

    // Asks again for the lists that are on the screen, which stay until the new ones come
    override suspend fun reload() {
        val now = mutableState.value
        UserListStore.pulled(name)
        if (now.anime is Load.Done) UserListStore.lists(getApplication(), name, false)?.let { found -> mutableState.update { it.copy(anime = Load.Done(found)) } }
        if (now.manga is Load.Done) UserListStore.lists(getApplication(), name, true)?.let { found -> mutableState.update { it.copy(manga = Load.Done(found)) } }
    }

    // Puts the lists of one kind on the page
    private fun put(manga: Boolean, lists: Load<List<UserListSection>>) = mutableState.update { if (manga) it.copy(manga = lists) else it.copy(anime = lists) }

    // Asks for the lists of one kind
    private fun load(manga: Boolean) {
        if (name.isBlank()) return
        mutableState.update { if (manga) it.copy(manga = Load.Loading) else it.copy(anime = Load.Loading) }
        viewModelScope.launch {
            // The lists show as the phone has them while they are asked
            val copy = UserListStore.kept(getApplication(), name, manga)
            if (copy != null) put(manga, Load.Done(copy))
            val found = UserListStore.lists(getApplication(), name, manga)
            if (found != null) put(manga, Load.Done(found)) else if (copy == null) put(manga, Load.Failed)
        }
    }
}
