package com.kaisou.app.features.explore.ui

// Compose animation
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
// Compose layouts and foundations
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
// Image loading
import coil3.compose.AsyncImage
// Coroutines
import kotlinx.coroutines.delay
// Java time
import java.time.Instant
import java.time.ZoneId
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.AgeRatingBadge
import com.kaisou.app.core.designsystem.components.WeeklyReleaseBadge
import com.kaisou.app.core.artwork.artRequest
import com.kaisou.app.core.artwork.logoRequest
import com.kaisou.app.core.designsystem.components.LoadSlot
import com.kaisou.app.core.designsystem.components.SlotPhase
import com.kaisou.app.core.designsystem.components.TitleLogo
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
        LoadSlot(
            phase = phase,
            loading = { ExploreHeroSkeleton(landscapeHeight) },
            failed = {}
        ) {
            HeroCarousel(hero.items, onOpenTitle, landscapeHeight)
        }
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

// One title: the wide picture with the fades of the top and the bottom into the page, its logo, and what is said of it
@Composable
private fun HeroSlide(item: ExploreHeroItem, onOpenTitle: (Int) -> Unit, landscapeHeight: Dp?) {
    val dimens = KaisouTheme.dimens
    val context = LocalContext.current
    // Lying down it is another arrangement, as on the Home, and the one below is how it is standing up
    if (landscapeHeight != null) {
        HeroLandscapeSlide(item, landscapeHeight, onOpenTitle)
        return
    }

    // Standing up the block is as tall as the title that says the most, with the logo and the lines at its bottom
    val open = { onOpenTitle(item.anilistId) }
    Box(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)) {
        Column {
            HeroBanner(item)

            // A copy nobody sees holds the room of the lines at their fullest, which is what the block is as tall as
            HeroDetails(
                item = item,
                synopsisLines = HomeDimens.HeroSynopsisLines,
                dividerTop = HomeDimens.HeroButtonsTop,
                reserve = true,
                modifier = Modifier.padding(horizontal = dimens.screenPadding).padding(top = dimens.spaceMedium).alpha(0f).clearAndSetSemantics { }
            )
            Spacer(modifier = Modifier.height(ExploreDimens.HeroBottomGap))
        }
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = dimens.screenPadding).padding(bottom = ExploreDimens.HeroBottomGap)) {
            TitleLogo(
                title = item.title,
                logo = item.logoUrl?.let { logoRequest(context, it, ExploreHeroSize.logo(context)) },
                maxHeight = ExploreDimens.HeroLogoMaxHeight,
                modifier = Modifier.fillMaxWidth().height(ExploreDimens.HeroLogoMaxHeight)
            )
            HeroDetails(
                item = item,
                synopsisLines = HomeDimens.HeroSynopsisLines,
                dividerTop = HomeDimens.HeroButtonsTop,
                reserve = false,
                modifier = Modifier.padding(top = dimens.spaceMedium)
            )
        }
    }
}

// One title when the phone lies down, as on the Home: the picture at the right melting into the page, the logo and facts at the left
@Composable
private fun HeroLandscapeSlide(item: ExploreHeroItem, height: Dp, onOpenTitle: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens
    val context = LocalContext.current
    val open = { onOpenTitle(item.anilistId) }

    Box(modifier = Modifier.fillMaxWidth().height(height).clickable(role = Role.Button, onClick = open)) {
        Box(modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(HomeDimens.HeroLandscapeArtFraction).fillMaxHeight()) {
            HeroPicture(item, Modifier.fillMaxSize())
            HeroArtEdgeFade()
        }
        HeroFade(landscape = true)

        // The lines at the bottom left: the logo, the facts and genres, the place, the synopsis and the button
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(HomeDimens.HeroLandscapeInfoWidth)
                .padding(horizontal = dimens.screenPadding)
                .padding(bottom = HomeDimens.HeroInfoBottom)
        ) {
            TitleLogo(
                title = item.title,
                logo = item.logoUrl?.let { logoRequest(context, it, ExploreHeroSize.logo(context)) },
                maxHeight = HomeDimens.HeroLandscapeTitleHeight,
                modifier = Modifier.fillMaxWidth()
            )
            HeroDetails(
                item = item,
                synopsisLines = HomeDimens.HeroLandscapeSynopsisLines,
                dividerTop = HomeDimens.HeroLandscapeButtonsTop,
                reserve = false,
                modifier = Modifier.padding(top = dimens.spaceSmall)
            )
        }
    }
}

// The picture of a title
@Composable
private fun HeroPicture(item: ExploreHeroItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    AsyncImage(
        model = artRequest(context, item.backdropUrl, ExploreHeroSize.backdrop(context)),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

// What is said under the logo, the short lines keeping their height with or without content, the synopsis keeping its own when asked
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroDetails(
    item: ExploreHeroItem,
    synopsisLines: Int,
    dividerTop: Dp,
    reserve: Boolean,
    modifier: Modifier = Modifier
) {
    val dimens = KaisouTheme.dimens

    Column(modifier = modifier) {
        HeroMeta(item)
        SynopsisRoom(lines = if (reserve) synopsisLines else 0, modifier = Modifier.padding(top = dimens.spaceSmall)) {
            item.synopsis?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = synopsisLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HeroDivider(Modifier.padding(top = dividerTop))
    }
}

// As on the Home: the age rating and the day it airs as small marks, then the year, the format and the genres in one line
@Composable
private fun HeroMeta(item: ExploreHeroItem) {
    val dimens = KaisouTheme.dimens
    val facts = item.facts
    val day = remember(facts.next) { facts.next?.let { Instant.ofEpochSecond(it.at).atZone(ZoneId.systemDefault()).dayOfWeek } }

    // Year and format, then a faint divider and the genres, as in 2026 • TV | Action, Mystery
    val details = if (facts.year != null) stringResource(R.string.home_hero_meta, facts.year, facts.format.orEmpty()) else facts.format.orEmpty()
    val genres = facts.genres.joinToString(", ")
    val divider = stringResource(R.string.home_hero_meta_divider)
    val dividerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HomeDimens.MetaDividerAlpha)
    val meta = remember(details, genres, divider, dividerColor) {
        buildAnnotatedString {
            append(details)
            if (genres.isNotBlank()) {
                withStyle(SpanStyle(color = dividerColor)) { append(divider) }
                append(genres)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), verticalAlignment = Alignment.CenterVertically) {
        item.rating?.let { AgeRatingBadge(it) }
        day?.let { WeeklyReleaseBadge(it) }
        Text(text = meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// The thin line that closes the synopsis, as quiet as the edge of the cards and fading out at both ends
@Composable
internal fun HeroDivider(modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ExploreDimens.HeroDividerHeight)
            .background(Brush.horizontalGradient(0f to Color.Transparent, ExploreDimens.HeroDividerFade to line, 1f - ExploreDimens.HeroDividerFade to line, 1f to Color.Transparent))
    )
}

// The room of the synopsis, as tall as its lines when it has them to keep, with the text or the placeholder of the lines in it
@Composable
internal fun SynopsisRoom(lines: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier) {
        if (lines > 0) Text(text = "", style = MaterialTheme.typography.bodySmall, minLines = lines, maxLines = lines)
        content()
    }
}
