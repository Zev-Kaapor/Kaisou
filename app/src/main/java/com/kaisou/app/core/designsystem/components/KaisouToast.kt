package com.kaisou.app.core.designsystem.components

// Compose animations and specifications
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
// Coroutines and reactive flows
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
// Project resources
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme

// What a notice says: its color and icon, which can be a failure or another, and an id to tell it from the next
data class ToastData(
    val message: String,
    val subtitle: String? = null,
    val isError: Boolean = false,
    val icon: ImageVector? = null,
    // A notice of a wait stays until this moment and says the seconds that are left
    val untilMillis: Long? = null,
    val countdown: ((Int) -> String)? = null,
    val id: Long = System.nanoTime()
)

// The notices of the app, any place shows one with a single call and they are drawn over the whole screen by the host
object Toasts {
    private val mutableCurrent = MutableStateFlow<ToastData?>(null)
    val current: StateFlow<ToastData?> = mutableCurrent.asStateFlow()

    // Shows a notice in place of the one that is on, from any thread
    fun show(message: String, subtitle: String? = null, isError: Boolean = false, icon: ImageVector? = null) {
        mutableCurrent.value = ToastData(message, subtitle, isError, icon)
    }

    // The notice of a wait, which stays under the others until it ends, and the end of the one the user put away
    private val mutableHeld = MutableStateFlow<ToastData?>(null)
    val held: StateFlow<ToastData?> = mutableHeld.asStateFlow()

    @Volatile
    private var putAwayUntil = 0L

    // Keeps a notice of a wait on screen until the moment given, a longer wait taking the place of a shorter one, from any thread
    fun hold(message: String, untilMillis: Long, isError: Boolean = false, countdown: (Int) -> String) {
        if (untilMillis <= putAwayUntil) return
        mutableHeld.update { on ->
            if (on?.untilMillis != null && on.untilMillis >= untilMillis) on else ToastData(message, isError = isError, untilMillis = untilMillis, countdown = countdown)
        }
    }

    // Takes a notice away, only when it is still the one on screen, a wait put away not coming back
    fun dismiss(id: Long) {
        mutableHeld.value?.takeIf { it.id == id }?.let { putAwayUntil = it.untilMillis ?: 0L }
        release(id)
    }

    // Takes a notice away because its time is over
    fun release(id: Long) {
        mutableCurrent.update { if (it?.id == id) null else it }
        mutableHeld.update { if (it?.id == id) null else it }
    }
}

// Draws the notice as an island at the top that comes down, opens, closes and goes up, a new notice taking its place
@Composable
fun ToastHost(modifier: Modifier = Modifier) {
    val current by Toasts.current.collectAsState()
    val held by Toasts.held.collectAsState()
    val toast = current ?: held

    // What the island holds, kept while it closes, and whether it is shown and whether it is open
    var shown by remember { mutableStateOf<ToastData?>(null) }
    var isVisible by remember { mutableStateOf(false) }
    var isOpen by remember { mutableStateOf(false) }

    LaunchedEffect(toast?.id) {
        val next = toast
        if (next == null) {
            // The island closes to the pill and then leaves
            isOpen = false
            delay(IslandCloseMillis)
            if (Toasts.current.value == null && Toasts.held.value == null) isVisible = false
            return@LaunchedEffect
        }

        shown = next.at(System.currentTimeMillis())
        if (!isVisible) {
            // It comes as the small pill and opens a moment after
            isVisible = true
            isOpen = false
            delay(IslandPeekMillis)
        }
        isOpen = true
        val until = next.untilMillis
        if (until == null) {
            delay(ToastMillis.toLong())
        } else {
            // The seconds go down until the wait ends, each change made when its second turns
            var left = until - System.currentTimeMillis()
            while (left > 0) {
                shown = next.at(until - left)
                delay((left - 1) % MillisPerSecond + 1)
                left = until - System.currentTimeMillis()
            }
        }
        Toasts.release(next.id)
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val openWidth = maxWidth * ToastWidthFraction

        AnimatedVisibility(
            visible = isVisible,
            enter = slideInVertically(tween(IslandSlideMillis)) { -it * 2 } + fadeIn(tween(IslandSlideMillis)),
            exit = slideOutVertically(tween(IslandSlideMillis)) { -it * 2 } + fadeOut(tween(IslandSlideMillis)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top = ToastTop)
        ) {
            shown?.let { data -> Island(data = data, isOpen = isOpen, openWidth = openWidth, onDismiss = { Toasts.dismiss(data.id) }) }
        }
    }
}

// The notice as it reads at a moment, a wait saying the seconds left of it
private fun ToastData.at(nowMillis: Long): ToastData {
    val until = untilMillis ?: return this
    val seconds = ((until - nowMillis + MillisPerSecond - 1) / MillisPerSecond).toInt().coerceAtLeast(1)
    return copy(subtitle = countdown?.invoke(seconds))
}

// The island, the round mark of what happened that stays and the words that appear when it opens
@Composable
private fun Island(data: ToastData, isOpen: Boolean, openWidth: Dp, onDismiss: () -> Unit) {
    val container = KaisouTheme.colors.veil
    val content = KaisouTheme.colors.onMedia
    val accent = if (data.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val icon = data.icon ?: if (data.isError) KaisouIcons.Close else KaisouIcons.Check

    // The width of the words, as the widest of their lines in the most room the island has, so it opens to what it says
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val messageStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
    val subtitleStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TabularFigures)
    val maxTextWidth = openWidth - ToastPaddingX * 2 - ToastBadge - ToastGap
    val textWidth = remember(data.message, data.subtitle, maxTextWidth, messageStyle, subtitleStyle) {
        val limit = Constraints(maxWidth = with(density) { maxTextWidth.roundToPx() })
        val message = measurer.measure(AnnotatedString(data.message), messageStyle, TextOverflow.Ellipsis, true, 2, constraints = limit).size.width
        val subtitle = data.subtitle?.let { measurer.measure(AnnotatedString(it), subtitleStyle, TextOverflow.Ellipsis, true, 3, constraints = limit).size.width } ?: 0
        with(density) { (maxOf(message, subtitle) + 1).toDp() }
    }
    val fittedWidth = (ToastPaddingX * 2 + ToastBadge + ToastGap + textWidth).coerceIn(ToastOpenMinWidth, openWidth)

    val width by animateDpAsState(
        targetValue = if (isOpen) fittedWidth else ToastClosedWidth,
        animationSpec = spring(dampingRatio = ToastBounce, stiffness = Spring.StiffnessMediumLow),
        label = "IslandWidth"
    )

    // The mark goes from the middle of the dot to the start as it opens, never narrower than itself
    val markStart by animateDpAsState(
        targetValue = if (isOpen) ToastPaddingX else (ToastClosedWidth - ToastBadge) / 2,
        animationSpec = spring(dampingRatio = ToastBounce, stiffness = Spring.StiffnessMediumLow),
        label = "IslandMark"
    )
    val markAlpha by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = tween(ToastMarkMillis, delayMillis = if (isOpen) ToastTextDelayMillis / 2 else 0),
        label = "IslandMarkAlpha"
    )
    val swipe = with(LocalDensity.current) { ToastSwipe.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .graphicsLayer { translationY = drag }
            .width(width)
            .animateContentSize(spring(dampingRatio = ToastBounce, stiffness = Spring.StiffnessMediumLow))
            .heightIn(min = ToastClosedHeight)
            .clip(RoundedCornerShape(ToastCorner))
            .background(container)
            .border(ToastBorder, content.copy(alpha = ToastBorderAlpha), RoundedCornerShape(ToastCorner))
            .pointerInput(data.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (drag < -swipe) onDismiss()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onVerticalDrag = { _, amount -> drag = (drag + amount).coerceAtMost(0f) }
                )
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = markStart, end = ToastPaddingX, top = ToastPaddingY, bottom = ToastPaddingY)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .requiredSize(ToastBadge)
                    .graphicsLayer { alpha = markAlpha }
                    .clip(CircleShape)
                    .background(accent.copy(alpha = ToastBadgeAlpha))
                    .border(ToastBorder, accent.copy(alpha = ToastBadgeBorderAlpha), CircleShape)
            ) {
                // The mark changes with a fade when a notice takes the place of another
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = { fadeIn(tween(ToastMarkMillis)) togetherWith fadeOut(tween(ToastMarkMillis)) },
                    label = "IslandMark"
                ) { shownIcon ->
                    Icon(
                        imageVector = shownIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(ToastBadgeIcon)
                    )
                }
            }

            // The words come in once the island has begun to open and leave first when it closes
            AnimatedVisibility(
                visible = isOpen,
                enter = fadeIn(tween(ToastTextMillis, delayMillis = ToastTextDelayMillis)),
                exit = fadeOut(tween(ToastTextExitMillis))
            ) {
                Row {
                    Spacer(modifier = Modifier.width(ToastGap))
                    Column(modifier = Modifier.requiredWidth(textWidth)) {
                        AnimatedContent(
                            targetState = data.message to data.subtitle,
                            transitionSpec = { fadeIn(tween(ToastMarkMillis)) togetherWith fadeOut(tween(ToastMarkMillis)) },
                            // The seconds of a wait change in place, without the fade of a new notice
                            contentKey = { it.first },
                            label = "IslandText"
                        ) { (message, subtitle) ->
                            Column {
                                Text(
                                    text = message,
                                    style = messageStyle,
                                    color = content,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                subtitle?.let {
                                    Text(
                                        text = it,
                                        style = subtitleStyle,
                                        color = content.copy(alpha = ToastSubtitleAlpha),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = ToastSubtitleTop)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// How long it stays open, waits as the pill, takes to close, comes down and goes up, and how its parts fade
private const val ToastMillis = 3000
private const val MillisPerSecond = 1000L
private const val IslandPeekMillis = 220L
private const val IslandCloseMillis = 320L
private const val IslandSlideMillis = 320
private const val ToastMarkMillis = 180
private const val ToastTextMillis = 220
private const val ToastTextDelayMillis = 120
private const val ToastTextExitMillis = 90

// How it is built, the width it opens to, how it springs, the room around it and inside it, and the alphas of its parts
private const val ToastWidthFraction = 0.92f
private const val ToastBounce = 0.72f
private val ToastTop = 10.dp
private val ToastClosedWidth = 44.dp
private val ToastOpenMinWidth = 150.dp
private val ToastClosedHeight = 44.dp
private val ToastCorner = 30.dp
private val ToastBorder = 0.5.dp
private val ToastPaddingX = 12.dp
private val ToastPaddingY = 8.dp
private val ToastBadge = 28.dp
private val ToastBadgeIcon = 16.dp
private val ToastGap = 12.dp
private val ToastSubtitleTop = 2.dp
private val ToastSwipe = 36.dp

// Figures of one width, so the island does not shake while seconds go down
private const val TabularFigures = "tnum"

// How strong the colors of the border, the badge and the subtitle are
private const val ToastBorderAlpha = 0.16f
private const val ToastBadgeAlpha = 0.16f
private const val ToastBadgeBorderAlpha = 0.24f
private const val ToastSubtitleAlpha = 0.62f
