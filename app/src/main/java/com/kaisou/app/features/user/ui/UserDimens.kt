package com.kaisou.app.features.user.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Sizes of the page of a person
object UserDimens {
    // The banner behind the name, up to the top of the screen, the share that stays clear before fading, and the picture over it
    val BannerHeight = 168.dp

    // How much of the top of the banner stays clear before it fades into the page
    const val BannerClear = 0.35f
    val Avatar = 88.dp

    // The days AniList keeps of a person as a grid of weeks: the gap between squares, their roundness and the line on the picked day
    const val ActivityWeeks = 27
    const val ActivityDaysInWeek = 7
    const val ActivityGap = 0.2f
    const val ActivityCorner = 0.25f
    val ActivityPickWidth = 1.5.dp

    // The strongest level AniList gives a day, and the weakest that is painted, as a share of the strongest color
    const val ActivityTopLevel = 10f
    const val ActivityFloor = 0.6f

    // The strip with the scale under the totals: how dark it is, how tall its bar is, and how much width the bar has at the top
    const val ScaleShade = 0.5f
    val TotalsBarHeight = 10.dp
    val ScaleTickWidth = 1.dp
    val ScaleTickHeight = 6.dp

    // How much of the width the bar has at the top of the scale
    const val TotalsBarReach = 5f / 6f

    // How tall the counts are, and the follow button beside the lines under the name: its height, icon and placeholder
    val CountHeight = 56.dp
    val FollowSize = 32.dp
    val FollowIcon = 16.dp
    val FollowSkeletonWidth = 96.dp

    // The icon of a line under the name, and the picture of a person in a list of people
    val FactIcon = 14.dp
    val PersonAvatar = 44.dp
    val PersonArrow = 24.dp

    // How many genres are named over the bar, and how many have a piece of it
    const val GenreNamed = 4
    const val GenreBarPieces = 6
    val GenreBarHeight = 8.dp

    // The lists: how many titles each row of cards has, the state dot, the switch padding and the placeholders
    const val ListWatching = 10
    const val ListFinished = 12
    val ListDot = 8.dp
    val SwitchPadding = 4.dp

    // The cover at the start of a thing the person did to a title
    val RecentCover = 60.dp

    // The bar and tabs of the page of a list, as small as AnymeX has them: the touch and the drawing of an icon, the texts
    val BarTouch = 44.dp
    val BarGlyph = 20.dp
    val BarTitleSize = 13.sp
    val TabTextSize = 12.sp
    val TabLine = 3.dp

    // How long the bar of the page of a list takes to change to the search
    val SearchMillis = 300

    // The sheets of the filter and of the order: the header, the buttons, the pills and tiles, and their marks
    val FilterChip = 36.dp
    val FilterArrow = 18.dp
    val FilterButton = 52.dp
    val FilterHeader = 48.dp
    val SortTile = 56.dp
    val SortGlyph = 22.dp

    // The placeholders: the shares of the width of the bars, how many lines and cards, and the height of the card of genres
    const val SkeletonName = 0.5f
    const val SkeletonSince = 0.35f
    const val SkeletonCounts = 0.55f
    const val SkeletonTitle = 0.4f
    const val SkeletonLastLine = 0.6f
    const val SkeletonAboutLines = 4
    const val SkeletonRecent = 3
    const val SkeletonButtons = 4
    val SkeletonGenres = 112.dp
    val SkeletonTotals = 96.dp
    val SkeletonDays = 152.dp

    // How far toward the background the bar of the totals fades, when it wears the color of the profile
    val BarFade = 0.35f

    // The tiles of the statistics: how many in a row and how tall each is
    const val StatTilesInRow = 3
    val StatTileHeight = 72.dp

    // How strong the color of the profile is behind the picked part of a segmented track
    const val StatTint = 0.32f

    // The bars of the statistics: the least width of each with its label, the gap between them, and how tall they get and at least are
    val StatBarSlot = 44.dp
    val StatBarSlotWidest = 40.dp
    val StatBarWidest = 36.dp
    const val StatBarsFitted = 14
    val StatBarGap = 2.dp
    val StatBarHeight = 96.dp
    val StatBarMinimum = 4.dp

    // The bar split in parts, the least share a part is drawn with, and how many placeholders the statistics have
    val StatShareHeight = 10.dp
    const val StatShareFloor = 0.012f
    const val StatSkeletonRows = 2

    // The width the percent of a part has, and how light a color of profile is before what is on it turns dark
    val StatPercentWidth = 44.dp
    const val StatLightColor = 0.4f

    // The entries of a section: how many come at a time, how many covers each shows, their shape and the picture of a person
    const val StatEntriesStep = 10
    const val StatCovers = 5
    const val StatCoverRatio = 2f / 3f
    val StatFace = 48.dp
    val StatEntrySkeleton = 168.dp

    // The community of a person: the height of the placeholders of each kind of card, and how many of each a block of the page shows
    val ReviewSkeleton = 112.dp
    val ThreadSkeleton = 96.dp
    val CommentSkeleton = 112.dp
    val MessageSkeleton = 96.dp
    const val ReviewSkeletonRows = 2
    const val CommunityPreview = 5

    // How much of the height of the screen the empty face of a section takes, which puts it in the middle under the title
    const val EmptyShare = 0.48f

    // How far a swipe to the side has to go to change the section of the page
    val SwipeDistance = 64.dp

    // The square that takes a card out of the favourites in the editing: its size, icon, distance from the corner and backdrop
    val FavouriteRemove = 26.dp
    val FavouriteRemoveIcon = 16.dp
    val FavouriteRemoveInset = 6.dp
    const val FavouriteRemoveAlpha = 0.78f

    // The room the arrow of a studio takes, which the square keeps in the editing so the line does not grow
    val FavouriteStudioSlot = 24.dp
}
