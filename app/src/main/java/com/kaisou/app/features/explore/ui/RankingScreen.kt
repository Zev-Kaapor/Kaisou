package com.kaisou.app.features.explore.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.snapshotFlow
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
// View model
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.title.ui.components.DetailsError

// The whole ranking by score, a page at a time with no end, as the page of the top of AniList is
@Composable
fun RankingScreen(onBack: () -> Unit, onOpenTitle: (Int) -> Unit, modifier: Modifier = Modifier, viewModel: RankingViewModel = viewModel()) {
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
    LaunchedEffect(listState, state.titles.size, state.loading) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= listState.layoutInfo.totalItemsCount - LoadAhead) viewModel.loadMore()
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
                text = stringResource(viewModel.kind.titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = dimens.spaceSmall)
            )
        }
        when {
            state.failed && state.titles.isEmpty() -> DetailsError(onRetry = viewModel::loadMore)
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollIndicator(listState),
                contentPadding = PaddingValues(vertical = dimens.spaceMedium),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
            ) {
                items(state.titles, key = { it.anilistId }) { title -> RankedRow(title, onClick = { onOpenTitle(title.anilistId) }) }
                when {
                    state.failed -> item(key = "error") { DetailsError(onRetry = viewModel::loadMore) }
                    state.loading || state.hasMore -> {
                        // The keys of the first page are not those of the next, so the list does not follow them to the end when the rows come
                        val first = state.titles.isEmpty()
                        items(if (first) SkeletonFirst else SkeletonMore, key = { (if (first) FirstKey else MoreKey) + it }) { RankedRowSkeleton() }
                    }
                }
            }
        }
    }
}

// How many rows before the end the next page is asked, and how many placeholders stand in for the first page and for the next
private const val LoadAhead = 4
private const val SkeletonFirst = 8
private const val SkeletonMore = 2

// What the keys of the placeholders of the first page and of the next ones start with
private const val FirstKey = "first-"
private const val MoreKey = "more-"
