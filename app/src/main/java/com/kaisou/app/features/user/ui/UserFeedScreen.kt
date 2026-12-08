package com.kaisou.app.features.user.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
// View model
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.NewButton
import com.kaisou.app.core.designsystem.components.rememberNewButtonState
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.EditorTexts
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.home.ui.components.StatusEditor
import com.kaisou.app.features.settings.data.rememberAdultFilter
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.ui.components.ActivityActions
import com.kaisou.app.features.user.ui.components.CommunityComment
import com.kaisou.app.features.user.ui.components.CommunityMessage
import com.kaisou.app.features.user.ui.components.CommunityThread
import com.kaisou.app.features.user.ui.components.EmptyScreen
import com.kaisou.app.features.user.ui.components.CommunityReview
import com.kaisou.app.features.user.ui.components.FeedSkeleton

// Every review or every thread of a person, each in its card, a page at a time as the end comes
@Composable
fun UserFeedScreen(
    onBack: () -> Unit,
    onOpenReview: (Int) -> Unit,
    onOpenThread: (Int) -> Unit,
    onOpenActivity: (Int) -> Unit,
    onOpenUser: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserFeedViewModel = viewModel()
) {
    val dimens = KaisouTheme.dimens
    val messageActions = remember(viewModel) {
        ActivityActions(isOwn = false, onLike = viewModel.buttons::toggleLike, onFollow = viewModel.buttons::toggleFollow, onOpenReplies = onOpenActivity, onDelete = {})
    }
    val allows = rememberAdultFilter()
    val reviews by viewModel.reviews.state.collectAsState()
    val threads by viewModel.threads.state.collectAsState()
    val comments by viewModel.comments.state.collectAsState()
    val messages by viewModel.messages.state.collectAsState()
    val messageComposer by viewModel.writer.composer.collectAsState()
    val kind = viewModel.kind
    val listState = rememberLazyListState(viewModel.scroll.index, viewModel.scroll.offset)
    val newButton = rememberNewButtonState(listState)
    val canMessage = kind == CommunityKind.Messages && viewModel.writer.canWrite
    val shownReviews = reviews.items.filter { allows(it.card.rating.adult) }
    val state: FeedUi<*> = when (kind) {
        CommunityKind.Reviews -> reviews
        CommunityKind.Threads -> threads
        CommunityKind.Comments -> comments
        CommunityKind.Messages -> messages
    }
    val count = if (kind == CommunityKind.Reviews) shownReviews.size else state.items.size

    // The position is kept by the view model, so it is the same when the phone is turned
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.scroll.index = index
            viewModel.scroll.offset = offset
        }
    }

    // The next page is asked for when the last cards are on the screen
    LaunchedEffect(listState, count) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= count - LoadAhead) viewModel.loadMore()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall), verticalAlignment = Alignment.CenterVertically) {
                HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
                Text(
                    text = stringResource(viewModel.kind.label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = dimens.spaceSmall)
                )
            }
            val height = when (kind) {
                CommunityKind.Reviews -> UserDimens.ReviewSkeleton
                CommunityKind.Threads -> UserDimens.ThreadSkeleton
                CommunityKind.Comments -> UserDimens.CommentSkeleton
                CommunityKind.Messages -> UserDimens.MessageSkeleton
            }
            when {
                state.failed && count == 0 -> DetailsError(onRetry = viewModel::loadMore)
                count == 0 && state.hasMore -> FeedSkeleton(dimens.spaceSmall, height)
                count == 0 -> EmptyScreen(onClear = null)
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().scrollIndicator(listState),
                    contentPadding = PaddingValues(bottom = dimens.spaceMedium + if (canMessage) ComponentDimens.NewButtonHeight + ComponentDimens.NewButtonBottom else 0.dp)
                ) {
                    when (kind) {
                        CommunityKind.Reviews ->
                            items(shownReviews, key = { found -> "feed-review-${found.review.id}" }) { found -> CommunityReview(found, onOpenReview) }
                        CommunityKind.Threads ->
                            items(threads.items, key = { thread -> "feed-thread-${thread.id}" }) { thread -> CommunityThread(thread, onOpenThread) }
                        CommunityKind.Comments ->
                            items(comments.items, key = { found -> "feed-comment-${found.comment.id}" }) { found -> CommunityComment(found, onOpenThread) }
                        CommunityKind.Messages ->
                            items(messages.items, key = { found -> "feed-message-${found.id}" }) { found -> CommunityMessage(found, onOpenActivity, onOpenUser, messageActions) }
                    }
                    when {
                        state.failed -> item(key = "feed-error") { DetailsError(onRetry = viewModel::loadMore) }
                        state.loading || state.hasMore -> item(key = "feed-more") { FeedSkeleton(dimens.spaceSmall, height) }
                    }
                }
            }
        }

        // The screen of writing a message to the person, over the list
        messageComposer?.let { composer ->
            StatusEditor(composer = composer, texts = EditorTexts.Message, onPost = viewModel.writer::send, onClose = viewModel.writer::close, onPostPrivate = { viewModel.writer.send(it, isPrivate = true) })
        }

        // The button to send a message, which stays in the part of the messages and loses its words as the list goes down
        if (canMessage) {
            NewButton(
                text = stringResource(R.string.user_message_write),
                wide = newButton.wide,
                onClick = viewModel.writer::open,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = ComponentDimens.NewButtonEnd, bottom = ComponentDimens.NewButtonBottom)
            )
        }
    }
}

// How many cards before the end the next page is asked
private const val LoadAhead = 4
