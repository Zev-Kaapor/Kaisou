package com.kaisou.app.features.home.data

// Reactive flows
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// What the user did to an activity: the numbers and marks it has now, null for what did not change, so every screen follows
data class ActivityEdit(
    val id: Int,
    val replyCount: Int? = null,
    val likeCount: Int? = null,
    val isLiked: Boolean? = null,
    val isSubscribed: Boolean? = null,
    val deleted: Boolean = false
)

// A message the user sent: the person who got it, so their page shows it, and who sent it, so their list of messages does
data class ActivityPosted(val recipientId: Int, val senderId: Int?)

// Tells the screens that hold an activity what changed on another one, so the page of a person is not left behind
object ActivityEdits {
    private val mutableEdits = MutableSharedFlow<ActivityEdit>(extraBufferCapacity = BufferSize)
    val edits: SharedFlow<ActivityEdit> = mutableEdits.asSharedFlow()

    // Tells that an activity changed
    fun publish(edit: ActivityEdit) {
        mutableEdits.tryEmit(edit)
    }

    // Tells that the user posted something new, which no screen has yet, so the ones that list activities ask for theirs again
    private val mutablePosted = MutableSharedFlow<ActivityPosted>(extraBufferCapacity = 1)
    val posted: SharedFlow<ActivityPosted> = mutablePosted.asSharedFlow()

    // Tells that something new was posted
    fun announcePosted(posted: ActivityPosted) {
        mutablePosted.tryEmit(posted)
    }

    // How many changes wait for a screen that is slow to take them
    private const val BufferSize = 32
}
