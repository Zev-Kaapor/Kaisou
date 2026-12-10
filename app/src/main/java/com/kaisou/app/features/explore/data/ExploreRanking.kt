package com.kaisou.app.features.explore.data

// Android context and annotations
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.graphics.toColorInt
// JSON
import org.json.JSONObject
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.anilist.AniCard
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.settings.data.AdultContent

// The rankings by score of anime, manga and light novels, each with the word that names it in the address, its kind for AniList, the words of its name and what it leaves out
enum class RankKind(val path: String, val type: String, @StringRes val titleRes: Int, val filter: String = "") {
    Anime("anime", "ANIME", R.string.explore_anime_top),
    Manga("manga", "MANGA", R.string.explore_manga_top, ", format_not: NOVEL"),
    Novel("novel", "MANGA", R.string.explore_novel_top, ", format: NOVEL");

    companion object {
        // The ranking an address names, the one of anime when it names none
        fun of(path: String?): RankKind = entries.firstOrNull { it.path == path } ?: Anime
    }
}

// A title of a ranking: its place, cover and the color of it, its genres, score, how many follow it and the lines that tell what it is
data class RankedUi(
    val rank: Int,
    val anilistId: Int,
    val title: String,
    val cover: String?,
    val color: Int?,
    val genres: List<String>,
    val score: Int?,
    val users: Int,
    val size: String,
    val season: String,
    val status: String
)

// A page of a ranking and whether there is another after it
data class RankedPage(val titles: List<RankedUi>, val hasMore: Boolean)

// Asks AniList for the titles by score, a page at a time, the way its own page of the top does
class ExploreRanking(context: Context) {
    private val client = AniListClient()
    private val resources = context.resources
    private val mapper = HomeMapper(resources)

    // A page of the ranking, null when AniList could not be reached, an old copy of it going to early at once while AniList is asked
    suspend fun page(kind: RankKind, page: Int, size: Int = PageSize, fresh: Boolean = false, early: ((RankedPage) -> Unit)? = null): RankedPage? {
        val adult = AdultContent.queryArgument()
        val query = "query (\$page: Int) { Page(page: \$page, perPage: $size) { pageInfo { hasNextPage } media(type: ${kind.type}${kind.filter}, sort: SCORE_DESC$adult) { $Fields } } }"
        val variables = JSONObject().put("page", page)

        // A copy on the phone young as the user chose for the Home serves again with no ask, as the shelves do
        val root = client.kept(query, variables, AniListSession.token, HomeFreshness.every.value.millis, fresh, early?.let { give -> { old -> give(read(old, page, size)) } }) ?: return null
        return read(root, page, size)
    }

    // The titles of an answer with their places, and whether there is another page
    private fun read(root: JSONObject, page: Int, size: Int): RankedPage {
        val block = root.optJSONObject("Page")
        val nodes = block?.optJSONArray("media")
        val titles = (0 until (nodes?.length() ?: 0)).mapNotNull { index ->
            val node = nodes?.optJSONObject(index) ?: return@mapNotNull null
            AniShelvesParser.card(node)?.let { card -> ranked((page - 1) * size + index + 1, card, node) }
        }
        return RankedPage(titles, block?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // A title with its place, the genres in the language of the app and the season it came out
    private fun ranked(rank: Int, card: AniCard, node: JSONObject): RankedUi {
        val genres = node.optJSONArray("genres")?.let { list -> (0 until list.length()).mapNotNull { mapper.genreName(list.getString(it)) } }.orEmpty()
        val season = if (node.isNull("season")) null else node.getString("season")
        val seasonYear = node.optInt("seasonYear")
        val color = node.optJSONObject("coverImage")?.optString("color")?.takeIf { it.startsWith("#") }?.let { runCatching { it.toColorInt() }.getOrNull() }
        return RankedUi(
            rank = rank,
            anilistId = card.id,
            title = card.title,
            cover = card.cover,
            color = color,
            genres = genres,
            score = card.score,
            users = node.optInt("popularity"),
            size = size(card),
            season = if (season != null && seasonYear > 0) "${mapper.seasonName(season) ?: season} $seasonYear" else card.year?.toString().orEmpty(),
            status = statusName(card.status)
        )
    }

    // The format and how many episodes or chapters a title has, with nothing about whether it is out, which the row says apart
    private fun size(card: AniCard): String {
        val length = when {
            card.episodes != null -> resources.getQuantityString(R.plurals.home_card_episodes, card.episodes, card.episodes)
            card.chapters != null -> resources.getQuantityString(R.plurals.home_card_chapters, card.chapters, card.chapters)
            else -> null
        }
        return listOfNotNull(mapper.formatName(card.format), length).joinToString(resources.getString(R.string.home_card_separator))
    }

    // How the app says whether a title is out, empty for the states it does not know
    private fun statusName(status: String?): String = when (status) {
        "FINISHED" -> resources.getString(R.string.title_status_finished)
        "RELEASING" -> resources.getString(R.string.title_status_releasing)
        "HIATUS" -> resources.getString(R.string.title_status_hiatus)
        "NOT_YET_RELEASED" -> resources.getString(R.string.title_status_not_yet)
        "CANCELLED" -> resources.getString(R.string.title_status_cancelled)
        else -> ""
    }

    private companion object {
        // How many titles come in a page of the whole ranking
        const val PageSize = 25

        // What a row needs: what a card needs, with the color of the cover, the genres, the followers and the season
        val Fields = AniShelvesParser.CardFields.replace("bannerImage ", "").replace("coverImage { extraLarge large }", "coverImage { large color }") +
            " genres popularity season seasonYear"
    }
}
