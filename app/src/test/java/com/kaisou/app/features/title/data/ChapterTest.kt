package com.kaisou.app.features.title.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Tests of the summaries of the chapters and of how far a manga got
class ChapterTest {
    // The summary comes out without the marks of the wiki, from the section that has it
    @Test
    fun `the summary comes out without the marks of the wiki`() {
        val page = "{{Infobox|a={{b}}}}\n==Short Summary==\n[[File:A.png|thumb|The [[cat]]]]'''Luffy''' meets [[Roronoa Zoro|Zoro]] at the base.<ref>x</ref> They fight the captain of the marines and then they leave the island.\n==Characters==\nOther"
        assertEquals("Luffy meets Zoro at the base. They fight the captain of the marines and then they leave the island.", ChapterWiki.extract(page))
    }

    // A page with no summary, or with one too short to be one, gives nothing
    @Test
    fun `a page with no summary gives nothing`() {
        assertNull(ChapterWiki.extract("==Characters==\nLuffy"))
        assertNull(ChapterWiki.extract("==Summary==\nSoon.\n"))
        assertNull(ChapterWiki.extract("==Publisher's summary==\n" + "word ".repeat(40)))
    }

    // A long text is cut at the end of a sentence, or else of a word
    @Test
    fun `a long text is cut at a sentence or a word`() {
        assertEquals("First sentence here.", ChapterWiki.clip("First sentence here. Second one goes on", 30))
        val cut = ChapterWiki.clip("word ".repeat(20), 30)
        assertTrue(cut.endsWith("word…") && cut.length <= 30)
    }

    // The wikis are guessed by the names and taken from Wikidata only when in English on Fandom
    @Test
    fun `the wikis come from the names and from Wikidata`() {
        assertEquals(listOf("spyxfamily", "spy-x-family"), ChapterWiki.slugs(listOf("SPY×FAMILY")))
        val body = """{"results":{"bindings":[{"wiki":{"value":"punpun"}},{"wiki":{"value":"zh.punpun:x"}},{"wiki":{"value":"tropedia:Akira"}},{"wiki":{"value":"frieren:Frieren_(Manga)"}}]}}"""
        assertEquals(listOf("punpun", "frieren"), ChapterWiki.parseWikidata(body))
    }

    // The page of a volume gives its summary, the English one when there are more languages
    @Test
    fun `the page of a volume gives its summary in English`() {
        val told = "Thorfinn is struck by an arrow while doing a job for his captain, and wakes up far from the ship and from everyone."
        assertEquals(told, ChapterWiki.extractVolume("==Publisher Summary==\n$told\n==Chapters==\nx"))
        assertEquals(told, ChapterWiki.extractVolume("==Synopsis==\n<tabber>\n|-|English=\n$told\n|-|Japanese=\nx\n</tabber>\n"))
        assertEquals(told, ChapterWiki.extractVolume("== Synopsis ==\n=== Japanese ===\nx\n=== English ===\n$told\n== List of Chapters ==\n"))
        assertNull(ChapterWiki.extractVolume("== Synopsis ==\n=== Japanese ===\n" + "word ".repeat(40)))
    }

    // The volume of a chapter comes from its page, or from MangaDex when the chapters around it agree
    @Test
    fun `the volume of a chapter is only taken when sure`() {
        assertEquals(3, ChapterWiki.volumeIn("{{Chapter\n| volume = [[Volume 3|3]]\n| pages = 20\n}}"))
        assertNull(ChapterWiki.volumeIn("{{Chapter\n| volume =\n| pages = 20\n}}"))
        val index = ChapterIndex(232, mapOf(1 to "1", 2 to "1", 5 to "1", 6 to "1", 9 to "2", 232 to "1"))
        assertEquals(1, index.volumeOf(2))
        assertEquals(1, index.volumeOf(4))
        assertNull(index.volumeOf(8))
        assertNull(index.volumeOf(232))
    }

    // MangaDex gives the last chapter and the volumes, and MangaUpdates its own last one
    @Test
    fun `the index tells how far the manga got`() {
        val index = ChapterIndex.parseDex("""{"volumes":{"1":{"chapters":{"1":{},"2":{}}},"none":{"chapters":{"10.5":{},"x":{}}}}}""")
        assertEquals(10, index.latest)
        assertEquals(mapOf(1 to "1", 2 to "1"), index.volumes)
        assertEquals(1200, ChapterIndex.parseUpdates("""{"latest_chapter":1200}"""))
        assertNull(ChapterIndex.parseUpdates("""{"latest_chapter":0}"""))
        assertNull(ChapterIndex.updatesId("123"))
        assertEquals(35L, ChapterIndex.updatesId("z"))
    }
}
