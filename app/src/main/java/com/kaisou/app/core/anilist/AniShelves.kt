package com.kaisou.app.core.anilist

// JSON parsing
import org.json.JSONArray
import org.json.JSONObject

// A title as the shelves of the Home need it, a small part of what a title has
data class AniCard(
    val id: Int,
    val title: String,
    // The names it goes by and the year it started, which the other sites find its pictures by
    val names: List<String>,
    val year: Int?,
    // The score from 0 to 100, null when it has none
    val score: Int?,
    val cover: String?,
    val banner: String?,
    // Whether it is out, like RELEASING, then the format, like TV or MANGA, and how many episodes or chapters it has
    val status: String?,
    val format: String?,
    val episodes: Int?,
    val chapters: Int?,
    // How many episodes have aired so far, known only while the title is airing, when it has no total yet
    val aired: Int?,
    // The id on MyAnimeList, which gives the rating of an anime, and whether AniList marks the title for adults
    val malId: Int? = null,
    val adult: Boolean = false,
    // The score the user gave it from 0 to 100, null when it is not on their list or has no score
    val userScore: Int? = null,
    // The other names it may be found by on the other sites, which are only tried when its own names find nothing
    val aliases: List<String> = emptyList()
)

// One list of the user shown as a shelf of the Home: the name it is found by, its kind and its state
class AniListAsk(val alias: String, val type: String, val status: String)

// A title on the list of the user and how far the user is in it
data class AniEntry(val card: AniCard, val progress: Int)

// A page of titles and whether there is another after it
data class AniCardPage(val cards: List<AniCard>, val hasMore: Boolean)

// A new episode that aired: the title, which episode it is and when it aired, in seconds
data class AniAiring(val card: AniCard, val episode: Int, val airedAt: Long)

// What a person did lately: moved a title on their list, with its status and progress, or wrote a text
data class AniActivity(
    val id: Int,
    val userId: Int,
    val userName: String,
    val avatar: String?,
    val createdAt: Long,
    val status: String?,
    val progress: String?,
    val text: String?,
    val card: AniCard?,
    // Whether the title is for adults, which the stories hide only when the option to hide them is on
    val adult: Boolean,
    val likeCount: Int,
    val replyCount: Int,
    val isLiked: Boolean,
    // Whether the user follows the activity, to know of its new comments, which only the questions that ask for it say
    val isSubscribed: Boolean = false,
    // Whether it is a message left on the page of the person, whose user is who sent it, which only the pages of a person ask for
    val isMessage: Boolean = false
)

// A comment on an activity, with the time in seconds
data class AniReply(
    val id: Int,
    val userId: Int,
    val userName: String,
    val avatar: String?,
    val text: String,
    val createdAt: Long,
    val likeCount: Int,
    val isLiked: Boolean
)

// How an activity stands after a like was given or taken back
data class AniLike(val isLiked: Boolean, val likeCount: Int)

// The shelves of the Home as AniList answers them
class AniShelves(
    // What the people the user follows did, the newest first, and what the user did
    val following: List<AniActivity>,
    val mine: List<AniActivity>,
    val watching: List<AniEntry>,
    val reading: List<AniEntry>,
    val plannedAnime: List<AniEntry>,
    val plannedManga: List<AniEntry>,
    val airing: List<AniAiring>,
    // What is on the way up, what is popular this season, what comes next season and what was added lately, no matter the user
    val trending: List<AniCard>,
    val trendingManga: List<AniCard>,
    val popular: List<AniCard>,
    val upcoming: List<AniCard>,
    val newAnime: List<AniCard>,
    val newManga: List<AniCard>,
    // The adult anime that came out lately, only asked when the user wants only the adult titles
    val recent: List<AniCard> = emptyList(),
    // The most popular adult anime among the recent ones, asked in place of the popular of the season
    val popularRecent: List<AniCard> = emptyList()
) {
    // The shelves come in parts that bring different lists and leave the others empty, so putting two together is joining each list
    fun merge(other: AniShelves) = AniShelves(
        following = following + other.following,
        mine = mine + other.mine,
        watching = watching + other.watching,
        reading = reading + other.reading,
        plannedAnime = plannedAnime + other.plannedAnime,
        plannedManga = plannedManga + other.plannedManga,
        airing = airing + other.airing,
        trending = trending + other.trending,
        trendingManga = trendingManga + other.trendingManga,
        popular = popular + other.popular,
        upcoming = upcoming + other.upcoming,
        newAnime = newAnime + other.newAnime,
        newManga = newManga + other.newManga,
        recent = recent + other.recent,
        popularRecent = popularRecent + other.popularRecent
    )

    // The same shelves with every card of a title changed as asked
    fun withCards(change: (AniCard) -> AniCard): AniShelves {
        // The titles of the lists and of the activities with their cards changed
        fun entries(list: List<AniEntry>) = list.map { it.copy(card = change(it.card)) }

        // An activity with no title is left as it is
        fun activities(list: List<AniActivity>) = list.map { activity -> activity.card?.let { activity.copy(card = change(it)) } ?: activity }
        return AniShelves(
            activities(following), activities(mine), entries(watching), entries(reading), entries(plannedAnime), entries(plannedManga),
            airing.map { it.copy(card = change(it.card)) }, trending.map(change), trendingManga.map(change), popular.map(change),
            upcoming.map(change), newAnime.map(change), newManga.map(change), recent.map(change), popularRecent.map(change)
        )
    }

    // The same shelves with the ones of what the user watches, reads and plans
    fun withLists(watching: List<AniEntry>, reading: List<AniEntry>, plannedAnime: List<AniEntry>, plannedManga: List<AniEntry>) =
        AniShelves(following, mine, watching, reading, plannedAnime, plannedManga, airing, trending, trendingManga, popular, upcoming, newAnime, newManga, recent, popularRecent)

    // The shelves with nothing in them
    companion object {
        val Empty = AniShelves(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )
    }
}

// The titles recommended for the user, anime and manga apart
class AniRecommended(val anime: List<AniCard>, val manga: List<AniCard>)

// Reads the answer of the one request that brings every shelf
object AniShelvesParser {
    // What a card needs of a title, asked of AniList
    const val CardFields = "id idMal isAdult title { romaji english native } synonyms status format episodes chapters nextAiringEpisode { episode airingAt } startDate { year } averageScore meanScore bannerImage coverImage { extraLarge large } mediaListEntry { userScore: score(format: POINT_100) }"

    // The names a title is known by: the English one and the romaji, and the native one first when the title is for adults
    fun names(media: JSONObject): List<String> {
        val title = media.optJSONObject("title")
        return listOfNotNull(text(title, "english"), text(title, "romaji"), text(title, "native").takeIf { media.optBoolean("isAdult") }).distinct()
    }

    // The other names the other sites may know a title by: Latin synonyms first, then the native name and the other synonyms
    fun aliases(media: JSONObject): List<String> {
        val native = text(media.optJSONObject("title"), "native")
        val synonyms = media.optJSONArray("synonyms")?.let { list -> (0 until list.length()).mapNotNull { list.optString(it).trim().takeIf { name -> name.isNotEmpty() } } }.orEmpty()
        val (latin, other) = synonyms.partition { name -> name.all { it.code < LatinLimit } }
        return (latin + listOfNotNull(native) + other).distinct().filter { it !in names(media) }
    }

    // The first code that is not of the Latin letters, which the names in another script start at
    private const val LatinLimit = 128

    // The new titles only count when some people already have them, otherwise the ones just made up fill the shelf
    const val NewMinPopularity = 100

    // How many recommendations are kept
    private const val RecommendedSize = 20

    // What is recommended after the list: anime from the whole list, manga from the last read, no repeats, adult or not as wanted
    fun parseRecommended(data: JSONObject, adultOnly: Boolean = false): AniRecommended {
        val found = mutableListOf<JSONObject>()
        for (key in listOf("byRating", "byNew")) {
            val items = data.optJSONObject(key)?.optJSONArray("recommendations") ?: continue
            for (index in 0 until items.length()) items.getJSONObject(index).optJSONObject("mediaRecommendation")?.let(found::add)
        }
        val lists = data.optJSONObject("mangaSeeds")?.optJSONArray("lists")
        for (listIndex in 0 until (lists?.length() ?: 0)) {
            val entries = lists!!.getJSONObject(listIndex).optJSONArray("entries") ?: continue
            for (entryIndex in 0 until entries.length()) {
                val nodes = entries.getJSONObject(entryIndex).optJSONObject("media")?.optJSONObject("recommendations")?.optJSONArray("nodes") ?: continue
                for (nodeIndex in 0 until nodes.length()) nodes.getJSONObject(nodeIndex).optJSONObject("mediaRecommendation")?.let(found::add)
            }
        }
        return AniRecommended(best(found, "ANIME", adultOnly), best(found, "MANGA", adultOnly))
    }

    // A comment, null when it has no id
    fun reply(json: JSONObject): AniReply? {
        if (json.isNull("id")) return null
        val user = json.optJSONObject("user")
        return AniReply(
            id = json.getInt("id"),
            userId = user?.optInt("id") ?: 0,
            userName = text(user, "name").orEmpty(),
            avatar = text(user?.optJSONObject("avatar"), "large"),
            text = text(json, "text").orEmpty(),
            createdAt = json.optLong("createdAt"),
            likeCount = json.optInt("likeCount"),
            isLiked = json.optBoolean("isLiked")
        )
    }

    // The ids of the anime that are a sequel of something the user finished, each once, only the adult ones when asked
    fun sequelIds(data: JSONObject, adultOnly: Boolean = false): List<Int> {
        val lists = data.optJSONObject("completed")?.optJSONArray("lists") ?: return emptyList()
        val ids = mutableListOf<Int>()
        for (listIndex in 0 until lists.length()) {
            val entries = lists.getJSONObject(listIndex).optJSONArray("entries") ?: continue
            for (entryIndex in 0 until entries.length()) {
                val edges = entries.getJSONObject(entryIndex).optJSONObject("media")?.optJSONObject("relations")?.optJSONArray("edges") ?: continue
                for (edgeIndex in 0 until edges.length()) {
                    val edge = edges.getJSONObject(edgeIndex)
                    val node = edge.optJSONObject("node") ?: continue
                    val wanted = !adultOnly || node.optBoolean("isAdult")
                    if (wanted && edge.optString("relationType") == "SEQUEL" && node.optString("type") == "ANIME" && !node.isNull("id")) ids += node.getInt("id")
                }
            }
        }
        return ids.distinct()
    }

    // The sequels found, the best scored first
    fun parseSequels(data: JSONObject): List<AniCard> = sequelCards(data).take(RecommendedSize)

    // All the sequels of an answer, the best scored first
    fun sequelCards(data: JSONObject): List<AniCard> = cards(data, "sequels").sortedByDescending { it.score ?: 0 }

    // The best scored recommendations of a type, adult or not as wanted, without the ones already on the list
    private fun best(found: List<JSONObject>, type: String, adultOnly: Boolean): List<AniCard> =
        found
            .filter { it.optString("type") == type && it.optBoolean("isAdult") == adultOnly && it.isNull("mediaListEntry") }
            .mapNotNull { card(it) }
            .distinctBy { it.id }
            .sortedByDescending { it.score ?: 0 }
            .take(RecommendedSize)

    // How far back the new episodes of the adult titles go, as theirs come out slowly, and the pages that bring them
    const val AdultAiredDays = 60L
    val AdultAiredPages = listOf("releasing", "releasingMore", "ended")
    private const val SecondsPerDay = 24L * 60L * 60L
    private const val MillisPerSecond = 1000L

    // Reads the shelves of the Home from the answer, the time given being the one the age of the adult episodes counts from
    fun parse(data: JSONObject, now: Long = System.currentTimeMillis() / MillisPerSecond): AniShelves =
        AniShelves(
            following = activities(data.optJSONObject("activity")?.optJSONArray("activities")),
            mine = activities(data.optJSONObject("mine")?.optJSONArray("activities")),
            watching = entries(data.optJSONObject("watching")),
            reading = entries(data.optJSONObject("reading")),
            plannedAnime = entries(data.optJSONObject("plannedAnime")),
            plannedManga = entries(data.optJSONObject("plannedManga")),
            airing = airing(data.optJSONObject("airing")?.optJSONArray("airingSchedules")) + adultAiring(data, now),
            trending = cards(data, "trending"),
            trendingManga = cards(data, "trendingManga"),
            popular = cards(data, "popular"),
            upcoming = cards(data, "upcoming"),
            newAnime = cards(data, "newAnime"),
            newManga = cards(data, "newManga"),
            recent = cards(data, "recent"),
            popularRecent = cards(data, "popularRecent")
        )

    // The activities of a list or of a text, and of a message when asked, the ones with no user left out
    fun activities(items: JSONArray?, withMessages: Boolean = false): List<AniActivity> {
        if (items == null) return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.getJSONObject(index)
            val typename = item.optString("__typename")
            val isMessage = withMessages && typename == "MessageActivity"
            if ((typename != "ListActivity" && typename != "TextActivity" && !isMessage) || item.isNull("id")) return@mapNotNull null
            val user = item.optJSONObject("user")?.takeUnless { it.isNull("id") } ?: return@mapNotNull null
            val isList = typename == "ListActivity"
            val media = item.optJSONObject("media")
            val card = if (isList) (card(media) ?: return@mapNotNull null) else null
            val text = if (isList) null else (text(item, "text") ?: return@mapNotNull null)
            AniActivity(
                id = item.getInt("id"),
                userId = user.getInt("id"),
                userName = text(user, "name").orEmpty(),
                avatar = text(user.optJSONObject("avatar"), "large"),
                createdAt = item.optLong("createdAt"),
                status = text(item, "status"),
                progress = text(item, "progress"),
                text = text,
                card = card,
                adult = media?.optBoolean("isAdult") == true,
                likeCount = item.optInt("likeCount"),
                replyCount = item.optInt("replyCount"),
                isLiked = item.optBoolean("isLiked"),
                isSubscribed = item.optBoolean("isSubscribed"),
                isMessage = isMessage
            )
        }
    }

    // The entries of a list of the user, in the order AniList sent them
    fun entries(collection: JSONObject?): List<AniEntry> {
        val lists = collection?.optJSONArray("lists") ?: return emptyList()
        return (0 until lists.length()).flatMap { index ->
            val entries = lists.getJSONObject(index).optJSONArray("entries") ?: JSONArray()
            (0 until entries.length()).mapNotNull { position ->
                val entry = entries.getJSONObject(position)
                card(entry.optJSONObject("media"))?.let { AniEntry(it, entry.optInt("progress")) }
            }
        }
    }

    // The episodes that aired, a title once with its newest episode, and the ones for adults left out
    fun airing(schedules: JSONArray?): List<AniAiring> {
        if (schedules == null) return emptyList()
        return (0 until schedules.length())
            .map { schedules.getJSONObject(it) }
            .filterNot { it.optJSONObject("media")?.optBoolean("isAdult") == true }
            .mapNotNull { item -> card(item.optJSONObject("media"))?.let { AniAiring(it, item.optInt("episode"), item.optLong("airingAt")) } }
            .distinctBy { it.card.id }
    }

    // The adult episodes of the last days read from their titles, each title once with its newest, the latest first
    private fun adultAiring(data: JSONObject, now: Long): List<AniAiring> {
        val since = now - AdultAiredDays * SecondsPerDay
        val titles = AdultAiredPages.mapNotNull { data.optJSONObject(it)?.optJSONArray("media") }
            .flatMap { media -> (0 until media.length()).map { media.getJSONObject(it) } }
        return titles.mapNotNull { media ->
            val nodes = media.optJSONObject("airingSchedule")?.optJSONArray("nodes") ?: return@mapNotNull null
            val newest = (0 until nodes.length()).map { nodes.getJSONObject(it) }
                .filter { it.optLong("airingAt") in since..now }
                .maxByOrNull { it.optLong("airingAt") } ?: return@mapNotNull null
            card(media)?.let { AniAiring(it, newest.optInt("episode"), newest.optLong("airingAt")) }
        }.distinctBy { it.card.id }.sortedByDescending { it.airedAt }
    }

    // The titles of a page of media
    private fun cards(data: JSONObject, key: String): List<AniCard> {
        val media = data.optJSONObject(key)?.optJSONArray("media") ?: return emptyList()
        return (0 until media.length()).mapNotNull { card(media.getJSONObject(it)) }
    }

    // Reads a card of a title, null when it has no id
    fun card(media: JSONObject?): AniCard? {
        if (media == null || media.isNull("id")) return null
        val title = media.optJSONObject("title")
        val cover = media.optJSONObject("coverImage")
        return AniCard(
            id = media.getInt("id"),
            // The English name is the one people know, the romaji is the fallback
            title = text(title, "english") ?: text(title, "romaji").orEmpty(),

            // An adult title often goes by its Japanese name on the other sites, so it is one of the names too
            names = names(media),
            year = media.optJSONObject("startDate")?.let { number(it, "year") },
            // The weighted score only comes when enough people scored the title, the plain mean of the scores fills the gap
            score = number(media, "averageScore") ?: number(media, "meanScore"),
            cover = text(cover, "extraLarge") ?: text(cover, "large"),
            banner = text(media, "bannerImage"),
            status = text(media, "status"),
            format = text(media, "format"),
            episodes = number(media, "episodes"),
            chapters = number(media, "chapters"),
            aired = media.optJSONObject("nextAiringEpisode")?.let { aired(it, System.currentTimeMillis() / 1000L) },
            malId = number(media, "idMal"),
            adult = media.optBoolean("isAdult"),
            userScore = media.optJSONObject("mediaListEntry")?.let { number(it, "userScore") },
            aliases = aliases(media)
        )
    }

    // How many episodes are out going by the next one, which counts too once its time has passed, since a kept answer gets old
    fun aired(next: JSONObject, nowSeconds: Long): Int? {
        val episode = number(next, "episode") ?: return null
        val out = if (next.optLong("airingAt") in 1..nowSeconds) episode else episode - 1
        return out.takeIf { it > 0 }
    }

    // Reads a positive number, null when it is missing
    private fun number(json: JSONObject, key: String): Int? = if (json.isNull(key)) null else json.optInt(key).takeIf { it > 0 }

    // Reads a text, null when it is missing or comes as "null"
    private fun text(json: JSONObject?, key: String): String? =
        if (json == null || json.isNull(key)) null else json.getString(key).takeIf { it.isNotBlank() }
}
