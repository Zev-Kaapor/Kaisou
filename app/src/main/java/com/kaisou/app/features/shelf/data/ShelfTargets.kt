package com.kaisou.app.features.shelf.data

// Android annotations
import androidx.annotation.StringRes
// Project resources
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.features.explore.data.ExploreShelf
import com.kaisou.app.features.explore.data.browseFilter
import com.kaisou.app.features.home.data.CardShape
import com.kaisou.app.features.home.data.ShelfId
import com.kaisou.app.features.home.data.ShelfUi

// Where the rest of a shelf comes from: a filter that picks it from AniList, what AniList recommends of one kind, the new episodes or the sequels
sealed interface ShelfSource {
    data class Filter(val filter: String) : ShelfSource
    data class Recommended(val manga: Boolean) : ShelfSource
    data object Airing : ShelfSource
    data object Sequels : ShelfSource
}

// Where a shelf opens to see all of it: the words of its name, the shape of its cards, where the rest of it comes from and what it had when it was left
class ShelfTarget(@StringRes val titleRes: Int, val shape: CardShape, val source: ShelfSource?, val kept: ShelfUi?)

// The shelves of the Home that were made for the user, kept as they were when their arrow was touched, to show first what the Home showed
object ShelfHandoff {
    private val kept = mutableMapOf<ShelfId, ShelfUi>()

    // Keeps the shelf as it is shown now
    fun keep(shelf: ShelfUi) {
        kept[shelf.id] = shelf
    }

    // The shelf as it was kept, none when the app was closed in between
    fun get(id: ShelfId): ShelfUi? = kept[id]
}

// Finds where each shelf opens, by the key put in the address, one for the shelves of the browser and one for the ones of the Home
object ShelfTargets {
    private const val ExplorePrefix = "explore:"
    private const val HomePrefix = "home:"

    // Where the rest of a shelf of the Home comes from, none for the ones of the lists of the user, which have their own screen
    private fun homeSource(id: ShelfId): ShelfSource? = when (id) {
        ShelfId.Trending -> filter(browseFilter(ExploreShelf.AnimeTrending))
        ShelfId.TrendingManga -> ShelfSource.Filter("type: MANGA, sort: TRENDING_DESC")
        ShelfId.Popular -> filter(browseFilter(ExploreShelf.AnimeSeason))
        ShelfId.Upcoming -> filter(browseFilter(ExploreShelf.AnimeUpcoming))
        ShelfId.NewAnime -> ShelfSource.Filter("type: ANIME, sort: ID_DESC, popularity_greater: ${AniShelvesParser.NewMinPopularity}")
        ShelfId.NewManga -> ShelfSource.Filter("type: MANGA, sort: ID_DESC, popularity_greater: ${AniShelvesParser.NewMinPopularity}")
        ShelfId.RecentPopular -> ShelfSource.Filter("type: ANIME, status_in: [RELEASING, FINISHED], sort: POPULARITY_DESC")
        ShelfId.RecentReleases -> ShelfSource.Filter("type: ANIME, status_in: [RELEASING, FINISHED], sort: START_DATE_DESC")
        ShelfId.NewEpisodes -> ShelfSource.Airing
        ShelfId.MissingSequels -> ShelfSource.Sequels
        ShelfId.RecommendedAnime -> ShelfSource.Recommended(manga = false)
        ShelfId.RecommendedManga -> ShelfSource.Recommended(manga = true)
        else -> null
    }

    // The source of a filter, none when the shelf has none
    private fun filter(text: String?): ShelfSource? = text?.let { ShelfSource.Filter(it) }

    // Whether a shelf of the Home has a place to see all of it besides the lists of the user
    fun opensFromHome(id: ShelfId): Boolean = homeSource(id) != null

    // The key of a shelf of the browser and of a shelf of the Home
    fun exploreKey(shelf: ExploreShelf): String = ExplorePrefix + shelf.name
    fun homeKey(id: ShelfId): String = HomePrefix + id.name

    // Where the shelf of a key opens, none when the key names nothing
    fun resolve(key: String?): ShelfTarget? {
        if (key == null) return null
        if (key.startsWith(ExplorePrefix)) {
            val shelf = ExploreShelf.entries.firstOrNull { it.name == key.removePrefix(ExplorePrefix) } ?: return null
            return filter(browseFilter(shelf))?.let { ShelfTarget(shelf.titleRes, CardShape.Poster, it, null) }
        }
        val id = ShelfId.entries.firstOrNull { it.name == key.removePrefix(HomePrefix) } ?: return null
        val kept = ShelfHandoff.get(id)

        // The new episodes are wide cards, as on the Home, even when the app was closed and what the Home showed is gone
        val shape = kept?.shape ?: if (id == ShelfId.NewEpisodes) CardShape.Wide else CardShape.Poster
        return homeSource(id)?.let { ShelfTarget(id.titleRes, shape, it, kept) }
    }
}
