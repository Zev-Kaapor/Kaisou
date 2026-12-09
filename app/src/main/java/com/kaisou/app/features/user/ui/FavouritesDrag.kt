package com.kaisou.app.features.user.ui

// Compose foundation, gestures and lazy grids
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
// Compose runtime and geometry
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

// A card held in a grid and moved with the finger, the other cards making room as it goes over them
class GridReorder(
    private val grid: LazyGridState,
    private val draggable: (String) -> Boolean,
    private val onMove: (from: String, to: String) -> Unit,
    private val onPick: () -> Unit
) {
    // The key of the card being held, null when none is
    var key by mutableStateOf<String?>(null)
        private set

    // Where the finger is in the grid, and where inside the card it took hold
    var pointer by mutableStateOf(Offset.Zero)
        private set
    private var grab = Offset.Zero

    // Takes hold of the card under the finger, when that card can be moved
    fun start(position: Offset) {
        val item = under(position) ?: return
        key = item.key as String
        pointer = position
        grab = position - Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
        onPick()
    }

    // Moves the held card with the finger and lets it take the place of the one it is over
    fun drag(delta: Offset) {
        pointer += delta
        swap()
    }

    // Lets go of the card, which settles in the place it was left
    fun stop() {
        key = null
    }

    // Where the held card is drawn away from the place the grid gave it, so it follows the finger whatever the other cards do
    fun shift(of: String): Offset {
        val item = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == of } ?: return Offset.Zero
        return pointer - grab - Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
    }

    // Puts the held card in the place of the card under the finger, which is also asked while the grid scrolls by itself
    fun swap() {
        val held = key ?: return
        val target = under(pointer)?.key as? String ?: return
        if (target != held) onMove(held, target)
    }

    // The card that has the point inside it, when it is one that can be moved
    private fun under(point: Offset) = grid.layoutInfo.visibleItemsInfo.firstOrNull { item ->
        (item.key as? String)?.let(draggable) == true &&
            point.x >= item.offset.x && point.x < item.offset.x + item.size.width &&
            point.y >= item.offset.y && point.y < item.offset.y + item.size.height
    }
}

// Remembers the holding of the cards of a grid, with the pick of a card felt in the hand
@Composable
fun rememberGridReorder(grid: LazyGridState, draggable: (String) -> Boolean, onMove: (from: String, to: String) -> Unit): GridReorder {
    val haptic = LocalHapticFeedback.current
    val canMove = rememberUpdatedState(draggable)
    val moved = rememberUpdatedState(onMove)
    return remember(grid) {
        GridReorder(grid, { canMove.value(it) }, { from, to -> moved.value(from, to) }, { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
    }
}

// The gesture on the grid: a long touch takes a card and the finger carries it, which the grid does not take for a scroll
fun Modifier.reorderGestures(reorder: GridReorder, enabled: Boolean): Modifier =
    if (!enabled) this else pointerInput(reorder) {
        detectDragGesturesAfterLongPress(
            onDragStart = reorder::start,
            onDrag = { change, delta ->
                change.consume()
                reorder.drag(delta)
            },
            onDragEnd = reorder::stop,
            onDragCancel = reorder::stop
        )
    }

// How the card held is drawn: over the others, a little bigger and following the finger
fun Modifier.heldCard(reorder: GridReorder, key: String): Modifier =
    zIndex(HeldLayer).graphicsLayer {
        val shift = reorder.shift(key)
        translationX = shift.x
        translationY = shift.y
        scaleX = HeldScale
        scaleY = HeldScale
    }

// Rolls the grid by itself while a card is held near its top or its bottom, so the card can go to a place that is not on the screen
@Composable
fun GridAutoScroll(grid: LazyGridState, reorder: GridReorder) {
    val density = LocalDensity.current
    val holding = reorder.key != null

    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        val zone = with(density) { EdgeZone.toPx() }
        val step = with(density) { ScrollStep.toPx() }
        while (true) {
            withFrameNanos { }
            val height = grid.layoutInfo.viewportSize.height
            val finger = reorder.pointer.y
            val move = when {
                finger < zone -> -step
                finger > height - zone -> step
                else -> 0f
            }
            if (move != 0f) {
                grid.scrollBy(move)
                reorder.swap()
            }
        }
    }
}

// The layer and the size of the card held, and how near the edge the grid starts to roll and how far it rolls each frame
private const val HeldLayer = 1f
private const val HeldScale = 1.05f
private val EdgeZone = 96.dp
private val ScrollStep = 10.dp
