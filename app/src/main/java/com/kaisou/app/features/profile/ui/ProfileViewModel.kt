package com.kaisou.app.features.profile.ui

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
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.navigation.ProfileKindArg
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.profile.data.ProfileRepository
import com.kaisou.app.features.profile.data.ProfileUi
import com.kaisou.app.features.user.data.FavouriteChanges
import com.kaisou.app.features.user.data.FavouriteKind
import com.kaisou.app.features.title.data.Load

// Loads the page of a character, a person of the staff or a studio when it is opened, and turns its favourite on and off
class ProfileViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val ref = ProfileRef(ProfileKind.of(savedStateHandle[ProfileKindArg]), checkNotNull(savedStateHandle[TitleIdArg]))
    private val repository = ProfileRepository(application)
    private val mutableState = MutableStateFlow<Load<ProfileUi>>(Load.Loading)
    val state: StateFlow<Load<ProfileUi>> = mutableState.asStateFlow()

    // What the voices say of themselves, by their ids, asked when the page of all the voices opens
    private val mutableAbouts = MutableStateFlow<Map<Int, String>>(emptyMap())
    val abouts: StateFlow<Map<Int, String>> = mutableAbouts.asStateFlow()
    private var askedAbouts = false

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()
    private var turningFavourite = false

    // Whether the page on the screen is still the copy of the phone, whose heart is not touched
    private var showingCopy = false

    init {
        load()
    }

    // Asks for the page again, keeping the one on the screen until the new one comes
    override suspend fun reload() {
        if (mutableState.value !is Load.Done) return load()
        repository.profile(ref)?.let {
            showingCopy = false
            mutableState.value = Load.Done(it)
        }
    }

    // Asks for the page
    fun load() {
        mutableState.value = Load.Loading
        viewModelScope.launch {
            // The copy of the phone shows while the page is asked
            val copy = repository.profile(ref, copy = true)
            showingCopy = copy != null
            if (copy != null) mutableState.value = Load.Done(copy)
            val profile = repository.profile(ref)
            if (profile != null) {
                showingCopy = false
                mutableState.value = Load.Done(profile)
            } else if (copy == null) {
                mutableState.value = Load.Failed
            }
        }
    }

    // Asks, once, what the voices of the page say of themselves
    fun loadAbouts(ids: List<Int>) {
        if (askedAbouts || ids.isEmpty()) return
        askedAbouts = true
        viewModelScope.launch { mutableAbouts.value = repository.aboutOf(ids) }
    }

    // The heart changes at once and goes back if AniList does not take it. The island says what happened
    fun toggleFavourite() {
        val before = (mutableState.value as? Load.Done)?.value ?: return
        if (turningFavourite) return
        if (showingCopy) return Toasts.show(getApplication<Application>().getString(R.string.title_favourite_failed), isError = true)
        turningFavourite = true
        setFavourite(!before.isFavourite)
        viewModelScope.launch {
            val application = getApplication<Application>()
            if (repository.toggleFavourite(ref)) {
                Toasts.show(application.getString(if (before.isFavourite) R.string.title_favourite_removed else R.string.title_favourite_added))

                // The page of the user shows the change when it is opened, with no other ask
                FavouriteChanges.announce(
                    application,
                    when (ref.kind) {
                        ProfileKind.Character -> FavouriteKind.Characters
                        ProfileKind.Staff -> FavouriteKind.Staff
                        ProfileKind.Studio -> FavouriteKind.Studios
                    }
                )
            } else {
                setFavourite(before.isFavourite)
                Toasts.show(application.getString(R.string.title_favourite_failed), isError = true)
            }
            turningFavourite = false
        }
    }

    // Sets whether the page is a favourite
    private fun setFavourite(value: Boolean) {
        mutableState.update { state -> if (state is Load.Done) Load.Done(state.value.copy(isFavourite = value)) else state }
    }
}
