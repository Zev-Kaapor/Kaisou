package com.kaisou.app.features.shelf.data

// Android context
import android.content.Context
// JSON
import org.json.JSONObject
// Project resources
import com.kaisou.app.core.anilist.AniCard
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.explore.data.CardPage
import com.kaisou.app.features.explore.data.ExploreRepository
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.settings.data.AdultMode

// Asks for the rest of a shelf a page at a time, each page one request of the limit of AniList
class ShelfFeeds(context: Context) {
    private val client = AniListClient()
    private val explore = ExploreRepository(context)
    private val mapper = HomeMapper(context.resources)

    // The moment the new episodes are counted back from, so the pages do not move while the list is open, set again when it starts over
    private var until = nowSeconds()

    // A page of the shelf from where it comes, null when AniList could not be reached, an old copy of a filtered one going to early at once
    suspend fun page(source: ShelfSource, page: Int, fresh: Boolean, early: ((CardPage) -> Unit)? = null): CardPage? {
        if (page == 1) until = nowSeconds()
        return when (source) {
            is ShelfSource.Filter -> explore.page(source.filter, page, fresh, early)
            is ShelfSource.Recommended -> recommended(source.manga, page)
            ShelfSource.Airing -> airing(page)
            ShelfSource.Sequels -> sequels(page)
        }
    }

    // What AniList recommends of a kind after the list of the user, the best rated first, a few pages in a row left out when the choice about adult titles hides all
    private suspend fun recommended(manga: Boolean, page: Int): CardPage? {
        if (AniListSession.viewer == null) return CardPage(emptyList(), false)
        val type = if (manga) "MANGA" else "ANIME"
        val query = "query (\$page: Int) { Page(page: \$page, perPage: $PageSize) { pageInfo { hasNextPage } " +
            "recommendations(sort: RATING_DESC, onList: true) { mediaRecommendation { $Fields } } } }"
        var tried = 0
        while (true) {
            val root = client.query(query, JSONObject().put("page", page + tried), AniListSession.token) ?: return null
            val block = root.optJSONObject("Page")
            val more = block?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
            val nodes = block?.optJSONArray("recommendations")
            val found = (0 until (nodes?.length() ?: 0))
                .mapNotNull { nodes?.optJSONObject(it)?.optJSONObject("mediaRecommendation") }
                .filter { it.optString("type") == type && AdultContent.allows(it.optBoolean("isAdult")) && it.isNull("mediaListEntry") }
                .mapNotNull { AniShelvesParser.card(it) }
                .distinctBy { it.id }
            tried++
            if (found.isNotEmpty()) return CardPage(found.map(::cardOf), more, tried)
            if (!more || tried >= AdultContent.DryPages) return CardPage(emptyList(), false, tried)
        }
    }

    // The episodes that aired, newest first and a title once, going back in time a page at a time, none when only the adult titles are wanted
    private suspend fun airing(page: Int): CardPage? {
        if (AdultContent.mode.value == AdultMode.Only) return CardPage(emptyList(), false)
        val query = "query (\$page: Int, \$until: Int) { Page(page: \$page, perPage: $PageSize) { pageInfo { hasNextPage } " +
            "airingSchedules(airingAt_lesser: \$until, sort: TIME_DESC) { airingAt episode media { $Fields } } } }"
        val root = client.query(query, JSONObject().put("page", page).put("until", until), AniListSession.token) ?: return null
        val block = root.optJSONObject("Page")
        val now = System.currentTimeMillis()
        val cards = AniShelvesParser.airing(block?.optJSONArray("airingSchedules")).map { mapper.airingCard(it, now) }
        return CardPage(cards, block?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // The sequels of what the user finished, a batch of them in each page
    private suspend fun sequels(page: Int): CardPage? {
        val userId = AniListSession.viewer?.id ?: return CardPage(emptyList(), false)
        val found = client.sequelsPage(userId, AniListSession.token, AdultContent.mode.value == AdultMode.Only, page) ?: return null
        return CardPage(found.cards.map(::cardOf), found.hasMore)
    }

    // A title as a card, with its format and length in the line under its name
    private fun cardOf(card: AniCard): CardUi = mapper.card(card, details = mapper.size(card))

    private companion object {
        // How many titles come in a page, the most AniList gives
        const val PageSize = 50

        // What a title needs: what a card needs and its kind
        const val Fields = AniShelvesParser.CardFields + " type"

        // The seconds since 1970, which is what AniList counts time in
        fun nowSeconds(): Long = System.currentTimeMillis() / 1000L
    }
}
