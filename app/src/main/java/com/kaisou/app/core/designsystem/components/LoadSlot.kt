package com.kaisou.app.core.designsystem.components

// Compose animation
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
// Compose state and runtime
import androidx.compose.runtime.Composable
// UI styling and utilities
import androidx.compose.ui.Modifier
// Project resources
import com.kaisou.app.core.designsystem.theme.KaisouMotion

// What a place on a page shows: the placeholder while it is asked, the error, nothing when it found nothing, or what it found
enum class SlotPhase { Loading, Failed, Empty, Done }

// A place on a page that fades from one phase to the next and grows or shrinks to the size of the new one, with no jump
@Composable
fun LoadSlot(
    phase: SlotPhase,
    loading: @Composable () -> Unit,
    failed: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    done: @Composable () -> Unit
) {
    Crossfade(
        targetState = phase,
        modifier = modifier.animateContentSize(tween(KaisouMotion.SlotFadeMillis)),
        animationSpec = tween(KaisouMotion.SlotFadeMillis),
        label = "loadSlot"
    ) { shown ->
        when (shown) {
            SlotPhase.Loading -> loading()
            SlotPhase.Failed -> failed()
            SlotPhase.Empty -> Unit
            SlotPhase.Done -> done()
        }
    }
}
