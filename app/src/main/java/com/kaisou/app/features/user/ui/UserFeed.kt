package com.kaisou.app.features.user.ui

// Android framework
import android.app.Application
import androidx.annotation.StringRes
// Reactive flows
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
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.features.home.data.ActivityEdit
import com.kaisou.app.features.home.data.ActivityEdits
import com.kaisou.app.features.home.data.ActivityPosted
import com.kaisou.app.features.home.data.ComposerUi
import com.kaisou.app.features.title.data.MarkdownTranslator
import com.kaisou.app.features.title.data.ReviewChange
import com.kaisou.app.features.title.data.ReviewSummaries
import com.kaisou.app.features.title.data.UserComment
import com.kaisou.app.features.title.data.ThreadTitles
import com.kaisou.app.features.title.data.TitleRepository
import com.kaisou.app.features.title.data.TitleThread
import com.kaisou.app.features.user.data.UserMessage
import com.kaisou.app.features.user.data.UserRepository
import com.kaisou.app.features.user.data.UserReview

// The parts of the community of a person, each a block on their page and a whole list of its own
enum class CommunityKind(val path: String, @StringRes val label: Int) {
    Reviews("reviews", R.string.title_section_reviews),
    Threads("threads", R.string.title_section_threads),
    Comments("comments", R.string.title_thread_comments),
    Messages("messages", R.string.user_messages);

    companion object {
        // The part of a route, the reviews when it is not known
        fun of(path: String?): CommunityKind = entries.firstOrNull { it.path == path } ?: Reviews
    }
}

// The reviews a person wrote, a page at a time, with their summaries in the language of the app
fun userReviewsFeed(scope: CoroutineScope, application: Application, person: suspend () -> Int?): Feed<UserReview> {
    val users = UserRepository(application)
    return Feed(
        scope = scope,
        person = person,
        fetch = { id, page, copy -> users.reviews(id, page, copy)?.let { it.reviews to it.hasMore } },
        translate = { found ->
            val done = ReviewSummaries.translated(found.map { it.review }).associateBy { it.id }
            found.map { item -> done[item.review.id]?.let { item.copy(review = it) } ?: item }
        },
        key = { it.review.id }
    )
}

// The threads a person started, a page at a time, with their titles in the language of the app
fun userThreadsFeed(scope: CoroutineScope, application: Application, person: suspend () -> Int?): Feed<TitleThread> {
    val titles = TitleRepository(application)
    return Feed(
        scope = scope,
        person = person,
        fetch = { id, page, copy -> titles.userThreadsPage(id, page, copy)?.let { it.threads to it.hasMore } },
        translate = ThreadTitles::translated,
        key = TitleThread::id
    )
}

// The comments a person wrote in the forum, a page at a time, with the titles of their threads in the language of the app
fun userCommentsFeed(scope: CoroutineScope, application: Application, person: suspend () -> Int?): Feed<UserComment> {
    val titles = TitleRepository(application)
    return Feed(
        scope = scope,
        person = person,
        fetch = { id, page, copy -> titles.userCommentsPage(id, page, copy)?.let { it.comments to it.hasMore } },
        translate = { found ->
            val names = MarkdownTranslator.translateLines(found.map { it.threadTitle }, AppLanguage.translationCode)
            found.mapIndexed { index, item -> item.copy(threadTitle = names[index]) }
        },
        key = { it.comment.id }
    )
}

// The messages a person sent to others, a page at a time
fun userMessagesFeed(scope: CoroutineScope, application: Application, person: suspend () -> Int?): Feed<UserMessage> {
    val users = UserRepository(application)
    return Feed(
        scope = scope,
        person = person,
        fetch = { id, page, copy -> users.messages(id, page, copy)?.let { it.messages to it.hasMore } },
        translate = { it },
        key = UserMessage::id
    )
}

// What the user did to an activity on its own screen, in the list of messages at once: hearts and comments, or gone if deleted
fun Feed<UserMessage>.follow(edit: ActivityEdit) = change { message ->
    when {
        message.id != edit.id -> message
        edit.deleted -> null
        else -> message.copy(
            likeCount = edit.likeCount ?: message.likeCount,
            replyCount = edit.replyCount ?: message.replyCount,
            isLiked = edit.isLiked ?: message.isLiked,
            isSubscribed = edit.isSubscribed ?: message.isSubscribed
        )
    }
}

// A review the user saved or deleted in the list of their reviews: gone when deleted, and the list asked again when saved
fun Feed<UserReview>.follow(change: ReviewChange) {
    if (change.deleted) change { found -> if (found.review.id == change.reviewId) null else found } else refresh()
}

// The island says a message was sent, and the screens that list activities are told to ask for theirs again
fun messageSent(application: Application, recipientId: Int) {
    Toasts.show(message = application.getString(R.string.message_sent), icon = KaisouIcons.Send)
    ActivityEdits.announcePosted(ActivityPosted(recipientId, AniListSession.viewer?.id))
}

// Writing a message to a person: whether the user can, and the screen of writing that opens, sends and closes
class MessageWriter(
    private val scope: CoroutineScope,
    private val users: UserRepository,
    private val person: suspend () -> Int?,
    private val isSelf: () -> Boolean
) {
    private val mutableComposer = MutableStateFlow<ComposerUi?>(null)
    val composer: StateFlow<ComposerUi?> = mutableComposer.asStateFlow()

    // What the screen does when a message was taken: the island says so, and the lists of activities ask for theirs again
    var onSent: (recipientId: Int) -> Unit = {}

    // Whether the user can write on this page, only when they are signed in and it is not their own
    val canWrite: Boolean get() = AniListSession.token != null && !isSelf()

    // Opens the screen to write a message
    fun open() {
        if (canWrite) mutableComposer.value = ComposerUi()
    }

    // Closes the screen to write a message
    fun close() {
        mutableComposer.value = null
    }

    // Sends what the user wrote, closing the screen when AniList takes it and saying so when it does not
    fun send(text: String, isPrivate: Boolean = false) {
        val open = mutableComposer.value ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || open.sending) return
        mutableComposer.value = open.copy(sending = true, failed = false)
        scope.launch {
            val id = person()
            val sent = id != null && users.sendMessage(id, trimmed, isPrivate)
            mutableComposer.update { if (it == null) null else ComposerUi(failed = !sent, sent = sent) }
            if (id != null && sent) onSent(id)
        }
    }
}

// What a list that comes a page at a time shows: what came, whether there are more, whether a page is coming and whether it failed
data class FeedUi<T>(val items: List<T> = emptyList(), val hasMore: Boolean = true, val loading: Boolean = false, val failed: Boolean = false)

// One page of a feed and whether there are more, null when AniList could not be reached
typealias FeedPage<T> = Pair<List<T>, Boolean>

// Asks for a list a page at a time, the first showing as the phone has it while the live one is asked, the next when the end comes
class Feed<T>(
    private val scope: CoroutineScope,
    private val person: suspend () -> Int?,
    private val fetch: suspend (id: Int, page: Int, copy: Boolean) -> FeedPage<T>?,
    private val translate: suspend (List<T>) -> List<T>,
    private val key: (T) -> Any
) {
    private val mutableState = MutableStateFlow(FeedUi<T>())
    val state: StateFlow<FeedUi<T>> = mutableState.asStateFlow()
    private var page = 0

    // Asks for the first page when none came yet, or when asking it failed
    fun ensureLoaded() {
        if (page == 0) loadMore()
    }

    // Asks for the first page again when there is a list to put it over, and for the first time when there is not
    fun refresh() {
        if (page == 0) return ensureLoaded()
        scope.launch { reload() }
    }

    // Changes what is on the screen without asking again, an item that goes out when the change is null
    fun change(transform: (T) -> T?) {
        mutableState.update { state -> state.copy(items = state.items.mapNotNull(transform)) }
    }

    // Asks for the first page again, which takes the place of what is on the screen when it comes
    suspend fun reload() {
        if (mutableState.value.loading || page == 0) return
        val id = person() ?: return
        val first = fetch(id, 1, false) ?: return
        val items = translate(first.first)
        page = 1
        mutableState.update { it.copy(items = items, hasMore = first.second, failed = false) }
    }

    // Asks for the next page when there is one and none is being asked
    fun loadMore() {
        val now = mutableState.value
        if (now.loading || !now.hasMore) return
        mutableState.value = now.copy(loading = true, failed = false)
        scope.launch {
            val id = person()
            if (id == null) {
                mutableState.update { it.copy(loading = false, failed = true) }
                return@launch
            }

            // The first page shows as the phone has it while it is asked
            if (page == 0) fetch(id, 1, true)?.let { copy -> mutableState.update { it.copy(items = copy.first) } }
            val next = fetch(id, page + 1, false)
            val before = mutableState.value
            mutableState.value = if (next == null) {
                before.copy(loading = false, failed = true)
            } else {
                val shown = if (page == 0) emptyList() else before.items
                page++
                before.copy(items = (shown + next.first).distinctBy(key), hasMore = next.second, loading = false)
            }

            // The texts show as they were written and come in the language of the app a moment after
            if (next != null) {
                val done = translate(next.first).associateBy(key)
                mutableState.update { state -> state.copy(items = state.items.map { done[key(it)] ?: it }) }
            }
        }
    }
}
