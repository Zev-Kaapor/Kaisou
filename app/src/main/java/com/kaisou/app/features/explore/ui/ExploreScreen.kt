package com.kaisou.app.features.explore.ui

// Compose layouts and foundations
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
// Material 3 components
import androidx.compose.material3.MaterialTheme
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.Avatar
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.home.ui.components.ShelfRow
import com.kaisou.app.features.home.ui.components.ShelfSkeleton

// The browser: the hero from the top of the screen, which scrolls, and the header of the Home floating over it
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

    // The hero is ready once its pictures came or their time ran out, and until then the shelves show their placeholders
    val heroReady = !hero.loading

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Lying down the picture is a part of the height of the screen, as on the Home, standing up it keeps its own shape
        val landscapeHeight = if (maxWidth > maxHeight) maxHeight * HomeDimens.HeroLandscapeHeightFraction else null

        val listState = rememberLazyListState()

        // As on the Home the header is clear over the picture and turns solid as the picture goes, following the scroll in between
        val heroHeight = landscapeHeight ?: (maxWidth / ExploreDimens.HeroRatio)
        val solidOffset = with(LocalDensity.current) { heroHeight.toPx() } * HomeDimens.HeaderSolidFraction
        val headerProgress by remember(solidOffset) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / solidOffset).coerceIn(0f, 1f)
            }
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item(key = "hero") { ExploreHero(hero, onOpenTitle, landscapeHeight = landscapeHeight) }
            items(ExploreShelf.entries, key = { it.name }) { shelf ->
                // The shelves wait for the hero, as on the Home, then each asks for its titles when it comes on the screen
                LaunchedEffect(shelf, heroReady) { if (heroReady) viewModel.ensure(shelf) }
                // Each shelf gets only its own titles, so one that arrives does not draw the others again
                val ready = heroReady
                ShelfBlock(shelf, shelves.cards[shelf].takeIf { ready }, shelf.ranking?.let { shelves.ranked[it] }.takeIf { ready }, onOpenTitle, onOpenRanking, onOpenShelf, Modifier.padding(bottom = KaisouTheme.dimens.spaceLarge))
            }
        }

        ExploreHomeHeader(
            viewer = viewer,
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = headerProgress),
            onSearch = onSearch,
            onProfile = onProfile,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

// A shelf: its row of posters or its few rows of a ranking, a placeholder of the same shape while it comes, nothing when it is empty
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

// The header of the Home without the bell and the numbers: the logo at the start, the magnifier and the account at the end
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreHomeHeader(viewer: AniViewer, containerColor: Color, onSearch: () -> Unit, onProfile: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)

            // The avatar sits in a bigger touch area, so the edge gets less room to keep the same margin as the Home
            .padding(
                start = dimens.screenPadding,
                end = dimens.screenPadding - (HomeDimens.HeaderAction - HomeDimens.Avatar) / 2,
                top = dimens.spaceExtraSmall,
                bottom = dimens.spaceExtraSmall
            ),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painter = painterResource(R.drawable.ic_logo), contentDescription = stringResource(R.string.app_name), modifier = Modifier.size(HomeDimens.Logo))
        Spacer(modifier = Modifier.weight(1f))
        HeaderAction(icon = KaisouIcons.Search, contentDescription = stringResource(R.string.home_search), onClick = onSearch)
        Avatar(avatarUrl = viewer.avatar, waiting = false, contentDescription = stringResource(R.string.home_profile), onClick = onProfile)
    }
}
