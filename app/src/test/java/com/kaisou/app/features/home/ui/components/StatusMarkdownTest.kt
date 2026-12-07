package com.kaisou.app.features.home.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

// Tests of the rendering of the formats of a text of AniList
class StatusMarkdownTest {
    // A text with a picture and a video is cut in their places, the picture staying in its line with its words
    @Test
    fun aTextWithAPictureAndAVideoIsCutInTheirPlaces() {
        val blocks = StatusMarkdown.blocks("before img220(https://x/a.png) middle\nyoutube(https://y/b) webm(https://z/c.webm) after")
        assertEquals(
            listOf(
                MarkdownBlock.Line(
                    listOf(MarkdownBlock.Text("before"), MarkdownBlock.Image("https://x/a.png", width = 220), MarkdownBlock.Text("middle")),
                    centered = false
                ),
                MarkdownBlock.Video("https://y/b", youtube = true),
                MarkdownBlock.Video("https://z/c.webm", youtube = false),
                MarkdownBlock.Text("after")
            ),
            blocks
        )
    }

    // A text with no picture is one part with its lines kept
    @Test
    fun aTextWithNoPictureIsOnePartWithItsLinesKept() {
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Text("one\ntwo")), StatusMarkdown.blocks("one\ntwo"))
    }

    // An italic that begins in a line and ends in the next one is resolved
    @Test
    fun anItalicThatBeginsInALineAndEndsInTheNextOneIsResolved() {
        val rendered = StatusMarkdown.render("_first line\nsecond line_\n\nplain _one_", Color.Blue, 16.sp)
        assertEquals("first line\nsecond line\n\nplain one", rendered.text)
        val italic = rendered.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }.map { it.start to it.end }
        assertEquals(listOf(0 to 22, 30 to 33), italic.sortedBy { it.first })
    }

    // A title written in a centered part stays centered and has no space under it, as on the site
    @Test
    fun aTitleInACenteredPartStaysCenteredWithNoSpaceUnderIt() {
        val part = StatusMarkdown.blocks("#~~~__Hey There!!__~~~ \n\n_Welcome to my profile_\n  \n---\n\nafter").first() as MarkdownBlock.Text
        val rendered = StatusMarkdown.render(part.text, Color.Blue, 16.sp)
        assertEquals("Hey There!!Welcome to my profile", rendered.text)
        val title = rendered.paragraphStyles.single { it.item.lineHeight.isSpecified }
        assertEquals(TextAlign.Center, title.item.textAlign)
    }

    // The empty line under the caption of a picture stays, so the caption is not stuck to the text below it
    @Test
    fun theEmptyLineUnderTheCaptionOfAPictureStays() {
        val part = StatusMarkdown.blocks("~~~img(https://x/a.png)\ncaption~~~\n\nText below").last() as MarkdownBlock.Text
        assertEquals("caption\nText below", StatusMarkdown.render(part.text, Color.Blue, 16.sp).text)
    }

    // Renders a text as one part, the way the screen does, giving what it shows
    private fun shown(text: String): String = StatusMarkdown.render((StatusMarkdown.blocks(text).first() as MarkdownBlock.Text).text, Color.Blue, 16.sp).text

    // The lists show a mark for each item, numbers going on from the first, and a list inside another goes deeper
    @Test
    fun theListsShowTheirMarksNumbersAndDepths() {
        assertEquals("• hello• world", shown("- hello\n- world"))
        assertEquals("6. ALL7. HAIL8. SATAN", shown("6. ALL\n6. HAIL\n6. SATAN"))
        assertEquals("• hello◦ world1. one2. two", shown("+ hello\n  + world\n1. one\n2. two"))
        assertEquals("• hello• world", shown("<ul><li>hello</li><li>world</li></ul>"))
        assertEquals("1. hello2. world", shown("<ol><li>hello</li><li>world</li></ol>"))
    }

    // A quote inside a quote is moved in and the marks of the quotes do not show
    @Test
    fun aQuoteInsideAQuoteIsMovedInWithoutItsMarks() {
        val rendered = StatusMarkdown.render("> hello\n>> world", Color.Blue, 16.sp)
        assertEquals("helloworld", rendered.text)
        assertEquals(1, rendered.paragraphStyles.count { it.item.textIndent != null })
        assertEquals("hello\nworld", shown("<blockquote>hello\nworld</blockquote>"))
    }

    // A title with a line of equals or dashes under it is a title, and the other lines across stay lines across
    @Test
    fun aTitleWithALineUnderItIsATitleAndTheOtherLinesAcrossStay() {
        val rendered = StatusMarkdown.render((StatusMarkdown.blocks("Hello\n==\n\nWorld\n--").first() as MarkdownBlock.Text).text, Color.Blue, 16.sp)
        assertEquals("HelloWorld", rendered.text)
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Text("text"), MarkdownBlock.Rule), StatusMarkdown.blocks("text\n\n- - -"))
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Rule), StatusMarkdown.blocks("* * *"))
    }

    // The tags of HTML for a title, a part aligned and the quote and the spoiler are read as the marks they stand for
    @Test
    fun theTagsOfHtmlAreReadAsTheMarksTheyStandFor() {
        assertEquals("Bigger", shown("<h1>Bigger</h1>"))
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Text("~~~hello~~~")), StatusMarkdown.blocks("<p align=\"center\">hello</p>"))
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Text("~!secret!~")), StatusMarkdown.blocks("<div rel=\"spoiler\">secret</div>"))
        val right = StatusMarkdown.render((StatusMarkdown.blocks("<p align=\"right\">to the right</p>").first() as MarkdownBlock.Text).text, Color.Blue, 16.sp)
        assertEquals("to the right", right.text)
        assertEquals(TextAlign.End, right.paragraphStyles.single().item.textAlign)
    }

    // Code shows as it is written, with no marks resolved inside it, whether it is fenced, moved in by four spaces or in a pre tag
    @Test
    fun codeShowsAsItIsWrittenWithNoMarksResolved() {
        assertEquals("a **b**", shown("```\na **b**\n```"))
        assertEquals("intro\n\na **b**", shown("intro\n\n    a **b**"))
        assertEquals("a **b**", shown("<pre>\na **b**\n</pre>"))
        assertEquals("blah works blah", shown("blah <code>**works**</code> blah"))
    }

    // A character after a backslash stays as it is, and the codes of letters are made letters, even the ones that would make a mark
    @Test
    fun aBackslashKeepsACharacterAndTheCodesOfLettersAreMadeLetters() {
        assertEquals("*hello world*", shown("\\*hello world\\*"))
        assertEquals("🤔 and 🤔", shown("&#x1f914; and &#129300;"))
        assertEquals("~!literal!~ <b>", shown("~&excl;literal&excl;~ &lt;b&gt;"))
    }

    // A link with no address keeps its words, and a link in angle brackets is the address itself
    @Test
    fun aLinkWithNoAddressKeepsItsWordsAndAnAddressInBracketsIsTheAddress() {
        assertEquals("blah hello world blah", shown("blah <a>hello world</a> blah"))
        assertEquals("https://www.google.com", shown("<https://www.google.com>"))
    }

    // A format wraps the selection and puts the cursor inside when nothing is selected
    @Test
    fun aFormatWrapsTheSelectionAndPutsTheCursorInsideWhenNothingIsSelected() {
        val selected = StatusMarkdown.apply(TextFieldValue("a word here", TextRange(2, 6)), MarkdownFormat.Bold)
        assertEquals("a **word** here", selected.text)
        val empty = StatusMarkdown.apply(TextFieldValue("ab", TextRange(1)), MarkdownFormat.Bold)
        assertEquals("a****b", empty.text)
        assertEquals(3, empty.selection.start)
    }

    // The lists number and mark each line of the selection
    @Test
    fun theListsNumberAndMarkEachLineOfTheSelection() {
        val numbered = StatusMarkdown.apply(TextFieldValue("x\ny", TextRange(0, 3)), MarkdownFormat.OrderedList)
        assertEquals("1. x\n2. y", numbered.text)
        val bulleted = StatusMarkdown.apply(TextFieldValue("x\ny", TextRange(0, 3)), MarkdownFormat.UnorderedList)
        assertEquals("- x\n- y", bulleted.text)
    }

    // A format that asks for an address puts it in the syntax
    @Test
    fun aFormatThatAsksForAnAddressPutsItInTheSyntax() {
        val linked = StatusMarkdown.apply(TextFieldValue("", TextRange(0)), MarkdownFormat.Link, "https://anilist.co")
        assertEquals("[link](https://anilist.co)", linked.text)
    }
}
