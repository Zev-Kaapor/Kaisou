package com.kaisou.app.features.home.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

// Tests of every combination of marks around words, pictures and videos, which must not leave a mark on the screen or lose a part
class StatusMarkdownCombinationsTest {
    private val picture = "https://a.test/p.png"
    private val youtube = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val webm = "https://a.test/v.webm"
    private val page = "https://a.test/page"

    // A piece of content, the words it shows and the pictures and videos it holds, each as kind and address
    private class Leaf(val text: String, val words: List<String>, val media: List<Pair<String, String>>)

    // A mark around a part, and whether it makes what it holds a spoiler
    private class Wrap(val name: String, val spoiler: Boolean, val apply: (String) -> String) {
        // The kind of mark, the same for its form in HTML
        val kind: String get() = name.removePrefix("html")
    }

    // A written piece with what it must show: its words and its pictures and videos with whether each is covered
    private class Fragment(val text: String, val words: List<String>, val media: List<Triple<String, String, Boolean>>)

    private val leaves = listOf(
        Leaf("alpha", listOf("alpha"), emptyList()),
        Leaf("alpha beta", listOf("alpha", "beta"), emptyList()),
        Leaf("img($picture)", emptyList(), listOf("img" to picture)),
        Leaf("img50%($picture)", emptyList(), listOf("img" to picture)),
        Leaf("img220($picture)", emptyList(), listOf("img" to picture)),
        Leaf("youtube($youtube)", emptyList(), listOf("youtube" to youtube)),
        Leaf("webm($webm)", emptyList(), listOf("webm" to webm)),
        Leaf("[alpha]($page)", listOf("alpha"), emptyList()),
        Leaf("[img($picture)]($page)", emptyList(), listOf("img" to picture)),
        Leaf("@gamma", listOf("@gamma"), emptyList()),
        Leaf("**alpha**", listOf("alpha"), emptyList()),
        Leaf("alpha img($picture) beta", listOf("alpha", "beta"), listOf("img" to picture)),
        Leaf("img($picture) img($picture)", emptyList(), listOf("img" to picture, "img" to picture)),
        Leaf("youtube($youtube) alpha", listOf("alpha"), listOf("youtube" to youtube)),
        Leaf("alpha!", listOf("alpha!"), emptyList()),
        Leaf("alpha\nbeta", listOf("alpha", "beta"), emptyList()),
        Leaf("`alpha`", listOf("alpha"), emptyList()),
        Leaf("~~alpha~~", listOf("alpha"), emptyList()),
        Leaf("_alpha_", listOf("alpha"), emptyList()),
        Leaf(page, listOf(page), emptyList()),
        Leaf("<a href=\"$page\">alpha</a>", listOf("alpha"), emptyList()),
        Leaf("<img src=\"$picture\" width=\"100\">", emptyList(), listOf("img" to picture)),
        Leaf("![alt]($picture)", emptyList(), listOf("img" to picture)),
        Leaf("img($picture)\nimg($picture)", emptyList(), listOf("img" to picture, "img" to picture)),
        Leaf("alpha\nyoutube($youtube)\nbeta", listOf("alpha", "beta"), listOf("youtube" to youtube))
    )

    private val inline = listOf(
        Wrap("spoiler", true) { "~!$it!~" },
        Wrap("center", false) { "~~~$it~~~" },
        Wrap("bold", false) { "**$it**" },
        Wrap("italic", false) { "_${it}_" },
        Wrap("strike", false) { "~~$it~~" },
        Wrap("htmlcenter", false) { "<center>$it</center>" },
        Wrap("htmlspoiler", true) { "<div rel=\"spoiler\">$it</div>" }
    )

    private val lines = listOf(
        Wrap("plain", false) { it },
        Wrap("heading", false) { "# $it" },
        Wrap("quote", false) { "> $it" },
        Wrap("bullet", false) { "- $it" },
        Wrap("number", false) { "1. $it" }
    )

    // The marks that must never be left on the screen when what was written is well formed
    private val leaks = listOf("~!", "!~", "~~~", "**", "](", "img(", "img5", "img2", "youtube(", "webm(", "<center", "<div", "</", "<a ", "<img", "`")

    // The marks around a piece that make sense: no same mark twice, no bold in a bold word, no strike touching a center or a spoiler
    private fun chains(): List<List<Wrap>> {
        val tildes = setOf("strike", "center", "spoiler")
        return listOf(emptyList<Wrap>()) + inline.map { listOf(it) } + inline.flatMap { a ->
            inline.filter { b -> b.kind != a.kind && !(a.kind == "strike" && b.kind in tildes) && !(b.kind == "strike" && a.kind in tildes) }
                .map { b -> listOf(a, b) }
        }
    }

    // Every leaf under every chain of marks and every line mark that makes sense, as a piece that must show what it holds
    private fun fragments(): List<Fragment> = buildList {
        for (leaf in leaves) for (chain in chains()) for (line in lines) {
            val kinds = chain.map { it.kind }
            if (leaf.text.startsWith("**") && "bold" in kinds) continue

            // A title, a quote and an item hold one line, and an exclamation at the end of a spoiler inside a center reads as its end
            if (leaf.text.contains('\n') && line.name != "plain") continue
            if (leaf.text == "alpha!" && "spoiler" in kinds && "center" in kinds) continue
            if (leaf.text == "~~alpha~~" && ("center" in kinds || "strike" in kinds)) continue

            // The innermost mark is applied first, so the list reads from the outside in
            var written = leaf.text
            chain.asReversed().forEach { written = it.apply(written) }
            val spoiler = chain.any { it.spoiler }
            add(Fragment(line.apply(written), leaf.words, leaf.media.map { Triple(it.first, it.second, spoiler) }))
        }
    }

    // Everything that was found wrong in a text, in words
    private fun problems(text: String, words: List<String>, media: List<Triple<String, String, Boolean>>): List<String> {
        val blocks = StatusMarkdown.blocks(text)
        val shown = StringBuilder()
        val found = mutableListOf<Triple<String, String, Boolean>>()
        fun walk(block: MarkdownBlock) {
            when (block) {
                is MarkdownBlock.Text -> shown.append(spoilerAnnotated(block.text, Color.Red, 14.sp, Color.Gray, emptyList()) {}.text).append('\n')
                is MarkdownBlock.Image -> found += Triple("img", block.url, block.spoiler)
                is MarkdownBlock.Video -> found += Triple(if (block.youtube) "youtube" else "webm", block.url, block.spoiler)
                is MarkdownBlock.Line -> block.parts.forEach(::walk)
                MarkdownBlock.Rule -> Unit
            }
        }
        blocks.forEach(::walk)
        val result = mutableListOf<String>()
        val screen = shown.toString()
        leaks.filter { screen.contains(it) }.forEach { result += "leaks '$it'" }
        if (screen.any { it in '\u0001'..'\u0006' || it in ''..'' }) result += "leaks a control mark"
        words.filter { !screen.contains(it.removePrefix("@")) }.forEach { result += "loses '$it'" }
        if (found != media) result += "media $found, expected $media"
        return result
    }

    // Prints what is wrong, one line each, and fails when something is
    private fun report(name: String, tried: Int, failures: List<String>) {
        println("COMBINATIONS $name tried $tried, wrong ${failures.size}")
        failures.take(FailuresShown).forEach { println("WRONG $it") }
        assertTrue("${failures.size} of $tried combinations are wrong", failures.isEmpty())
    }

    // Every piece alone, between words, in several lines and twice shows all it holds and leaves no mark
    @Test
    fun noCombinationOfMarksLeavesAMarkOrLosesAPart() {
        val failures = mutableListOf<String>()
        var tried = 0
        for (fragment in fragments()) {
            val layouts = listOf(
                "alone" to fragment.text,
                "between" to "before ${fragment.text} after",
                "lines" to "before\n${fragment.text}\nafter",
                "twice" to "${fragment.text}\n${fragment.text}"
            )
            for ((layout, text) in layouts) {
                tried++
                val around = if (layout == "alone" || layout == "twice") emptyList() else listOf("before", "after")
                val wrong = problems(text, fragment.words + around, if (layout == "twice") fragment.media + fragment.media else fragment.media)
                if (wrong.isNotEmpty()) failures += "$layout | ${fragment.text.replace("\n", "\\n")} => ${wrong.joinToString("; ")}"
            }
        }
        report("pieces", tried, failures)
    }

    // Documents made of several pieces, in lines and between paragraphs, each piece keeping what it holds
    @Test
    fun documentsOfSeveralPiecesKeepEveryPart() {
        val pieces = fragments()
        val random = Random(Seed)
        val failures = mutableListOf<String>()
        repeat(Documents) {
            val chosen = List(2 + random.nextInt(3)) { pieces[random.nextInt(pieces.size)] }
            val joiner = "\n\n"
            val text = chosen.joinToString(joiner) { it.text }
            val wrong = problems(text, chosen.flatMap { it.words }, chosen.flatMap { it.media })
            if (wrong.isNotEmpty()) failures += "${text.replace("\n", "\\n")} => ${wrong.joinToString("; ")}"
        }
        report("documents", Documents, failures)
    }

    // How many wrong combinations are printed, how many documents are drawn and the seed that draws them
    private companion object {
        const val FailuresShown = 100000
        const val Documents = 4000
        const val Seed = 42
    }
}
