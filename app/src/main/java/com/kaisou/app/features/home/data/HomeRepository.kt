package com.kaisou.app.features.home.data

// Android framework
import android.content.Context
// Project resources
import com.kaisou.app.core.anilist.AniCard
import com.kaisou.app.core.anilist.AniListAsk
import com.kaisou.app.core.anilist.AniLike
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.ListSnapshot
import com.kaisou.app.core.anilist.AniRecommended
import com.kaisou.app.core.anilist.AniShelves
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.settings.data.AdultMode
import com.kaisou.app.features.user.data.ListMirror

// What is known of what goes under the hero, in the parts it comes in, each one null while it is not known
data class HomeParts(
    val top: AniShelves? = null,
    val below: AniShelves? = null,
    val discover: AniShelves? = null,
    val recommended: AniRecommended? = null,
    val sequels: List<AniCard>? = null,
    val lists: ListSnapshot? = null
)

// Asks AniList for the Home and turns the answer into what the screens show
class HomeRepository(context: Context) {
    private val client = AniListClient()
    private val mapper = HomeMapper(context.resources)

    // The parts under the hero: the top and the lists are what the page waits for, and the lower ones can be asked from what was kept
    suspend fun top(userId: Int, maxAgeMillis: Long = 0L): AniShelves? = client.topShelves(userId, AniListSession.token, maxAgeMillis)

    // The lists of the user as AniList has them now, or the copy when it was kept within the age given
    suspend fun lists(userId: Int, maxAgeMillis: Long = 0L): ListSnapshot? = ListMirror.fetch(userId, maxAgeMillis)

    // Whether the user wants only the adult titles, which changes what is asked
    private val adultOnly: Boolean get() = AdultContent.mode.value == AdultMode.Only

    // Asks for the episodes that aired, a copy kept within the age given used as it is, the adult ones coming with the discovery
    suspend fun below(userId: Int, maxAgeMillis: Long = 0L): AniShelves? =
        if (adultOnly) AniShelves.Empty else client.belowShelves(userId, AniListSession.token, maxAgeMillis)

    // Asks for the shelves of discovery, a copy kept within the age given being used as it is
    suspend fun discover(userId: Int, maxAgeMillis: Long = 0L): AniShelves? = client.discoverShelves(userId, AniListSession.token, adultOnly, maxAgeMillis)

    // Asks for what is recommended, a copy kept within the age given being used as it is
    suspend fun recommended(userId: Int, maxAgeMillis: Long = 0L): AniRecommended? = client.recommended(userId, AniListSession.token, adultOnly, maxAgeMillis)

    // Asks for the missing sequels, a copy kept within the age given being used as it is
    suspend fun sequels(userId: Int, maxAgeMillis: Long = 0L): List<AniCard>? = client.missingSequels(userId, AniListSession.token, adultOnly, maxAgeMillis)

    // Gives what was kept of the lists and of the lower parts
    suspend fun kept(userId: Int): HomeParts =
        HomeParts(
            below = if (adultOnly) null else client.keptBelow(userId),
            discover = client.keptDiscover(userId, adultOnly),
            recommended = client.keptRecommended(userId, adultOnly),
            sequels = client.keptSequels(userId, adultOnly),
            lists = ListMirror.kept(userId)
        )

    // The stories and the shelves from the parts that are known, null while the top is not
    fun build(userId: Int, parts: HomeParts): HomeShelvesUi? {
        val top = parts.top ?: return null
        val lists = parts.lists
        var shelves = top.merge(parts.below ?: AniShelves.Empty).merge(parts.discover ?: AniShelves.Empty).merge(mine(lists))
        var recommended = parts.recommended
        var sequels = parts.sequels
        if (lists != null) {
            // The scores of the user come from the lists, so a copy of a shelf never shows an old one
            val scored = { card: AniCard -> card.copy(userScore = lists.score(card.id)) }
            shelves = shelves.withCards(scored)

            // What went to the lists since a copy was made is no longer recommended nor missing
            val outside = { cards: List<AniCard> -> cards.filterNot { it.id in lists.marks } }
            recommended = recommended?.let { AniRecommended(outside(it.anime), outside(it.manga)) }
            sequels = sequels?.let(outside)
        }
        val states = lists?.let { copy -> ListAsks.values.distinctBy { it.alias }.associate { it.alias to copy.shelf(it.type == Manga, setOf(it.status), StateSize) } }
        return mapper.shelves(shelves, userId, recommended, sequels, states, AdultContent::allows)
    }

    // The shelves of what the user watches, reads and plans, read from the copy of the lists
    private fun mine(lists: ListSnapshot?): AniShelves =
        if (lists == null) {
            AniShelves.Empty
        } else {
            AniShelves.Empty.withLists(
                watching = lists.shelf(manga = false, statuses = Current, size = ShelfSize),
                reading = lists.shelf(manga = true, statuses = Current, size = ShelfSize),
                plannedAnime = lists.shelf(manga = false, statuses = Planning, size = ShelfSize),
                plannedManga = lists.shelf(manga = true, statuses = Planning, size = ShelfSize)
            )
        }

    // The like of an activity, given or taken back, and how it stands now, null when it did not go
    suspend fun toggleLike(activityId: Int): AniLike? = client.toggleLike(activityId, reply = false, token = AniListSession.token)

    // Follows an activity or stops following it, and whether it is followed now, null when it did not go
    suspend fun toggleSubscription(activityId: Int, subscribe: Boolean): Boolean? = client.toggleSubscription(activityId, subscribe, AniListSession.token)

    // The same for a comment
    suspend fun toggleReplyLike(replyId: Int): AniLike? = client.toggleLike(replyId, reply = true, token = AniListSession.token)

    // Deleting a comment of the user and changing its text, which give true and the comment as AniList kept it
    suspend fun deleteReply(replyId: Int): Boolean = client.deleteReply(replyId, AniListSession.token)

    // Edits a reply to an activity
    suspend fun editReply(activityId: Int, replyId: Int, text: String): ReplyUi? =
        client.editReply(activityId, replyId, text, AniListSession.token)?.let(mapper::reply)

    // Deletes an activity of the user, true when AniList did it
    suspend fun deleteActivity(activityId: Int): Boolean = client.deleteActivity(activityId, AniListSession.token)

    // Posts a status of the user, true when AniList took it
    suspend fun postStatus(text: String): Boolean = client.postStatus(text, AniListSession.token)

    // The comments of an activity from the oldest, and writing one, null when AniList did not answer
    suspend fun replies(activityId: Int, copy: Boolean = false): List<ReplyUi>? =
        client.replies(activityId, AniListSession.token, copy)?.sortedBy { it.createdAt }?.map(mapper::reply)

    // Posts a reply to an activity
    suspend fun reply(activityId: Int, text: String): ReplyUi? = client.reply(activityId, text, AniListSession.token)?.let(mapper::reply)

    // A pull of the Home asks for the whole lists when they are old enough, to find what was deleted outside the app
    fun pulled() = ListMirror.pulled(PulledWholeMillis)

    // The featured titles with where the user is in each as the copy of the lists says, which follows every change
    fun followed(heroes: List<HeroUi>, lists: ListSnapshot?): List<HeroUi> = if (lists == null) heroes else heroes.map { mapper.followed(it, lists.marks[it.anilistId]) }

    // The featured titles are drawn from the pool each time they are asked, null when AniList fails or has none
    suspend fun heroes(): List<HeroUi>? =
        client.heroPool(AniListSession.token, adultOnly, HomeFreshness.every.value.millis)
            ?.takeIf { it.isNotEmpty() }
            ?.map(mapper::hero)
            ?.filter { AdultContent.mode.value != AdultMode.Hide || !it.adult }
            ?.takeIf { it.isNotEmpty() }
            ?.shuffled()
            ?.take(HeroCount)

    // The shelves that are a state of the list and what reads each, the movies and the series sharing the list of the anime
    companion object {
        // The states of what the user is in the middle of and of what is planned
        private val Current = setOf("CURRENT", "REPEATING")
        private val Planning = setOf("PLANNING")

        // The name AniList gives the kind of the manga
        private const val Manga = "MANGA"

        // How many titles a shelf of the lists holds, and one of a state, which is split in two for the anime
        private const val ShelfSize = 20
        private const val StateSize = 60

        // How old the whole lists must be for a pull of the Home to ask them again
        private const val PulledWholeMillis = 60L * 60L * 1000L

        val ListAsks: Map<ShelfId, AniListAsk> = mapOf(
            ShelfId.CompletedTv to AniListAsk("completedAnime", "ANIME", "COMPLETED"),
            ShelfId.CompletedMovie to AniListAsk("completedAnime", "ANIME", "COMPLETED"),
            ShelfId.CompletedManga to AniListAsk("completedManga", "MANGA", "COMPLETED"),
            ShelfId.PausedAnime to AniListAsk("pausedAnime", "ANIME", "PAUSED"),
            ShelfId.PausedManga to AniListAsk("pausedManga", "MANGA", "PAUSED"),
            ShelfId.DroppedAnime to AniListAsk("droppedAnime", "ANIME", "DROPPED"),
            ShelfId.DroppedManga to AniListAsk("droppedManga", "MANGA", "DROPPED")
        )
    }
}
