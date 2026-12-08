package com.kaisou.app.features.title.data

// Reactive flows
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// A review the user saved or deleted, so the lists of the reviews of the user show it at once
data class ReviewChange(val reviewId: Int, val deleted: Boolean)

// Tells the screens that list reviews that the user changed one
object ReviewChanges {
    private val mutableChanged = MutableSharedFlow<ReviewChange>(extraBufferCapacity = BufferSize)
    val changed: SharedFlow<ReviewChange> = mutableChanged.asSharedFlow()

    // Tells that a review was saved or deleted
    fun announce(change: ReviewChange) {
        mutableChanged.tryEmit(change)
    }

    // How many changes wait for a screen that is slow to take them
    private const val BufferSize = 8
}
