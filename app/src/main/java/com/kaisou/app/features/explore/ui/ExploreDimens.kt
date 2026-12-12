package com.kaisou.app.features.explore.ui

// UI units
import androidx.compose.ui.unit.dp

// The measures of the browser, taken from the concept drawn on the screen of the phone, where 3 pixels are 1 dp
object ExploreDimens {
    // The hero standing up: how wide it is for its height, and the size of its logo
    const val HeroRatio = 1.4f
    val HeroLogoMaxHeight = 52.dp

    // The air between the last line of the hero and the first shelf under it
    val HeroBottomGap = 16.dp

    // How far from the top of the screen the picture standing up starts
    val HeroBannerGap = 20.dp

    // How thick the line under the synopsis is, and how much of it fades at each end
    val HeroDividerHeight = 1.dp
    const val HeroDividerFade = 0.15f

    // The picture melting into the page: how much of it turns transparent at the top and at the bottom
    const val HeroFadeTop = 0.28f
    const val HeroFadeBottom = 0.4f

    // The rows of a ranking: the room of the place, the cover and its shape, how many genres show, how many rows show before the arrow
    val RankWidth = 44.dp
    val RankCoverWidth = 64.dp
    const val RankCoverRatio = 2f / 3f
    const val RankGenresMax = 3
    const val RankPreviewCount = 5

    // The padding of a genre tag, and how light a cover color has to be for the words on it to be dark
    val RankTagPaddingVertical = 2.dp
    const val RankLightColor = 0.5f

    // The placeholder of a row: the bar of the place, how many genre pills and how big, how long the last line is
    const val RankSkeletonPlace = 0.6f
    const val RankSkeletonTags = 3
    val RankSkeletonTagWidth = 56.dp
    val RankSkeletonTagHeight = 22.dp
    const val RankSkeletonDetails = 0.8f

    // The placeholder of the hero: the width of its logo and of the mark of the day, and how far its ends melt into the page
    const val SkeletonLogoWidth = 0.5f
    val SkeletonDayWidth = 44.dp
    const val SkeletonArtFadeIn = 0.12f
    const val SkeletonArtFadeOut = 0.2f
}
