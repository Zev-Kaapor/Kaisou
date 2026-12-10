package com.kaisou.app.features.shelf.ui

// UI units
import androidx.compose.ui.unit.dp

// The measures of the screen that shows all of a shelf
object ShelfDimens {
    // The least width of a wide card, which makes two of them in a row on a phone and more where there is room
    val WideMin = 160.dp

    // How many rows before the end the next page is asked
    const val LoadAhead = 4

    // How many placeholders stand in for the first page and for the next, enough for a few rows of three or of two
    const val SkeletonFirst = 12
    const val SkeletonMore = 6
}
