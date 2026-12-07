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

    // An italic around a centered part with a picture goes around the words, which stay in the line of the picture as on the site
    @Test
    fun anItalicAroundACenteredPartGoesAroundTheWords() {
        assertEquals(
            listOf(
                MarkdownBlock.Line(
                    listOf(MarkdownBlock.Image("https://a.test/a.gif", width = 23, centered = true), MarkdownBlock.Text("~~~_see you_~~~")),
                    centered = true
                )
            ),
            StatusMarkdown.blocks("_~~~ img23(https://a.test/a.gif) see you ~~~_")
        )
    }

    // A whole description with a centered title, an italic paragraph, a line and an italic centered part keeps each mark in its place
    @Test
    fun aWholeDescriptionKeepsEachMarkInItsPlace() {
        assertEquals(
            listOf(
                MarkdownBlock.Text("~~~# __Hey__~~~ \n\n_Welcome\nShark_"),
                MarkdownBlock.Rule,
                MarkdownBlock.Line(
                    listOf(
                        MarkdownBlock.Image("https://a.test/a.gif", width = 23, centered = true),
                        MarkdownBlock.Text("~~~_see you_~~~"),
                        MarkdownBlock.Image("https://a.test/b.gif", width = 40, centered = true)
                    ),
                    centered = true
                )
            ),
            StatusMarkdown.blocks("#~~~__Hey__~~~ \n\n_Welcome\nShark_\n  \n---\n\n_~~~ img23(https://a.test/a.gif) see you img40(https://a.test/b.gif) ~~~_")
        )
    }

    // Pictures side by side in a line stay in one row, and a picture with words in its line too, but a video stands alone
    @Test
    fun picturesAndWordsOfOneLineStayInOneRow() {
        val first = MarkdownBlock.Image("https://a.test/a.png", width = 80)
        val second = MarkdownBlock.Image("https://a.test/b.png", width = 80)
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Line(listOf(first, second), centered = false)), StatusMarkdown.blocks("img80(https://a.test/a.png) img80(https://a.test/b.png)"))
        assertEquals(
            listOf<MarkdownBlock>(MarkdownBlock.Line(listOf(MarkdownBlock.Text("before"), first, MarkdownBlock.Text("after")), centered = false)),
            StatusMarkdown.blocks("before img80(https://a.test/a.png) after")
        )
        assertEquals(
            listOf(MarkdownBlock.Text("before"), MarkdownBlock.Video("https://y/b", youtube = true)),
            StatusMarkdown.blocks("before youtube(https://y/b)")
        )
    }

    // A picture and a link written in HTML are read as the ones of the markdown, with the width when it is given
    @Test
    fun htmlPicturesAndLinksAreReadLikeTheMarkdownOnes() {
        assertEquals(
            listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/c.png", link = "https://a.test/page")),
            StatusMarkdown.blocks("<a href=\"https://a.test/page\"><img src=\"https://a.test/c.png\" alt=\"x\" border=\"0\"></a>")
        )
        assertEquals(
            listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/c.png", width = 50)),
            StatusMarkdown.blocks("<img width=\"50\" src='https://a.test/c.png'>")
        )
    }

    // A picture of the markdown, one from an address with no lock and a video of YouTube given by its code are read as the site does
    @Test
    fun theMarkdownPictureTheLockAndTheYoutubeCodeAreReadAsTheSiteDoes() {
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/c.png")), StatusMarkdown.blocks("![fallback text](http://a.test/c.png)"))
        assertEquals(
            listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/c.png", link = "https://a.test/page")),
            StatusMarkdown.blocks("[![image](https://a.test/c.png)](https://a.test/page)")
        )
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Video("https://www.youtube.com/watch?v=D0q0QeQbw9U", youtube = true)), StatusMarkdown.blocks("youtube(D0q0QeQbw9U)"))
    }

    // The pictures of a spoiler are marked as spoilers, with the words around them in spoiler marks of their own, in HTML spoilers too
    @Test
    fun picturesInsideASpoilerAreMarkedAsSpoilers() {
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/s.png", spoiler = true)), StatusMarkdown.blocks("~!img(https://a.test/s.png)!~"))
        assertEquals(
            listOf<MarkdownBlock>(
                MarkdownBlock.Line(listOf(MarkdownBlock.Text("~!look!~"), MarkdownBlock.Image("https://a.test/s.png", width = 220, spoiler = true), MarkdownBlock.Text("~!more!~")), centered = false)
            ),
            StatusMarkdown.blocks("~!look img220(https://a.test/s.png) more!~")
        )
        assertEquals(
            listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/s.png", spoiler = true)),
            StatusMarkdown.blocks("<div rel=\"spoiler\"><img src=\"https://a.test/s.png\"></div>")
        )
        assertEquals(listOf<MarkdownBlock>(MarkdownBlock.Image("https://a.test/s.png")), StatusMarkdown.blocks("img(https://a.test/s.png)"))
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
