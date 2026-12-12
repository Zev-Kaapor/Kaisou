package com.kaisou.app.features.explore.data

// Android context
import android.content.Context
// JSON
import org.json.JSONObject
// Java time
import java.time.LocalDate
// Project resources
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniSeason
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.settings.data.AdultContent

// A page of titles, whether there is another after it, and how many pages of AniList it took to fill it
data class CardPage(val cards: List<CardUi>, val hasMore: Boolean, val pages: Int = 1)

// The next episode of a title on the air and when it airs, in seconds
data class NextEpisode(val number: Int, val at: Long)

// What the hero says about a title besides its pictures: the year, the format, the genres, the next episode and the synopsis
data class HeroFacts(
    val year: Int?,
    val format: String?,
    val genres: List<String>,
    val next: NextEpisode?,
    // The synopsis as AniList gives it, in English and on one paragraph
    val synopsis: String
)

// A title of the hero with what is said about it
data class HeroTitle(val card: CardUi, val facts: HeroFacts)

// Asks AniList for what the browser shows
class ExploreRepository(context: Context) {
    private val client = AniListClient()
    private val mapper = HomeMapper(context.resources)

    // The answer to a question, a copy on the phone young as the user chose for the Home, none of it when asked to be fresh
    private suspend fun answer(query: String, variables: JSONObject, fresh: Boolean, early: ((JSONObject) -> Unit)? = null): JSONObject? =
        client.kept(query, variables, AniListSession.token, HomeFreshness.every.value.millis, fresh, early)

    // The titles of the hero: the most popular on the air and of the next season, mixed, in one question of two points
    suspend fun spotlight(fresh: Boolean = false): List<HeroTitle>? {
        val adult = AdultContent.queryArgument()
        val season = AniSeason.of(LocalDate.now())
        val query = "query { " +
            "airing: Page(perPage: $AiringCount) { media(type: ANIME, status: RELEASING, sort: POPULARITY_DESC$adult) { $HeroFields } } " +
            "coming: Page(perPage: $ComingCount) { media(type: ANIME, status: NOT_YET_RELEASED, season: ${season.name}, seasonYear: ${season.year}, sort: POPULARITY_DESC$adult) { $HeroFields } } }"
        val root = answer(query, JSONObject(), fresh) ?: return null
        val airing = titles(root, "airing")
        val coming = titles(root, "coming")

        // Two of what is on the air and then one of what is coming, so the hero is never only one of them
        return airing.chunked(AiringRun).flatMapIndexed { index, run -> run + listOfNotNull(coming.getOrNull(index)) } + coming.drop(airing.chunked(AiringRun).size)
    }

    // The titles of one of the lists of the answer with what the hero says about each, each once
    private fun titles(root: JSONObject, name: String): List<HeroTitle> {
        val nodes = root.optJSONObject(name)?.optJSONArray("media") ?: return emptyList()
        return (0 until nodes.length()).mapNotNull { nodes.optJSONObject(it) }.mapNotNull { node ->
            AniShelvesParser.card(node)?.let { card -> card to facts(node) }
        }.distinctBy { it.first.id }.map { (card, facts) -> HeroTitle(mapper.card(card, details = mapper.size(card)), facts) }
    }

    // What the hero says about a title: year, format, genres, next episode and synopsis
    private fun facts(node: JSONObject): HeroFacts {
        val genres = node.optJSONArray("genres")?.let { list -> (0 until list.length()).mapNotNull { mapper.genreName(list.getString(it)) } }.orEmpty()
        val next = node.optJSONObject("nextAiringEpisode")?.let { NextEpisode(it.optInt("episode"), it.optLong("airingAt")) }?.takeIf { it.number > 0 }
        return HeroFacts(
            year = node.optInt("seasonYear").takeIf { it > 0 } ?: node.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 },
            format = mapper.formatName(node.optString("format")),
            genres = genres.take(GenresMax),
            next = next,
            synopsis = node.optString("description").takeIf { it != "null" }.orEmpty().replace(Tags, " ").replace(Spaces, " ").trim()
        )
    }

    // The titles of one shelf, one point of the limit, null when AniList could not be reached, an old copy going to early at once
    suspend fun cards(shelf: ExploreShelf, fresh: Boolean = false, early: ((List<CardUi>) -> Unit)? = null): List<CardUi>? {
        val filter = browseFilter(shelf) ?: return null
        val query = "query { Page(perPage: $ShelfCount) { media($filter${AdultContent.queryArgument()}) { $CardFields } } }"
        return answer(query, JSONObject(), fresh, early?.let { give -> { old -> give(cards(old, "Page")) } })?.let { cards(it, "Page") }
    }

    // A page of the whole shelf picked by a filter, 25 at a time with no end, null when AniList could not be reached
    suspend fun page(filter: String, page: Int, fresh: Boolean = false, early: ((CardPage) -> Unit)? = null): CardPage? {
        val query = "query (\$page: Int) { Page(page: \$page, perPage: $PageSize) { pageInfo { hasNextPage } media($filter${AdultContent.queryArgument()}) { $CardFields } } }"
        val root = answer(query, JSONObject().put("page", page), fresh, early?.let { give -> { old -> give(cardPage(old)) } }) ?: return null
        return cardPage(root)
    }

    // The titles of an answer made of a page and whether there is another
    private fun cardPage(root: JSONObject): CardPage =
        CardPage(cards(root, "Page"), root.optJSONObject("Page")?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)

    // The titles of one of the lists of the answer, each once
    private fun cards(root: JSONObject, name: String): List<CardUi> {
        val nodes = root.optJSONObject(name)?.optJSONArray("media") ?: return emptyList()
        return (0 until nodes.length()).mapNotNull { nodes.optJSONObject(it) }.mapNotNull { AniShelvesParser.card(it) }
            .distinctBy { it.id }.map { card -> mapper.card(card, details = mapper.size(card)) }
    }

    private companion object {
        // How many titles come from each list, and how many of the ones on the air go before one that is coming
        const val AiringCount = 4
        const val ComingCount = 2
        const val AiringRun = 2

        // How many titles each shelf under the hero has, and how many come in a page of the whole shelf
        const val ShelfCount = 15
        const val PageSize = 25

        // The marks of the page that AniList leaves in a synopsis and the runs of blanks, which become a single space
        val Tags = Regex("<[^>]*>")
        val Spaces = Regex("\\s+")

        // How many genres the hero shows
        const val GenresMax = 3

        // What a title of the hero needs besides the cards: genres, year, cover color and places in the rankings
        val HeroFields = "${AniShelvesParser.CardFields.replace("bannerImage ", "").replace("coverImage { extraLarge large }", "coverImage { large color }")} " +
            "genres seasonYear description(asHtml: false)"

        // What a title needs here is what the cards need: the cover that is not the biggest and no wide picture
        val CardFields = AniShelvesParser.CardFields.replace("bannerImage ", "").replace("coverImage { extraLarge large }", "coverImage { large }")
    }
}
