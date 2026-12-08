package com.kaisou.app.features.home.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

// Tests of a video that is centered and a spoiler at once, in each order the marks can be written
class StatusMarkdownVideoTest {
    private val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val covered = listOf(MarkdownBlock.Video(url, youtube = true, spoiler = true))

    // The spoiler inside the center, the center inside the spoiler and the two marks glued all give a covered video
    @Test
    fun aCenteredVideoInASpoilerIsCoveredInEveryOrderOfTheMarks() {
        listOf(
            "~~~ ~!youtube($url)!~ ~~~",
            "~~~~!youtube($url)!~~~~",
            "~!~~~youtube($url)~~~!~",
            "~~~\n~!youtube($url)!~\n~~~",
            "~!youtube($url)!~"
        ).forEach { assertEquals(it, covered, StatusMarkdown.blocks(it)) }
    }

    // A centered video with no spoiler is not covered
    @Test
    fun aCenteredVideoWithNoSpoilerIsNotCovered() {
        assertEquals(listOf(MarkdownBlock.Video(url, youtube = true)), StatusMarkdown.blocks("~~~youtube($url)~~~"))
    }

    // The picture of a video of YouTube is found in its three kinds of address
    @Test
    fun theThumbnailOfAYoutubeVideoIsFoundInItsAddresses() {
        val thumbnail = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
        listOf(url, "https://youtu.be/dQw4w9WgXcQ", "https://www.youtube.com/embed/dQw4w9WgXcQ").forEach {
            assertEquals(it, thumbnail, StatusMarkdown.youtubeThumbnail(it))
        }
    }
}
