package com.kaisou.app.features.title.ui

// Android application and view model
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Application
import android.content.res.Configuration
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Image loading
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
// Coroutines and reactive flows
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
// Kotlin math
import kotlin.math.roundToInt
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.anilist.SeasonNumber
import com.kaisou.app.core.artwork.ArtworkRepository
import com.kaisou.app.core.artwork.SeasonPictures
import com.kaisou.app.core.artwork.LogoCheck
import com.kaisou.app.core.artwork.artRequest
import com.kaisou.app.core.artwork.logoRequest
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.anilist.AniDescription
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.core.rating.ContentRating
import com.kaisou.app.core.rating.RatingQuery
import com.kaisou.app.core.rating.RatingRepository
import com.kaisou.app.core.translation.GoogleTranslator
import com.kaisou.app.features.home.data.HeroArt
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.title.data.ListDraft
import com.kaisou.app.features.title.data.ListEntry
import com.kaisou.app.features.title.data.ListStatus
import com.kaisou.app.features.user.data.FavouriteChanges
import com.kaisou.app.features.user.data.FavouriteKind
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.data.MangaArtClient
import com.kaisou.app.features.title.data.MangaCover
import com.kaisou.app.features.title.data.NewsClient
import com.kaisou.app.features.title.data.ThemeClient
import com.kaisou.app.features.title.data.TitleRelation
import com.kaisou.app.features.title.data.EpisodeGroups
import com.kaisou.app.features.title.data.EpisodeTranslator
import com.kaisou.app.features.title.data.ReviewSummaries
import com.kaisou.app.features.title.data.ThreadTitles
import com.kaisou.app.features.title.data.SummaryState
import com.kaisou.app.features.title.data.TitleEpisode
import com.kaisou.app.features.title.data.TitleExtras
import com.kaisou.app.features.title.data.TitleRepository
import com.kaisou.app.features.title.data.upNext
import com.kaisou.app.features.title.data.TitleStatus
import com.kaisou.app.features.title.data.TitleUi
import com.kaisou.app.features.title.data.TitleUiState
import com.kaisou.app.features.title.ui.components.TitleTab
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.features.title.data.ListChanges
import com.kaisou.app.features.title.data.TitleTrailer
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import com.kaisou.app.core.rating.AgeGroup
// Java time
import java.time.LocalDate

// Loads the title of the page as soon as it is opened and keeps it while the page is on the stack
class TitleViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[TitleIdArg])
    private val repository = TitleRepository(application)

    // Writing the review of the user from the community, which asks for the community again when it is saved
    val writer = ReviewWriter(application, viewModelScope, repository, id) { mutableState.value.title?.let { askCommunity(it, quiet = true) } }
    private val mutableState = MutableStateFlow(
        TitleUiState(
            posterSize = posterSize(application),
            backdropSize = backdropSize(application),
            logoSize = logoSize(application)
        )
    )
    val state: StateFlow<TitleUiState> = mutableState.asStateFlow()

    // Where the page was left, the tab that is open and the order of the episodes, which stay when the phone is turned
    val scroll = ScrollPosition()
    var tab by mutableStateOf(TitleTab.Details)
    var newestFirst by mutableStateOf(false)

    // The source of the episodes, which stays when the phone is turned. It is only the look for now
    var episodeSource by mutableStateOf<String?>(null)

    // The season or range of the episodes that is open, null while the user did not pick one
    var episodeGroup by mutableStateOf<Int?>(null)
        private set

    // Opens a season or a range of the episodes, and puts its texts in the language of the app when TMDB had not
    fun pickGroup(index: Int) {
        episodeGroup = index
        translateOpen()
    }

    // The texts of the open season that TMDB did not have in the language, put in it by Google Translate while they show as they are
    private fun translateOpen() {
        if (!AppLanguage.needsTranslation) return
        val title = mutableState.value.title ?: return
        val list = (mutableState.value.episodes as? Load.Done)?.value ?: return
        val groups = EpisodeGroups.of(list).ifEmpty { return }
        val open = groups[EpisodeGroups.open(groups, episodeGroup, title.upNext)].episodes
        if (open.all { it.localized || (it.title == null && it.overview == null) }) return
        viewModelScope.launch {
            val filled = EpisodeTranslator.fill(open, AppLanguage.translationCode).associateBy { it.number }
            mutableState.update { state ->
                val current = (state.episodes as? Load.Done)?.value ?: return@update state
                state.copy(episodes = Load.Done(current.map { episode -> filled[episode.number]?.copy(rating = episode.rating, filler = episode.filler) ?: episode }))
            }
        }
    }

    // Whether the favourite is going to AniList, so a second touch while the first is going is left out
    private var turningFavourite = false

    // When the title on the page was asked for
    private var askedAt = 0L

    // Whether the top on the screen is still the copy of the phone, which nothing is changed from
    private var showingCopy = false

    // The tab on the screen, and whether the community missed a pull while another was shown
    private var shownTab = TitleTab.Details
    private var communityMissed = false

    init {
        load()
    }

    // The heart of the title: it changes at once and goes back if AniList does not take it. The island says what happened
    fun toggleFavourite() {
        val before = mutableState.value.title ?: return
        if (turningFavourite || refused(R.string.title_favourite_failed)) return
        turningFavourite = true
        setFavourite(!before.isFavourite)
        viewModelScope.launch {
            val application = getApplication<Application>()
            if (repository.toggleFavourite(before.anilistId, before.manga)) {
                Toasts.show(application.getString(if (before.isFavourite) R.string.title_favourite_removed else R.string.title_favourite_added))

                // The page of the user shows the change when it is opened, with no other ask
                FavouriteChanges.announce(application, if (before.manga) FavouriteKind.Manga else FavouriteKind.Anime)
            } else {
                setFavourite(before.isFavourite)
                Toasts.show(application.getString(R.string.title_favourite_failed), isError = true)
            }
            turningFavourite = false
        }
    }

    // Whether the list is going to AniList, so a second touch while the first is going is left out
    private var savingEntry = false

    // Puts the title on the list or changes its entry, shown at once and undone if AniList does not take it, with a notice
    fun saveEntry(draft: ListDraft, notice: ProgressNotice? = null) {
        val before = mutableState.value.title ?: return
        if (savingEntry || refused(R.string.title_list_failed)) return
        savingEntry = true
        setEntry(
            ListEntry(
                before.entry?.id ?: 0, draft.status, draft.progress, draft.progressVolumes, draft.score, draft.repeat, draft.notes,
                draft.isPrivate, draft.hidden, draft.startedAt, draft.completedAt,
                draft.customLists ?: before.entry?.customLists.orEmpty(),
                draft.advancedScores?.let { scores -> mutableState.value.listOptions?.advancedScoring.orEmpty().zip(scores).toMap() } ?: before.entry?.advancedScores.orEmpty()
            )
        )
        viewModelScope.launch {
            val application = getApplication<Application>()
            val saved = repository.saveEntry(before.anilistId, draft)
            if (saved != null) {
                setEntry(saved)
                ListChanges.changed()

                // What the island says is what was done when it was a mark of the progress, otherwise that the list was saved
                if (notice != null) Toasts.show(notice.message, notice.subtitle, icon = notice.icon) else Toasts.show(application.getString(R.string.title_list_saved))
            } else {
                setEntry(before.entry)
                Toasts.show(application.getString(R.string.title_list_failed), isError = true)
            }
            savingEntry = false
        }
    }

    // Marks how far the user is, up to an episode, the status following what they do as Dantotsu does, never going to planned
    fun markEpisode(number: Int) {
        val title = mutableState.value.title ?: return
        val entry = title.entry ?: return
        val total = if (title.manga) title.chapters else title.episodes

        // How far the user was, which for a finished title is all of it
        val done = if (entry.status == ListStatus.Completed) total ?: entry.progress else entry.progress
        val goingBack = number < done
        val status = when {
            entry.status == ListStatus.Repeating -> ListStatus.Repeating
            goingBack -> if (entry.status == ListStatus.Completed) ListStatus.Current else entry.status
            total != null && number >= total -> ListStatus.Completed
            else -> ListStatus.Current
        }

        // The day it was finished goes with the status
        val completedAt = if (status == ListStatus.Completed) entry.completedAt ?: LocalDate.now() else null
        saveEntry(
            ListDraft(
                status, number, entry.progressVolumes, entry.score, entry.repeat, entry.notes, entry.isPrivate, entry.hidden,
                entry.startedAt, completedAt
            ),
            progressNotice(entry.status, status, number, total, goingBack)
        )
    }

    // What the island says about a mark of progress: going back, finishing, watching again, starting, resuming or going on
    private fun progressNotice(before: ListStatus, after: ListStatus, number: Int, total: Int?, goingBack: Boolean): ProgressNotice {
        val application = getApplication<Application>()

        // Writes a text of the island from a resource
        fun text(id: Int, vararg args: Any) = application.getString(id, *args)
        val manga = mutableState.value.title?.manga == true
        val upTo = text(if (manga) R.string.title_reading_up_to else R.string.title_progress_up_to, number)
        return if (goingBack) {
            when {
                before == ListStatus.Completed -> ProgressNotice(
                    text(R.string.title_progress_not_finished),
                    if (number > 0) text(if (manga) R.string.title_reading_back_at else R.string.title_progress_back_at, number) else text(R.string.title_progress_back_start),
                    KaisouIcons.Back
                )
                number == 0 -> ProgressNotice(text(R.string.title_progress_cleared), text(if (manga) R.string.title_reading_cleared_note else R.string.title_progress_cleared_note), KaisouIcons.Back)
                else -> ProgressNotice(text(R.string.title_progress_undone), text(if (manga) R.string.title_reading_undone_note else R.string.title_progress_undone_note, number), KaisouIcons.Back)
            }
        } else {
            when {
                after == ListStatus.Completed && total != null ->
                    ProgressNotice(text(R.string.title_progress_finished), application.resources.getQuantityString(if (manga) R.plurals.title_reading_finished_note else R.plurals.title_progress_finished_note, total, total), KaisouIcons.ListChecks)
                after == ListStatus.Repeating -> ProgressNotice(text(if (manga) R.string.title_reading_again else R.string.title_progress_rewatching), upTo, KaisouIcons.Repeat)
                before == ListStatus.Planning -> ProgressNotice(text(if (manga) R.string.title_reading_started else R.string.title_progress_started), upTo, KaisouIcons.ListVideo)
                before == ListStatus.Paused || before == ListStatus.Dropped -> ProgressNotice(text(if (manga) R.string.title_reading_resumed else R.string.title_progress_resumed), upTo, KaisouIcons.ListVideo)
                else -> ProgressNotice(text(R.string.title_progress_updated), upTo, KaisouIcons.Check)
            }
        }
    }

    // Takes the title off the list, which shows at once and goes back if AniList does not take it
    fun removeEntry() {
        val before = mutableState.value.title ?: return
        val entry = before.entry ?: return
        if (savingEntry || refused(R.string.title_list_failed)) return
        savingEntry = true
        setEntry(null)
        viewModelScope.launch {
            val application = getApplication<Application>()
            if (repository.removeEntry(entry.id)) {
                ListChanges.changed()
                Toasts.show(application.getString(R.string.title_list_removed))
            } else {
                setEntry(entry)
                Toasts.show(application.getString(R.string.title_list_failed), isError = true)
            }
            savingEntry = false
        }
    }

    // Says a change was not made and asks for the title again, while what is on the screen is only the copy
    private fun refused(message: Int): Boolean {
        if (!showingCopy) return false
        Toasts.show(getApplication<Application>().getString(message), isError = true)
        viewModelScope.launch { askHeader() }
        return true
    }

    // Asks for the top of the title and puts it over what is shown, null when AniList did not answer
    private suspend fun askHeader(): TitleUi? {
        val fresh = repository.header(id, fresh = true) ?: return null
        askedAt = System.currentTimeMillis()
        showingCopy = false
        if (!turningFavourite && !savingEntry) mutableState.update { state -> if (state.status == TitleStatus.Content) state.copy(title = fresh) else state }
        return fresh
    }

    // Sets the entry and its status on the title
    private fun setEntry(entry: ListEntry?) {
        mutableState.update { state ->
            state.copy(title = state.title?.copy(entry = entry, listStatus = entry?.status, nextUnit = entry?.nextUnit ?: 1))
        }
    }

    // Asks for the title again without showing it, to keep the heart, the list and the score right, not using requests needlessly
    fun refresh() {
        if (mutableState.value.status != TitleStatus.Content || turningFavourite || savingEntry) return
        if (System.currentTimeMillis() - askedAt < RefreshMinMillis) return
        viewModelScope.launch { askHeader() }
    }

    // Sets whether the title is a favourite
    private fun setFavourite(value: Boolean) {
        mutableState.update { state -> state.copy(title = state.title?.copy(isFavourite = value)) }
    }

    // Asks again for what is alive, the rest only once its copy is old, keeping what is on the screen until the new answers come
    override suspend fun reload() {
        if (mutableState.value.status != TitleStatus.Content) return load()
        val fresh = askHeader() ?: return
        coroutineScope {
            val shown = mutableState.value
            if (shown.details is Load.Done) launch { askExtras(fresh) } else loadExtras()
            if (shown.episodes is Load.Done) launch { askEpisodes(fresh, quiet = true) }

            // The community is only asked while it is the one shown, otherwise when it is opened again
            if (shown.community is Load.Done) {
                if (shownTab == TitleTab.Community) launch { askCommunity(fresh, quiet = true) } else communityMissed = true
            }
        }
    }

    // Asks for the title and then its pictures, synopsis and rating, showing the page only when they are ready or their time ended
    fun load() {
        mutableState.update { it.copy(status = TitleStatus.Loading) }
        viewModelScope.launch {
            val recent = repository.recentHeader(id)
            val copy = if (recent == null) repository.keptHeader(id) else null
            val title = recent ?: copy ?: repository.header(id)
            if (title == null) {
                mutableState.update { it.copy(status = TitleStatus.Error) }
                return@launch
            }
            val art = loadArt(title)
            showingCopy = copy != null
            askedAt = System.currentTimeMillis()
            mutableState.update { it.copy(status = TitleStatus.Content, title = title, art = art) }
            launch { sharpenPoster(title) }
            if (copy != null) launch { askHeader() }
            loadExtras()
            loadListOptions(title.manga)
            if (!title.manga) {
                loadThemes(title)
                loadGallery(title)
            }
            loadNews(title)
        }
    }

    // The posters, backdrops and logos of an anime, which most of the time the pictures of the page already left on the phone
    private fun loadGallery(title: TitleUi) {
        viewModelScope.launch {
            val gallery = runCatching { ArtworkRepository.Shared.gallery(title.anilistId, title.query, AppLanguage.code) }.getOrNull() ?: return@launch
            mutableState.update { it.copy(gallery = gallery) }
        }
    }

    // Asks for what comes after the top in one question, then the order of the series, with the page not waiting for them
    fun loadExtras() {
        val title = mutableState.value.title ?: return
        mutableState.update { it.copy(details = Load.Loading, recommendations = Load.Loading, people = Load.Loading) }
        viewModelScope.launch {
            repository.keptExtras(title.anilistId)?.let(::showExtras)
            askExtras(title)
        }
    }

    // Asks for what comes after the top and puts it over what is shown, which stays when there is no answer
    private suspend fun askExtras(title: TitleUi) {
        val extras = repository.extras(title.anilistId)
        if (extras != null) showExtras(extras)
        val shown = (mutableState.value.details as? Load.Done)?.value
        if (shown == null) mutableState.update { it.copy(details = Load.Failed, recommendations = Load.Failed, people = Load.Failed) }
        if (shown != null && shown.trailer == null) loadFallbackTrailer(title)
        shown?.ageGroup?.let { group -> applyMangaRating(group) }
        loadWatchOrder(shown?.relations.orEmpty(), shown?.malId)
    }

    // Puts what comes after the top in the page
    private fun showExtras(extras: TitleExtras) {
        mutableState.update { it.copy(details = Load.Done(extras.details), recommendations = Load.Done(extras.recommendations), people = Load.Done(extras.people)) }
    }

    // The age of a manga from its tags is its rating on the top, with the symbol in Brazil and the square elsewhere
    private fun applyMangaRating(group: AgeGroup) {
        val rating = ContentRating(group, official = false, symbol = AppLanguage.region == BrazilRegion)
        mutableState.update { state -> state.art?.let { state.copy(art = it.withRating(rating)) } ?: state }
    }

    // The trailer TMDB has for a title AniList has none for, asked once the details show none
    private fun loadFallbackTrailer(title: TitleUi) {
        if (title.manga) return
        viewModelScope.launch {
            val id = ArtworkRepository.Shared.trailer(title.anilistId, title.query, AppLanguage.code) ?: return@launch
            val trailer = TitleTrailer("https://www.youtube.com/watch?v=$id", "https://img.youtube.com/vi/$id/hqdefault.jpg", id)
            mutableState.update { state ->
                val details = (state.details as? Load.Done)?.value
                if (details != null && details.trailer == null) state.copy(details = Load.Done(details.copy(trailer = trailer))) else state
            }
        }
    }

    // Asks for the order of the series again
    fun retryWatchOrder() {
        val details = (mutableState.value.details as? Load.Done)?.value
        loadWatchOrder(details?.relations.orEmpty(), details?.malId)
    }

    // Asks for the order of the series from the relations of the title
    private fun loadWatchOrder(relations: List<TitleRelation>, malId: Int?) {
        val title = mutableState.value.title ?: return
        mutableState.update { if (it.watchOrder is Load.Done) it else it.copy(watchOrder = Load.Loading) }
        viewModelScope.launch {
            val order = repository.watchOrder(title.anilistId, title.manga, relations, malId)
            mutableState.update { if (order != null) it.copy(watchOrder = Load.Done(order)) else if (it.watchOrder is Load.Done) it else it.copy(watchOrder = Load.Failed) }
        }
    }

    // The episodes and the community are only asked when their tab is opened, and again when it is opened after a failure
    fun openTab(tab: TitleTab) {
        val title = mutableState.value.title ?: return
        shownTab = tab
        when (tab) {
            TitleTab.Episodes -> if (mutableState.value.episodes.let { it is Load.Idle || it is Load.Failed }) loadEpisodes(title)
            TitleTab.Community -> if (mutableState.value.community.let { it is Load.Idle || it is Load.Failed }) {
                loadCommunity(title)
            } else if (communityMissed) {
                communityMissed = false
                viewModelScope.launch { askCommunity(title, quiet = true) }
            }
            TitleTab.Details -> Unit
        }
    }

    // Asks for the episodes again
    fun retryEpisodes() {
        mutableState.value.title?.let(::loadEpisodes)
    }

    // Asks for the news again
    fun retryNews() {
        mutableState.value.title?.let(::loadNews)
    }

    // Asks for the community again
    fun retryCommunity() {
        mutableState.value.title?.let(::loadCommunity)
    }

    // How the user gives a score and the lists they made, from their account. The editor of the list uses them when it opens
    private fun loadListOptions(manga: Boolean) {
        viewModelScope.launch {
            val options = repository.listOptions(manga) ?: return@launch
            mutableState.update { it.copy(listOptions = options) }
        }
    }

    // The openings and endings come from MyAnimeList by its id, left out when there is none or it cannot be reached
    private fun loadThemes(title: TitleUi) {
        val malId = title.malId ?: return
        mutableState.update { it.copy(themes = Load.Loading) }
        viewModelScope.launch {
            val themes = ThemeClient.themes(malId)
            mutableState.update { it.copy(themes = if (themes == null) Load.Failed else Load.Done(themes)) }
        }
    }

    // The news come from Kuroiru by the id of MyAnimeList for an anime, and from MangaBaka by the one of AniList for a manga
    private fun loadNews(title: TitleUi) {
        mutableState.update { it.copy(news = Load.Loading) }
        viewModelScope.launch {
            val news = NewsClient.news(title.anilistId, title.malId, title.manga)
            mutableState.update { it.copy(news = if (news == null) Load.Failed else Load.Done(news)) }
        }
    }

    // Asks for the episodes of the title
    private fun loadEpisodes(title: TitleUi) {
        mutableState.update { it.copy(episodes = Load.Loading) }
        viewModelScope.launch { askEpisodes(title, quiet = false) }
    }

    // Asks the wiki for the summary of a chapter that is open, once, again only when the wikis could not be reached
    fun askSummary(number: Int) {
        val title = mutableState.value.title ?: return
        val chapter = (mutableState.value.episodes as? Load.Done)?.value?.firstOrNull { it.number == number } ?: return
        if (!title.manga || chapter.overview != null || chapter.summary == SummaryState.Asking || chapter.summary == SummaryState.Missing) return
        changeChapter(number) { it.copy(summary = SummaryState.Asking) }
        viewModelScope.launch {
            val found = repository.chapterSummary(title, number)
            changeChapter(number) {
                when {
                    found == null -> it.copy(summary = SummaryState.Failed)
                    found.text == null -> it.copy(summary = SummaryState.Missing)
                    else -> it.copy(overview = found.text, summary = SummaryState.Pending)
                }
            }
        }
    }

    // Changes one chapter of the list on the screen
    private fun changeChapter(number: Int, change: (TitleEpisode) -> TitleEpisode) = changeEpisodes { if (it.number == number) change(it) else it }

    // Puts the chapters of a manga in the page, the summaries already found staying on them
    private suspend fun askChapters(title: TitleUi) {
        val chapters = repository.chapters(title)
        mutableState.update { state ->
            val shown = (state.episodes as? Load.Done)?.value.orEmpty().associateBy { it.number }
            state.copy(episodes = Load.Done(chapters.map { chapter -> shown[chapter.number]?.takeIf { it.overview != null }?.copy(image = chapter.image) ?: chapter }))
        }
    }

    // Puts the episodes in the page, a quiet question leaving the ones shown until the new ones are whole
    private suspend fun askEpisodes(title: TitleUi, quiet: Boolean) {
        if (title.manga) return askChapters(title)

        // The season and the backdrop of the title help the episodes that the sites lack, which show that backdrop
        val season = SeasonNumber.of(title.startDate, ArtworkRepository.Shared.seasonStarts(title.anilistId, title.query), title.seasonMarker, title.hasPrequel, title.isContinuation)
        val picture = mutableState.value.art?.backdropUrl ?: title.bannerUrl ?: title.coverUrl
        val found = repository.episodes(title, season, picture)
        if (found == null) {
            if (!quiet) mutableState.update { it.copy(episodes = Load.Failed) }
            return
        }

        // The list shows at once as ani.zip has it and then comes again with the names and texts in the language of the app
        if (!quiet) mutableState.update { it.copy(episodes = Load.Done(found.episodes)) }
        val translated = repository.translatedEpisodes(found)
        if (quiet || translated != found.episodes) {
            mutableState.update { state ->
                val shown = (state.episodes as? Load.Done)?.value.orEmpty().associateBy { it.number }
                state.copy(episodes = Load.Done(translated.map { it.copy(rating = shown[it.number]?.rating ?: it.rating, filler = shown[it.number]?.filler == true) }))
            }
        }
        translateOpen()

        // The scores and the filler marks come last, each time a source answers, and go on whatever the list has by then
        repository.episodeRatings(found, onFillers = { fillers -> changeEpisodes { it.copy(filler = it.number in fillers) } }) { rated ->
            changeEpisodes { it.copy(rating = rated[it.number] ?: it.rating) }
        }
    }

    // Changes each episode of the list on the screen, if there is one
    private fun changeEpisodes(change: (TitleEpisode) -> TitleEpisode) {
        mutableState.update { state ->
            val current = (state.episodes as? Load.Done)?.value ?: return@update state
            state.copy(episodes = Load.Done(current.map(change)))
        }
    }

    // Asks for the community of the title, its copy shown while the new one comes
    private fun loadCommunity(title: TitleUi) {
        mutableState.update { it.copy(community = Load.Loading) }
        viewModelScope.launch {
            val copy = repository.keptCommunity(title.anilistId, title.manga)
            if (copy != null) mutableState.update { it.copy(community = Load.Done(copy)) }
            askCommunity(title, quiet = copy != null)
        }
    }

    // Puts the community in the page, a quiet question leaving the one shown until the new one is whole
    private suspend fun askCommunity(title: TitleUi, quiet: Boolean) = coroutineScope {
        val community = repository.community(title.anilistId, title.manga)
        if (community == null) {
            if (!quiet) mutableState.update { it.copy(community = Load.Failed) }
            return@coroutineScope
        }
        if (!quiet) mutableState.update { it.copy(community = Load.Done(community)) }

        // The summaries of the reviews and the titles of the threads come in the language of the app a moment after the tab
        val reviews = async { ReviewSummaries.translated(community.reviews) }
        val threads = async { ThreadTitles.translated(community.threads) }
        if (quiet) {
            val whole = community.copy(reviews = reviews.await(), threads = threads.await())
            mutableState.update { it.copy(community = Load.Done(whole)) }
        } else {
            launch {
                val summaries = reviews.await()
                mutableState.update { state -> (state.community as? Load.Done)?.let { state.copy(community = Load.Done(it.value.copy(reviews = summaries))) } ?: state }
            }
            launch {
                val names = threads.await()
                mutableState.update { state -> (state.community as? Load.Done)?.let { state.copy(community = Load.Done(it.value.copy(threads = names))) } ?: state }
            }
        }
    }

    // The same look for pictures, translation and rating as the hero of the Home, a manga keeping the cover and banner of AniList
    private suspend fun loadArt(title: TitleUi): HeroArt {
        var posterUrl: String? = null
        var backdropUrl: String? = null
        var logoUrl: String? = null
        var synopsis: String? = null
        var rating: ContentRating? = null
        var covers = emptyList<MangaCover>()

        // Whether the pictures of the season were already put in the page with the others, so they are not asked for again
        var usedSeasonArt = false

        // The season does not wait for the pictures nor is it lost when a site is slow, it is put in the title when it comes
        val seasonJob = if (title.manga) null else viewModelScope.async {
            SeasonNumber.of(title.startDate, ArtworkRepository.Shared.seasonStarts(title.anilistId, title.query), title.seasonMarker, title.hasPrequel, title.isContinuation)
        }
        // The covers of a manga are asked apart from the wait, so what it cuts is not lost: it goes into the page when ready
        val mangaArt = if (title.manga) viewModelScope.async { loadMangaArt(title) } else null
        val startedAt = System.currentTimeMillis()
        withTimeoutOrNull(ArtWaitMillis) {
            val context = getApplication<Application>()
            val loader = SingletonImageLoader.get(context)
            val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            coroutineScope {
                if (AppLanguage.needsTranslation) {
                    launch { synopsis = GoogleTranslator.translate(title.synopsis.take(TranslatedCharacters), AppLanguage.translationCode)?.let(AniDescription::tidy) }
                }
                if (title.manga) {
                    posterUrl = title.coverUrl
                    backdropUrl = title.bannerUrl
                    launch {
                        rating = RatingRepository.forCard(AppLanguage.region, RatingQuery(title.anilistId, title.malId, title.adult, true, title.query))
                    }

                    // The art of a manga is its MangaDex volume covers, the first for the title, the AniList one when none
                    launch {
                        val volumes = mangaArt?.await() ?: return@launch
                        covers = volumes.covers
                        volumes.poster?.let { posterUrl = it }
                    }
                    return@coroutineScope
                }
                launch {
                    // The pictures of the season are asked with the series when it has several seasons, so each title shows its own
                    val own = async {
                        val season = seasonJob?.await()
                        val several = ArtworkRepository.Shared.seasonStarts(title.anilistId, title.query).size > 1
                        if (season != null && (season > 1 || several)) {
                            ArtworkRepository.Shared.seasonArt(title.anilistId, title.query, season, title.startDate, AppLanguage.code)
                        } else {
                            SeasonPictures.None
                        }
                    }
                    val found = ArtworkRepository.Shared.art(title.anilistId, title.query, AppLanguage.code)
                    val mine = own.await()
                    usedSeasonArt = mine.posterUrl != null || mine.backdropUrl != null
                    posterUrl = mine.posterUrl ?: found.posterUrl
                    backdropUrl = mine.backdropUrl ?: found.backdropUrl

                    // A picture that could not be downloaded is left for the one of the series
                    suspend fun loaded(url: String?, size: Size): String? = url?.takeIf { loader.execute(artRequest(context, it, size)) is SuccessResult }
                    coroutineScope {
                        launch { rating = RatingRepository.find(AppLanguage.region, title.malId, title.adult, found.certifications) }
                        launch {
                            // The picture of the way the screen is in is downloaded now, so it comes up whole
                            val backdropSize = mutableState.value.backdropSize
                            val posterSize = mutableState.value.posterSize
                            if (landscape) {
                                backdropUrl = loaded(mine.backdropUrl, backdropSize) ?: loaded(found.backdropUrl, backdropSize)
                                if (backdropUrl == null) posterUrl = loaded(mine.posterUrl, posterSize) ?: loaded(found.posterUrl, posterSize)
                            } else {
                                posterUrl = loaded(mine.posterUrl, posterSize) ?: loaded(found.posterUrl, posterSize)
                            }
                        }
                        launch {
                            // The first logo that can be seen on the dark page, the black ones are turned down
                            for (url in found.logos) {
                                val loadedLogo = loader.execute(logoRequest(context, url, mutableState.value.logoSize))
                                if (loadedLogo is SuccessResult && LogoCheck.isVisibleOnDark(loadedLogo.image.toBitmap())) {
                                    logoUrl = url
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }
        mutableState.update { it.copy(covers = covers) }
        if (mangaArt != null && !mangaArt.isCompleted) viewModelScope.launch { showLateMangaArt(mangaArt.await()) }
        val season = if (seasonJob?.isCompleted == true) seasonJob.await() else null
        if (seasonJob != null) {
            viewModelScope.launch {
                val found = season ?: seasonJob.await()
                if (season == null && found != null) {
                    // The page puts the pictures in when this ends, so the season is put in after them
                    val shown = mutableState.first { it.art != null }
                    mutableState.update { state -> state.art?.let { state.copy(art = it.withSeason(found)) } ?: shown }
                }
                if (found != null && !usedSeasonArt) showSeasonArt(title, found)
            }
        }

        // Where each picture of the hero came from and how long it took, to tell a poor picture of AniList from one too late
        Log.i(ArtTag, "title=${title.anilistId} manga=${title.manga} poster=${artSource(posterUrl, title)} backdrop=${artSource(backdropUrl, title)} " +
            "waited=${System.currentTimeMillis() - startedAt}ms late=${mangaArt?.isCompleted == false}")
        return HeroArt(posterUrl, backdropUrl, logoUrl, synopsis, rating, season)
    }

    // The volume covers of a manga from MangaDex and the poster downloaded in full quality, null when none could be
    private suspend fun loadMangaArt(title: TitleUi): MangaVolumes {
        val context = getApplication<Application>()
        val found = MangaArtClient.covers(title.anilistId, title.query.names, AppLanguage.code, AppLanguage.region).orEmpty()
        val url = MangaArtClient.poster(found)?.original?.takeIf { !title.hasPrequel }
        val loader = SingletonImageLoader.get(context)
        return MangaVolumes(found, url?.takeIf { loader.execute(artRequest(context, it, mutableState.value.posterSize)) is SuccessResult })
    }

    // The covers and the poster that came after the wait, put in the page that is already on the screen
    private suspend fun showLateMangaArt(volumes: MangaVolumes) {
        mutableState.first { it.art != null }
        mutableState.update { state ->
            state.copy(covers = volumes.covers, art = state.art?.let { art -> volumes.poster?.let { art.withPictures(it, art.backdropUrl) } ?: art })
        }
    }

    // Tells whether a picture is the one of AniList or from which site it came
    private fun artSource(url: String?, title: TitleUi): String = when (url) {
        null -> "none"
        title.coverUrl -> "anilist-cover"
        title.bannerUrl -> "anilist-banner"
        else -> url.substringAfter("://").substringBefore('/')
    }

    // The volume covers of a manga and the poster in full quality that was downloaded
    private class MangaVolumes(val covers: List<MangaCover>, val poster: String?)

    // A season after the first has its own poster and backdrop when the sites have them, downloaded first so it changes at once
    private suspend fun showSeasonArt(title: TitleUi, season: Int) {
        if (season <= 1) return
        val pictures = ArtworkRepository.Shared.seasonArt(title.anilistId, title.query, season, title.startDate, AppLanguage.code)
        val context = getApplication<Application>()
        val loader = SingletonImageLoader.get(context)
        val poster = pictures.posterUrl?.takeIf { loader.execute(artRequest(context, it, mutableState.value.posterSize)) is SuccessResult }
        val backdrop = pictures.backdropUrl?.takeIf { loader.execute(artRequest(context, it, mutableState.value.backdropSize)) is SuccessResult }
        if (poster == null && backdrop == null) return
        mutableState.first { it.art != null }
        mutableState.update { state -> state.art?.let { state.copy(art = it.withPictures(poster ?: it.posterUrl, backdrop ?: it.backdropUrl)) } ?: state }
        sharpenPoster(title)
    }

    // A poster of a season that the sites have only narrow is swapped for the same art in a big size, when the series has it
    private suspend fun sharpenPoster(title: TitleUi) {
        if (title.manga) return
        val narrow = mutableState.value.art?.posterUrl ?: return
        val twin = ArtworkRepository.Shared.sharpTwin(title.anilistId, title.query, AppLanguage.code, narrow)
        Log.i(ArtTag, "twin title=${title.anilistId} narrow=${artSource(narrow, title)} found=${twin != null}")
        if (twin == null) return
        val context = getApplication<Application>()
        if (SingletonImageLoader.get(context).execute(artRequest(context, twin, mutableState.value.posterSize)) !is SuccessResult) return

        // Only when the poster on the page is still the narrow one, so a picture that came meanwhile is not taken away
        mutableState.update { state ->
            state.art?.takeIf { it.posterUrl == narrow }?.let { state.copy(art = it.withPictures(twin, it.backdropUrl)) } ?: state
        }
    }

    // Constants of the view model
    private companion object {
        // The country whose symbols of rating are the official ones of the app
        const val BrazilRegion = "BR"

        // How long the page waits for its pictures before it shows with what it has, and the name of what it tells the log
        const val ArtWaitMillis = 6_000L
        const val ArtTag = "KaisouArt"

        // The least time between two questions about the title that is on the page when the user comes back to the app
        const val RefreshMinMillis = 2L * 60_000L

        // How much of the synopsis is translated
        const val TranslatedCharacters = 2_000

        // The poster fills the width of the screen, standing up
        fun posterSize(application: Application): Size {
            val metrics = application.resources.displayMetrics
            val width = minOf(metrics.widthPixels, metrics.heightPixels)
            return Size(width, (width * HomeDimens.HeroAspect).roundToInt())
        }

        // The backdrop fills the screen lying down, as wide as the long side and as tall as the short one
        fun backdropSize(application: Application): Size {
            val metrics = application.resources.displayMetrics
            return Size(maxOf(metrics.widthPixels, metrics.heightPixels), minOf(metrics.widthPixels, metrics.heightPixels))
        }

        // The logo fits in a share of the width and a height, the same box the title gives it
        fun logoSize(application: Application): Size {
            val metrics = application.resources.displayMetrics
            val width = minOf(metrics.widthPixels, metrics.heightPixels) * ComponentDimens.TitleLogoWidthFraction
            return Size(width.roundToInt(), (ComponentDimens.TitleLogoMaxHeight.value * metrics.density).roundToInt())
        }
    }
}

// What the island says when the progress is marked: the line, what is under it and its icon
class ProgressNotice(val message: String, val subtitle: String, val icon: ImageVector)
