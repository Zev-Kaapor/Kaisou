package com.kaisou.app.features.notifications.ui

// UI units
import androidx.compose.ui.unit.dp

// The measures of the screen of notifications
object NotificationDimens {
    // The picture of who did it and the cover of a title, the cover being a poster
    val Avatar = 44.dp
    val CoverWidth = 40.dp
    const val CoverRatio = 2f / 3f

    // The seal over the picture of a person that says what they did, its icon and how far it sticks out of the corner
    val Badge = 20.dp
    val BadgeIcon = 12.dp
    val BadgeOffset = 4.dp

    // The dot that marks what is new, with the ring that cuts it from the picture, and how far it sticks out of the corner
    val Dot = 12.dp
    val DotRing = 2.dp
    val DotOffset = 4.dp

    // The placeholders: how many cards fill the screen at first, how many wait at the end of a list that asks for more, and the lines
    const val SkeletonRows = 8
    const val SkeletonMoreRows = 2
    const val SkeletonSentenceFraction = 0.9f
    const val SkeletonSentenceEndFraction = 0.6f
    const val SkeletonTimeFraction = 0.3f

    // How many lines the sentence and the second line take at most
    const val SentenceLines = 3
    const val DetailLines = 2

    // How many cards before the end the next page is asked
    const val LoadAhead = 4
}
