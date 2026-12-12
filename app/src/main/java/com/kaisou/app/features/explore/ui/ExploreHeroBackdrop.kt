package com.kaisou.app.features.explore.ui

// Compose layouts and foundations
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
// Images
import coil3.compose.AsyncImage
// Project resources
import com.kaisou.app.core.artwork.artRequest

// The wide picture standing up, a little under the top, its top and its bottom turning transparent so no edge is left
@Composable
fun HeroBanner(item: ExploreHeroItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val feather = remember { featherBrush(ExploreDimens.HeroFadeTop, ExploreDimens.HeroFadeBottom) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        AsyncImage(
            model = artRequest(context, item.backdropUrl, ExploreHeroSize.backdrop(context)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = ExploreDimens.HeroBannerGap)
                .fillMaxWidth()
                .height(maxWidth / ExploreDimens.HeroRatio)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(brush = feather, blendMode = BlendMode.DstIn)
                }
        )
    }
}

// How much of the picture shows from its top to its bottom: nothing at the ends and all of it in the middle, for the mask of the edges
private fun featherBrush(top: Float, bottom: Float): Brush =
    Brush.verticalGradient(0f to Color.Transparent, top to Color.Black, 1f - bottom to Color.Black, 1f to Color.Transparent)
