package com.kaisou.app.features.explore.ui

// Android framework and lifecycle
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
// Image loading
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
// Coroutines
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
// Project resources
import com.kaisou.app.core.artwork.ArtworkRepository
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.artwork.LogoCheck
import com.kaisou.app.core.artwork.artRequest
import com.kaisou.app.core.artwork.logoRequest
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.core.rating.ContentRating
import com.kaisou.app.core.rating.RatingRepository
import com.kaisou.app.core.translation.GoogleTranslator
import com.kaisou.app.features.explore.data.ExploreRanking
import com.kaisou.app.features.explore.data.ExploreRepository
import com.kaisou.app.features.explore.data.ExploreShelf
import com.kaisou.app.features.explore.data.HeroFacts
import com.kaisou.app.features.explore.data.HeroTitle
import com.kaisou.app.features.explore.data.RankKind
import com.kaisou.app.features.explore.data.RankedUi
import com.kaisou.app.features.home.data.CardUi

// A title of the hero: its name, the wide picture, its logo when it can be seen on the dark page, and what is said of it
data class ExploreHeroItem(
    val anilistId: Int,
    val title: String,
    val backdropUrl: String,
    val logoUrl: String?,
    val facts: HeroFacts,
    val synopsis: String?,
    // The age rating of the title for the country of the user, null when it has none
    val rating: ContentRating?
)

// The hero at the top of the browser: its titles, and whether they are still coming
data class ExploreHero(val items: List<ExploreHeroItem> = emptyList(), val loading: Boolean = true)

// What the shelves have so far: the cards of the ones that are rows of posters and the rows of the rankings, each when it came
data class ExploreShelves(val cards: Map<ExploreShelf, List<CardUi>> = emptyMap(), val ranked: Map<RankKind, List<RankedUi>> = emptyMap())

// The browser: for now the hero, which is made of what is popular on the air and what is coming
class ExploreViewModel(application: Application) : AndroidViewModel(application), Reloadable {
    private val repository = ExploreRepository(application)
    private val artwork = ArtworkRepository.Shared
    private val mutableHero = MutableStateFlow(ExploreHero())
    val hero: StateFlow<ExploreHero> = mutableHero.asStateFlow()

    private val ranking = ExploreRanking(application)
    private val mutableShelves = MutableStateFlow(ExploreShelves())
    val shelves: StateFlow<ExploreShelves> = mutableShelves.asStateFlow()

    // The shelves already asked for, so each is asked once while the browser lives
    private val asked = mutableSetOf<ExploreShelf>()

    init {
        viewModelScope.launch { showHero() }
    }

    // Asks for the titles of a shelf when it comes on the screen, so the limit of AniList is spent only on what is seen
    fun ensure(shelf: ExploreShelf) {
        if (!asked.add(shelf)) return
        viewModelScope.launch { if (!load(shelf, fresh = false)) asked.remove(shelf) }
    }

    // Asks again for the hero and for each shelf that was asked, each keeping what it shows until its answer comes
    override suspend fun reload() {
        coroutineScope {
            launch { showHero(fresh = true) }
            asked.toList().forEach { shelf -> launch { load(shelf, fresh = true) } }
        }
    }

    // Asks for the titles of a shelf and puts them where they go, false when AniList could not be reached
    private suspend fun load(shelf: ExploreShelf, fresh: Boolean): Boolean {
        val kind = shelf.ranking
        if (kind != null) {
            // An old copy on the phone shows at once and the answer of AniList is put over it, changing nothing when it is the same
            val page = ranking.page(kind, 1, ExploreDimens.RankPreviewCount, fresh) { old ->
                mutableShelves.update { it.copy(ranked = it.ranked + (kind to old.titles)) }
            } ?: return false
            mutableShelves.update { it.copy(ranked = it.ranked + (kind to page.titles)) }
        } else {
            val cards = repository.cards(shelf, fresh) { old -> mutableShelves.update { it.copy(cards = it.cards + (shelf to old)) } } ?: return false
            mutableShelves.update { it.copy(cards = it.cards + (shelf to cards)) }
        }
        return true
    }

    // Asks for the titles and then their pictures, and shows the hero with the ones ready in time, asking again keeps the old one
    private suspend fun showHero(fresh: Boolean = false) {
        val cards = repository.spotlight(fresh).orEmpty()
        val items = withTimeoutOrNull(ArtWaitMillis) {
            coroutineScope { cards.map { title -> async { itemOf(title) } }.awaitAll().filterNotNull() }
        }.orEmpty()
        if (items.isNotEmpty() || !fresh) mutableHero.value = ExploreHero(items, loading = false)
    }

    // The pictures of a title downloaded in the size the hero draws them, so they come up whole, null when it has no wide picture
    private suspend fun itemOf(title: HeroTitle): ExploreHeroItem? = coroutineScope {
        val card = title.card

        // AniList gives the synopsis in English, so it is translated while the pictures come, only when the app is not in English
        val synopsis = async {
            val text = title.facts.synopsis.take(TranslatedCharacters).takeIf { it.isNotBlank() } ?: return@async null
            if (AppLanguage.needsTranslation) GoogleTranslator.translate(text, AppLanguage.translationCode) ?: text else text
        }
        val found = artwork.art(card.anilistId, card.rating.art, AppLanguage.code)
        val rating = async { RatingRepository.find(AppLanguage.region, card.rating.malId, card.rating.adult, found.certifications) }
        val context = getApplication<Application>()
        val loader = SingletonImageLoader.get(context)
        val backdrop = found.backdropUrl?.takeIf { loader.execute(artRequest(context, it, ExploreHeroSize.backdrop(context))) is SuccessResult } ?: return@coroutineScope null

        // The first logo that can be seen on the dark page, the black ones are turned down
        var logo: String? = null
        for (url in found.logos) {
            val loaded = loader.execute(logoRequest(context, url, ExploreHeroSize.logo(context)))
            if (loaded is SuccessResult && LogoCheck.isVisibleOnDark(loaded.image.toBitmap())) {
                logo = url
                break
            }
        }
        ExploreHeroItem(card.anilistId, card.title, backdrop, logo, title.facts, synopsis.await(), rating.await())
    }

    // How long the pictures of the hero are waited for before it shows with the ones that came
    private companion object {
        const val ArtWaitMillis = 6_000L

        // How much of the synopsis is translated, the hero shows only a few lines of it
        const val TranslatedCharacters = 600
    }
}

// The sizes the pictures of the hero are downloaded in, the same the hero asks for them with
object ExploreHeroSize {
    // The wide picture fills the width of the screen at the proportion of the hero
    fun backdrop(context: Context): Size {
        val width = context.resources.displayMetrics.widthPixels
        return Size(width, (width / ExploreDimens.HeroRatio).toInt())
    }

    // The logo fits in the share of the width and the height the title gives it
    fun logo(context: Context): Size {
        val metrics = context.resources.displayMetrics
        return Size(
            (metrics.widthPixels * ComponentDimens.TitleLogoWidthFraction).toInt(),
            (ExploreDimens.HeroLogoMaxHeight.value * metrics.density).toInt()
        )
    }
}
