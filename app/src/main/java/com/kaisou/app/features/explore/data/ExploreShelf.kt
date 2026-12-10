package com.kaisou.app.features.explore.data

// Android annotations
import androidx.annotation.StringRes
// Java time
import java.time.LocalDate
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.anilist.AniSeason

// The shelves of the browser in the order they come down the screen, each kind next to its twins: the words of the name and the ranking it is, if it is one
enum class ExploreShelf(@StringRes val titleRes: Int, val ranking: RankKind? = null) {
    AnimeTrending(R.string.explore_anime_trending),
    MangaTrending(R.string.explore_manga_trending),
    NovelTrending(R.string.explore_novel_trending),
    AnimeSeason(R.string.explore_anime_season),
    MangaPopular(R.string.explore_manga_popular),
    AnimeUpcoming(R.string.explore_anime_upcoming),
    MangaUpcoming(R.string.explore_manga_upcoming),
    NovelUpcoming(R.string.explore_novel_upcoming),
    AnimeAllTime(R.string.explore_anime_all_time),
    MangaAllTime(R.string.explore_manga_all_time),
    NovelAllTime(R.string.explore_novel_all_time),
    Manhwa(R.string.explore_manhwa_popular),
    AnimeTop(R.string.explore_anime_top, RankKind.Anime),
    MangaTop(R.string.explore_manga_top, RankKind.Manga),
    NovelTop(R.string.explore_novel_top, RankKind.Novel)
}

// What picks the titles of a shelf in a question of AniList, with the season as the app counts it now, none for the ones that are a ranking
fun browseFilter(shelf: ExploreShelf): String? {
    val season = AniSeason.of(LocalDate.now())
    val next = season.next()
    val manga = "type: MANGA${RankKind.Manga.filter}"
    val novel = "type: MANGA${RankKind.Novel.filter}"
    return when (shelf) {
        ExploreShelf.AnimeTrending -> "type: ANIME, sort: TRENDING_DESC"
        ExploreShelf.MangaTrending -> "$manga, sort: TRENDING_DESC"
        ExploreShelf.NovelTrending -> "$novel, sort: TRENDING_DESC"
        ExploreShelf.AnimeSeason -> "type: ANIME, season: ${season.name}, seasonYear: ${season.year}, sort: POPULARITY_DESC"
        ExploreShelf.MangaPopular -> "$manga, status: RELEASING, sort: POPULARITY_DESC"
        ExploreShelf.AnimeUpcoming -> "type: ANIME, season: ${next.name}, seasonYear: ${next.year}, sort: POPULARITY_DESC"
        ExploreShelf.MangaUpcoming -> "$manga, status: NOT_YET_RELEASED, sort: POPULARITY_DESC"
        ExploreShelf.NovelUpcoming -> "$novel, status: NOT_YET_RELEASED, sort: POPULARITY_DESC"
        ExploreShelf.AnimeAllTime -> "type: ANIME, sort: POPULARITY_DESC"
        ExploreShelf.MangaAllTime -> "$manga, sort: POPULARITY_DESC"
        ExploreShelf.NovelAllTime -> "$novel, sort: POPULARITY_DESC"
        ExploreShelf.Manhwa -> "$manga, countryOfOrigin: KR, sort: POPULARITY_DESC"
        ExploreShelf.AnimeTop, ExploreShelf.MangaTop, ExploreShelf.NovelTop -> null
    }
}
