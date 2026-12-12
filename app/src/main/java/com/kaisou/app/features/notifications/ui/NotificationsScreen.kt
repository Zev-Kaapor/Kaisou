package com.kaisou.app.features.notifications.ui

// Animation
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
// Images, view model and coroutines
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
// Java math
import kotlin.math.abs
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.browser.InAppBrowser
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouMotion
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.core.navigation.NavSections
import com.kaisou.app.core.navigation.NavSectionsHost
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.notifications.data.NotificationCount
import com.kaisou.app.features.notifications.data.NotificationKind
import com.kaisou.app.features.notifications.data.NotificationUi
import com.kaisou.app.features.notifications.data.sentenceArgs
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.settings.data.rememberAdultFilter
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.EnterScope
import com.kaisou.app.features.title.ui.components.RoundImage
import com.kaisou.app.features.title.ui.components.relativeTime
import com.kaisou.app.features.user.ui.UserDimens
import com.kaisou.app.features.user.ui.components.ActivityLine
import com.kaisou.app.features.user.ui.components.EmptyScreen

// The notifications of the user in sections shown by the bar of the app, each in its card, a swipe going to the next section
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenActivity: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = viewModel()
) {
    val dimens = KaisouTheme.dimens
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val unread by NotificationCount.unread.collectAsState()
    val allows = rememberAdultFilter()
    val tab = state.tab
    val feed = state.feed
    val items = feed.items.filter { allows(it.adult) }
    val hasNew = (unread ?: state.unreadAtOpen) > 0

    // How far the cards of the section that was just opened have come in, from nothing to all, and how far to the side they start
    var enter by remember { mutableFloatStateOf(1f) }
    var enterShift by remember { mutableFloatStateOf(0f) }

    // The sections go to the bar of the app while the screen is there, and are taken from it when the screen goes
    val barOwner = remember { Any() }
    DisposableEffect(barOwner) { onDispose { NavSectionsHost.clear(barOwner) } }
    val tabLabels = NotificationTab.entries.map { stringResource(it.label) }

    // Each notification leads to where it happened: the activity, the title, the person, and the forum on the site
    val open: (NotificationUi) -> Unit = { item ->
        when {
            item.activityId != null -> onOpenActivity(item.activityId)
            item.threadId != null -> InAppBrowser.open(context, forumAddress(item))
            item.mediaId != null -> onOpenTitle(item.mediaId)
            item.person != null -> onOpenProfile(item.person)
            item.userName != null -> onOpenUser(item.userName)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        val shiftPx = with(density) { maxWidth.toPx() } * TitleDimens.SectionShift

        // Opens a section: its cards slide in from the side it is on, and its first page is asked when it has none
        val openTab: (Int) -> Unit = { index ->
            if (index != tab.ordinal) {
                enterShift = if (index > tab.ordinal) shiftPx else -shiftPx
                enter = 0f
                viewModel.openTab(NotificationTab.entries[index])
                scope.launch { animate(0f, 1f, animationSpec = tween(KaisouMotion.ExpandMillis)) { value, _ -> enter = value } }
            }
        }

        // The section that is open is read here, in the composition, so the bar follows it when it changes
        SideEffect { NavSectionsHost.show(barOwner, NavSections(tabLabels, NotificationTab.entries.map { it.icon }, tab.ordinal), openTab) }

        // A swipe to the side opens the section next to this one
        val swipe by rememberUpdatedState { to: Int -> openTab((tab.ordinal + to).coerceIn(0, NotificationTab.entries.lastIndex)) }
        val swipeDistance = with(density) { UserDimens.SwipeDistance.toPx() }
        val swipes = Modifier.pointerInput(Unit) {
            var moved = 0f
            detectHorizontalDragGestures(
                onDragStart = { moved = 0f },
                onDragEnd = { if (abs(moved) > swipeDistance) swipe(if (moved < 0) 1 else -1) }
            ) { _, amount -> moved += amount }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall), verticalAlignment = Alignment.CenterVertically) {
                HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
                Text(
                    text = stringResource(R.string.notif_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f).padding(horizontal = dimens.spaceSmall)
                )

                // The check that tells AniList everything was seen, only while there is something new
                if (hasNew && !state.readAll) {
                    HeaderAction(icon = KaisouIcons.Check, contentDescription = stringResource(R.string.cd_mark_all_read), onClick = viewModel::markAllRead)
                }
            }

            // Each section has its own list, which starts at the top when the section changes
            Box(modifier = Modifier.weight(1f).fillMaxWidth().then(swipes)) {
                key(tab) {
                    when {
                        feed.failed && items.isEmpty() -> DetailsError(onRetry = viewModel::loadMore)
                        items.isEmpty() && feed.hasMore -> NotificationSkeleton(NotificationDimens.SkeletonRows, Modifier.padding(top = dimens.spaceSmall))
                        items.isEmpty() -> EmptyScreen(onClear = null)
                        else -> NotificationList(
                            items = items,
                            loading = feed.loading || feed.hasMore,
                            failed = feed.failed,
                            isNew = state::isNew,
                            enter = { enter },
                            enterShift = { enterShift },
                            onOpen = open,
                            onMore = viewModel::loadMore
                        )
                    }
                }
            }
        }
    }
}

// The cards of one section, the next page asked as the last ones come on the screen
@Composable
private fun NotificationList(
    items: List<NotificationUi>,
    loading: Boolean,
    failed: Boolean,
    isNew: (NotificationUi) -> Boolean,
    enter: () -> Float,
    enterShift: () -> Float,
    onOpen: (NotificationUi) -> Unit,
    onMore: () -> Unit
) {
    val dimens = KaisouTheme.dimens
    val listState = rememberLazyListState()

    LaunchedEffect(listState, items.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= items.size - NotificationDimens.LoadAhead) onMore()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().scrollIndicator(listState),
        contentPadding = PaddingValues(top = dimens.spaceSmall, bottom = dimens.spaceMedium)
    ) {
        with(EnterScope(this, enter, enterShift)) {
            items(items, key = { "notification-${it.id}" }) { item -> NotificationCard(item, isNew(item), onClick = { onOpen(item) }) }
        }
        when {
            failed -> item(key = "notification-error") { DetailsError(onRetry = onMore) }
            loading -> item(key = "notification-more") { NotificationSkeleton(NotificationDimens.SkeletonMoreRows) }
        }
    }
}

// A notification in its card: the picture of who or what it is about, the sentence, how long ago and a dot while it is new
@Composable
private fun NotificationCard(item: NotificationUi, isNew: Boolean, onClick: () -> Unit) {
    val dimens = KaisouTheme.dimens
    val sentence = stringResource(item.kind.text, *item.sentenceArgs())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .padding(bottom = dimens.spaceSmall)
            .clip(MaterialTheme.shapes.medium)
            .background(KaisouTheme.colors.elevated)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(dimens.spaceMedium),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The dot of what is new sits on the top corner of the picture, so it takes no room from the sentence
        Box {
            when {
                item.avatar != null -> Box {
                    RoundImage(url = item.avatar, size = NotificationDimens.Avatar)

                    // The seal on the picture says what the person did, so the sections need no filter of their own
                    item.kind.badge()?.let { badge ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = NotificationDimens.BadgeOffset, y = NotificationDimens.BadgeOffset)
                                .size(NotificationDimens.Badge)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(imageVector = badge, contentDescription = null, tint = KaisouTheme.colors.onAccentFill, modifier = Modifier.size(NotificationDimens.BadgeIcon))
                        }
                    }
                }
                item.cover != null -> AsyncImage(
                    model = item.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(NotificationDimens.CoverWidth)
                        .aspectRatio(NotificationDimens.CoverRatio)
                        .clip(MaterialTheme.shapes.small)
                        .background(KaisouTheme.colors.skeleton)
                )
                else -> Box(modifier = Modifier.size(NotificationDimens.Avatar).clip(CircleShape).background(KaisouTheme.colors.skeleton))
            }
            if (isNew) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = NotificationDimens.DotOffset, y = -NotificationDimens.DotOffset)
                        .size(NotificationDimens.Dot)
                        .border(NotificationDimens.DotRing, KaisouTheme.colors.elevated, CircleShape)
                        .padding(NotificationDimens.DotRing)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
            // Two tones as in the activities: the title in the accent and the words around it in white
            ActivityLine(text = sentence, title = item.title.orEmpty(), maxLines = NotificationDimens.SentenceLines)
            item.status?.let { status ->
                Text(text = statusLabel(status), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            item.detail?.let { detail ->
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = NotificationDimens.DetailLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(text = relativeTime(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// The icon that tells what a person did, null for the kinds that show the cover of a title instead of a person
private fun NotificationKind.badge(): ImageVector? = when (this) {
    NotificationKind.ActivityLike, NotificationKind.ActivityReplyLike, NotificationKind.ThreadLike, NotificationKind.ThreadCommentLike -> KaisouIcons.HeartFilled
    NotificationKind.ActivityReply, NotificationKind.ActivityReplySubscribed, NotificationKind.ThreadCommentReply, NotificationKind.ThreadSubscribed -> KaisouIcons.Reply
    NotificationKind.ActivityMessage, NotificationKind.ActivityMention, NotificationKind.ThreadCommentMention -> KaisouIcons.Comment
    NotificationKind.Following -> KaisouIcons.PersonFilled
    else -> null
}

// How a submission stands in words of the app, and as AniList wrote it, made readable, for a state this version does not know
@Composable
private fun statusLabel(status: String): String = when (status) {
    "PENDING" -> stringResource(R.string.notif_status_pending)
    "ACCEPTED" -> stringResource(R.string.notif_status_accepted)
    "PARTIALLY_ACCEPTED" -> stringResource(R.string.notif_status_partial)
    "REJECTED" -> stringResource(R.string.notif_status_rejected)
    else -> status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

// The address on the site of the thread of a notification, at the comment when it speaks of one
private fun forumAddress(item: NotificationUi): String =
    "$ForumThread${item.threadId}" + (item.commentId?.let { "$ForumComment$it" } ?: "")

// Where the forum is on the site, since the app has no screen for it yet
private const val ForumThread = "https://anilist.co/forum/thread/"
private const val ForumComment = "/comment/"
