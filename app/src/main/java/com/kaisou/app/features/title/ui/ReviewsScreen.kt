package com.kaisou.app.features.title.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.NewButton
import com.kaisou.app.core.designsystem.components.rememberKeptListState
import com.kaisou.app.core.designsystem.components.rememberNewButtonState
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.ReviewCard
import com.kaisou.app.features.title.ui.components.ReviewEditor
import com.kaisou.app.features.title.ui.components.ReviewsSkeleton

// All the reviews of a title, a page at a time: the next one is asked for when the list gets near its end. Each one opens to be read
@Composable
fun ReviewsScreen(onBack: () -> Unit, onOpenReview: (Int) -> Unit, modifier: Modifier = Modifier, viewModel: ReviewsViewModel = viewModel()) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val writer = viewModel.writer
    val mine by writer.mine.collectAsState()
    val composer by writer.composer.collectAsState()
    val listState = rememberKeptListState(viewModel.scroll)
    val newButton = rememberNewButtonState(listState)

    // The next page is asked for when the last rows are on the screen
    LaunchedEffect(listState, state.reviews.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= state.reviews.size - LoadAhead) viewModel.loadMore()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
                Text(
                    text = stringResource(R.string.title_section_reviews),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = dimens.spaceSmall)
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollIndicator(listState),
                contentPadding = PaddingValues(
                    start = dimens.screenPadding,
                    end = dimens.screenPadding,
                    top = dimens.spaceSmall,
                    bottom = dimens.spaceSmall + ComponentDimens.NewButtonHeight + ComponentDimens.NewButtonBottom
                ),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
            ) {
                items(state.reviews, key = { it.id }) { review -> ReviewCard(review = review, onClick = { onOpenReview(review.id) }) }
                when {
                    state.failed -> item(key = "error") { DetailsError(onRetry = viewModel::loadMore) }
                    // Each placeholder has its own key, or the list holds on to the first one and ends at the bottom
                    state.loading || state.hasMore -> item(key = if (state.reviews.isEmpty()) "loading-first" else "loading-more") {
                        ReviewsSkeleton(count = if (state.reviews.isEmpty()) TitleDimens.SkeletonCardsFirst else TitleDimens.SkeletonCardsNext)
                    }
                }
            }
        }

        // The button to write the review, or to change the one the user has, losing its words as the list goes down
        if (writer.canWrite) {
            val has = mine.review != null
            NewButton(
                text = stringResource(if (has) R.string.review_edit else R.string.review_write),
                wide = newButton.wide,
                icon = if (has) KaisouIcons.Edit else KaisouIcons.Plus,
                onClick = writer::open,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = ComponentDimens.NewButtonEnd, bottom = ComponentDimens.NewButtonBottom)
            )
        }

        // The screen of writing, over the list
        composer?.let { open ->
            ReviewEditor(composer = open, mine = mine.review, onSave = writer::save, onDelete = writer::delete, onClose = writer::close)
        }
    }
}

// How many rows before the end of the list the next page is asked for
private const val LoadAhead = 4
