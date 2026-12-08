package com.kaisou.app.features.home.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
// Project resources
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import androidx.compose.ui.text.style.TextOverflow

// A text of AniList with the spoilers between ~! and !~ covered until touched, the rest having its markers resolved
@Composable
fun SpoilerText(
    text: String,
    style: TextStyle,
    color: Color,
    linkColor: Color,
    headingSize: TextUnit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    fillWidth: Boolean = true
) {
    val cover = KaisouTheme.colors.skeleton

    // The covers that were opened, by their place in the text, which stay when the phone is turned
    var opened by rememberSaveable { mutableStateOf(listOf<Int>()) }

    val rendered = remember(text, opened, cover, linkColor) {
        spoilerAnnotated(text, linkColor, headingSize, cover, opened) { index -> opened = if (index in opened) opened - index else opened + index }
    }
    Text(text = rendered, style = style, color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = if (fillWidth) modifier.fillMaxWidth() else modifier)
}

// The text with the spoilers covered until touched, the covers in the list shown, and the rest with its markers resolved
internal fun spoilerAnnotated(
    text: String,
    linkColor: Color,
    headingSize: TextUnit,
    cover: Color,
    opened: List<Int>,
    onToggle: (Int) -> Unit
): AnnotatedString {
    val parts = split(StatusMarkdown.normalize(text))
    return buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (!part.spoiler) {
                append(StatusMarkdown.render(part.text, linkColor, headingSize))
            } else {
                val shown = index in opened
                val link = LinkAnnotation.Clickable(tag = "spoiler-$index") { onToggle(index) }
                // A spoiler has its marks resolved as the rest of the text, as on the site
                val inner = StatusMarkdown.render(part.text, linkColor, headingSize)
                withLink(link) {
                    // Covered, the words have the color of the block, so only the block shows
                    if (shown) withStyle(SpanStyle(background = cover)) { append(inner) } else withStyle(SpanStyle(color = cover, background = cover)) { append(inner.text) }
                }
            }
        }
    }
}

// A part of a text, with whether it is a spoiler
private class Part(val text: String, val spoiler: Boolean)

private val Spoiler = Regex("~!(.+?)!~", RegexOption.DOT_MATCHES_ALL)

// The text cut in the pieces that are open and the ones that are covered, in order
private fun split(text: String): List<Part> {
    val parts = mutableListOf<Part>()
    var from = 0
    Spoiler.findAll(text).forEach { match ->
        if (match.range.first > from) parts += Part(text.substring(from, match.range.first), spoiler = false)
        parts += Part(match.groupValues[1], spoiler = true)
        from = match.range.last + 1
    }
    if (from < text.length) parts += Part(text.substring(from), spoiler = false)
    return parts
}
