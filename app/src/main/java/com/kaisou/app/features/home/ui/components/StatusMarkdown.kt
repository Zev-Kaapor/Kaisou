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
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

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

    // A picture: the width asked, whether in percent, whether centered, the address it opens and whether it was a spoiler
    data class Image(
        val url: String,
        val width: Int? = null,
        val percent: Boolean = false,
        val centered: Boolean = false,
        val link: String? = null,
        val spoiler: Boolean = false
    ) : MarkdownBlock

    // A line with pictures among its words or side by side, which stay together in a row as on the site, centered when their part was
    data class Line(val parts: List<MarkdownBlock>, val centered: Boolean) : MarkdownBlock

    // A line across the text, as three dashes make
    data object Rule : MarkdownBlock

    // A video, whether it is from YouTube and whether it was a spoiler
    data class Video(val url: String, val youtube: Boolean, val spoiler: Boolean = false) : MarkdownBlock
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
                if (inner.range.isEmpty() || inline.kind == Kind.Mention) return@forEach
                addStyle(SpanStyle(color = marker), match.range.first, inner.range.first)
                addStyle(SpanStyle(color = marker), inner.range.last + 1, match.range.last + 1)
                inline.style?.let { addStyle(it, inner.range.first, inner.range.last + 1) }
            }
        }
        QuoteLine.findAll(text).forEach { addStyle(SpanStyle(color = quote, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1) }
        HeadingLine.findAll(text).forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1) }
    }

    // The text cut where a line with a picture or a video is, or a line across, each one a part of its own
    fun blocks(whole: String): List<MarkdownBlock> {
        val result = mutableListOf<MarkdownBlock>()
        val words = StringBuilder()

        // The lines with no picture or video are gathered, to be cut at the lines across
        fun flush() {
            addText(result, words.toString())
            words.clear()
        }
        apartMedia(spreadEmphasis(coverSpoilerMedia(tidy(normalize(whole))))).split("\n").forEach { line ->
            val parts = mediaParts(line)
            if (parts == null) {
                words.append(line).append('\n')
            } else {
                flush()
                result += placed(parts)
            }
        }
        flush()
        return result
    }

    // The code of a YouTube video in its address, null when it is not in it
    fun youtubeId(address: String): String? = YoutubeCode.find(address)?.groupValues?.get(1)

    // The picture a YouTube video shows before it is played, from its address, null when the code of the video is not in it
    fun youtubeThumbnail(address: String): String? = youtubeId(address)?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }

    // The pieces of a line that has a picture or a video, in their order, null when it has none
    private fun mediaParts(line: String): List<MarkdownBlock>? {
        val found = MediaMarkup.findAll(line).toList()
        if (found.isEmpty()) return null
        val parts = mutableListOf<MarkdownBlock>()
        var cursor = 0
        found.forEach { match ->
            // A picture that stood in a centered part has the mark of it right before, which is not part of the text
            val centered = match.range.first > 0 && line[match.range.first - 1] == CenterMark
            line.substring(cursor, match.range.first - if (centered) 1 else 0).trim().takeIf { it.isNotEmpty() }?.let { parts += MarkdownBlock.Text(it) }
            val kind = match.groupValues[1].lowercase()
            val spoiler = match.groupValues[2].isNotEmpty()
            val size = match.groupValues[3]
            val url = match.groupValues[4].trim().let { address ->
                when {
                    // A picture from an address with no lock is asked with it, and a video of YouTube may be only its code
                    kind == "img" -> address.replaceFirst(Insecure, "https://")
                    kind == "youtube" && !address.startsWith("http", ignoreCase = true) -> "https://www.youtube.com/watch?v=$address"
                    else -> address
                }
            }
            cursor = match.range.last + 1

            // The address a picture opens, which was around it, comes right after it between two marks
            val link = LinkAfter.find(line, cursor)?.takeIf { it.range.first == cursor }
            if (link != null) cursor = link.range.last + 1
            parts += if (kind == "img") {
                MarkdownBlock.Image(url, size.trimEnd('%').toIntOrNull()?.takeIf { it > 0 }, size.endsWith("%"), centered, link?.groupValues?.get(1), spoiler)
            } else {
                MarkdownBlock.Video(url, youtube = kind == "youtube", spoiler = spoiler)
            }
        }
        line.substring(cursor).trim().takeIf { it.isNotEmpty() }?.let { parts += MarkdownBlock.Text(it) }
        return parts
    }

    // The pieces of a line as blocks: words and pictures of one line stay together in a row, a video and a lone picture stand alone
    private fun placed(parts: List<MarkdownBlock>): List<MarkdownBlock> {
        if (parts.size < 2 || parts.any { it is MarkdownBlock.Video }) return parts
        val centered = parts.any { it is MarkdownBlock.Image && it.centered || it is MarkdownBlock.Text && it.text.startsWith("~~~") }
        return listOf(MarkdownBlock.Line(parts, centered))
    }

    // Adds a part of text to the blocks, cut where a line across is, the empty pieces left out
    private fun addText(result: MutableList<MarkdownBlock>, text: String) {
        text.split(RuleLine).forEachIndexed { index, piece ->
            if (index > 0) result += MarkdownBlock.Rule
            piece.trim().takeIf { it.isNotEmpty() }?.let { result += MarkdownBlock.Text(it) }
        }
    }

    // What the site accepts besides its own marks: HTML tags, the picture of the markdown and a title with a line under it
    fun normalize(text: String): String {
        var result = TildesAfterSpoiler.replace(TildesBeforeSpoiler.replace(text, "~~~ "), " ")
        result = MarkdownImage.replace(result) { " img(${it.groupValues[1]}) " }
        if (result.contains('<')) result = TildesAfterSpoiler.replace(TildesBeforeSpoiler.replace(htmlToMarks(result), "~~~ "), " ")
        result = Setext.replace(result) { "${"#".repeat(if (it.groupValues[2][0] == '=') 1 else 2)} ${it.groupValues[1]}" }
        if (result.contains("~!")) result = aroundSpoilers(CenteredSpoiler.replace(aroundSpoilers(result, EmphasisSpan)) { "~!~~~${it.groupValues[1]}~~~!~" }, CenterSpan)
        return result
    }

    // A mark around words that hold a spoiler goes around each piece instead, and inside the spoiler, so no mark is cut by the cover
    private fun aroundSpoilers(text: String, span: Regex): String {
        var result = text
        repeat(EmphasisPasses) {
            result = span.replace(result) { match ->
                val mark = match.groupValues[1]
                val inner = match.groupValues[2]
                if (!inner.contains("~!")) return@replace match.value
                buildString {
                    var cursor = 0
                    SpoilerSpan.findAll(inner).forEach { spoiler ->
                        append(markPiece(inner.substring(cursor, spoiler.range.first), mark))
                        append("~!").append(mark).append(spoiler.groupValues[1]).append(mark).append("!~")
                        cursor = spoiler.range.last + 1
                    }
                    append(markPiece(inner.substring(cursor), mark))
                }
            }
        }
        return result
    }

    // A piece of words in the mark, its spaces kept outside, and nothing to mark when it has only spaces or other marks
    private fun markPiece(piece: String, mark: String): String {
        val words = piece.trim()
        if (words.isEmpty() || words.all { it in PartMarks }) return piece
        return piece.substring(0, piece.indexOf(words)) + mark + words + mark + piece.substring(piece.indexOf(words) + words.length)
    }

    // The HTML tags the site accepts written as the marks the rest of the code reads
    private fun htmlToMarks(text: String): String {
        var result = HtmlPre.replace(text) { "\n```\n${it.groupValues[1]}\n```\n" }
        result = HtmlImage.replace(result) { tag ->
            val attributes = tag.groupValues[1]
            val source = HtmlSource.find(attributes)?.groupValues?.get(1) ?: return@replace ""
            val width = HtmlWidth.find(attributes)?.let { it.groupValues[1] + it.groupValues[2] }.orEmpty()
            " img$width($source) "
        }
        result = HtmlLink.replace(result) { tag ->
            val inner = tag.groupValues[2].trim()
            if (inner.contains("img", ignoreCase = true)) "[ $inner ](${tag.groupValues[1]})" else "[$inner](${tag.groupValues[1]})"
        }
        result = HtmlTint.replace(result) { "$TintMark${it.groupValues[1]}$TintMark" }
        result = HtmlSpoiler.replace(result) { "~!${it.groupValues[1]}!~" }
        result = HtmlAligned.replace(result) { tag ->
            val words = tag.groupValues[3]
            when (tag.groupValues[2].lowercase()) {
                "center" -> "~~~$words~~~"
                "right" -> "$AlignMark" + "r$words$AlignMark"
                "justify" -> "$AlignMark" + "j$words$AlignMark"
                else -> words
            }
        }
        result = HtmlQuote.replace(result) { quote -> "\n" + quote.groupValues[1].trim().lines().joinToString("\n") { "> $it" } + "\n" }
        result = HtmlHeading.replace(result) { "\n${"#".repeat(it.groupValues[1].toInt())} ${it.groupValues[2].trim()}\n" }
        result = HtmlCode.replace(result) { "$CodeMark${it.groupValues[1]}$CodeMark" }
        result = htmlLists(result)
        HtmlPairs.forEach { (pattern, mark) -> result = pattern.replace(result) { mark + it.groupValues[1] + mark } }
        result = HtmlAutoLink.replace(result) { it.groupValues[1] }
        result = HtmlLoose.replace(result) { if (it.value.startsWith("<br", ignoreCase = true)) "\n" else if (it.value.startsWith("<hr", ignoreCase = true)) "\n---\n" else "" }
        return HtmlBare.replace(result, "")
    }

    // The lists of HTML as the lines of a list, a number for each item of an ordered list and two spaces for each depth
    private fun htmlLists(text: String): String {
        val ordered = ArrayList<Boolean>()
        val counts = ArrayList<Int>()
        return HtmlListTag.replace(text) { tag ->
            val name = tag.groupValues[2].lowercase()
            val closing = tag.groupValues[1] == "/"
            when {
                name != "li" && !closing -> {
                    ordered += name == "ol"
                    counts += 0
                    "\n"
                }
                name != "li" -> {
                    if (ordered.isNotEmpty()) {
                        ordered.removeAt(ordered.lastIndex)
                        counts.removeAt(counts.lastIndex)
                    }
                    "\n"
                }
                closing -> ""
                else -> {
                    if (counts.isNotEmpty()) counts[counts.lastIndex]++
                    val label = if (ordered.lastOrNull() == true) "${counts.last()}." else "-"
                    "\n" + "  ".repeat((ordered.size - 1).coerceAtLeast(0)) + "$label "
                }
            }
        }
    }

    // The text with the letters written as codes made letters, the way the site shows them
    private fun decode(text: String): String = Entity.replace(text) { entity ->
        val name = entity.groupValues[1]
        val code = when {
            name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HexRadix)
            name.startsWith("#") -> name.drop(1).toIntOrNull()
            else -> Entities[name]
        }
        code?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: entity.value
    }

    // What goes on the screen for a piece of text: the codes made letters and the characters kept from the marks given back
    private fun plain(text: String): String = Kept.replace(decode(text)) { (it.value[0].code - KeptBase).toChar().toString() }

    // Moves inside a centered part what is written around it, a title mark, an italic or a bold, and keeps the link of a picture
    private fun tidy(text: String): String {
        val linked = LinkedMedia.replace(text) { "${it.groupValues[1]}$LinkMark${it.groupValues[2].trim()}$LinkMark" }
        val titled = TitleBeforeCenter.replace(linked) { "~~~${it.groupValues[1]} " }
        return MarkedCenter.replace(titled) { match ->
            val (mark, inner, closing) = match.destructured
            if (mark.isEmpty() || closing.isEmpty()) match.value else "~~~" + markText(inner, mark) + "~~~"
        }
    }

    // Puts a mark around each piece of text between the pictures and videos of a part, the pictures left as they are
    private fun markText(inner: String, mark: String): String {

        // Puts the mark around a piece that has words
        fun wrap(piece: String): String = piece.trim().let { if (it.isEmpty() || it.all { char -> char in PartMarks }) piece else " $mark$it$mark " }
        val result = StringBuilder()
        var cursor = 0
        MediaMarkup.findAll(inner).forEach { media ->
            result.append(wrap(inner.substring(cursor, media.range.first))).append(media.value)
            cursor = media.range.last + 1

            // The address a picture opens stays right after it
            LinkAfter.find(inner, cursor)?.takeIf { it.range.first == cursor }?.let {
                result.append(it.value)
                cursor = it.range.last + 1
            }
        }
        return result.append(wrap(inner.substring(cursor))).toString()
    }

    // A spoiler with media is cut so the media carry the mark of it and each piece of words keeps its own spoiler marks
    private fun coverSpoilerMedia(text: String): String = SpoilerSpan.replace(text) { span ->
        if (!MediaMarkup.containsMatchIn(span.groupValues[1])) return@replace span.value

        // A center around it goes back outside, and the marks of bold or italic go around each piece of words
        val trimmed = span.groupValues[1].trim()
        val centered = trimmed.length > CenterMarks.length * 2 && trimmed.startsWith(CenterMarks) && trimmed.endsWith(CenterMarks)
        val inner = spreadEmphasis(if (centered) trimmed.substring(CenterMarks.length, trimmed.length - CenterMarks.length) else span.groupValues[1])
        val covered = inner.split("\n").joinToString("\n") { line ->
            buildString {
                var cursor = 0
                MediaMarkup.findAll(line).forEach { media ->
                    append(spoiled(line.substring(cursor, media.range.first)))
                    append(media.groupValues[1]).append(SpoilerMark).append(media.groupValues[3]).append('(').append(media.groupValues[4]).append(')')
                    cursor = media.range.last + 1

                    // The address of a picture stays right after it
                    LinkAfter.find(line, cursor)?.takeIf { it.range.first == cursor }?.let {
                        append(it.value)
                        cursor = it.range.last + 1
                    }
                }
                append(spoiled(line.substring(cursor)))
            }
        }
        if (centered) "$CenterMarks $covered $CenterMarks" else covered
    }

    // Words between the media of a spoiler, in spoiler marks of their own, left alone when they are only spaces or the marks of a part
    private fun spoiled(words: String): String = if (words.all { it in PartMarks || it.isWhitespace() }) words else "~!${words.trim()}!~"

    // A bold, an italic or a strike around pictures or videos goes around each piece of words between them
    private fun spreadEmphasis(text: String): String = EmphasisSpan.replace(text) { span ->
        // What is inside is spread first, so a bold around an italic gets each piece in the two marks
        if (MediaMarkup.containsMatchIn(span.groupValues[2])) markText(spreadEmphasis(span.groupValues[2]), span.groupValues[1]) else span.value
    }

    // A centered part with a picture or video is cut so each line with media stands apart and the words stay centered
    private fun apartMedia(text: String): String = CenterBlock.replace(text) { center ->
        val inner = center.groupValues[1]
        if (!MediaMarkup.containsMatchIn(inner)) {
            center.value
        } else {
            val lines = mutableListOf<String>()
            val words = mutableListOf<String>()

            // The lines with no media that were gathered are centered together, as they were
            fun flush() {
                words.joinToString("\n").trim().takeIf { it.isNotEmpty() }?.let { lines += "~~~$it~~~" }
                words.clear()
            }
            inner.split("\n").forEach { line ->
                if (MediaMarkup.containsMatchIn(line)) {
                    flush()
                    lines += centeredMedia(line)
                } else {
                    words += line
                }
            }
            flush()
            lines.joinToString("\n")
        }
    }

    // A line of a centered part with media: each piece of words in its own ~~~ and each picture with the mark of its part
    private fun centeredMedia(line: String): String = buildString {
        var cursor = 0
        MediaMarkup.findAll(line).forEach { media ->
            append(centeredWords(line.substring(cursor, media.range.first)))
            append(CenterMark).append(media.value)
            cursor = media.range.last + 1

            // The address of a picture stays right after it
            LinkAfter.find(line, cursor)?.takeIf { it.range.first == cursor }?.let {
                append(it.value)
                cursor = it.range.last + 1
            }
        }
        append(centeredWords(line.substring(cursor)))
    }

    // Some words between ~~~ and ~~~ to be centered, nothing when there are none
    private fun centeredWords(words: String): String = words.trim().takeIf { it.isNotEmpty() }?.let { "~~~$it~~~ " }.orEmpty()

    // A part of text as the site shows it: markers resolved, links opening, and only what is between ~~~ and ~~~ centered
    fun render(text: String, link: Color, heading: TextUnit): AnnotatedString = buildAnnotatedString {
        var cursor = 0
        AlignBlock.findAll(text).forEach { match ->
            // A part centered with ~~~ or put at the end or justified with the mark of the tags of HTML
            val centered = match.groups[1] != null
            val inner = if (centered) match.groupValues[1] else match.groupValues[3]
            val align = if (centered) TextAlign.Center else if (match.groupValues[2] == "r") TextAlign.End else TextAlign.Justify

            // A paragraph starts on its own line, so only the line break that ends the line is not added
            lines(text.substring(cursor, match.range.first).removeSuffix("\n"), link, heading)
            withStyle(ParagraphStyle(textAlign = align)) { lines(inner.trim('\n'), link, heading, align) }
            cursor = match.range.last + 1

            // The empty lines left after it make no space, but the ones under the caption of a picture stay, which is not a title
            if (match.range.first == 0 && !HeadingLine.containsMatchIn(inner)) {
                if (text.startsWith("\n", cursor)) cursor++
            } else {
                BlankLines.find(text, cursor)?.takeIf { it.range.first == cursor }?.let { cursor = it.range.last + 1 }
            }
        }
        lines(text.substring(cursor), link, heading)
    }

    // The lines of a text, each one as what it is: a quote, a title, an item of a list or a line of text
    private fun AnnotatedString.Builder.lines(text: String, link: Color, heading: TextUnit, align: TextAlign = TextAlign.Unspecified) {
        // The lines that follow one another are a paragraph, its marks resolved together, since an italic can end in the next line
        val paragraph = mutableListOf<String>()
        var first = true
        var titled = false
        var afterParagraph = false

        // The number each depth of a list has reached, and whether the lines are between three backticks
        val numbers = IntArray(ListDepths)
        var fenced = false

        // Adds a line break unless it is the first or the line before was a paragraph, which ends on its own
        fun lineBreak() {
            if (!first && !afterParagraph) append("\n")
            first = false
            afterParagraph = false
        }

        // Resolves the paragraph that was gathered and clears it
        fun flush() {
            if (paragraph.isEmpty()) return
            lineBreak()
            inline(paragraph.joinToString("\n"), link)
            paragraph.clear()
        }
        text.lines().forEach { line ->
            // Between three backticks the lines show as written, in monospace
            if (line.trimStart().startsWith("```")) {
                flush()
                fenced = !fenced
                return@forEach
            }
            if (fenced) {
                lineBreak()
                withStyle(CodeStyle) { append(line) }
                return@forEach
            }

            // The empty lines right under a title are left out
            if (titled && line.isBlank()) return@forEach
            titled = HeadingLine.matches(line)
            val listItem = ListItem.matchEntire(line)
            if (listItem == null && line.isNotBlank()) numbers.fill(0)
            when {
                // Four spaces in front make a line of code, unless it is an item of a list moved in
                paragraph.isEmpty() && listItem == null && line.isNotBlank() && (line.startsWith("    ") || line.startsWith("\t")) -> {
                    lineBreak()
                    withStyle(CodeStyle) { append(line.removePrefix("    ").removePrefix("\t")) }
                }
                line.startsWith(">") -> {
                    flush()
                    val depth = line.takeWhile { it == '>' || it == ' ' }.count { it == '>' }
                    val quoted = line.dropWhile { it == '>' || it == ' ' }
                    if (depth <= 1) {
                        lineBreak()
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(quoted, link) }
                    } else {
                        // A quote inside a quote is a paragraph moved in for each one it is inside
                        first = false
                        withStyle(ParagraphStyle(textIndent = TextIndent((QuoteStep * (depth - 1)).em, (QuoteStep * (depth - 1)).em))) {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(quoted, link) }
                        }
                        afterParagraph = true
                    }
                }
                HeadingLine.matches(line) -> {
                    flush()
                    first = false

                    // The first title is the biggest, the second a little less, and the rest the size of a title
                    val level = line.takeWhile { it == '#' }.length
                    val size = heading * (if (level == 1) FirstTitle else if (level == 2) SecondTitle else 1f)

                    // A title is a paragraph of its own with the line height of its size, and the line break that ends it is not added
                    withStyle(ParagraphStyle(textAlign = align, lineHeight = size * TitleLineHeight)) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = size)) { inline(line.replace(HeadingMark, ""), link) }
                    }
                    afterParagraph = true
                }
                listItem != null -> {
                    flush()
                    first = false

                    // The numbers of a deeper list start over, and a list of numbers goes on from the first one written
                    val level = (listItem.groupValues[1].length / ListIndentSpaces).coerceAtMost(ListDepths - 1)
                    val mark = listItem.groupValues[2]
                    for (deeper in level + 1 until ListDepths) numbers[deeper] = 0
                    val label = if (mark[0].isDigit()) {
                        numbers[level] = if (numbers[level] == 0) mark.takeWhile { it.isDigit() }.toInt() else numbers[level] + 1
                        "${numbers[level]}."
                    } else {
                        numbers[level] = 0
                        Bullets[level % Bullets.size]
                    }

                    // An item is a paragraph moved in by its depth, with what wraps hanging under its words
                    withStyle(ParagraphStyle(textIndent = TextIndent((ListStep * level).em, (ListStep * level + ListHang).em))) {
                        append("$label ")
                        inline(listItem.groupValues[3], link)
                    }
                    afterParagraph = true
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

    // A line with its markers resolved, the characters written after a backslash kept from them
    private fun AnnotatedString.Builder.inline(text: String, link: Color) = resolve(Escaped.replace(text) { (KeptBase + it.groupValues[1][0].code).toChar().toString() }, link)

    // The marks of a line resolved, the nearest one first and what is inside it resolved the same way
    private fun AnnotatedString.Builder.resolve(text: String, link: Color) {
        val linkStyle = TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))
        var cursor = 0
        while (cursor < text.length) {
            val next = Inlines.mapNotNull { inline -> inline.regex.find(text, cursor)?.let { inline to it } }.minByOrNull { it.second.range.first }
            if (next == null) {
                append(plain(text.substring(cursor)))
                break
            }
            val (inline, match) = next
            append(plain(text.substring(cursor, match.range.first)))
            val inner = match.groupValues[1]
            when (inline.kind) {
                Kind.Emphasis -> withStyle(inline.style ?: SpanStyle()) { resolve(inner, link) }
                Kind.Tint -> withStyle(SpanStyle(color = link)) { resolve(inner, link) }
                Kind.Link -> withLink(LinkAnnotation.Url(match.groupValues[2].trim(), linkStyle)) { resolve(inner, link) }
                Kind.Url -> withLink(LinkAnnotation.Url(inner, linkStyle)) { append(inner) }
                Kind.Mention -> withLink(LinkAnnotation.Url("https://anilist.co/user/$inner", linkStyle)) { append("@$inner") }
                Kind.Media -> Unit
            }
            cursor = match.range.last + 1
        }
    }

    // The kinds of marker of the text
    private enum class Kind { Emphasis, Tint, Link, Url, Media, Mention }

    // A marker of the text, with what is inside it in the first group
    private class Inline(val regex: Regex, val kind: Kind, val style: SpanStyle?)

    // How code looks, in monospace over a faint background
    private val CodeStyle = SpanStyle(background = Color(0x30FFFFFF), fontFamily = FontFamily.Monospace)

    private val Inlines = listOf(
        Inline(Regex("~~~([^~]+)~~~"), Kind.Emphasis, null),
        Inline(Regex("~!([^!]+)!~"), Kind.Emphasis, SpanStyle(background = Color(0x40FFFFFF))),
        // What is inside a mark can go over a line break, but not over an empty line, which ends the paragraph
        Inline(Regex("~~((?:[^~\\n]|\\n(?!\\n))+)~~"), Kind.Emphasis, SpanStyle(textDecoration = TextDecoration.LineThrough)),
        Inline(Regex("\\*\\*((?:[^*\\n]|\\n(?!\\n))+)\\*\\*"), Kind.Emphasis, SpanStyle(fontWeight = FontWeight.Bold)),
        Inline(Regex("(?<!\\*)\\*((?:[^*\\n]|\\n(?!\\n))+)\\*(?!\\*)"), Kind.Emphasis, SpanStyle(fontStyle = FontStyle.Italic)),
        Inline(Regex("__((?:[^_\\n]|\\n(?!\\n))+)__"), Kind.Emphasis, SpanStyle(fontWeight = FontWeight.Bold)),
        Inline(Regex("(?<![\\w_])_((?:[^_\\n]|\\n(?!\\n))+)_(?![\\w_])"), Kind.Emphasis, SpanStyle(fontStyle = FontStyle.Italic)),
        Inline(Regex("`([^`\\n]+)`"), Kind.Emphasis, CodeStyle),
        Inline(Regex("$CodeMark([^$CodeMark]+)$CodeMark"), Kind.Emphasis, SpanStyle(fontFamily = FontFamily.Monospace)),
        Inline(Regex("$TintMark([^$TintMark]+)$TintMark"), Kind.Tint, null),
        Inline(Regex("\\[([^\\]\\n]+)]\\(([^)\\n]*)\\)"), Kind.Link, null),
        Inline(Regex("(?i)(img|webm|youtube)\\d*%?\\(([^)\\n]*)\\)"), Kind.Media, null),
        Inline(Regex("(https?://[^\\s)\\]]+)"), Kind.Url, null),
        // A person written with an at sign in front, which opens their page, as the site makes it
        Inline(Regex("(?<![\\w@/.])@([A-Za-z0-9_]{2,20})(?![\\w@])"), Kind.Mention, null)
    )

    // The code of a video of YouTube in its address, whether it is the short one, the one that watches or the one that embeds
    private val YoutubeCode = Regex("(?:youtu\\.be/|[?&]v=|embed/|shorts/|/v/)([A-Za-z0-9_-]{11})")

    // The kind, the width asked and the address of a picture or video, and the mark before one in a centered part
    private val MediaMarkup = Regex("(?i)(img|webm|youtube)($SpoilerMark?)(\\d*%?)\\(([^)\\n]*)\\)")

    // The marks of a spoiler that has media, which stay out of the text and go on the media, so the pictures are covered as the words
    private val SpoilerSpan = Regex("~!(.+?)!~", RegexOption.DOT_MATCHES_ALL)

    // Marks a media as one of a spoiler, between its name and its size
    private const val SpoilerMark = '\u0003'

    // Mark put before a picture or video that stood in a centered part
    private const val CenterMark = '\u0001'

    // Marks for a part put at the end or justified, a word of code, a link with no address and a character kept
    private const val AlignMark = '\u0004'
    private const val CodeMark = '\u0005'
    private const val TintMark = '\u0006'
    private const val KeptBase = 0xE000

    // A part centered, at the end or justified, the picture of the markdown, a title with a line under it and an address in brackets
    private val AlignBlock = Regex("~~~([\\s\\S]+?)~~~|$AlignMark([rj])([\\s\\S]+?)$AlignMark")
    private val MarkdownImage = Regex("(?<!(?<!~)~)!\\[[^\\]\\n]*]\\(([^)\\n]*)\\)")

    // The marks that wrap a part, a bold, an italic or a strike, and how many times they are looked for inside one another
    private const val PartMarks = "~*_"
    private const val CenterMarks = "~~~"
    private const val EmphasisPasses = 3
    private val EmphasisSpan = Regex("(\\*\\*|__|(?<!~)~~(?!~)|(?<![*\\w])\\*(?!\\*)|(?<![\\w_])_(?!_))((?:(?!\\1)[^\\n]|\\n(?!\\n))+?)\\1")
    // The marks of a center and of a spoiler written glued are pulled apart, and a center with only a spoiler goes inside it
    private val CenterSpan = Regex("(~~~)((?:(?!\\n\\n)[\\s\\S])+?)~~~")
    private val TildesBeforeSpoiler = Regex("~~~(?=~!)")
    private val TildesAfterSpoiler = Regex("(?<=!~)(?=~~~)")
    private val CenteredSpoiler = Regex("~~~[ \\t]*~!((?:(?!!~)[\\s\\S])+?)!~[ \\t]*~~~")
    private val Setext = Regex("(?m)^([^\\n#>*+\\-\\s][^\\n]*)\\n[ \\t]*(={2,}|-{2,})[ \\t]*$")
    private val HtmlAutoLink = Regex("<(https?://[^>\\s]+)>")
    private val Insecure = Regex("(?i)^http://")

    // The characters kept from the marks by a backslash, the codes of letters, and the ones the site knows by name
    private val Escaped = Regex("\\\\([\\\\`*_{}\\[\\]()#+.!~<>|-])")
    private val Kept = Regex("[-]")
    private val Entity = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);")
    private const val HexRadix = 16
    private val Entities = mapOf(
        "amp" to 38, "lt" to 60, "gt" to 62, "quot" to 34, "apos" to 39, "nbsp" to 160, "lpar" to 40, "rpar" to 41, "excl" to 33,
        "tilde" to 126, "ast" to 42, "lowbar" to 95, "lsqb" to 91, "rsqb" to 93, "num" to 35, "bsol" to 92, "hellip" to 8230,
        "mdash" to 8212, "ndash" to 8211, "copy" to 169, "hearts" to 9829
    )

    // The tags of HTML for the parts of a page, the ones that wrap a part and the ones that only leave a line or a word
    private val HtmlPre = Regex("(?is)<pre[^>]*>\\s*(.*?)\\s*</pre>")
    private val HtmlTint = Regex("(?is)<a\\b(?![^>]*\\bhref)[^>]*>(.*?)</a>")
    private val HtmlSpoiler = Regex("(?is)<div[^>]*\\brel\\s*=\\s*[\"']spoiler[\"'][^>]*>(.*?)</div>")
    private val HtmlAligned = Regex("(?is)<(p|div)\\b[^>]*\\balign\\s*=\\s*[\"']?(\\w+)[\"']?[^>]*>(.*?)</\\1>")
    private val HtmlQuote = Regex("(?is)<blockquote[^>]*>(.*?)</blockquote>")
    private val HtmlHeading = Regex("(?is)<h([1-5])[^>]*>(.*?)</h\\1>")
    private val HtmlCode = Regex("(?is)<code[^>]*>(.*?)</code>")
    private val HtmlListTag = Regex("(?i)<(/?)(ul|ol|li)\\b[^>]*>")
    private val HtmlBare = Regex("(?i)</?(?:p|div|u|span)\\b[^>]*>")

    // An item of a list: how far it is moved in, its mark and its words, and how the lists look
    private val ListItem = Regex("^( *)([-*+]|\\d+[.)])[ \\t]+(\\S.*)$")
    private const val ListIndentSpaces = 2
    private const val ListDepths = 6
    private val Bullets = listOf("\u2022", "\u25E6", "\u25AA")
    private const val ListStep = 1.5f
    private const val ListHang = 1.25f
    private const val QuoteStep = 1.5f

    // The HTML tags of pictures, links and breaks, which the site accepts
    private val HtmlImage = Regex("(?i)<img\\b([^>]*)>")
    private val HtmlSource = Regex("(?i)\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']")
    private val HtmlWidth = Regex("(?i)\\bwidth\\s*=\\s*[\"']?(\\d+)(%?)")
    private val HtmlLink = Regex("(?is)<a\\b[^>]*?\\bhref\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>")
    private val HtmlLoose = Regex("(?i)<br\\s*/?>|<hr\\s*/?>|</?a\\b[^>]*>")

    // The HTML tags that wrap words, with the mark each one becomes
    private val HtmlPairs = listOf(
        Regex("(?is)<center>(.*?)</center>") to "~~~",
        Regex("(?is)<(?:b|strong)>(.*?)</(?:b|strong)>") to "**",
        Regex("(?is)<(?:i|em)>(.*?)</(?:i|em)>") to "_",
        Regex("(?is)<(?:del|strike)>(.*?)</(?:del|strike)>") to "~~"
    )
    private val QuoteLine = Regex("(?m)^>.*$")
    private val HeadingLine = Regex("(?m)^#{1,5}(?!#)[ \\t]*\\S.*$")
    private val HeadingMark = Regex("^#{1,5}[ \\t]*")
    private val CenterBlock = Regex("~~~([\\s\\S]+?)~~~")
    private val BlankLines = Regex("(?:[ \\t]*\\n)+")

    // A line across, a title mark or an italic or bold around a centered part, a link around a picture and the link kept after it
    private val RuleLine = Regex("(?m)^[ \\t]*(?:(?:-[ \\t]*){3,}|(?:\\*[ \\t]*){3,}|_{3,})$")
    private val TitleBeforeCenter = Regex("(?m)^[ \\t]*(#{1,5})[ \\t]*~~~")
    private val MarkedCenter = Regex("(?:(?<!\\S)(__|\\*\\*|_|\\*))?~~~([\\s\\S]+?)~~~(\\1)?")
    private val LinkedMedia = Regex("\\[\\s*((?i:img|webm|youtube)\\d*%?\\([^)\\n]*\\))\\s*]\\(([^)\\n]*)\\)")
    private val LinkMark = '\u0002'
    private val LinkAfter = Regex("\u0002([^\u0002]*)\u0002")

    // The sizes of the first and second titles beside the others, and the marks that start an item of a list
    private val FirstTitle = 1.35f
    private val SecondTitle = 1.15f

    // How many times its size a line of a title is high
    private val TitleLineHeight = 1.25f
}
