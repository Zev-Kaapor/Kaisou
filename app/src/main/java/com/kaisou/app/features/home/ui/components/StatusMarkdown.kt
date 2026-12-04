package com.kaisou.app.features.home.ui.components

// Compose text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

// The formats of the text of AniList that the editor offers, in the order of the two rows of buttons
enum class MarkdownFormat(val syntax: String, val offset: Int, val asksAddress: Boolean = false) {
    Bold("****", 2),
    Italic("**", 1),
    Strikethrough("~~~~", 2),
    Spoiler("~!!~", 2),
    Link("[link](%s)", 0, asksAddress = true),
    Image("img(%s)", 0, asksAddress = true),
    Youtube("youtube(%s)", 0, asksAddress = true),
    OrderedList("1. ", 3),
    UnorderedList("- ", 2),
    Heading("# ", 2),
    Center("~~~~~~", 3),
    Quote("> ", 2),
    Code("``", 1),
    Video("webm(%s)", 0, asksAddress = true)
}

// A text of AniList cut in parts shown each in its way: text, picture, and video, a picture with the width it was asked
sealed interface MarkdownBlock {
    // A part of text
    data class Text(val text: String) : MarkdownBlock

    // A picture, with the width asked, whether it is in percent, whether it stood in a centered part and the address it opens
    data class Image(val url: String, val width: Int? = null, val percent: Boolean = false, val centered: Boolean = false, val link: String? = null) : MarkdownBlock

    // A line across the text, as three dashes make
    data object Rule : MarkdownBlock

    // A video, and whether it is from YouTube
    data class Video(val url: String, val youtube: Boolean) : MarkdownBlock
}

// What the editor does with the text of AniList: puts a format in it, shows it styled while it is typed, and shows it as the site will
object StatusMarkdown {
    // Wraps a selection in the syntax, or turns it into a list, or puts the syntax at the cursor, asking an address when needed
    fun apply(value: TextFieldValue, format: MarkdownFormat, address: String? = null): TextFieldValue {
        val text = value.text
        val start = value.selection.min
        val end = value.selection.max
        val selected = text.substring(start, end)

        val inserted: String
        val cursor: Int
        when {
            format.asksAddress -> {
                inserted = format.syntax.replace("%s", address.orEmpty())
                cursor = inserted.length
            }
            selected.isEmpty() -> {
                inserted = format.syntax
                cursor = format.offset
            }
            format == MarkdownFormat.UnorderedList -> {
                inserted = selected.lines().joinToString("\n") { "- $it" }
                cursor = inserted.length
            }
            format == MarkdownFormat.OrderedList -> {
                inserted = selected.lines().mapIndexed { index, line -> "${index + 1}. $line" }.joinToString("\n")
                cursor = inserted.length
            }
            else -> {
                inserted = format.syntax.substring(0, format.offset) + selected + format.syntax.substring(format.offset)
                cursor = inserted.length
            }
        }
        return TextFieldValue(text.replaceRange(start, end, inserted), TextRange(start + cursor))
    }

    // The same text with the markers faint and what is between them styled. Nothing is taken out, so the cursor stays where it is
    fun highlight(text: String, marker: Color, quote: Color): AnnotatedString = buildAnnotatedString {
        append(text)
        for (inline in Inlines) {
            inline.regex.findAll(text).forEach { match ->
                val inner = match.groups[1] ?: return@forEach
                if (inner.range.isEmpty()) return@forEach
                addStyle(SpanStyle(color = marker), match.range.first, inner.range.first)
                addStyle(SpanStyle(color = marker), inner.range.last + 1, match.range.last + 1)
                inline.style?.let { addStyle(it, inner.range.first, inner.range.last + 1) }
            }
        }
        QuoteLine.findAll(text).forEach { addStyle(SpanStyle(color = quote, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1) }
        HeadingLine.findAll(text).forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1) }
    }

    // The text cut where a picture, a video or a line across is, each one a part of its own. The text between them keeps its lines
    fun blocks(whole: String): List<MarkdownBlock> {
        val text = apartMedia(tidy(whole))
        val result = mutableListOf<MarkdownBlock>()
        var cursor = 0
        MediaMarkup.findAll(text).forEach { match ->
            // A picture that stood in a centered part has the mark of it right before, which is not part of the text
            val centered = match.range.first > 0 && text[match.range.first - 1] == CenterMark
            addText(result, text.substring(cursor, match.range.first - if (centered) 1 else 0))
            val kind = match.groupValues[1].lowercase()
            val size = match.groupValues[2]
            val url = match.groupValues[3].trim()
            cursor = match.range.last + 1

            // The address a picture opens, which was around it, comes right after it between two marks
            val link = LinkAfter.find(text, cursor)?.takeIf { it.range.first == cursor }
            if (link != null) cursor = link.range.last + 1
            result += if (kind == "img") {
                MarkdownBlock.Image(url, size.trimEnd('%').toIntOrNull()?.takeIf { it > 0 }, size.endsWith("%"), centered, link?.groupValues?.get(1))
            } else {
                MarkdownBlock.Video(url, youtube = kind == "youtube")
            }
        }
        addText(result, text.substring(cursor))
        return result
    }

    // Adds a part of text to the blocks, cut where a line across is, the empty pieces left out
    private fun addText(result: MutableList<MarkdownBlock>, text: String) {
        text.split(RuleLine).forEachIndexed { index, piece ->
            if (index > 0) result += MarkdownBlock.Rule
            piece.trim().takeIf { it.isNotEmpty() }?.let { result += MarkdownBlock.Text(it) }
        }
    }

    // Moves inside a centered part what is written around it, a title mark, an italic or a bold, and keeps the link of a picture
    private fun tidy(text: String): String {
        val titled = TitleBeforeCenter.replace(text) { "~~~${it.groupValues[1]} " }
        val marked = MarkedCenter.replace(titled) { match ->
            val (mark, inner, closing) = match.destructured
            if (mark.isEmpty() || closing.isEmpty()) match.value else "~~~" + markText(inner, mark) + "~~~"
        }
        return LinkedMedia.replace(marked) { "${it.groupValues[1]}$LinkMark${it.groupValues[2].trim()}$LinkMark" }
    }

    // Puts a mark around each piece of text between the pictures and videos of a part, the pictures left as they are
    private fun markText(inner: String, mark: String): String {

        // Puts the mark around a piece that has words
        fun wrap(piece: String): String = piece.trim().let { if (it.isEmpty()) piece else " $mark$it$mark " }
        val result = StringBuilder()
        var cursor = 0
        MediaMarkup.findAll(inner).forEach { media ->
            result.append(wrap(inner.substring(cursor, media.range.first))).append(media.value)
            cursor = media.range.last + 1
        }
        return result.append(wrap(inner.substring(cursor))).toString()
    }

    // A centered part with a picture or video is cut so the media stands alone and the rest stays centered, each in its own ~~~
    private fun apartMedia(text: String): String = CenterBlock.replace(text) { center ->
        val inner = center.groupValues[1]
        if (!MediaMarkup.containsMatchIn(inner)) {
            center.value
        } else {
            buildString {
                var cursor = 0
                MediaMarkup.findAll(inner).forEach { media ->
                    inner.substring(cursor, media.range.first).trim().takeIf { it.isNotEmpty() }?.let { append("~~~").append(it).append("~~~\n") }
                    append(CenterMark).append(media.value).append('\n')
                    cursor = media.range.last + 1
                }

                // The address of the last picture stays right after it
                val tail = inner.substring(cursor)
                val link = LinkAfter.find(tail)?.takeIf { it.range.first == 0 }
                if (link != null) {
                    if (isNotEmpty()) setLength(length - 1)
                    append(link.value).append('\n')
                }
                tail.substring(link?.value?.length ?: 0).trim().takeIf { it.isNotEmpty() }?.let { append("~~~").append(it).append("~~~") }
            }.trimEnd('\n')
        }
    }

    // A part of text as the site shows it: markers resolved, links opening, and only what is between ~~~ and ~~~ centered
    fun render(text: String, link: Color, heading: TextUnit): AnnotatedString = buildAnnotatedString {
        var cursor = 0
        CenterBlock.findAll(text).forEach { match ->
            // A paragraph starts on its own line, so only the line break that ends the line is not added
            lines(text.substring(cursor, match.range.first).removeSuffix("\n"), link, heading)
            withStyle(ParagraphStyle(textAlign = TextAlign.Center)) { lines(match.groupValues[1].trim('\n'), link, heading) }
            cursor = match.range.last + 1

            // The empty lines left after it make no space, as on the site
            BlankLines.find(text, cursor)?.takeIf { it.range.first == cursor }?.let { cursor = it.range.last + 1 }
        }
        lines(text.substring(cursor), link, heading)
    }

    // The lines of a text, each one as what it is: a quote, a title, an item of a list or a line of text
    private fun AnnotatedString.Builder.lines(text: String, link: Color, heading: TextUnit) {
        // The lines that follow one another are a paragraph, its marks resolved together, since an italic can end in the next line
        val paragraph = mutableListOf<String>()
        var first = true
        var titled = false

        // Adds a line break unless it is the first
        fun lineBreak() {
            if (!first) append("\n")
            first = false
        }

        // Resolves the paragraph that was gathered and clears it
        fun flush() {
            if (paragraph.isEmpty()) return
            lineBreak()
            inline(paragraph.joinToString("\n"), link)
            paragraph.clear()
        }
        text.lines().forEach { line ->
            // The empty lines right under a title are left out
            if (titled && line.isBlank()) return@forEach
            titled = HeadingLine.matches(line)
            when {
                line.startsWith(">") -> {
                    flush()
                    lineBreak()
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(line.removePrefix(">").trimStart(), link) }
                }
                HeadingLine.matches(line) -> {
                    flush()
                    lineBreak()

                    // The first title is the biggest, the second a little less, and the rest the size of a title
                    val level = line.takeWhile { it == '#' }.length
                    val size = heading * (if (level == 1) FirstTitle else if (level == 2) SecondTitle else 1f)
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = size)) { inline(line.replace(HeadingMark, ""), link) }
                }
                BulletMarks.any { line.startsWith(it) } -> {
                    flush()
                    lineBreak()
                    append("2022 ")
                    inline(line.drop(BulletLength), link)
                }
                line.isEmpty() -> {
                    flush()
                    lineBreak()
                }
                else -> paragraph += line
            }
        }
        flush()
    }

    // A line with its markers resolved, the nearest one first and what is inside it resolved the same way
    private fun AnnotatedString.Builder.inline(text: String, link: Color) {
        val linkStyle = TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))
        var cursor = 0
        while (cursor < text.length) {
            val next = Inlines.mapNotNull { inline -> inline.regex.find(text, cursor)?.let { inline to it } }.minByOrNull { it.second.range.first }
            if (next == null) {
                append(text.substring(cursor))
                break
            }
            val (inline, match) = next
            append(text.substring(cursor, match.range.first))
            val inner = match.groupValues[1]
            when (inline.kind) {
                Kind.Emphasis -> withStyle(inline.style ?: SpanStyle()) { inline(inner, link) }
                Kind.Link -> withLink(LinkAnnotation.Url(match.groupValues[2].trim(), linkStyle)) { inline(inner, link) }
                Kind.Url -> withLink(LinkAnnotation.Url(inner, linkStyle)) { append(inner) }
                Kind.Media -> Unit
            }
            cursor = match.range.last + 1
        }
    }

    // The kinds of marker of the text
    private enum class Kind { Emphasis, Link, Url, Media }

    // A marker of the text, with what is inside it in the first group
    private class Inline(val regex: Regex, val kind: Kind, val style: SpanStyle?)

    private val Inlines = listOf(
        Inline(Regex("~~~([^~]+)~~~"), Kind.Emphasis, null),
        Inline(Regex("~!([^!]+)!~"), Kind.Emphasis, SpanStyle(background = Color(0x40FFFFFF))),
        // What is inside a mark can go over a line break, but not over an empty line, which ends the paragraph
        Inline(Regex("~~((?:[^~\\n]|\\n(?!\\n))+)~~"), Kind.Emphasis, SpanStyle(textDecoration = TextDecoration.LineThrough)),
        Inline(Regex("\\*\\*((?:[^*\\n]|\\n(?!\\n))+)\\*\\*"), Kind.Emphasis, SpanStyle(fontWeight = FontWeight.Bold)),
        Inline(Regex("(?<!\\*)\\*((?:[^*\\n]|\\n(?!\\n))+)\\*(?!\\*)"), Kind.Emphasis, SpanStyle(fontStyle = FontStyle.Italic)),
        Inline(Regex("__((?:[^_\\n]|\\n(?!\\n))+)__"), Kind.Emphasis, SpanStyle(fontWeight = FontWeight.Bold)),
        Inline(Regex("(?<![\\w_])_((?:[^_\\n]|\\n(?!\\n))+)_(?![\\w_])"), Kind.Emphasis, SpanStyle(fontStyle = FontStyle.Italic)),
        Inline(Regex("`([^`\\n]+)`"), Kind.Emphasis, SpanStyle(background = Color(0x30FFFFFF), fontFamily = FontFamily.Monospace)),
        Inline(Regex("\\[([^\\]\\n]+)]\\(([^)\\n]*)\\)"), Kind.Link, null),
        Inline(Regex("(?i)(img|webm|youtube)\\d*%?\\(([^)\\n]*)\\)"), Kind.Media, null),
        Inline(Regex("(https?://[^\\s)\\]]+)"), Kind.Url, null)
    )

    // The kind, the width asked and the address of a picture or video, and the mark before one in a centered part
    private val MediaMarkup = Regex("(?i)(img|webm|youtube)(\\d*%?)\\(([^)\\n]*)\\)")

    // Mark put before a picture or video that stood in a centered part
    private const val CenterMark = '\u0001'
    private val QuoteLine = Regex("(?m)^>.*$")
    private val HeadingLine = Regex("(?m)^#{1,5}(?!#)[ \\t]*\\S.*$")
    private val HeadingMark = Regex("^#{1,5}[ \\t]*")
    private val CenterBlock = Regex("~~~([\\s\\S]+?)~~~")
    private val BlankLines = Regex("(?:[ \\t]*\\n)+")

    // A line across, a title mark or an italic or bold around a centered part, a link around a picture and the link kept after it
    private val RuleLine = Regex("(?m)^[ \\t]*(?:-{3,}|\\*{3,}|_{3,})[ \\t]*$")
    private val TitleBeforeCenter = Regex("(?m)^[ \\t]*(#{1,5})[ \\t]*~~~")
    private val MarkedCenter = Regex("(?:(?<!\\S)(__|\\*\\*|_|\\*))?~~~([\\s\\S]+?)~~~(\\1)?")
    private val LinkedMedia = Regex("\\[\\s*((?i:img|webm|youtube)\\d*%?\\([^)\\n]*\\))\\s*]\\(([^)\\n]*)\\)")
    private val LinkMark = '\u0002'
    private val LinkAfter = Regex("\u0002([^\u0002]*)\u0002")

    // The sizes of the first and second titles beside the others, and the marks that start an item of a list
    private val FirstTitle = 1.35f
    private val SecondTitle = 1.15f
    private val BulletMarks = listOf("- ", "* ", "+ ")
    private val BulletLength = 2
}
