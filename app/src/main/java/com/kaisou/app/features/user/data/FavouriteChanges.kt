package com.kaisou.app.features.user.data

// Android framework
import android.content.Context
// Reactive flows
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
// Project resources
import com.kaisou.app.core.auth.AniListSession

// Tells the page of the user that the favourites of a kind changed, by a heart or by the editing, so it shows them as they are
object FavouriteChanges {
    private val mutableChanged = MutableSharedFlow<FavouriteKind>(extraBufferCapacity = BufferSize)
    val changed: SharedFlow<FavouriteKind> = mutableChanged.asSharedFlow()

    // Goes up with each change, so what was kept of the page of the user for the old favourites is not taken for the new ones
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    // Tells that the favourites of a kind changed, after forgetting what was kept of them on the phone
    suspend fun announce(context: Context, kind: FavouriteKind) {
        AniListSession.viewer?.name?.let { UserRepository(context).forgetFavourites(it, kind) }
        mutableVersion.update { it + 1 }
        mutableChanged.tryEmit(kind)
    }

    // How many changes wait for a page that is slow to take them
    private const val BufferSize = 8
}
