package com.kaisou.app.features.user.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
// Math
import kotlin.math.roundToInt
import kotlin.random.Random
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.theme.KaisouTheme

// A face and a line picked at random, once for each time they are shown, so the pages do not say the same thing every time
@Composable
private fun rememberEmptyWords(): Pair<String, String> {
    val faces = stringArrayResource(R.array.user_list_kaomoji)
    val lines = stringArrayResource(R.array.user_list_empty_lines)

    // The picks are numbers kept by the screen, since the lists of the resources are new ones each time the page is drawn
    val picks = rememberSaveable { intArrayOf(Random.nextInt(Int.MAX_VALUE), Random.nextInt(Int.MAX_VALUE)) }
    return faces[picks[0] % faces.size] to lines[picks[1] % lines.size]
}

// The face of a whole screen, as high as what is under its top down to the end of the window, so it stays when the bar below leaves
@Composable
fun EmptyScreen(onClear: (() -> Unit)?, modifier: Modifier = Modifier) {
    val window = LocalWindowInfo.current.containerSize.height
    var top by remember { mutableIntStateOf(-1) }
    val known = top >= 0

    // Until the top is known the face is not drawn, so it does not show in a place it will leave
    EmptyList(
        onClear = onClear,
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { top = it.positionInWindow().y.roundToInt() }
            .then(if (known) Modifier.anchoredHeight(window - top) else Modifier.fillMaxSize())
            .alpha(if (known) 1f else 0f)
    )
}

// A height kept even when the parent has less room, with the content staying at the top and not centered in the room there is
private fun Modifier.anchoredHeight(height: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
    layout(placeable.width, minOf(height, constraints.maxHeight)) { placeable.place(0, 0) }
}

// The face at the end of a list, in the middle of what is left from the last block to the end of the list, drawn once that is known
@Composable
fun EmptyRest(listState: LazyListState, key: String, bottom: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val room by remember(listState, key) {
        derivedStateOf {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == key }
            if (item == null) -1 else info.viewportEndOffset - item.offset
        }
    }
    val known = room > 0

    EmptyList(
        onClear = null,
        modifier = modifier
            .then(if (known) Modifier.requiredHeight(with(density) { room.toDp() - bottom }) else Modifier)
            .alpha(if (known) 1f else 0f)
    )
}

// What a page says with no title: a face that changes, a friendly line and a way to take the filters back, in the middle of its place
@Composable
fun EmptyList(onClear: (() -> Unit)?, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens
    val (face, line) = rememberEmptyWords()

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding, vertical = dimens.spaceExtraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall, Alignment.CenterVertically)
    ) {
        Text(text = face, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Text(
            text = line,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onClear != null) {
            Text(
                text = stringResource(R.string.user_list_reset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClear).padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall)
            )
        }
    }
}
