package com.kaisou.app.features.explore.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
// View model
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.anilist.AniViewer
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.explore.data.ExploreShelf
import com.kaisou.app.features.explore.data.RankKind
import com.kaisou.app.features.explore.data.RankedUi
import com.kaisou.app.features.home.data.CardShape
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.ui.components.Avatar
import com.kaisou.app.features.home.ui.components.ShelfRow
import com.kaisou.app.features.home.ui.components.ShelfSkeleton

// The browser: the hero from the top of the screen, which scrolls, and the bar of the search floating over it with the picture of the account
@Composable
fun ExploreScreen(
    viewer: AniViewer,
    onSearch: () -> Unit,
    onProfile: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenRanking: (RankKind) -> Unit,
    onOpenShelf: (ExploreShelf) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = viewModel()
) {
    val hero by viewModel.hero.collectAsState()
    val shelves by viewModel.shelves.collectAsState()

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Lying down the picture is a part of the height of the screen, as on the Home, standing up it keeps its own shape
        val landscapeHeight = if (maxWidth > maxHeight) maxHeight * ExploreDimens.HeroLandscapeHeight else null
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = "hero") { ExploreHero(hero, onOpenTitle, landscapeHeight = landscapeHeight) }
            items(ExploreShelf.entries, key = { it.name }) { shelf ->
                // A shelf asks for its titles only when it comes on the screen
                LaunchedEffect(shelf) { viewModel.ensure(shelf) }
                // Each shelf gets only its own titles, so one that arrives does not draw the others again
                ShelfBlock(shelf, shelves.cards[shelf], shelf.ranking?.let { shelves.ranked[it] }, onOpenTitle, onOpenRanking, onOpenShelf, Modifier.padding(bottom = KaisouTheme.dimens.spaceLarge))
            }
        }
        ExploreSearchBar(viewer = viewer, onSearch = onSearch, onProfile = onProfile, modifier = Modifier.align(Alignment.TopCenter))
    }
}

// A shelf: its row of posters or its few rows of a ranking, a placeholder of the same shape while its titles come, nothing when it has none
@Composable
private fun ShelfBlock(
    shelf: ExploreShelf,
    cards: List<CardUi>?,
    rows: List<RankedUi>?,
    onOpenTitle: (Int) -> Unit,
    onOpenRanking: (RankKind) -> Unit,
    onOpenShelf: (ExploreShelf) -> Unit,
    modifier: Modifier = Modifier
) {
    val kind = shelf.ranking

    when {
        kind != null && rows != null -> if (rows.isNotEmpty()) RankedPreview(shelf.titleRes, rows, onOpenTitle, onSeeAll = { onOpenRanking(kind) }, modifier = modifier)
        kind != null -> RankedPreviewSkeleton(modifier)
        cards != null -> if (cards.isNotEmpty()) ShelfRow(shelf.titleRes, CardShape.Poster, cards, onOpenTitle, modifier, onSeeAll = { onOpenShelf(shelf) })
        else -> Box(modifier = modifier) { ShelfSkeleton(CardShape.Poster) }
    }
}

// A grey pill that floats over what is under it: the magnifier and the words that ask for a search, which open it when touched, and the account
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreSearchBar(viewer: AniViewer, onSearch: () -> Unit, onProfile: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    val page = MaterialTheme.colorScheme.background

    // The page behind the bar, so what scrolls under it is hidden and then melts away under the bar instead of being cut
    Column(modifier = modifier.fillMaxWidth().background(page).windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = ExploreDimens.BarMaxWidth)
                .padding(start = dimens.screenPadding, top = ExploreDimens.BarTopGap, end = dimens.screenPadding)
                .clip(CircleShape)
                .background(KaisouTheme.colors.elevated)
                .padding(horizontal = dimens.spaceMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(ExploreDimens.BarHeight)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onSearch),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
            ) {
                Icon(imageVector = KaisouIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(ExploreDimens.SearchIcon))
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Avatar(
                avatarUrl = viewer.avatar,
                waiting = false,
                contentDescription = stringResource(R.string.home_profile),
                onClick = onProfile,
                touchSize = ExploreDimens.BarHeight,
                size = ExploreDimens.BarAvatar
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(ExploreDimens.BarScrim).background(Brush.verticalGradient(listOf(page, Color.Transparent))))
    }
}
