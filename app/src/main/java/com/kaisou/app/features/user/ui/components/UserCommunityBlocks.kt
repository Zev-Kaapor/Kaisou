package com.kaisou.app.features.user.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
// Project resources
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.SpoilerText
import com.kaisou.app.features.title.data.TitleThread
import com.kaisou.app.features.title.data.UserComment
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.BlockTitle
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.ReviewCard
import com.kaisou.app.features.title.ui.components.RoundImage
import com.kaisou.app.features.title.ui.components.SeeAllArrow
import com.kaisou.app.features.title.ui.components.ThreadRow
import com.kaisou.app.features.title.ui.components.relativeTime
import com.kaisou.app.features.user.data.UserReview
import com.kaisou.app.features.user.ui.CommunityKind
import com.kaisou.app.features.user.ui.FeedUi
import com.kaisou.app.features.user.ui.UserDimens

// The community of a person: the latest reviews, threads and comments they wrote, each block with an arrow to all
fun LazyListScope.userCommunityItems(
    listState: LazyListState,
    reviews: FeedUi<UserReview>,
    threads: FeedUi<TitleThread>,
    comments: FeedUi<UserComment>,
    allows: (Boolean) -> Boolean,
    onOpenReview: (Int) -> Unit,
    onOpenThread: (Int) -> Unit,
    onOpenAll: (CommunityKind) -> Unit,
    onRetry: () -> Unit
) {
    val shown = reviews.items.filter { allows(it.card.rating.adult) }.take(UserDimens.CommunityPreview)
    communityTitle(CommunityKind.Reviews, onOpenAll)
    items(shown, key = { found -> "community-review-${found.review.id}" }) { found -> CommunityReview(found, onOpenReview) }
    previewEnd("reviews", reviews, shown.isEmpty(), UserDimens.ReviewSkeleton, onRetry)

    communityTitle(CommunityKind.Threads, onOpenAll)
    items(threads.items.take(UserDimens.CommunityPreview), key = { thread -> "community-thread-${thread.id}" }) { thread ->
        CommunityThread(thread, onOpenThread)
    }
    previewEnd("threads", threads, threads.items.isEmpty(), UserDimens.ThreadSkeleton, onRetry)

    communityTitle(CommunityKind.Comments, onOpenAll)
    items(comments.items.take(UserDimens.CommunityPreview), key = { found -> "community-comment-${found.comment.id}" }) { found ->
        CommunityComment(found, onOpenThread)
    }
    previewEnd("comments", comments, comments.items.isEmpty(), UserDimens.CommentSkeleton, onRetry)

    // With nothing in all the blocks, the face says so under them
    if (reviews.isSettled() && threads.isSettled() && comments.isSettled()) item(key = "community-empty") { EmptyRest(listState, "community-empty", KaisouTheme.dimens.spaceLarge) }
}

// Whether the list came and has nothing in it
private fun FeedUi<*>.isSettled(): Boolean = items.isEmpty() && !loading && !hasMore && !failed

// The name of a block of the community with the arrow that opens all of it
private fun LazyListScope.communityTitle(kind: CommunityKind, onOpenAll: (CommunityKind) -> Unit) {
    item(key = "community-${kind.path}-title") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = KaisouTheme.dimens.screenPadding).padding(top = TitleDimens.BlockTop),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BlockTitle(text = stringResource(kind.label), modifier = Modifier.weight(1f))
            SeeAllArrow { onOpenAll(kind) }
        }
    }
}

// What stands under the name of a block with no cards: the placeholders while it comes or the error, and nothing when it is empty
private fun LazyListScope.previewEnd(name: String, state: FeedUi<*>, empty: Boolean, height: Dp, onRetry: () -> Unit) {
    if (!empty) return
    when {
        state.failed -> item(key = "community-$name-error") { DetailsError(onRetry = onRetry) }
        state.loading || state.hasMore -> item(key = "community-$name-more") { FeedSkeleton(KaisouTheme.dimens.spaceSmall, height) }
    }
}

// A review of the person in the card of the reviews of a title, with the cover and the name of the title where the author would be
@Composable
internal fun CommunityReview(found: UserReview, onOpenReview: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens

    Box(modifier = Modifier.padding(horizontal = dimens.screenPadding)) {
        ReviewCard(
            review = found.review.copy(author = found.card.title, avatar = found.card.imageUrl),
            onClick = { onOpenReview(found.review.id) },
            modifier = Modifier.padding(top = dimens.spaceSmall),
            nameLines = 2
        )
    }
}

// A thread in the card of the forum of a title, with the same sides as the other cards
@Composable
internal fun CommunityThread(thread: TitleThread, onOpenThread: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens

    Box(modifier = Modifier.padding(horizontal = dimens.screenPadding)) {
        ThreadRow(thread = thread, onClick = { onOpenThread(thread.id) }, modifier = Modifier.padding(top = dimens.spaceSmall))
    }
}

// A comment in a card like the one of a review: the picture of the person and the thread, how it starts, and the day and the hearts
@Composable
internal fun CommunityComment(found: UserComment, onOpenThread: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens
    val comment = found.comment

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .padding(top = dimens.spaceSmall)
            .clip(MaterialTheme.shapes.medium)
            .background(KaisouTheme.colors.elevated)
            .clickable(role = Role.Button) { onOpenThread(found.threadId) }
            .padding(dimens.spaceMedium),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), verticalAlignment = Alignment.CenterVertically) {
            RoundImage(url = comment.avatar, size = TitleDimens.ReviewAvatar)
            Text(
                text = found.threadTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        SpoilerText(
            text = comment.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            linkColor = MaterialTheme.colorScheme.primary,
            headingSize = MaterialTheme.typography.bodySmall.fontSize,
            maxLines = TitleDimens.ReviewLines
        )
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = relativeTime(comment.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = KaisouIcons.Heart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TitleDimens.ThreadCountIcon)
                )
                Text(text = comment.likes.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// Placeholders of the cards while a page of reviews, threads or comments is asked
@Composable
internal fun FeedSkeleton(top: Dp, height: Dp) {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = top)) {
        repeat(UserDimens.ReviewSkeletonRows) { index ->
            if (index > 0) Spacer(modifier = Modifier.height(dimens.spaceSmall))
            Box(modifier = Modifier.fillMaxWidth().height(height).skeleton(MaterialTheme.shapes.medium))
        }
    }
}
