package com.kaisou.app.features.user.ui

// Android framework
import android.app.Application
// Coroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.features.home.data.ActivityEdit
import com.kaisou.app.features.home.data.ActivityEdits
import com.kaisou.app.features.home.data.HomeRepository
import com.kaisou.app.features.user.data.UserMessage

// What the heart and the bell of a message do: they change at once and go back if AniList does not take them, and every screen follows
class MessageButtons(
    private val application: Application,
    private val scope: CoroutineScope,
    private val messages: Feed<UserMessage>,
    private val home: HomeRepository = HomeRepository(application)
) {
    // The hearts that are going to AniList, so a second touch does not go before the first is answered
    private val liking = mutableSetOf<Int>()

    // The heart changes at once and the count AniList says is put in when it answers
    fun toggleLike(messageId: Int) {
        val before = messages.state.value.items.firstOrNull { it.id == messageId } ?: return
        if (!liking.add(messageId)) return
        ActivityEdits.publish(ActivityEdit(messageId, likeCount = (before.likeCount + if (before.isLiked) -1 else 1).coerceAtLeast(0), isLiked = !before.isLiked))
        scope.launch {
            val result = home.toggleLike(messageId)
            if (result == null) {
                ActivityEdits.publish(ActivityEdit(messageId, likeCount = before.likeCount, isLiked = before.isLiked))
                Toasts.show(application.getString(R.string.like_failed), isError = true)
            } else {
                ActivityEdits.publish(ActivityEdit(messageId, likeCount = result.likeCount, isLiked = result.isLiked))
                Toasts.show(
                    message = application.getString(if (result.isLiked) R.string.activity_liked else R.string.like_removed),
                    icon = if (result.isLiked) KaisouIcons.HeartFilled else KaisouIcons.Heart
                )
            }
            liking.remove(messageId)
        }
    }

    // The bell follows the message or stops following it, and the island says what happened
    fun toggleFollow(messageId: Int) {
        val before = messages.state.value.items.firstOrNull { it.id == messageId } ?: return
        ActivityEdits.publish(ActivityEdit(messageId, isSubscribed = !before.isSubscribed))
        scope.launch {
            val now = home.toggleSubscription(messageId, !before.isSubscribed)
            if (now == null) {
                ActivityEdits.publish(ActivityEdit(messageId, isSubscribed = before.isSubscribed))
                Toasts.show(application.getString(R.string.activity_follow_failed), isError = true)
            } else {
                ActivityEdits.publish(ActivityEdit(messageId, isSubscribed = now))
                Toasts.show(
                    message = application.getString(if (now) R.string.activity_followed else R.string.activity_unfollowed),
                    icon = if (now) KaisouIcons.BellRinging else KaisouIcons.Bell
                )
            }
        }
    }
}
