package com.kaisou.app.core.designsystem.components

// Compose animation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
// Project resources
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouMotion

// Whether the button that makes something new shows its words, which it loses while the list goes down and gets back when it goes up
class NewButtonState {
    var wide by mutableStateOf(true)
}

// The state of a button that makes something new, which follows where the list is, so a list with nothing to scroll leaves it wide
@Composable
fun rememberNewButtonState(listState: LazyListState): NewButtonState {
    val state = remember { NewButtonState() }
    LaunchedEffect(listState) {
        var last = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { now ->
            val down = now.first > last.first || (now.first == last.first && now.second > last.second + ScrollThreshold)
            val up = now.first < last.first || (now.first == last.first && now.second < last.second - ScrollThreshold)
            if (now.first == 0 && now.second == 0) state.wide = true else if (down) state.wide = false else if (up) state.wide = true
            if (down || up) last = now
        }
    }
    return state
}

// The button that makes something new, white, with a plus before its words, which go out to leave only the round plus
@Composable
fun NewButton(text: String, wide: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector = KaisouIcons.Plus) {
    // Round with only the plus when it is not wide, so the room around the plus follows the words going in and out
    val sidePadding by animateDpAsState(
        targetValue = if (wide) ComponentDimens.NewButtonPaddingX else (ComponentDimens.NewButtonHeight - ComponentDimens.NewButtonIcon) / 2,
        animationSpec = tween(KaisouMotion.NewButtonMillis),
        label = "NewButtonPadding"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(ComponentDimens.NewButtonHeight)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = sidePadding)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = MaterialTheme.colorScheme.background,
            modifier = Modifier.size(ComponentDimens.NewButtonIcon)
        )
        AnimatedVisibility(
            visible = wide,
            enter = expandHorizontally(tween(KaisouMotion.NewButtonMillis)) + fadeIn(tween(KaisouMotion.NewButtonMillis)),
            exit = shrinkHorizontally(tween(KaisouMotion.NewButtonMillis)) + fadeOut(tween(KaisouMotion.NewButtonMillis))
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.background,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = ComponentDimens.NewButtonIconGap)
            )
        }
    }
}

// How many pixels of scroll count to change the button that makes something new
private const val ScrollThreshold = 4
