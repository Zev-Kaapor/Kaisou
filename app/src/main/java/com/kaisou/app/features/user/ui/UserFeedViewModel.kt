package com.kaisou.app.features.user.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.UserFeedIdArg
import com.kaisou.app.core.navigation.UserFeedKindArg
import com.kaisou.app.features.home.data.ActivityEdits
import com.kaisou.app.features.title.data.ReviewChanges
import com.kaisou.app.features.user.data.UserRepository

// The whole list of the reviews or of the threads of a person, a page at a time
class UserFeedViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[UserFeedIdArg])
    val kind: CommunityKind = CommunityKind.of(savedStateHandle[UserFeedKindArg])
    private val person: suspend () -> Int? = { id }

    // Only the part that was opened is asked for
    val reviews = userReviewsFeed(viewModelScope, application, person)
    val threads = userThreadsFeed(viewModelScope, application, person)
    val comments = userCommentsFeed(viewModelScope, application, person)
    val messages = userMessagesFeed(viewModelScope, application, person)

    // The heart and the bell of the messages
    val buttons = MessageButtons(application, viewModelScope, messages)

    // Writing a message to the person, in the part of the messages
    val writer = MessageWriter(viewModelScope, UserRepository(application), person) { AniListSession.viewer?.id == id }

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        // A message that was sent shows in the list of messages when AniList has it
        writer.onSent = { recipient -> messageSent(getApplication(), recipient) }
        viewModelScope.launch { ActivityEdits.posted.collect { posted -> if (kind == CommunityKind.Messages && id == posted.senderId) messages.refresh() } }

        // What the user does to an activity on its own screen shows in the messages at once
        viewModelScope.launch { ActivityEdits.edits.collect { edit -> messages.follow(edit) } }

        // A review the user saved or deleted shows in their own list of reviews at once
        viewModelScope.launch { ReviewChanges.changed.collect { change -> if (id == AniListSession.viewer?.id) reviews.follow(change) } }
        loadMore()
    }

    // Asks for the next page of the part that is open
    fun loadMore() = when (kind) {
        CommunityKind.Reviews -> reviews.loadMore()
        CommunityKind.Threads -> threads.loadMore()
        CommunityKind.Comments -> comments.loadMore()
        CommunityKind.Messages -> messages.loadMore()
    }

    // Asks again for the part that is open, which stays until the new comes
    override suspend fun reload() = when (kind) {
        CommunityKind.Reviews -> reviews.reload()
        CommunityKind.Threads -> threads.reload()
        CommunityKind.Comments -> comments.reload()
        CommunityKind.Messages -> messages.reload()
    }
}
