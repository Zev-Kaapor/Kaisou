package com.kaisou.app.features.user.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.UserFeedIdArg
import com.kaisou.app.core.navigation.UserFeedKindArg

// The whole list of the reviews or of the threads of a person, a page at a time
class UserFeedViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[UserFeedIdArg])
    val kind: CommunityKind = CommunityKind.of(savedStateHandle[UserFeedKindArg])
    private val person: suspend () -> Int? = { id }

    // Only the part that was opened is asked for
    val reviews = userReviewsFeed(viewModelScope, application, person)
    val threads = userThreadsFeed(viewModelScope, application, person)
    val comments = userCommentsFeed(viewModelScope, application, person)

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        loadMore()
    }

    // Asks for the next page of the part that is open
    fun loadMore() = when (kind) {
        CommunityKind.Reviews -> reviews.loadMore()
        CommunityKind.Threads -> threads.loadMore()
        CommunityKind.Comments -> comments.loadMore()
    }

    // Asks again for the part that is open, which stays until the new comes
    override suspend fun reload() = when (kind) {
        CommunityKind.Reviews -> reviews.reload()
        CommunityKind.Threads -> threads.reload()
        CommunityKind.Comments -> comments.reload()
    }
}
