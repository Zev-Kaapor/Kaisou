package com.kaisou.app.features.title.data

// Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
// JSON parsing
import org.json.JSONObject
// Java networking and text
import java.net.URLEncoder
import java.text.Normalizer
// Project resources
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.net.Gates
import com.kaisou.app.core.net.HttpText
import com.kaisou.app.core.translation.GoogleTranslator

// What was found of a chapter: its summary, or nothing when no wiki tells of it
class ChapterSummary(val text: String?)

// The summaries of the chapters of a manga, or of their volumes, from its wiki on Fandom, found by Wikidata or by the names
object ChapterWiki {
    // Where the wiki of each manga and the summaries are kept, how long when found and when not
    private const val WikiSpace = "chapter-wiki1"
    private const val TextSpace = "chapter-text6"
    private const val FallbackSpace = "chapter-fallback2"
    private const val VolumeSpace = "volume-text2"
    private const val FoundMillis = 30L * 24L * 60L * 60L * 1000L
    private const val MissingMillis = 24L * 60L * 60L * 1000L

    // How many names make the guesses, the longest text shown, the most that is translated and the shortest taken for a summary
    private const val MaxNames = 3
    private const val MaxLength = 500
    private const val SourceLength = 650
    private const val MinLength = 80

    // How the page of a chapter is called, first as a wiki that also tells of a novel calls the ones of the manga
    private const val MangaChapter = "Manga Chapter"
    private const val PlainChapter = "Chapter"
    private const val PlainVolume = "Volume"

    // How many digits a number filled with zeros has in the name of a page
    private const val ChapterDigits = 3
    private const val VolumeDigits = 2

    // The address of Wikidata and the wiki it names that is not of Fandom
    private const val WikidataUrl = "https://query.wikidata.org/sparql?format=json&query="
    private const val OtherFarm = "tropedia"

    // The names a section of summary goes by, and the marks of the wiki that are taken out of its text
    private val Heading = Regex("\\n==+\\s*'*(Short Summary|Long Summary|Quick Summary|Chapter Summary|Summary|Synopsis|Plot|Story)'*\\s*==+[ \\t]*\\n(.*?)(?=\\n==[^=]|$)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val VolumeHeading = Regex("\\n==+\\s*'*(Volume Summary|Publisher'?s? Summary|Plot Summary|Plot Overview|Summary|Synopsis|Description)'*\\s*==+[ \\t]*\\n(.*?)(?=\\n==[^=]|$)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    // The English part of a section told in more languages, as a tab or under its own name, and the number of the volume of a chapter
    private val EnglishPart = Regex("(?:\\|-\\|\\s*English\\s*=|===+\\s*English[^=\\n]*===+)(.*?)(?=\\|-\\||</tabber>|\\n===|$)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val Parts = Regex("<tabber>|===+\\s*Japanese", RegexOption.IGNORE_CASE)
    private val VolumeField = Regex("(?im)^\\s*\\|\\s*vol(?:ume)?\\s*=[^\\d\\n|]{0,20}(\\d{1,3})\\b")
    private val Hidden = Regex("<ref[^>]*/>|<ref.*?</ref>|<!--.*?-->|<gallery.*?</gallery>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val Template = Regex("\\{\\{[^\\{\\}]*\\}\\}|\\{\\|[^\\{\\}]*?\\|\\}", RegexOption.DOT_MATCHES_ALL)
    private val Picture = Regex("\\[\\[(File|Image):(?:[^\\[\\]]|\\[\\[[^\\]]*\\]\\])*\\]\\]", RegexOption.IGNORE_CASE)
    private val Link = Regex("\\[\\[(?:[^\\]|]*\\|)?([^\\]]*)\\]\\]")
    private val Outside = Regex("\\[https?://\\S+ ?([^\\]]*)\\]")
    private val Marks = Regex("(?m)^=+[^=\\n]+=+\\s*$|^[*#:;]+|'{2,}|<[^>]+>")
    private val Spaces = Regex("\\s+")
    private val Accents = Regex("\\p{Mn}+")
    private val Word = Regex("[a-z0-9]+")

    // The summary of a chapter or of its volume in the language given, empty when no wiki has it, null when none could be reached
    suspend fun summary(anilistId: Int, names: List<String>, number: Int, volume: Int?, language: String?): ChapterSummary? {
        val found = withContext(Dispatchers.IO) { kept(anilistId, number) ?: ask(anilistId, names, number, volume) } ?: return null
        val text = found.text ?: return found
        val translated = if (language == null) text else GoogleTranslator.translate(text, language) ?: text
        return ChapterSummary(clip(translated, MaxLength))
    }

    // What was kept of a chapter, a missing one only for a while
    private fun kept(anilistId: Int, number: Int): ChapterSummary? {
        val key = "$anilistId-$number"

        // The summary of a volume standing in is kept for less, so the one of the chapter can still show up
        AppStore.get(FallbackSpace, key, MissingMillis)?.let { return ChapterSummary(it) }
        val text = AppStore.get(TextSpace, key, FoundMillis) ?: return null
        if (text.isEmpty()) return AppStore.get(TextSpace, key, MissingMillis)?.let { ChapterSummary(null) }
        return ChapterSummary(text)
    }

    // Asks every wiki for the chapter and only then for its volume, the one that told of a chapter before being the only one asked
    private fun ask(anilistId: Int, names: List<String>, number: Int, volume: Int?): ChapterSummary? {
        val known = AppStore.get(WikiSpace, anilistId.toString(), FoundMillis)
        val wikis = if (known != null) listOf(known) else (wikidata(anilistId) + slugs(names)).distinct()
        var reached = false
        val volumes = mutableListOf<Pair<String, Int>>()
        for (wiki in wikis) {
            // The page of the chapter also says its volume, which counts more than what MangaDex says
            var of = volume
            var answered = false
            for (title in listOf("$MangaChapter $number") + titles(PlainChapter, number)) {
                val answer = page(wiki, title) ?: break
                reached = true
                answered = true
                val text = answer.optJSONObject("parse")?.optString("wikitext") ?: continue
                extract(text)?.let { return keep(anilistId, number, wiki, it) }
                of = volumeIn(text) ?: of
                break
            }
            if (answered) of?.let { volumes.add(wiki to it) }
        }
        if (!reached) return null
        volumes.firstNotNullOfOrNull { (wiki, of) -> volumeSummary(anilistId, wiki, of) }?.let { text ->
            AppStore.put(FallbackSpace, "$anilistId-$number", text)
            return ChapterSummary(text)
        }
        AppStore.put(TextSpace, "$anilistId-$number", "")
        return ChapterSummary(null)
    }

    // The names the page of a chapter or of a volume can have, the number plain or filled with zeros
    private fun titles(kind: String, number: Int): List<String> {
        val width = if (kind == PlainVolume) VolumeDigits else ChapterDigits
        return listOf("$kind $number", "$kind ${number.toString().padStart(width, '0')}").distinct()
    }

    // Keeps what a wiki told of a chapter and that the wiki is the one of the manga
    private fun keep(anilistId: Int, number: Int, wiki: String, text: String): ChapterSummary {
        AppStore.put(WikiSpace, anilistId.toString(), wiki)
        AppStore.put(TextSpace, "$anilistId-$number", text)
        return ChapterSummary(text)
    }

    // The summary of a volume on a wiki, kept so its other chapters do not ask for it again, null when there is none
    private fun volumeSummary(anilistId: Int, wiki: String, volume: Int): String? {
        val key = "$anilistId-$volume"
        AppStore.get(VolumeSpace, key, FoundMillis)?.let { return it }

        // On a wiki that calls the chapters of the manga apart, the plain page of a volume is the one of the novel
        if (page(wiki, "$MangaChapter 1")?.has("parse") != false) return null
        val text = titles(PlainVolume, volume)
            .firstNotNullOfOrNull { title -> page(wiki, title)?.optJSONObject("parse")?.optString("wikitext")?.let(::extractVolume) }
        return text?.also { AppStore.put(VolumeSpace, key, it) }
    }

    // The number of the volume the page of a chapter says it is in
    internal fun volumeIn(wikitext: String): Int? = VolumeField.find(wikitext)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

    // The answer of a wiki for a page, null when the wiki does not exist or could not be reached
    private fun page(wiki: String, title: String): JSONObject? =
        runCatching {
            val address = "https://$wiki.fandom.com/api.php?action=parse&prop=wikitext&redirects=1&format=json&formatversion=2&page=" + enc(title)
            Gates.Fandom.run { HttpText.get(address) }?.let(::JSONObject)
        }.getOrNull()

    // The wikis Wikidata knows for the manga by its id on AniList, none when it fails
    private fun wikidata(anilistId: Int): List<String> =
        runCatching {
            val query = "SELECT ?wiki WHERE { ?item wdt:P8731 \"$anilistId\" ; wdt:P4073|wdt:P6262 ?wiki }"
            HttpText.get(WikidataUrl + enc(query))?.let(::parseWikidata).orEmpty()
        }.getOrDefault(emptyList())

    // The wikis in English of an answer of Wikidata, each value being the name of the wiki, with a page of it or not
    internal fun parseWikidata(body: String): List<String> {
        val rows = JSONObject(body).getJSONObject("results").getJSONArray("bindings")
        return (0 until rows.length())
            .map { rows.getJSONObject(it).getJSONObject("wiki").getString("value").substringBefore(':') }
            .filter { it.isNotBlank() && '.' !in it && it != OtherFarm }
            .distinct()
    }

    // The names a wiki could have for the names of the title, with its words together or apart
    internal fun slugs(names: List<String>): List<String> =
        names.take(MaxNames).flatMap { name ->
            val plain = Normalizer.normalize(name.replace("×", " x ").replace("'", "").replace("’", ""), Normalizer.Form.NFKD).replace(Accents, "").lowercase()
            val words = Word.findAll(plain).map { it.value }.toList()
            listOf(words.joinToString(""), words.joinToString("-"))
        }.filter { it.isNotEmpty() }.distinct()

    // The text of the summary of a page without the marks of the wiki, null when the page has none
    internal fun extract(wikitext: String): String? = sections(Heading, wikitext).firstNotNullOfOrNull(::clean)

    // The text of the summary of the page of a volume, only the English part when it is told in more languages
    internal fun extractVolume(wikitext: String): String? =
        sections(VolumeHeading, wikitext).firstNotNullOfOrNull { body ->
            val english = EnglishPart.find(body)?.groupValues?.get(1)
            (english ?: body.takeUnless(Parts::containsMatchIn))?.let(::clean)
        }

    // The bodies of the sections of a page that go by one of the names
    private fun sections(heading: Regex, wikitext: String): Sequence<String> =
        heading.findAll("\n" + wikitext.replace("\r", "")).map { it.groupValues[2] }

    // A section without the marks of the wiki, null when too little is left to be a summary
    private fun clean(section: String): String? {
        var body = section.replace(Hidden, " ")

        // The templates and tables go from the inside out, since one can hold another
        while (Template.containsMatchIn(body)) body = body.replace(Template, " ")
        body = body.replace(Picture, " ").replace(Link, "$1").replace(Outside, "$1").replace(Marks, " ").replace(Spaces, " ").trim()
        return body.takeIf { it.length >= MinLength }?.let { clip(it, SourceLength) }
    }

    // Cuts a text that is too long at the end of a sentence, or else of a word
    internal fun clip(text: String, length: Int): String {
        if (text.length <= length) return text
        val cut = text.take(length - 1)
        val sentence = cut.lastIndexOf(". ")
        return if (sentence >= length / 2) cut.take(sentence + 1) else cut.substringBeforeLast(' ') + "…"
    }

    // Makes a text safe for an address
    private fun enc(text: String): String = URLEncoder.encode(text, Charsets.UTF_8.name()).replace("+", "%20")
}
