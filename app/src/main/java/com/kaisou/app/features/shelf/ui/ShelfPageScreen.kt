package com.kaisou.app.features.shelf.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
// Material 3 components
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
import androidx.compose.ui.res.stringResource
// View model
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.data.CardShape
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.CardTextSkeleton
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.home.ui.components.TitleCard
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.SimpleCard
import com.kaisou.app.features.user.ui.components.EmptyScreen

// All of a shelf: its cards in a grid that holds as many as fit, a page at a time when AniList has more, with the name of the shelf over it
@Composable
fun ShelfPageScreen(onBack: () -> Unit, onOpenTitle: (Int) -> Unit, modifier: Modifier = Modifier, viewModel: ShelfPageViewModel = viewModel()) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState(viewModel.scroll.index, viewModel.scroll.offset)
    val wide = state.shape == CardShape.Wide
    val coming = state.loading || state.hasMore

    // The position is kept by the view model, so it is the same when the phone is turned
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.scroll.index = index
            viewModel.scroll.offset = offset
        }
    }

    // The next page is asked for when the last rows are on the screen, and again after a page that added nothing new while there is more
    LaunchedEffect(gridState, state.cards.size, state.loading) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= gridState.layoutInfo.totalItemsCount - ShelfDimens.LoadAhead) viewModel.loadMore()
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
            viewModel.titleRes?.let { title ->
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = dimens.spaceSmall)
                )
            }
        }
        when {
            state.failed && state.cards.isEmpty() -> DetailsError(onRetry = viewModel::loadMore)
            state.cards.isEmpty() && !coming -> EmptyScreen(onClear = null)
            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive((if (wide) ShelfDimens.WideMin else HomeDimens.PosterWidth) + dimens.spaceSmall),
                modifier = Modifier.fillMaxSize().scrollIndicator(gridState),
                contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
            ) {
                items(state.cards, key = { it.anilistId }) { card ->
                    if (wide) {
                        // A wide card takes the whole width of its column, so the columns fill the screen
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            TitleCard(card, maxWidth, HomeDimens.WideRatio, showWide = false, onClick = { onOpenTitle(card.anilistId) })
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { SimpleCard(card = card, onClick = { onOpenTitle(card.anilistId) }) }
                    }
                }

                // What is coming stands in the grid as cards, the same as the ones that will take their place, and not as a row apart
                when {
                    state.failed -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) { DetailsError(onRetry = viewModel::loadMore) }
                    coming -> {
                        // The keys of the first page are not those of the next, so the list does not follow them to the end when the cards come
                        val first = state.cards.isEmpty()
                        items(if (first) ShelfDimens.SkeletonFirst else ShelfDimens.SkeletonMore, key = { (if (first) FirstKey else MoreKey) + it }) { CardSkeleton(wide) }
                    }
                }
            }
        }
    }
}

// What the keys of the placeholders of the first page and of the next ones start with
private const val FirstKey = "first-"
private const val MoreKey = "more-"

// The place of a card that is still coming, the cover and the lines under it, in the size of the real one
@Composable
private fun CardSkeleton(wide: Boolean) {
    SkeletonHost(modifier = Modifier.fillMaxWidth()) {
        if (wide) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(HomeDimens.WideRatio).skeleton(MaterialTheme.shapes.medium))
                CardTextSkeleton()
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(modifier = Modifier.width(HomeDimens.PosterWidth)) {
                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(HomeDimens.PosterRatio).skeleton(MaterialTheme.shapes.medium))
                    CardTextSkeleton()
                }
            }
        }
    }
}
