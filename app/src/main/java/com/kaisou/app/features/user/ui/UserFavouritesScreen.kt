package com.kaisou.app.features.user.ui

// Back handling and Compose layouts and foundations
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.settings.data.rememberAdultFilter
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.ui.CastCard
import com.kaisou.app.features.title.ui.components.CardsGridSkeleton
import com.kaisou.app.features.title.ui.components.CastRowsSkeleton
import com.kaisou.app.features.title.ui.components.PostersRowSkeleton
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.SimpleCard
import com.kaisou.app.features.user.data.FavouriteKind

// All the favourites of one kind a page at a time: posters in a grid, characters and staff in cast cards, studios in lines
@Composable
fun UserFavouritesScreen(
    onBack: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserFavouritesViewModel = viewModel()
) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState(viewModel.scroll.index, viewModel.scroll.offset)
    val titles = viewModel.kind == FavouriteKind.Anime || viewModel.kind == FavouriteKind.Manga
    val studios = viewModel.kind == FavouriteKind.Studios
    val allows = rememberAdultFilter()
    val cards = state.cards.filter { allows(it.rating.adult) }
    val count = state.cards.size + state.people.size + state.studios.size

    // The editing moves the cards by holding them, only once the whole list is here, and the way back drops what was changed
    val editing = state.editing && !state.preparing && !state.saving
    val reorder = rememberGridReorder(gridState, draggable = { it !in FixedItems }, onMove = viewModel::move)
    GridAutoScroll(gridState, reorder)
    BackHandler(enabled = state.editing, onBack = viewModel::cancelEditing)

    // The position is kept by the view model, so it is the same when the phone is turned
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.scroll.index = index
            viewModel.scroll.offset = offset
        }
    }

    // The next page is asked for when the last rows are on the screen
    LaunchedEffect(gridState, count) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= gridState.layoutInfo.totalItemsCount - LoadAhead) viewModel.loadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
            Text(
                text = stringResource(viewModel.kind.title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(horizontal = dimens.spaceSmall)
            )

            // The pencil that starts the editing of the list of the user, which becomes the check that confirms it in the same place
            if (viewModel.canEdit && !state.isEmpty) {
                if (!state.editing) {
                    HeaderAction(icon = KaisouIcons.Edit, contentDescription = stringResource(R.string.cd_edit_favourites), onClick = viewModel::startEditing)
                } else if (!state.preparing) {
                    HeaderAction(icon = KaisouIcons.Check, contentDescription = stringResource(R.string.cd_confirm_favourites), onClick = viewModel::finishEditing)
                }
            }
        }
        when {
            state.failed && state.isEmpty -> DetailsError(onRetry = viewModel::loadMore)
            state.isEmpty && state.hasMore -> when {
                titles -> CardsGridSkeleton(grouped = false)
                studios -> StudioRowsSkeleton(SkeletonRows, Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium))
                else -> CastRowsSkeleton(SkeletonRows)
            }
            else -> LazyVerticalGrid(
                state = gridState,
                columns = if (titles) GridCells.Adaptive(HomeDimens.PosterWidth + dimens.spaceSmall) else GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize().scrollIndicator(gridState).reorderGestures(reorder, editing),
                contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                verticalArrangement = Arrangement.spacedBy(if (titles) dimens.spaceMedium else dimens.spaceSmall)
            ) {
                if (cards.isEmpty() && state.people.isEmpty() && state.studios.isEmpty() && !state.hasMore) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(R.string.profile_media_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(dimens.screenPadding)
                        )
                    }
                }
                items(cards, key = { it.favouriteKey() }) { card ->
                    val key = card.favouriteKey()
                    Box(modifier = Modifier.fillMaxWidth().then(if (reorder.key == key) Modifier.heldCard(reorder, key) else Modifier.animateItem()), contentAlignment = Alignment.TopCenter) {
                        Box {
                            SimpleCard(card = card, onClick = { if (!state.editing) onOpenTitle(card.anilistId) })
                            if (editing) RemoveMark(onClick = { viewModel.remove(key) }, modifier = Modifier.align(Alignment.TopEnd).padding(UserDimens.FavouriteRemoveInset))
                        }
                    }
                }
                items(state.people, key = { it.favouriteKey() }) { person ->
                    val key = person.favouriteKey()
                    Box(modifier = Modifier.fillMaxWidth().then(if (reorder.key == key) Modifier.heldCard(reorder, key) else Modifier.animateItem())) {
                        CastCard(person) { if (!state.editing) onOpenProfile(it) }
                        if (editing) RemoveMark(onClick = { viewModel.remove(key) }, modifier = Modifier.align(Alignment.TopEnd).padding(UserDimens.FavouriteRemoveInset))
                    }
                }
                items(state.studios, key = { it.favouriteKey() }) { studio ->
                    val key = studio.favouriteKey()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (reorder.key == key) Modifier.heldCard(reorder, key) else Modifier.animateItem())
                            .clip(MaterialTheme.shapes.medium)
                            .background(KaisouTheme.colors.elevated)
                            .clickable(role = Role.Button) { if (!state.editing) onOpenProfile(studio.ref) }
                            .padding(dimens.spaceMedium),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = studio.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        // The square takes the place of the arrow with the same room, so the line is as tall while editing
                        if (editing) {
                            Box(modifier = Modifier.size(UserDimens.FavouriteStudioSlot), contentAlignment = Alignment.Center) {
                                RemoveMark(onClick = { viewModel.remove(key) }, modifier = Modifier.requiredSize(UserDimens.FavouriteRemove))
                            }
                        } else {
                            Icon(imageVector = KaisouIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                when {
                    state.failed -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) { DetailsError(onRetry = viewModel::loadMore) }
                    state.loading || state.hasMore -> item(key = "loading-more", span = { GridItemSpan(maxLineSpan) }) {
                        // What waits at the end looks like the kind: posters, flat lines for the studios, cards for the people
                        when {
                            titles -> PostersRowSkeleton()
                            studios -> StudioRowsSkeleton(SkeletonMore)
                            else -> CastRowsSkeleton(SkeletonMore)
                        }
                    }
                }
            }
        }
    }
}

// The small rounded square at the corner of a card that takes it out of the favourites while they are edited
@Composable
private fun RemoveMark(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(UserDimens.FavouriteRemove)
            .clip(MaterialTheme.shapes.small)
            .background(KaisouTheme.colors.veil.copy(alpha = UserDimens.FavouriteRemoveAlpha))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = KaisouIcons.Close,
            contentDescription = stringResource(R.string.cd_remove_favourite),
            tint = KaisouTheme.colors.onMedia,
            modifier = Modifier.size(UserDimens.FavouriteRemoveIcon)
        )
    }
}

// The placeholder of the studios: flat lines as tall as the real ones, the name at the start and the round arrow at the end
@Composable
internal fun StudioRowsSkeleton(rows: Int, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            repeat(rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(KaisouTheme.colors.elevated)
                        .padding(dimens.spaceMedium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.fillMaxWidth(HomeDimens.SkeletonTitleFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                    Spacer(modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.size(UserDimens.FavouriteStudioSlot).skeleton(CircleShape))
                }
            }
        }
    }
}

// The items of the grid that are not favourites, which cannot be held
private val FixedItems = setOf("empty", "error", "loading-more")

// How many rows before the end the next page is asked, and how many placeholders stand in for the first page and the next
private const val LoadAhead = 4
private const val SkeletonRows = 8
private const val SkeletonMore = 2
