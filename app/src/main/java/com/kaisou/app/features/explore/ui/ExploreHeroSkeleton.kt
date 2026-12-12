package com.kaisou.app.features.explore.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
// Compose state and runtime
import androidx.compose.runtime.Composable
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.Dp
// Project resources
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.ArtIcon
import com.kaisou.app.features.home.ui.components.meltingArt

// The place of the hero while it comes, as the Home draws its own: a dark picture melting into the page and a block for each line
@Composable
fun ExploreHeroSkeleton(landscapeHeight: Dp?, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens
    val art = MaterialTheme.colorScheme.surfaceContainer

    if (landscapeHeight != null) {
        // Lying down the picture is at the right melting into the page and the lines are at the bottom left, as in the real hero
        SkeletonHost(modifier = modifier.fillMaxWidth().height(landscapeHeight)) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(HomeDimens.HeroLandscapeArtFraction).fillMaxHeight().meltingArt(art))
                ArtIcon(modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(HomeDimens.HeroLandscapeArtFraction).fillMaxHeight())
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(HomeDimens.HeroLandscapeInfoWidth)
                        .padding(horizontal = dimens.screenPadding)
                        .padding(bottom = HomeDimens.HeroInfoBottom)
                ) {
                    Box(modifier = Modifier.fillMaxWidth(ExploreDimens.SkeletonLogoWidth).height(HomeDimens.HeroLandscapeTitleHeight).skeleton())
                    HeroDetailsSkeleton(
                        synopsisLines = HomeDimens.HeroLandscapeSynopsisLines,
                        dividerTop = HomeDimens.HeroLandscapeButtonsTop,
                        modifier = Modifier.padding(top = dimens.spaceSmall)
                    )
                }
            }
        }
        return
    }

    // Standing up the picture has its logo on its bottom and the lines go under it
    Column(modifier = modifier.fillMaxWidth()) {
        SkeletonHost(modifier = Modifier.fillMaxWidth()) {
        // The block is as tall as the real picture with the room above it, and its ends are transparent
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ExploreDimens.HeroBannerGap + maxWidth / ExploreDimens.HeroRatio)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                ExploreDimens.SkeletonArtFadeIn to art,
                                1f - ExploreDimens.SkeletonArtFadeOut to art,
                                1f to Color.Transparent
                            )
                        )
                ) {
                    ArtIcon(modifier = Modifier.fillMaxSize().padding(top = ExploreDimens.HeroBannerGap))
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = dimens.screenPadding)
                            .fillMaxWidth(ExploreDimens.SkeletonLogoWidth)
                            .height(ExploreDimens.HeroLogoMaxHeight)
                            .skeleton()
                    )
                }
            }
            HeroDetailsSkeleton(
                synopsisLines = HomeDimens.HeroSynopsisLines,
                dividerTop = HomeDimens.HeroButtonsTop,
                modifier = Modifier.padding(horizontal = dimens.screenPadding).padding(top = dimens.spaceMedium)
            )
        }
        Spacer(modifier = Modifier.height(ExploreDimens.HeroBottomGap))
    }
}

// The lines under the logo, in the order and height of the real ones: the rating and facts, the synopsis and the line after it
@Composable
private fun HeroDetailsSkeleton(synopsisLines: Int, dividerTop: Dp, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens
    val typography = MaterialTheme.typography
    val textHeight = lineHeight(typography.bodySmall)

    Column(modifier = modifier) {
        // The mark of the rating and the line of the year, the format and the genres, as the Home has them
        Row(
            modifier = Modifier.heightIn(min = textHeight),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(HomeDimens.SkeletonTagWidth, HomeDimens.HeroTagHeight).skeleton())
            Box(modifier = Modifier.size(ExploreDimens.SkeletonDayWidth, HomeDimens.HeroTagHeight).skeleton(CircleShape))
            Box(modifier = Modifier.size(HomeDimens.SkeletonMetaWidth, ComponentDimens.SkeletonLineHeight).skeleton())
        }
        SynopsisRoom(lines = synopsisLines, modifier = Modifier.padding(top = dimens.spaceSmall)) {
            Column {
                repeat(synopsisLines) { index ->
                    val last = index == synopsisLines - 1
                    Box(modifier = Modifier.fillMaxWidth().height(textHeight), contentAlignment = Alignment.CenterStart) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (last) ComponentDimens.SkeletonLastLineFraction else 1f)
                                .height(ComponentDimens.SkeletonLineHeight)
                                .skeleton()
                        )
                    }
                }
            }
        }
        HeroDivider(Modifier.padding(top = dividerTop))
    }
}

// The height of a line of a text style, as the real line takes it
@Composable
private fun lineHeight(style: TextStyle): Dp = with(LocalDensity.current) { (if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * LineHeightFactor).toDp() }

// How many times the size of the letters a line is tall when the style does not say
private const val LineHeightFactor = 1.2f
