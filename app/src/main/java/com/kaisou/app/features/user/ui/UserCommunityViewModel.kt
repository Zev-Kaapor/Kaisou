package com.kaisou.app.features.user.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Project resources
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.navigation.UserNameArg
import com.kaisou.app.features.home.data.ActivityEdits
import com.kaisou.app.features.title.data.ReviewChanges
import com.kaisou.app.features.user.data.UserRepository
import kotlinx.coroutines.launch

// The first reviews and threads of a person for the blocks of their page, asked as the section is opened
class UserCommunityViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val name: String = checkNotNull(savedStateHandle[UserNameArg])
    private val users = UserRepository(application)

    // The number of the person, which the page of the profile already holds
    private val person: suspend () -> Int? = { users.user(name)?.id }

    val reviews = userReviewsFeed(viewModelScope, application, person)
    val threads = userThreadsFeed(viewModelScope, application, person)
    val comments = userCommentsFeed(viewModelScope, application, person)
    val messages = userMessagesFeed(viewModelScope, application, person)

    // The heart and the bell of the messages
    val buttons = MessageButtons(application, viewModelScope, messages)

    // Writing a message to the person
    val writer = MessageWriter(viewModelScope, users, person) { name.equals(AniListSession.viewer?.name, ignoreCase = true) }

    init {
        // A message that was sent shows in the list of messages when AniList has it
        writer.onSent = { recipient -> messageSent(getApplication(), recipient) }
        viewModelScope.launch { ActivityEdits.posted.collect { posted -> if (person() == posted.senderId) messages.refresh() } }

        // What the user does to an activity on its own screen shows in the messages at once
        viewModelScope.launch { ActivityEdits.edits.collect { edit -> messages.follow(edit) } }

        // A review the user saved or deleted shows in their own list of reviews at once
        viewModelScope.launch { ReviewChanges.changed.collect { change -> if (person() == AniListSession.viewer?.id) reviews.follow(change) } }
    }

    // Asks for the first page of each when it was not asked yet
    fun ensureLoaded() {
        reviews.ensureLoaded()
        threads.ensureLoaded()
        comments.ensureLoaded()
        messages.ensureLoaded()
    }

    // Asks again for what was asked, which stays until the new comes
    override suspend fun reload() {
        reviews.reload()
        threads.reload()
        comments.reload()
        messages.reload()
    }
}
