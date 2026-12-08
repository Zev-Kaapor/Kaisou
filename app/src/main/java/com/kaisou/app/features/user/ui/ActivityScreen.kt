package com.kaisou.app.features.user.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.designsystem.components.ConfirmDialog
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.core.navigation.LocalOpenUser
import com.kaisou.app.features.home.data.ReplyUi
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.home.ui.components.ReplyComposer
import com.kaisou.app.features.home.ui.components.ReplyMenu
import com.kaisou.app.features.home.ui.components.ReplyRow
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.ui.components.ActivityActions
import com.kaisou.app.features.user.ui.components.UserActivitySkeleton
import com.kaisou.app.features.user.ui.components.UserActivityCard

// One activity with all its words and its comments under it, the field to comment at the bottom
@Composable
fun ActivityScreen(onBack: () -> Unit, onOpenTitle: (Int) -> Unit, modifier: Modifier = Modifier, viewModel: UserActivityViewModel = viewModel()) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val openUser = LocalOpenUser.current
    val item = state.items.firstOrNull()
    var toDelete by remember { mutableStateOf<Int?>(null) }
    var replyMenu by remember { mutableStateOf<ReplyUi?>(null) }
    var replyToDelete by remember { mutableStateOf<ReplyUi?>(null) }
    val ownUserId = AniListSession.viewer?.id
    val isOwn = item != null && item.authorId == ownUserId
    val actions = remember(viewModel, isOwn) {
        ActivityActions(
            isOwn = isOwn,
            onLike = viewModel::toggleLike,
            onFollow = viewModel::toggleFollow,
            onOpenReplies = {},
            onDelete = { toDelete = it }
        )
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .imePadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
                Text(
                    text = stringResource(R.string.activity_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = dimens.spaceSmall)
                )
            }

            // The activity, then its comments, with a placeholder or the failure while they are not there
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().scrollIndicator(listState),
                contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.spaceSmall),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
            ) {
                when {
                    item != null -> item(key = "activity") { UserActivityCard(item, onOpenTitle, actions = actions, expanded = true) }
                    state.failed -> item(key = "error") { DetailsError(onRetry = viewModel::retrySingle) }
                    else -> item(key = "loading") { UserActivitySkeleton(cards = 1) }
                }
                val replies = state.replies
                if (replies != null) {
                    items(replies.items, key = { it.id }) { reply ->
                        ReplyRow(
                            reply = reply,
                            onLike = { viewModel.toggleReplyLike(reply.id) },
                            onMenu = { replyMenu = reply },
                            onProfile = { openUser(reply.userName) }
                        )
                    }
                    if (replies.items.isEmpty() && !replies.loading) item(key = "empty") {
                        Text(
                            text = stringResource(R.string.story_replies_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(dimens.screenPadding)
                        )
                    }
                }
            }

            // The field to comment, only when the comments are there to be answered
            state.replies?.let { replies ->
                ReplyComposer(
                    replies = replies,
                    onSend = viewModel::sendReply,
                    onCancelEdit = viewModel::cancelEditingReply,
                    modifier = Modifier.padding(horizontal = dimens.screenPadding)
                )
            }
        }

        replyMenu?.let { reply ->
            ReplyMenu(
                reply = reply,
                activityId = state.replies?.activityId ?: 0,
                isOwn = reply.userId == ownUserId,
                onEdit = { viewModel.startEditingReply(reply.id) },
                onDelete = { replyToDelete = reply },
                onDismiss = { replyMenu = null }
            )
        }
        replyToDelete?.let { reply ->
            ConfirmDialog(
                title = stringResource(R.string.reply_delete_title),
                text = stringResource(R.string.reply_delete_text),
                confirmLabel = stringResource(R.string.story_delete_confirm),
                cancelLabel = stringResource(R.string.action_cancel),
                onConfirm = {
                    replyToDelete = null
                    viewModel.deleteReply(reply.id)
                },
                onDismiss = { replyToDelete = null }
            )
        }
        toDelete?.let { id ->
            ConfirmDialog(
                title = stringResource(R.string.story_delete_title),
                text = stringResource(R.string.story_delete_text),
                confirmLabel = stringResource(R.string.story_delete_confirm),
                cancelLabel = stringResource(R.string.action_cancel),
                onConfirm = {
                    toDelete = null
                    viewModel.deleteActivity(id)
                    onBack()
                },
                onDismiss = { toDelete = null }
            )
        }
    }
}
