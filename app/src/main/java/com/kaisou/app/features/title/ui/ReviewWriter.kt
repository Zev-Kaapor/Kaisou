package com.kaisou.app.features.title.ui

// Android framework
import android.app.Application
// Reactive flows and coroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.features.home.data.ComposerUi
import com.kaisou.app.features.title.data.MyReview
import com.kaisou.app.features.title.data.ReviewChange
import com.kaisou.app.features.title.data.ReviewChanges
import com.kaisou.app.features.title.data.ReviewDraft
import com.kaisou.app.features.title.data.TitleRepository

// The review the user has of the title, known once AniList was asked, null when there is none
data class MyReviewUi(val asked: Boolean = false, val review: MyReview? = null)

// Writing the review of a title: the one the user has, and the screen that opens, sends and closes, then the page asks again
class ReviewWriter(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: TitleRepository,
    private val mediaId: Int,
    private val onSaved: suspend () -> Unit
) {
    private val mutableMine = MutableStateFlow(MyReviewUi())
    val mine: StateFlow<MyReviewUi> = mutableMine.asStateFlow()
    private val mutableComposer = MutableStateFlow<ComposerUi?>(null)
    val composer: StateFlow<ComposerUi?> = mutableComposer.asStateFlow()

    // Whether the user can write a review, only when they are signed in
    val canWrite: Boolean get() = AniListSession.token != null

    // Whether the review of the user is being asked, so a second touch does not ask it again
    private var asking = false

    // Opens the screen to write the review, asking first for the one the user has when it is not known, which a touch pays for
    fun open() {
        val user = AniListSession.viewer?.id ?: return
        if (!canWrite || asking) return
        if (mutableMine.value.asked) {
            mutableComposer.value = ComposerUi()
            return
        }
        asking = true
        scope.launch {
            val review = repository.myReview(mediaId, user)
            mutableMine.value = MyReviewUi(asked = true, review = review)
            mutableComposer.value = ComposerUi()
            asking = false
        }
    }

    // Closes the screen to write the review
    fun close() {
        mutableComposer.value = null
    }

    // Sends the review, closing the screen when AniList takes it and saying so when it does not
    fun save(draft: ReviewDraft) {
        val open = mutableComposer.value ?: return
        if (open.sending) return
        mutableComposer.value = open.copy(sending = true, failed = false)
        scope.launch {
            val saved = repository.saveReview(mediaId, mutableMine.value.review?.id, draft)
            mutableComposer.update { if (it == null) null else ComposerUi(failed = saved == null, sent = saved != null) }
            if (saved == null) return@launch
            mutableMine.value = MyReviewUi(asked = true, review = MyReview(saved, draft.summary, draft.body, draft.score, draft.isPrivate))
            Toasts.show(message = application.getString(R.string.review_saved), icon = KaisouIcons.Check)
            ReviewChanges.announce(ReviewChange(saved, deleted = false))
            onSaved()
        }
    }

    // Deletes the review of the user, closing the screen of writing when AniList takes it and saying so when it does not
    fun delete() {
        val review = mutableMine.value.review ?: return
        val open = mutableComposer.value ?: return
        if (open.sending) return
        mutableComposer.value = open.copy(sending = true, failed = false)
        scope.launch {
            if (!repository.deleteReview(review.id)) {
                mutableComposer.update { it?.copy(sending = false) }
                Toasts.show(message = application.getString(R.string.review_delete_failed), isError = true)
                return@launch
            }
            mutableMine.value = MyReviewUi(asked = true)
            mutableComposer.value = null
            Toasts.show(message = application.getString(R.string.review_deleted), icon = KaisouIcons.Trash)
            ReviewChanges.announce(ReviewChange(review.id, deleted = true))
            onSaved()
        }
    }
}
