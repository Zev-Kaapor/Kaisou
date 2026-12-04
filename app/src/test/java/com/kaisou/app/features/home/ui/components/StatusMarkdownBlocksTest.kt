package com.kaisou.app.features.home.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

// Tests of the cutting of a text of AniList in parts
class StatusMarkdownBlocksTest {
    // A centered picture stands alone and the caption stays centered
    @Test
    fun aCenteredPictureStandsAloneAndTheCaptionStaysCentered() {
        val text = "intro\n\n~~~img440(https://a.test/b.jpg)~~~\n~~~*caption*~~~\n\nnext"
        assertEquals(
            listOf(
                MarkdownBlock.Text("intro"),
                MarkdownBlock.Image("https://a.test/b.jpg", width = 440, centered = true),
                MarkdownBlock.Text("~~~*caption*~~~\n\nnext")
            ),
            StatusMarkdown.blocks(text)
        )
    }

    // A centered part with text around the picture keeps each pair of marks
    @Test
    fun aCenteredPartWithTextAroundThePictureKeepsEachPairOfMarks() {
        val text = "~~~before\nimg(https://a.test/b.jpg)\nafter~~~"
        assertEquals(
            listOf(
                MarkdownBlock.Text("~~~before~~~"),
                MarkdownBlock.Image("https://a.test/b.jpg", centered = true),
                MarkdownBlock.Text("~~~after~~~")
            ),
            StatusMarkdown.blocks(text)
        )
    }

    // The width of a picture is kept in pixels or in percent
    @Test
    fun theWidthOfAPictureIsKeptInPixelsOrInPercent() {
        assertEquals(
            listOf(MarkdownBlock.Image("https://a.test/b.jpg", width = 50, percent = true), MarkdownBlock.Image("https://a.test/c.jpg", width = 220)),
            StatusMarkdown.blocks("img50%(https://a.test/b.jpg)\n\nimg220(https://a.test/c.jpg)")
        )
    }

    // A text with no media is one part
    @Test
    fun aTextWithNoMediaIsOnePart() {
        assertEquals(listOf(MarkdownBlock.Text("one\n\ntwo\n~~~three~~~")), StatusMarkdown.blocks("one\n\ntwo\n~~~three~~~"))
    }

    // A title mark before a centered part goes inside it, and three dashes make a line across
    @Test
    fun aTitleBeforeACenteredPartGoesInsideItAndThreeDashesMakeALine() {
        assertEquals(
            listOf(MarkdownBlock.Text("~~~# __Hey__~~~"), MarkdownBlock.Rule, MarkdownBlock.Text("bye")),
            StatusMarkdown.blocks("#~~~__Hey__~~~\n---\nbye")
        )
    }

    // An italic around a centered part with a picture goes around the words, and the picture stays centered with its width
    @Test
    fun anItalicAroundACenteredPartGoesAroundTheWords() {
        val blocks = StatusMarkdown.blocks("_~~~ img23(https://a.test/a.gif) see you ~~~_")
        assertEquals(MarkdownBlock.Image("https://a.test/a.gif", width = 23, centered = true), blocks.first())
        assertEquals(MarkdownBlock.Text("~~~_see you_~~~"), blocks.last())
    }

    // A whole description with a centered title, an italic paragraph, a line and an italic centered part keeps each mark in its place
    @Test
    fun aWholeDescriptionKeepsEachMarkInItsPlace() {
        assertEquals(
            listOf(
                MarkdownBlock.Text("~~~# __Hey__~~~ \n\n_Welcome\nShark_"),
                MarkdownBlock.Rule,
                MarkdownBlock.Image("https://a.test/a.gif", width = 23, centered = true),
                MarkdownBlock.Text("~~~_see you_~~~"),
                MarkdownBlock.Image("https://a.test/b.gif", width = 40, centered = true)
            ),
            StatusMarkdown.blocks("#~~~__Hey__~~~ \n\n_Welcome\nShark_\n  \n---\n\n_~~~ img23(https://a.test/a.gif) see you img40(https://a.test/b.gif) ~~~_")
        )
    }

    // A picture inside a link opens the address of the link
    @Test
    fun aPictureInsideALinkOpensTheAddressOfTheLink() {
        assertEquals(
            listOf(MarkdownBlock.Image("https://a.test/b.jpg", width = 200, link = "https://a.test/page")),
            StatusMarkdown.blocks("[ img200(https://a.test/b.jpg) ](https://a.test/page)")
        )
    }
}
