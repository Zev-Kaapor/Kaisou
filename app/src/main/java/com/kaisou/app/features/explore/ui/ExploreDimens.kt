package com.kaisou.app.features.explore.ui

// UI units
import androidx.compose.ui.unit.dp

// The measures of the browser, taken from the concept drawn on the screen of the phone, where 3 pixels are 1 dp
object ExploreDimens {
    // The bar of the search: how tall it is, how far under the clock it starts, the magnifier in it and the picture of the account at its end
    val BarHeight = 40.dp
    val BarTopGap = 8.dp

    // The widest the bar gets, so it does not stretch over the whole screen when the phone lies down
    val BarMaxWidth = 640.dp
    val SearchIcon = 20.dp
    val BarAvatar = 30.dp

    // How tall the melting under the bar is, where what scrolls under the bar fades into the page
    val BarScrim = 16.dp

    // The hero lying down: how wide it is for its height, where it starts, which is where the melting under the bar ends, the logo that hangs on the end of it
    const val HeroRatio = 1.766f
    val HeroTop = BarTopGap + BarHeight + BarScrim
    val HeroLogoMaxHeight = 52.dp
    val HeroLogoStart = 32.33.dp

    // How much of the height and of the width of the screen the picture takes when the phone lies down, with the logo at the left of it
    const val HeroLandscapeHeight = 0.5f
    const val HeroLandscapeArt = 0.56f

    // The room under the picture for the logo that hangs under it, its middle a little under the end of the picture
    val HeroTail = 36.dp

    // The air between the logo that hangs on the picture and the first shelf under it
    val HeroBottomGap = 16.dp

    // The top of the picture melts into the page over this height, starting as the page itself so the edge of the picture never shows
    val HeroTopFade = 52.dp

    // The bottom of the picture melts into the page over this height, short so the art is not eaten
    val HeroBottomFade = 32.dp

    // The cover of the page along the top, each stop the place in it and how much of the picture it hides
    val HeroTopFadeStops = listOf(0f to 1f, 0.15f to 0.9f, 0.4f to 0.6f, 0.7f to 0.25f, 1f to 0f)

    // The same for the bottom, eased so there is no band where the picture ends
    val HeroBottomFadeStops = listOf(0f to 0f, 0.4f to 0.35f, 0.75f to 0.8f, 1f to 1f)

    // The rows of a ranking: the room of the place, the cover and its shape, how many genres show, how many rows the browser shows before the arrow
    val RankWidth = 44.dp
    val RankCoverWidth = 64.dp
    const val RankCoverRatio = 2f / 3f
    const val RankGenresMax = 3
    const val RankPreviewCount = 5

    // The padding of a genre tag, and how light a cover color has to be for the words on it to be dark
    val RankTagPaddingVertical = 2.dp
    const val RankLightColor = 0.5f

    // The placeholder of a row: how much of the room the bar of the place takes, how many genre pills and how big, how long the last line is
    const val RankSkeletonPlace = 0.6f
    const val RankSkeletonTags = 3
    val RankSkeletonTagWidth = 56.dp
    val RankSkeletonTagHeight = 22.dp
    const val RankSkeletonDetails = 0.8f
}
