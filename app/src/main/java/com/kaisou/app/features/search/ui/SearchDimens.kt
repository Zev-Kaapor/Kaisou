package com.kaisou.app.features.search.ui

// UI units
import androidx.compose.ui.unit.dp

// The measures of the search
object SearchDimens {
    // A user in the row of the results: the width of what holds the picture and the name, and the picture
    val UserWidth = 76.dp
    val UserAvatar = 64.dp

    // The icon of the hint that shows before anything is searched
    val HintIcon = 48.dp

    // The placeholders of the blocks, each as the block it stands for: the line of the title, the users and the people of a row, the studios
    const val SkeletonTitleFraction = 0.3f
    const val SkeletonUsers = 5
    const val SkeletonPeople = 4
    const val SkeletonNameFraction = 0.8f
    val ChipHeight = 28.dp
    val ChipWidths = listOf(96.dp, 128.dp, 76.dp, 112.dp, 88.dp)

    // The icon of a search in the history
    val HistoryIcon = 20.dp
}
