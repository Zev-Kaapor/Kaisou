package com.kaisou.app.features.user.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.navigation.UserNameArg
import com.kaisou.app.features.user.data.UserRepository

// The first reviews and threads of a person for the blocks of their page, asked as the section is opened
class UserCommunityViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val name: String = checkNotNull(savedStateHandle[UserNameArg])
    private val users = UserRepository(application)

    // The number of the person, which the page of the profile already holds
    private val person: suspend () -> Int? = { users.user(name)?.id }

    val reviews = userReviewsFeed(viewModelScope, application, person)
    val threads = userThreadsFeed(viewModelScope, application, person)
    val comments = userCommentsFeed(viewModelScope, application, person)

    // Asks for the first page of each when it was not asked yet
    fun ensureLoaded() {
        reviews.ensureLoaded()
        threads.ensureLoaded()
        comments.ensureLoaded()
    }

    // Asks again for what was asked, which stays until the new comes
    override suspend fun reload() {
        reviews.reload()
        threads.reload()
        comments.reload()
    }
}
