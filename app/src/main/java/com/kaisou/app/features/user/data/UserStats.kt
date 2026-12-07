package com.kaisou.app.features.user.data

// Android resources
import androidx.annotation.StringRes
// JSON
import org.json.JSONObject
// Project resources
import com.kaisou.app.R

// One part of a chart: what it stands for, null when AniList does not know, its titles, mean score and minutes or chapters
data class StatBucket(val key: String?, val count: Int, val meanScore: Double, val amount: Int)

// The numbers of anime or of manga of a person: totals, what was consumed and is planned, and the parts of each chart
data class KindStats(
    val count: Int,
    val meanScore: Double,
    val deviation: Double,
    val consumed: Int,
    val minutes: Int,
    val volumes: Int,
    val planned: Int,
    val scores: List<StatBucket>,
    val lengths: List<StatBucket>,
    val formats: List<StatBucket>,
    val statuses: List<StatBucket>,
    val countries: List<StatBucket>,
    val releaseYears: List<StatBucket>,
    val startYears: List<StatBucket>
)

// The statistics of a person, the anime and the manga
data class UserStats(val anime: KindStats, val manga: KindStats)

// The sections of the statistics, with their name, the list AniList has for them, what names each entry and whether manga have it
enum class StatSection(@StringRes val label: Int, val chart: String, val field: String, val manga: Boolean) {
    Overview(R.string.user_tab_overview, "", "", true),
    Genres(R.string.user_stats_genres, "genres", "genre", true),
    Tags(R.string.user_stats_tags, "tags", "tag", true),
    VoiceActors(R.string.user_stats_voice_actors, "voiceActors", "voiceActor", false),
    Studios(R.string.user_stats_studios, "studios", "studio", false),
    Staff(R.string.user_stats_staff, "staff", "staff", true)
}

// One entry of a section: who or what it is, its titles, mean score, minutes or chapters, and the titles and characters behind it
data class StatEntry(
    val id: Int,
    val name: String,
    val image: String?,
    val count: Int,
    val meanScore: Double,
    val amount: Int,
    val titles: List<Int>,
    val characters: List<Int>
)

// How the entries of a section are ordered, the largest first, with the name AniList has for the order
enum class StatSort(val order: String) { Count("COUNT_DESC"), Score("MEAN_SCORE_DESC"), Amount("PROGRESS_DESC") }

// Reads the statistics AniList gives of a person
object UserStatsParser {
    // The question of the statistics of a person by their name
    val Query: String = "query (\$name: String) { User(name: \$name) { statistics { " +
        "anime { ${fields("episodesWatched minutesWatched", "minutesWatched")} } " +
        "manga { ${fields("chaptersRead volumesRead", "chaptersRead")} } } } }"

    // How many entries of a section are asked, the most AniList gives
    private const val EntriesShown = 30

    // The question of one section of the statistics of anime or of manga, in one order
    fun query(section: StatSection, manga: Boolean, sort: StatSort): String {
        val named = when (section) {
            StatSection.Tags -> "tag { id name }"
            StatSection.VoiceActors -> "voiceActor { id name { userPreferred } image { large } } characterIds"
            StatSection.Staff -> "staff { id name { userPreferred } image { large } }"
            StatSection.Studios -> "studio { id name }"
            else -> section.field
        }
        val amount = if (manga) "chaptersRead" else "minutesWatched"
        return "query (\$name: String) { User(name: \$name) { statistics { ${if (manga) "manga" else "anime"} { " +
            "${section.chart}(limit: $EntriesShown, sort: ${sort.order}) { $named count meanScore $amount mediaIds } } } } }"
    }

    // The entries of a section in an answer, null when it has none of the statistics
    fun entries(root: JSONObject, section: StatSection, manga: Boolean): List<StatEntry>? {
        val kind = root.optJSONObject("User")?.optJSONObject("statistics")?.optJSONObject(if (manga) "manga" else "anime") ?: return null
        val list = kind.optJSONArray(section.chart) ?: return null
        return (0 until list.length()).mapNotNull { index ->
            val entry = list.getJSONObject(index)
            val named = entry.optJSONObject(section.field)
            val name = when {
                section == StatSection.Genres -> entry.optString(section.field)
                section == StatSection.Tags || section == StatSection.Studios -> named?.optString("name")
                else -> named?.optJSONObject("name")?.optString("userPreferred")
            }
            if (name.isNullOrBlank()) return@mapNotNull null
            StatEntry(
                id = named?.optInt("id") ?: name.hashCode(),
                name = name,
                image = named?.optJSONObject("image")?.optString("large")?.takeIf { it.isNotBlank() && !it.endsWith(NoPicture) },
                count = entry.optInt("count"),
                meanScore = entry.optDouble("meanScore", 0.0),
                amount = entry.optInt(if (manga) "chaptersRead" else "minutesWatched"),
                titles = numbers(entry, "mediaIds"),
                characters = numbers(entry, "characterIds")
            )
        }
    }

    // The numbers of a list
    private fun numbers(json: JSONObject, key: String): List<Int> = json.optJSONArray(key)?.let { list -> (0 until list.length()).map { list.getInt(it) } }.orEmpty()

    // The end of the address of the picture AniList gives to who has none
    private const val NoPicture = "/default.jpg"

    // The status of the titles that were only planned
    private const val Planning = "PLANNING"

    // The fields of one kind, with what its totals count and what each part of its charts adds up
    private fun fields(totals: String, amount: String): String {
        val charts = listOf("scores" to "score", "lengths" to "length", "formats" to "format", "statuses" to "status", "countries" to "country", "releaseYears" to "releaseYear", "startYears" to "startYear")
        return "count meanScore standardDeviation $totals " + charts.joinToString(" ") { (chart, key) -> "$chart { $key count meanScore $amount }" }
    }

    // The statistics of an answer, null when it has none
    fun parse(root: JSONObject): UserStats? {
        val statistics = root.optJSONObject("User")?.optJSONObject("statistics") ?: return null
        val anime = statistics.optJSONObject("anime") ?: return null
        val manga = statistics.optJSONObject("manga") ?: return null
        return UserStats(kind(anime, "episodesWatched", "minutesWatched"), kind(manga, "chaptersRead", "chaptersRead"))
    }

    // The numbers of one kind, the years and the scores in order, the lengths from the shortest and the rest from the largest
    private fun kind(json: JSONObject, consumed: String, amount: String): KindStats {
        val statuses = buckets(json, "statuses", "status", amount)
        return KindStats(
            count = json.optInt("count"),
            meanScore = json.optDouble("meanScore", 0.0),
            deviation = json.optDouble("standardDeviation", 0.0),
            consumed = json.optInt(consumed),
            minutes = json.optInt("minutesWatched"),
            volumes = json.optInt("volumesRead"),
            planned = statuses.firstOrNull { it.key == Planning }?.amount ?: 0,
            scores = buckets(json, "scores", "score", amount).sortedBy { start(it.key) },
            lengths = buckets(json, "lengths", "length", amount).sortedBy { start(it.key) },
            formats = buckets(json, "formats", "format", amount).sortedByDescending { it.count },
            statuses = statuses.sortedByDescending { it.count },
            countries = buckets(json, "countries", "country", amount).sortedByDescending { it.count },
            releaseYears = buckets(json, "releaseYears", "releaseYear", amount).sortedBy { start(it.key) },
            startYears = buckets(json, "startYears", "startYear", amount).sortedBy { start(it.key) }
        )
    }

    // The parts of one chart
    private fun buckets(json: JSONObject, chart: String, key: String, amount: String): List<StatBucket> {
        val list = json.optJSONArray(chart) ?: return emptyList()
        return (0 until list.length()).map { list.getJSONObject(it) }.map {
            StatBucket(if (it.isNull(key)) null else it.optString(key), it.optInt("count"), it.optDouble("meanScore", 0.0), it.optInt(amount))
        }
    }

    // The number a key starts with, which orders ranges like 7-16 and 101+, the unknown ones last
    private fun start(key: String?): Int = key?.takeWhile { it.isDigit() }?.toIntOrNull() ?: Int.MAX_VALUE
}
