package com.kaisou.app.features.user.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
// View model and images
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.ui.components.EmptyScreen

// The people a person follows or is followed by, each with their picture, name and how the user and they follow each other
@Composable
fun UserPeopleScreen(onBack: () -> Unit, onOpenUser: (String) -> Unit, modifier: Modifier = Modifier, viewModel: UserPeopleViewModel = viewModel()) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState(viewModel.scroll.index, viewModel.scroll.offset)

    // The position is kept by the view model, so it is the same when the phone is turned
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.scroll.index = index
            viewModel.scroll.offset = offset
        }
    }

    // The next page is asked for when the last rows are on the screen
    LaunchedEffect(listState, state.people.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= state.people.size - LoadAhead) viewModel.loadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall), verticalAlignment = Alignment.CenterVertically) {
            HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
            Text(
                text = stringResource(viewModel.kind.title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = dimens.spaceSmall)
            )
        }
        when {
            state.failed && state.people.isEmpty() -> DetailsError(onRetry = viewModel::loadMore)
            state.people.isEmpty() && state.hasMore -> PeopleSkeleton(SkeletonRows, Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium))
            state.people.isEmpty() -> EmptyScreen(onClear = null)
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollIndicator(listState),
                contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
            ) {
                items(state.people, key = { it.id }) { person -> PersonRow(person, onClick = { onOpenUser(person.name) }) }
                when {
                    state.failed -> item(key = "error") { DetailsError(onRetry = viewModel::loadMore) }
                    state.loading || state.hasMore -> item(key = "loading-more") { PeopleSkeleton(SkeletonMore) }
                }
            }
        }
    }
}

// A person as a card with their picture, name and, when it is so, that they follow the user or that both follow each other
@Composable
internal fun PersonRow(person: UserPerson, onClick: () -> Unit) {
    val dimens = KaisouTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(KaisouTheme.colors.elevated)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(UserDimens.PersonAvatar).clip(CircleShape).background(KaisouTheme.colors.skeleton)) {
            person.avatar?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = person.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (person.followsYou) {
                Text(
                    text = stringResource(if (person.followed) R.string.user_follow_each_other else R.string.user_follows_you),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(imageVector = KaisouIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// The placeholder of the cards of the people: the picture, the name and the arrow, in the same places and sizes as the real ones
@Composable
internal fun PeopleSkeleton(rows: Int, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = modifier.fillMaxWidth()) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (index == 0) 0.dp else dimens.spaceSmall)
                    .clip(MaterialTheme.shapes.medium)
                    .background(KaisouTheme.colors.elevated)
                    .padding(dimens.spaceSmall),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(UserDimens.PersonAvatar).skeleton(CircleShape))
                Box(modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.fillMaxWidth(UserDimens.SkeletonName).height(ComponentDimens.SkeletonLineHeight).skeleton())
                }
                Box(modifier = Modifier.size(UserDimens.PersonArrow).skeleton())
            }
        }
    }
}

// How many rows before the end the next page is asked, and how many placeholders stand in for the first page and the next
private const val LoadAhead = 4
private const val SkeletonRows = 8
private const val SkeletonMore = 2
