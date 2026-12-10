package com.kaisou.app.features.explore.ui

// Compose animation
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsTopHeight
// Material 3 components
import androidx.compose.material3.MaterialTheme
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
// Image loading
import coil3.compose.AsyncImage
// Coroutines
import kotlinx.coroutines.delay
// Project resources
import com.kaisou.app.core.artwork.artRequest
import com.kaisou.app.core.artwork.logoRequest
import com.kaisou.app.core.designsystem.components.LoadSlot
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.SlotPhase
import com.kaisou.app.core.designsystem.components.TitleLogo
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.HeroArtEdgeFade
import com.kaisou.app.features.home.ui.components.HeroFade

// The hero of the browser: wide pictures that start under the bar, each melting into the page with its logo hanging on its end
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreHero(hero: ExploreHero, onOpenTitle: (Int) -> Unit, modifier: Modifier = Modifier, landscapeHeight: Dp? = null) {
    val phase = when {
        hero.items.isNotEmpty() -> SlotPhase.Done
        hero.loading -> SlotPhase.Loading
        else -> SlotPhase.Empty
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // The picture starts under the bar, which is under the clock, so the bar always lies on the page and not on the art
        Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBarsIgnoringVisibility))
        Spacer(modifier = Modifier.height(ExploreDimens.HeroTop))
        LoadSlot(
            phase = phase,
            loading = {
                Column {
                    SkeletonHost(modifier = Modifier.fillMaxWidth()) {
                        val shape = Modifier.fillMaxWidth()
                        Box(modifier = (if (landscapeHeight != null) shape.height(landscapeHeight) else shape.aspectRatio(ExploreDimens.HeroRatio)).skeleton(RectangleShape))
                    }
                    Spacer(modifier = Modifier.height(if (landscapeHeight != null) ExploreDimens.HeroBottomGap else ExploreDimens.HeroTail + ExploreDimens.HeroBottomGap))
                }
            },
            failed = {}
        ) {
            HeroCarousel(hero.items, onOpenTitle, landscapeHeight)
        }

        // Lying down the logo is inside the picture, so only a little air is left before the first shelf
        if (landscapeHeight != null) Spacer(modifier = Modifier.height(ExploreDimens.HeroBottomGap))
    }
}

// The titles one at a time as on the Home: one fades into the next after its time or on a swipe
@Composable
private fun HeroCarousel(items: List<ExploreHeroItem>, onOpenTitle: (Int) -> Unit, landscapeHeight: Dp?) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val swipeThreshold = with(LocalDensity.current) { HomeDimens.HeroSwipeThreshold.toPx() }
    val shown = index.coerceIn(0, items.lastIndex)

    // Each title gets its time, then the next one fades in, and a swipe starts the time over
    LaunchedEffect(items, shown) {
        delay(HomeDimens.HeroAdvanceMillis)
        index = (shown + 1) % items.size
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(items.size, shown) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onHorizontalDrag = { _, delta -> dragged += delta },
                    onDragEnd = {
                        if (dragged < -swipeThreshold) index = (shown + 1) % items.size
                        if (dragged > swipeThreshold) index = (shown - 1 + items.size) % items.size
                    }
                )
            }
    ) {
        Crossfade(targetState = shown, animationSpec = tween(HomeDimens.HeroFadeMillis), label = "exploreHero") { page ->
            HeroSlide(items[page], onOpenTitle, landscapeHeight)
        }
    }
}

// One title: the wide picture with the fades of the top and the bottom into the page, and the logo hanging on the end of the picture
@Composable
private fun HeroSlide(item: ExploreHeroItem, onOpenTitle: (Int) -> Unit, landscapeHeight: Dp?) {
    val dimens = KaisouTheme.dimens
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background

    // The top starts as the page itself so no edge of the picture shows, the brush made once for a color and not at each frame
    val topFade = remember(background) { coverBrush(ExploreDimens.HeroTopFadeStops, background) }
    val bottomFade = remember(background) { coverBrush(ExploreDimens.HeroBottomFadeStops, background) }

    // Lying down it is another arrangement, as on the Home, and the one below is how it is standing up
    if (landscapeHeight != null) {
        HeroLandscapeSlide(item, landscapeHeight, topFade, onOpenTitle)
        return
    }

    Box(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenTitle(item.anilistId) }) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(ExploreDimens.HeroRatio)) {
                AsyncImage(
                    model = artRequest(context, item.backdropUrl, ExploreHeroSize.backdrop(context)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // The top melts into the page from the color of the page and the bottom a little at the end
                Box(modifier = Modifier.fillMaxWidth().height(ExploreDimens.HeroTopFade).background(topFade))
                Box(modifier = Modifier.fillMaxWidth().height(ExploreDimens.HeroBottomFade).align(Alignment.BottomCenter).background(bottomFade))
            }
            Spacer(modifier = Modifier.height(ExploreDimens.HeroTail + ExploreDimens.HeroBottomGap))
        }
        TitleLogo(
            title = item.title,
            logo = item.logoUrl?.let { logoRequest(context, it, ExploreHeroSize.logo(context)) },
            maxHeight = ExploreDimens.HeroLogoMaxHeight,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = ExploreDimens.HeroBottomGap)
                .padding(start = ExploreDimens.HeroLogoStart, end = dimens.screenPadding)
                .fillMaxWidth()
                .height(ExploreDimens.HeroLogoMaxHeight)
        )
    }
}

// One title when the phone lies down: the picture at the right with its left edge and its end melting into the page, the logo at the left
@Composable
private fun HeroLandscapeSlide(item: ExploreHeroItem, height: Dp, topFade: Brush, onOpenTitle: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxWidth().height(height).clickable(role = Role.Button) { onOpenTitle(item.anilistId) }) {
        Box(modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(ExploreDimens.HeroLandscapeArt).fillMaxHeight()) {
            AsyncImage(
                model = artRequest(context, item.backdropUrl, ExploreHeroSize.backdrop(context)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            HeroArtEdgeFade()
        }
        Box(modifier = Modifier.fillMaxWidth().height(ExploreDimens.HeroTopFade).background(topFade))
        HeroFade(landscape = true)
        TitleLogo(
            title = item.title,
            logo = item.logoUrl?.let { logoRequest(context, it, ExploreHeroSize.logo(context)) },
            maxHeight = ExploreDimens.HeroLogoMaxHeight,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(HomeDimens.HeroLandscapeInfoWidth)
                .padding(start = ExploreDimens.HeroLogoStart, bottom = dimens.spaceLarge)
                .height(ExploreDimens.HeroLogoMaxHeight)
        )
    }
}

// A brush down the picture in which the page covers it by the stops, each the place in the picture and how much of it is hidden
private fun coverBrush(stops: List<Pair<Float, Float>>, page: Color): Brush =
    Brush.verticalGradient(*stops.map { (at, cover) -> at to page.copy(alpha = cover) }.toTypedArray())
