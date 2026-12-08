package com.kaisou.app.features.title.data

// Android framework
import android.content.Context
import android.net.Uri
// UI styling and utilities
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.toColorInt
// Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
// JSON parsing
import org.json.JSONArray
import org.json.JSONObject
// Java time and utilities
import java.net.URLEncoder
import java.text.Collator
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.random.Random
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.user.data.ListMirror
import com.kaisou.app.core.anilist.AniDescription
import com.kaisou.app.core.anilist.AniLike
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.anilist.SeasonNumber
import com.kaisou.app.core.anilist.StaffRoles
import com.kaisou.app.core.artwork.ArtQuery
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.core.designsystem.theme.Background
import com.kaisou.app.core.designsystem.theme.ContainerHigh
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.core.language.DubLanguage
import com.kaisou.app.core.translation.GoogleTranslator
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.core.anilist.AboutSnippet
import com.kaisou.app.core.net.HttpText
import com.kaisou.app.core.rating.AgeGroup
import com.kaisou.app.core.rating.AgeTag
import com.kaisou.app.core.rating.MangaAgeEstimate

// Asks AniList for the title of a page and turns the answer into what the screen shows. Prototype: the top of the page and the details
class TitleRepository(context: Context) {
    private val client = AniListClient()
    private val resources = context.resources
    private val formatNames by lazy { names(R.array.format_keys, R.array.format_names) }
    private val genreNames by lazy { names(R.array.genre_keys, R.array.genre_names) }
    private val sourceNames by lazy { names(R.array.title_source_keys, R.array.title_source_names) }
    private val seasonNames by lazy { names(R.array.title_season_keys, R.array.title_season_names) }
    private val roleNames by lazy { names(R.array.title_role_keys, R.array.title_role_names) }
    private val staffRoles by lazy { StaffRoles(resources.getStringArray(R.array.title_staff_keys), resources.getStringArray(R.array.title_staff_names)) }
    private val relationNames by lazy { names(R.array.title_relation_keys, R.array.title_relation_names) }
    private val mapper = HomeMapper(resources)

    // The title of the page, the one seen a moment ago unless a new one is asked for, null when AniList fails or does not know it
    suspend fun header(id: Int, fresh: Boolean = false): TitleUi? {
        if (!fresh) recentHeader(id)?.let { return it }
        val data = askAll(HeaderQuery, id) ?: return null
        val title = readHeader(data) ?: return null
        withContext(Dispatchers.IO) { AppStore.put(HeaderSpace, id.toString(), data.toString()) }
        return title.also { headers.put(id, it) }
    }

    // The title seen a moment ago, still good as it is
    fun recentHeader(id: Int): TitleUi? = headers.get(id)?.value

    // The copy on the phone of the top of a title, however old, shown while AniList is asked
    suspend fun keptHeader(id: Int): TitleUi? = withContext(Dispatchers.IO) { AppStore.getAny(HeaderSpace, id.toString()) }?.let { readHeader(JSONObject(it)) }

    // Reads the top of a title with the friends that have it
    private fun readHeader(data: JSONObject): TitleUi? {
        val title = data.optJSONObject("Media")?.let(::parse) ?: return null
        return title.copy(friends = friends(data.optJSONObject("friends")?.optJSONArray("mediaList"), title.manga))
    }

    // Everything after the top in one question: the details, recommendations, characters and staff, kept on the phone for a while
    suspend fun extras(id: Int): TitleExtras? {
        val variables = JSONObject().put("id", id)
        val raw = kept(ExtrasSpace, id.toString()) { client.query(ExtrasQuery, variables, AniListSession.token)?.toString() } ?: return null
        return readExtras(raw)
    }

    // The copy on the phone of what comes after the top, however old, shown while a newer one is asked
    suspend fun keptExtras(id: Int): TitleExtras? = withContext(Dispatchers.IO) { AppStore.getAny(ExtrasSpace, id.toString()) }?.let { readExtras(it) }

    // Reads what comes after the top, the scores of the user taken from the copy of the lists so an old copy never shows an old one
    private suspend fun readExtras(raw: String): TitleExtras? {
        val data = JSONObject(raw)
        val lists = AniListSession.viewer?.id?.let { ListMirror.kept(it) }

        // A card with the score the user has for it now
        fun scored(card: CardUi) = if (lists == null) card else card.copy(userScore = lists.score(card.anilistId)?.let { it / ScoreScale })
        val details = data.optJSONObject("details") ?: return null
        val parsed = parseDetails(details)
        val people = cast(data.optJSONObject("cast") ?: details)

        // The ones that made the title are in the data too, by what they did, each one a link
        val makers = people.creators.groupBy { it.role }.map { (role, list) -> TitleDatum(role.orEmpty(), list.map { it.name }, list.map { it.ref }) }
        return TitleExtras(
            details = parsed.copy(tags = inTheLanguage(parsed.tags), data = afterStudios(parsed.data, makers), relations = parsed.relations.map { it.copy(card = scored(it.card)) }),
            recommendations = recommendations(data.optJSONObject("recommended") ?: details).map(::scored),
            people = people
        )
    }

    // The friends that have the title on a list, with where it is, how far they are and the score they gave, the user left out
    private fun friends(list: JSONArray?, manga: Boolean): List<TitleFriend> =
        objects(list).mapNotNull { entry ->
            val user = entry.optJSONObject("user") ?: return@mapNotNull null
            val name = text(user, "name") ?: return@mapNotNull null
            TitleFriend(
                name = name,
                avatar = user.optJSONObject("avatar")?.let { text(it, "large") },
                status = listNames(manga)[text(entry, "status")].orEmpty(),
                progress = number(entry, "progress"),
                score = entry.optDouble("score", 0.0).takeIf { it > 0 }?.toFloat(),
                url = "https://anilist.co/user/$name"
            )
        }.filterNot { it.name.equals(AniListSession.viewer?.name, ignoreCase = true) }

    // The names of the tags in the language of the app, in its alphabetical order, a name not translated staying as AniList has it
    private suspend fun inTheLanguage(tags: List<TitleTag>): List<TitleTag> {
        if (!AppLanguage.needsTranslation || tags.isEmpty()) return tags
        val names = GoogleTranslator.translateLines(tags.map { it.name }, AppLanguage.translationCode)
        val collator = Collator.getInstance(Locale.getDefault())
        return tags.zip(names) { tag, name -> tag.copy(name = name) }.sortedWith(compareBy(collator) { it.name })
    }

    // The makers go right after the studios and producers, or after the numbers when it has none, as AniList does
    private fun afterStudios(data: List<TitleDatum>, makers: List<TitleDatum>): List<TitleDatum> {
        val anchors = listOf(R.string.title_data_producers, R.string.title_data_studios, R.string.title_data_favourites).map(resources::getString)
        val at = anchors.firstNotNullOfOrNull { label -> data.indexOfFirst { it.label == label }.takeIf { it >= 0 } } ?: (data.size - 1)
        return data.take(at + 1) + makers + data.drop(at + 1)
    }

    // How old what changes slowly may get, the time the user chose for the general shelves of the Home
    private val generalMillis: Long get() = HomeFreshness.every.value.millis

    // What was kept on the phone for a title when still good, or what AniList says, which is then kept, the old copy on failure
    private suspend fun kept(space: String, key: String, load: suspend () -> String?): String? {
        withContext(Dispatchers.IO) { AppStore.get(space, key, generalMillis) }?.let { return it }
        val fresh = load() ?: return withContext(Dispatchers.IO) { AppStore.getAny(space, key) }
        withContext(Dispatchers.IO) { AppStore.put(space, key, fresh) }
        return fresh
    }

    // What other people recommend after this title, as cards, the ones that most people agree on first
    private fun recommendations(media: JSONObject?): List<CardUi> =
        objects(media?.optJSONObject("recommendations")?.optJSONArray("nodes"))
            .filter { it.optInt("rating") > 0 }
            .mapNotNull { AniShelvesParser.card(it.optJSONObject("mediaRecommendation")) }
            .distinctBy { it.id }
            .map { mapper.card(it, details = mapper.size(it)) }

    // The characters with the person that voices them and the staff
    private fun cast(media: JSONObject?): TitlePeople =
        TitlePeople(
            characters = people(media?.optJSONObject("characters"), CharacterPage, DubLanguage.ofCountry(media?.let { text(it, "countryOfOrigin") }), ::voicesOf),
            staff = people(media?.optJSONObject("staff"), StaffPage) { emptyList() },
            creators = creators(media?.optJSONObject("staff")),
            moreCharacters = media?.optJSONObject("characters")?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true,
            moreStaff = media?.optJSONObject("staff")?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
        )

    // The staff with a part that makes the title: who wrote, drew, directed, made the music, each once
    private fun creators(block: JSONObject?): List<TitlePerson> =
        objects(block?.optJSONArray("edges")).mapNotNull { edge ->
            val raw = text(edge, "role") ?: return@mapNotNull null
            if (!CreatorRole.containsMatchIn(raw)) return@mapNotNull null
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val id = node.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val name = node.optJSONObject("name")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            TitlePerson(name, node.optJSONObject("image")?.let { text(it, "large") }, roleNames[raw] ?: staffRoles.translate(raw), null, "https://anilist.co/staff/$id", ProfileRef(ProfileKind.Staff, id))
        }.distinctBy { it.url }.take(MaxCreators)

    // The voices of a character in all the languages AniList has, who voices it in each, as AniList lists them
    private fun voicesOf(edge: JSONObject): List<TitleVoice> =
        objects(edge.optJSONArray("voiceActors")).mapNotNull { actor ->
            val name = actor.optJSONObject("name")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            TitleVoice(name, text(actor, "languageV2") ?: return@mapNotNull null)
        }.distinct()

    // The voice shown under a character: the one in the original language of the title, or the first that came
    private fun shownVoice(voices: List<TitleVoice>, original: DubLanguage): TitleVoice? =
        voices.firstOrNull { it.language.equals(original.englishName, ignoreCase = true) } ?: voices.firstOrNull()

    // Reads the characters or the staff of a title with the voice each shows
    private fun people(block: JSONObject?, kind: String, original: DubLanguage = DubLanguage.Japanese, voicesOf: (JSONObject) -> List<TitleVoice>): List<TitlePerson> {
        val edges = block?.optJSONArray("edges") ?: return emptyList()
        return (0 until edges.length()).mapNotNull { index ->
            val edge = edges.getJSONObject(index)
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            val name = node.optJSONObject("name")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            TitlePerson(
                name = name,
                image = node.optJSONObject("image")?.let { text(it, "large") },
                // A character has a role in the title, a person of the staff has what they did
                role = text(edge, "role")?.let { roleNames[it] ?: staffRoles.translate(it) },
                voice = shownVoice(voicesOf(edge), original)?.name,
                about = AboutSnippet.of(text(node, "description")),
                url = "https://anilist.co/$kind/${node.getInt("id")}",
                ref = ProfileRef(ProfileKind.of(kind), node.getInt("id"))
            )
        }.distinctBy { it.url }
    }

    // The beginnings of the people of a page in the language of the app, all in one go
    private suspend fun withAboutTranslated(people: List<TitlePerson>): List<TitlePerson> {
        val withAbout = people.filter { it.about != null }
        if (withAbout.isEmpty()) return people
        val translated = AboutSnippet.translated(withAbout.map { it.about.orEmpty() })
        val byUrl = withAbout.map { it.url }.zip(translated).toMap()
        return people.map { person -> byUrl[person.url]?.let { person.copy(about = it) } ?: person }
    }

    // A page of all the characters or all the staff of a title, 25 at a time, null when AniList could not be reached
    suspend fun castPage(id: Int, staff: Boolean, page: Int, copy: Boolean = false): CastPage? {
        val variables = JSONObject().put("id", id).put("page", page)
        val query = if (staff) CastStaffQuery else CastCharactersQuery

        // A cast changes slowly, so a young copy is the answer
        val found = if (copy) client.copy(query, variables, AniListSession.token) else client.copy(query, variables, AniListSession.token, generalMillis) ?: client.query(query, variables, AniListSession.token, phone = true)
        val media = found?.optJSONObject("Media") ?: return null
        val block = media.optJSONObject(if (staff) "staff" else "characters")
        val people = if (staff) {
            people(block, StaffPage) { emptyList() }
        } else {
            people(block, CharacterPage, DubLanguage.ofCountry(text(media, "countryOfOrigin")), ::voicesOf)
        }
        return CastPage(withAboutTranslated(people), block?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // The reviews, how the scores and lists are spread and the forum threads, null when AniList could not be reached
    suspend fun community(id: Int, manga: Boolean): TitleCommunity? {
        communities.get(id)?.let { return it.value }
        val variables = JSONObject().put("id", id).put("fresh", -Random.nextInt(1, Int.MAX_VALUE))

        // The reviews and the numbers change slowly, so while their copy is young only what people are doing is asked
        val slow = withContext(Dispatchers.IO) { AppStore.get(CommunityMediaSpace, id.toString(), generalMillis) }
        val data = client.query(if (slow == null) CommunityQuery else CommunityLiveQuery, variables, AniListSession.token) ?: return null
        if (slow != null) {
            data.put("Media", JSONObject(slow))
        } else {
            data.optJSONObject("Media")?.let { withContext(Dispatchers.IO) { AppStore.put(CommunityMediaSpace, id.toString(), it.toString()) } }
        }
        withContext(Dispatchers.IO) { AppStore.put(CommunitySpace, id.toString(), data.toString()) }
        return readCommunity(data, manga).also { communities.put(id, it) }
    }

    // The copy on the phone of the community, however old, shown while AniList is asked
    suspend fun keptCommunity(id: Int, manga: Boolean): TitleCommunity? =
        withContext(Dispatchers.IO) { AppStore.getAny(CommunitySpace, id.toString()) }?.let { readCommunity(JSONObject(it), manga) }

    // Reads the community of a title from its answer
    private fun readCommunity(data: JSONObject, manga: Boolean): TitleCommunity {
        val media = data.optJSONObject("Media")
        val threads = data.optJSONObject("threads")?.optJSONArray("threads")
        val reviews = media?.optJSONObject("reviews")?.optJSONArray("nodes")
        val stats = media?.optJSONObject("stats")
        return TitleCommunity(
            reviews = objects(reviews).take(MaxReviews).mapNotNull(::reviewOf),
            scores = objects(stats?.optJSONArray("scoreDistribution")).map { TitleScoreBar(it.optInt("score"), it.optInt("amount")) }.sortedBy { it.score },
            statuses = objects(stats?.optJSONArray("statusDistribution")).mapNotNull { share ->
                listNames(manga)[text(share, "status")]?.let { TitleStatusShare(it, share.optInt("amount")) }
            },
            activity = objects(data.optJSONObject("activity")?.optJSONArray("activities")).mapNotNull(::activityOf),
            popularity = media?.optInt("popularity") ?: 0,
            favourites = media?.optInt("favourites") ?: 0,
            trends = objects(media?.optJSONObject("trends")?.optJSONArray("nodes")).map { TitleTrend(it.optLong("date"), it.optInt("trending")) }.sortedBy { it.day },
            threads = objects(threads).mapNotNull(::threadOf)
        )
    }

    // What a person did to the title as AniList gives it, said in the language of the app, null when it has no author
    private fun activityOf(activity: JSONObject): TitleActivity? {
        val id = activity.optInt("id").takeIf { it > 0 } ?: return null
        val user = activity.optJSONObject("user") ?: return null
        val name = text(user, "name") ?: return null
        val status = text(activity, "status").orEmpty().lowercase()
        val progress = text(activity, "progress").orEmpty()
        val range = " - " in progress

        // Writes the line of an activity for a range or a single number
        fun of(single: Int, several: Int) = resources.getString(if (range) several else single, progress)
        val said = when {
            status.startsWith("rewatched") -> of(R.string.activity_rewatched, R.string.activity_rewatched_range)
            status.startsWith("watched") -> of(R.string.activity_watched, R.string.activity_watched_range)
            status.startsWith("reread") -> of(R.string.activity_reread, R.string.activity_reread_range)
            status.startsWith("read") -> of(R.string.activity_read, R.string.activity_read_range)
            status.startsWith("plans to watch") -> resources.getString(R.string.activity_plans_watch)
            status.startsWith("plans to read") -> resources.getString(R.string.activity_plans_read)
            status.startsWith("completed") -> resources.getString(R.string.activity_completed)
            status.startsWith("paused") -> resources.getString(R.string.activity_paused)
            status.startsWith("dropped") -> resources.getString(R.string.activity_dropped)
            else -> return null
        }
        return TitleActivity(id, name, user.optJSONObject("avatar")?.let { text(it, "large") }, said, activity.optLong("createdAt"))
    }

    // A thread of the forum as AniList gives it, null when it has no title
    private fun threadOf(thread: JSONObject): TitleThread? {
        val id = thread.optInt("id").takeIf { it > 0 } ?: return null
        val user = thread.optJSONObject("user")
        return TitleThread(
            id = id,
            title = text(thread, "title") ?: return null,
            replies = thread.optInt("replyCount"),
            author = user?.let { text(it, "name") }.orEmpty(),
            avatar = user?.optJSONObject("avatar")?.let { text(it, "large") },
            likes = thread.optInt("likeCount"),
            createdAt = thread.optLong("createdAt"),
            url = "https://anilist.co/forum/thread/$id"
        )
    }

    // A page of the threads of a title, the ones with the newest answer first. Null when AniList could not be reached
    suspend fun threadsPage(id: Int, page: Int, copy: Boolean = false): ThreadsPage? {
        val block = client.copyOrAsk(ThreadsQuery, JSONObject().put("id", id).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        return ThreadsPage(objects(block.optJSONArray("threads")).mapNotNull(::threadOf), block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // A page of the threads a person started, the newest first. Null when AniList could not be reached
    suspend fun userThreadsPage(userId: Int, page: Int, copy: Boolean = false): ThreadsPage? {
        val block = client.copyOrAsk(UserThreadsQuery, JSONObject().put("id", userId).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        return ThreadsPage(objects(block.optJSONArray("threads")).mapNotNull(::threadOf), block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // A thread with its whole text, null when it has not what a thread needs
    private fun threadBody(found: JSONObject): ThreadBody? {
        val thread = threadOf(found) ?: return null
        val tags = objects(found.optJSONArray("categories")).mapNotNull { category -> text(category, "name")?.let { ThreadTag(it) } } +
            objects(found.optJSONArray("mediaCategories")).mapNotNull { media ->
                val name = media.optJSONObject("title")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
                ThreadTag(name, media.optInt("id").takeIf { it > 0 })
            }
        return ThreadBody(thread, text(found, "body").orEmpty(), found.optBoolean("isLiked"), found.optBoolean("isSubscribed"), found.optBoolean("isLocked"), tags)
    }

    // Follows a thread or stops following it, only when the user touches the bell, null when AniList did not do it
    suspend fun subscribeThread(id: Int, subscribe: Boolean): Boolean? =
        client.query(SubscribeThreadQuery, JSONObject().put("id", id).put("subscribe", subscribe), AniListSession.token)
            ?.optJSONObject("ToggleThreadSubscription")?.optBoolean("isSubscribed")

    // Writes a comment or an answer on a thread, only after the user confirms, giving it as AniList has it, null when not taken
    suspend fun saveComment(threadId: Int, parentId: Int?, comment: String): ThreadComment? {
        val variables = JSONObject().put("id", threadId).put("text", comment)
        if (parentId != null) variables.put("parent", parentId)
        return client.query(SaveThreadCommentQuery, variables, AniListSession.token)?.optJSONObject("SaveThreadComment")?.let(::commentOf)
    }

    // The titles of AniList that are linked in a text, to show them as cards, by id
    suspend fun linkedTitles(ids: List<Int>): Map<Int, LinkedTitle> {
        if (ids.isEmpty()) return emptyMap()
        val media = client.query(LinkedTitlesQuery, JSONObject().put("ids", JSONArray(ids.take(LinkedMax))), AniListSession.token)
            ?.optJSONObject("Page")?.optJSONArray("media") ?: return emptyMap()
        return objects(media).mapNotNull { item ->
            val id = item.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val name = item.optJSONObject("title")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            val info = listOfNotNull(text(item, "format")?.replace('_', ' '), item.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 }?.toString()).joinToString(" · ")
            id to LinkedTitle(id, name, item.optJSONObject("coverImage")?.let { text(it, "large") }, info)
        }.toMap()
    }

    // A thread with its whole text and the first page of its comments in one question, each null when unreachable or missing
    suspend fun threadWithComments(id: Int, copy: Boolean = false): Pair<ThreadBody?, CommentsPage?> {
        val root = client.copyOrAsk(ThreadWithCommentsQuery, JSONObject().put("id", id), AniListSession.token, copy) ?: return null to null
        return root.optJSONObject("Thread")?.let(::threadBody) to root.optJSONObject("comments")?.let(::commentsPage)
    }

    // A page of the comments of a thread, each with the answers to it that AniList gives. Null when AniList could not be reached
    suspend fun threadComments(id: Int, page: Int): CommentsPage? {
        val block = client.query(ThreadCommentsQuery, JSONObject().put("id", id).put("page", page), AniListSession.token)?.optJSONObject("Page") ?: return null
        return commentsPage(block)
    }

    // A page of the comments a person wrote, the newest first, each with its thread. Null when AniList could not be reached
    suspend fun userCommentsPage(userId: Int, page: Int, copy: Boolean = false): UserCommentsPage? {
        val block = client.copyOrAsk(UserCommentsQuery, JSONObject().put("id", userId).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        val comments = objects(block.optJSONArray("threadComments")).mapNotNull { found ->
            val thread = found.optJSONObject("thread")
            val comment = commentOf(found) ?: return@mapNotNull null
            UserComment(comment, thread?.optInt("id")?.takeIf { it > 0 } ?: found.optInt("threadId"), thread?.let { text(it, "title") }.orEmpty())
        }
        return UserCommentsPage(comments, block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // Reads a page of the comments of a thread
    private fun commentsPage(block: JSONObject): CommentsPage =
        CommentsPage(objects(block.optJSONArray("threadComments")).mapNotNull(::commentOf), block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)

    // Reads one comment, null when it has no author
    private fun commentOf(comment: JSONObject): ThreadComment? {
        val user = comment.optJSONObject("user") ?: return null
        return ThreadComment(
            id = comment.optInt("id").takeIf { it > 0 } ?: return null,
            author = text(user, "name") ?: return null,
            avatar = user.optJSONObject("avatar")?.let { text(it, "large") },
            text = text(comment, "comment").orEmpty(),
            likes = comment.optInt("likeCount"),
            liked = comment.optBoolean("isLiked"),
            createdAt = comment.optLong("createdAt"),
            replies = objects(comment.optJSONArray("childComments")).mapNotNull(::commentOf)
        )
    }

    // Likes a thread or a comment or takes it back, only when the user touches the heart, null when AniList did not do it
    suspend fun toggleThreadLike(id: Int): AniLike? = client.toggleLikeOf(id, "THREAD", AniListSession.token)

    // Likes or unlikes a comment of a thread
    suspend fun toggleCommentLike(id: Int): AniLike? = client.toggleLikeOf(id, "THREAD_COMMENT", AniListSession.token)

    // A review as AniList gives it, null when it has no author
    private fun reviewOf(review: JSONObject): TitleReview? {
        val user = review.optJSONObject("user") ?: return null
        return TitleReview(
            id = review.getInt("id"),
            author = text(user, "name") ?: return null,
            avatar = user.optJSONObject("avatar")?.let { text(it, "large") },
            score = number(review, "score"),
            summary = text(review, "summary").orEmpty(),
            helpful = review.optInt("rating"),
            url = "https://anilist.co/review/${review.getInt("id")}",
            votes = review.optInt("ratingAmount"),
            createdAt = review.optLong("createdAt")
        )
    }

    // The review the user wrote of a title, null when there is none or AniList could not be asked
    suspend fun myReview(mediaId: Int, userId: Int): MyReview? {
        val root = client.query(MyReviewQuery, JSONObject().put("media", mediaId).put("user", userId), AniListSession.token, keep = false) ?: return null
        val found = root.optJSONObject("Review") ?: return null
        return MyReview(found.getInt("id"), found.optString("summary"), found.optString("body"), found.optInt("score"), found.optBoolean("private"))
    }

    // Saves a review, a new one or the change of the one the user has, and gives its number, null when AniList did not take it
    suspend fun saveReview(mediaId: Int, id: Int?, draft: ReviewDraft): Int? {
        val variables = JSONObject().put("media", mediaId).put("summary", draft.summary).put("body", draft.body).put("score", draft.score).put("private", draft.isPrivate)
        if (id != null) variables.put("id", id)
        return client.query(SaveReviewQuery, variables, AniListSession.token)?.optJSONObject("SaveReview")?.optInt("id")?.takeIf { it > 0 }
    }

    // Deletes the review of the user, true when AniList took it
    suspend fun deleteReview(id: Int): Boolean =
        client.query(DeleteReviewQuery, JSONObject().put("id", id), AniListSession.token)?.optJSONObject("DeleteReview")?.optBoolean("deleted") == true

    // A page of the reviews of a title, the most useful first. Null when AniList could not be reached
    suspend fun reviewsPage(id: Int, page: Int, copy: Boolean = false): ReviewsPage? {
        val block = client.copyOrAsk(ReviewsQuery, JSONObject().put("id", id).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        return ReviewsPage(objects(block.optJSONArray("reviews")).mapNotNull(::reviewOf), block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // A review with its whole text. Null when AniList could not be reached or does not have it
    suspend fun review(id: Int, copy: Boolean = false): ReviewBody? {
        val media = client.copyOrAsk(ReviewQuery, JSONObject().put("id", id), AniListSession.token, copy)?.optJSONObject("Review") ?: return null
        val review = reviewOf(media) ?: return null
        return ReviewBody(review, text(media, "body").orEmpty(), voteOf(text(media, "userRating")))
    }

    // Votes on a review, up, down or taking it back, only when the user touches a thumb, null when AniList did not take it
    suspend fun rateReview(id: Int, vote: ReviewVote): ReviewTally? {
        val rating = when (vote) {
            ReviewVote.Up -> "UP_VOTE"
            ReviewVote.Down -> "DOWN_VOTE"
            ReviewVote.None -> "NO_VOTE"
        }
        val result = client.query(RateReviewQuery, JSONObject().put("id", id).put("rating", rating), AniListSession.token)?.optJSONObject("RateReview") ?: return null
        return ReviewTally(result.optInt("rating"), result.optInt("ratingAmount"), voteOf(text(result, "userRating")))
    }

    // Reads a vote of a review
    private fun voteOf(rating: String?): ReviewVote = when (rating) {
        "UP_VOTE" -> ReviewVote.Up
        "DOWN_VOTE" -> ReviewVote.Down
        else -> ReviewVote.None
    }

    // What the user has done with the title, as AniList names the lists in the language of the app, reading or watching
    private fun listNames(manga: Boolean): Map<String, String> =
        if (manga) names(R.array.title_list_keys, R.array.title_list_names_manga) else names(R.array.title_list_keys, R.array.title_list_names_anime)

    // Reads a JSON array as objects
    private fun objects(list: JSONArray?): List<JSONObject> = if (list == null) emptyList() else (0 until list.length()).map { list.getJSONObject(it) }

    // The whole series in the order to take it, a card for each title, kept on the phone, null when AniList could not be reached
    suspend fun watchOrder(id: Int, manga: Boolean, relations: List<TitleRelation>, malId: Int?): TitleWatchOrder? {
        val ordered = (if (!manga && malId != null) chiakiOrder(malId) else null) ?: run {
            val seeds = relations.filter { it.type in SeriesTies }.map { it.card.anilistId }
            val raw = keptSeries(id, seeds, manga) ?: return null
            inOrder(objects(JSONArray(raw)))
        }
        val separator = resources.getString(R.string.home_card_separator)
        val cards = ordered.mapNotNull { item ->
            val card = AniShelvesParser.card(item) ?: return@mapNotNull null
            val meta = listOfNotNull(card.format?.let { formatNames[it] }, card.year?.toString()).joinToString(separator)
            mapper.card(card, details = if (card.id == id) resources.getString(R.string.title_watch_current) else meta)
        }
        return TitleWatchOrder(cards, cards.indexOfFirst { it.anilistId == id }.coerceAtLeast(0))
    }

    // The titles of an anime in the order chiaki.site gives, asked by the id on MyAnimeList and read from AniList, null when none
    private suspend fun chiakiOrder(malId: Int): List<JSONObject>? {
        keptOrder(malId, generalMillis)?.let { return it }
        val page = withContext(Dispatchers.IO) {
            try {
                HttpText.get(ChiakiOrderUrl + malId, headers = ChiakiHeaders)
            } catch (_: Exception) {
                null
            }
        } ?: return keptOrder(malId, Long.MAX_VALUE)
        val ids = ChiakiRow.findAll(page).map { it.groupValues[1].toInt() }.distinct().toList()
        if (ids.isEmpty()) return null
        val found = HashMap<Int, JSONObject>()
        for (batch in ids.chunked(SeriesBatch)) {
            val variables = JSONObject().put("ids", JSONArray(batch))
            val media = client.query(MalCardsQuery, variables, AniListSession.token)?.optJSONObject("Page")?.optJSONArray("media")
            if (media == null) {
                if (found.isEmpty()) return null
                break
            }
            objects(media).forEach { found[it.optInt("idMal")] = it }
        }
        val ordered = ids.mapNotNull { found[it] }
        if (ordered.isEmpty()) return null
        withContext(Dispatchers.IO) {
            AppStore.put(OrderSpace, malId.toString(), JSONArray(ordered).toString())
            ordered.forEach { item ->
                val member = item.optInt("idMal")
                if (member > 0 && member != malId) AppStore.put(OrderSpace, member.toString(), "$SeriesPointer$malId")
            }
        }
        return ordered
    }

    // The order of an anime as kept within the age given, its own or the one of the title of the series that holds it
    private suspend fun keptOrder(malId: Int, lifeMillis: Long): List<JSONObject>? = pointed(OrderSpace, malId.toString(), lifeMillis)?.let { objects(JSONArray(it)) }

    // What is kept under a key within the age given, followed to the key it points to
    private suspend fun pointed(space: String, key: String, lifeMillis: Long): String? = withContext(Dispatchers.IO) {
        val own = AppStore.get(space, key, lifeMillis) ?: return@withContext null
        val text = if (own.startsWith(SeriesPointer)) AppStore.get(space, own.removePrefix(SeriesPointer), lifeMillis) else own
        text?.takeUnless { it.startsWith(SeriesPointer) }
    }

    // The series as kept or asked: the title asked keeps all of it and the others only its id, so going between them asks nothing
    private suspend fun keptSeries(id: Int, seeds: List<Int>, manga: Boolean): String? {
        pointed(SeriesSpace, id.toString(), generalMillis)?.let { return it }
        val found = series(id, seeds, manga) ?: return pointed(SeriesSpace, id.toString(), Long.MAX_VALUE)
        val text = found.toString()
        withContext(Dispatchers.IO) {
            AppStore.put(SeriesSpace, id.toString(), text)
            objects(found).forEach { item ->
                val member = item.getInt("id")
                if (member != id) AppStore.put(SeriesSpace, member.toString(), "$SeriesPointer$id")
            }
        }
        return text
    }

    // The day a title started as a number that can be sorted, the ones with no day last
    private fun startKey(item: JSONObject): Int {
        val start = item.optJSONObject("startDate")
        val year = start?.let { number(it, "year") } ?: return Int.MAX_VALUE
        return year * 10_000 + (number(start, "month") ?: 0) * 100 + (number(start, "day") ?: 0)
    }

    // The titles of a series in the order to take them: what AniList says comes before goes first, the rest by the day they started
    private fun inOrder(items: List<JSONObject>): List<JSONObject> {
        val ids = items.map { it.getInt("id") }.toSet()
        val before = mutableMapOf<Int, MutableSet<Int>>()
        items.forEach { item ->
            val id = item.getInt("id")
            objects(item.optJSONObject("relations")?.optJSONArray("edges")).forEach { edge ->
                val other = edge.optJSONObject("node")?.optInt("id") ?: return@forEach
                if (other !in ids) return@forEach
                when (text(edge, "relationType")) {
                    "PREQUEL" -> before.getOrPut(id) { mutableSetOf() }.add(other)
                    "SEQUEL" -> before.getOrPut(other) { mutableSetOf() }.add(id)
                }
            }
        }
        val remaining = items.sortedBy(::startKey).toMutableList()
        val result = mutableListOf<JSONObject>()
        while (remaining.isNotEmpty()) {
            // The first by day that has nothing left before it, and when they wait for each other in a loop, the first by day
            val waiting = remaining.map { it.getInt("id") }.toSet()
            val next = remaining.firstOrNull { item -> before[item.getInt("id")].orEmpty().none { it in waiting } } ?: remaining.first()
            result += next
            remaining -= next
        }
        return result
    }

    // The titles of the series from this one and its ties, following before, after and apart stories until nothing is new
    private suspend fun series(id: Int, seeds: List<Int>, manga: Boolean): JSONArray? {
        val found = LinkedHashMap<Int, JSONObject>()
        var next = (listOf(id) + seeds).distinct()
        var hops = 0
        while (next.isNotEmpty() && found.size < MaxSeries && hops < MaxHops) {
            val variables = JSONObject().put("ids", JSONArray(next.take(SeriesBatch))).put("type", if (manga) MangaType else AnimeType)
            val media = client.query(WatchOrderQuery, variables, AniListSession.token)?.optJSONObject("Page")?.optJSONArray("media")
            if (media == null) {
                if (found.isEmpty()) return null
                break
            }
            val tied = mutableListOf<Int>()
            objects(media).forEach { item ->
                found[item.getInt("id")] = item
                objects(item.optJSONObject("relations")?.optJSONArray("edges")).forEach { edge ->
                    val node = edge.optJSONObject("node") ?: return@forEach
                    if (text(edge, "relationType") in SeriesTies && text(node, "type") == (if (manga) MangaType else AnimeType)) tied += node.getInt("id")
                }
            }
            next = tied.distinct().filter { it !in found }
            hops++
        }
        return JSONArray(found.values.toList())
    }

    // The episodes of an anime that already aired, those ani.zip lacks as numbers only, null when ani.zip could not be reached
    suspend fun episodes(title: TitleUi, season: Int? = null, fallbackImage: String? = null): EpisodeSet? {
        val asked = EpisodeClient.episodes(title.anilistId, AppLanguage.code, AppLanguage.region) ?: return null

        // A title ani.zip has no episodes for gets them from IMDb and TMDB, and what none of them has shows the picture of the title
        val found = if (asked.episodes.isEmpty()) EpisodeFallback.build(title, season) ?: asked else asked
        val known = found.episodes.associateBy { it.number }
        val today = LocalDate.now().toString()
        val aired = when {
            title.nextAiring != null -> title.nextAiring.episode - 1
            title.releaseState == ReleaseState.Finished -> title.episodes ?: found.episodes.maxOfOrNull { it.number } ?: 0

            // A title still on the way counts only the episodes ani.zip has with a day that came, not the ones with only a number
            else -> found.episodes.filter { it.aired == null || it.aired.take(IsoDateLength) <= today }.maxOfOrNull { it.number } ?: 0
        }
        return EpisodeSet(
            episodes = (1..aired.coerceAtMost(MaxEpisodes)).map { number ->
                (known[number] ?: TitleEpisode(number, null, null, null, null)).let { episode -> if (episode.image == null) episode.copy(image = fallbackImage) else episode }
            },
            tmdbId = found.tmdbId,
            imdbId = found.imdbId,
            malId = found.malId,
            tvdbId = found.tvdbId
        )
    }

    // The chapters of a manga, up to the total of AniList or to where other sites say it got, each with the cover of its volume
    suspend fun chapters(title: TitleUi): List<TitleEpisode> {
        val covers = MangaArtClient.covers(title.anilistId, title.query.names, AppLanguage.code, AppLanguage.region).orEmpty()
        val index = ChapterIndex.of(MangaArtClient.ids(title.anilistId))
        val progress = title.entry?.progress ?: 0
        val total = title.chapters ?: maxOf(index.latest ?: (progress + ChaptersAhead), progress)
        val byVolume = covers.asReversed().associateBy { it.volume }
        return (1..total.coerceAtMost(MaxChapters)).map { number ->
            val cover = index.volumes[number]?.let { byVolume[it] }?.thumbnail
            TitleEpisode(number, null, cover ?: title.bannerUrl ?: title.coverUrl, null, null, localized = true)
        }
    }

    // The summary of a chapter, or else of its volume, from the wiki of the manga, in the language of the app
    suspend fun chapterSummary(title: TitleUi, number: Int): ChapterSummary? {
        val volume = ChapterIndex.of(MangaArtClient.ids(title.anilistId)).volumeOf(number)
        return ChapterWiki.summary(title.anilistId, title.query.names, number, volume, AppLanguage.translationCode.takeIf { AppLanguage.needsTranslation })
    }

    // What people score each episode, IMDb first, then MyAnimeList, TVmaze and TMDB, given as each source answers
    suspend fun episodeRatings(found: EpisodeSet, onFillers: suspend (Set<Int>) -> Unit, onScores: suspend (Map<Int, Float>) -> Unit) =
        EpisodeRatings.rate(found, AppLanguage.code, AppLanguage.region, onFillers, onScores)

    // The same episodes with their names and what they tell in the language of the app
    suspend fun translatedEpisodes(found: EpisodeSet): List<TitleEpisode> = EpisodeTranslator.translate(found, AppLanguage.code, AppLanguage.region)

    // Asks without AniList's cache of about a minute, by making each question different, so the heart and the list are never old
    private suspend fun askAll(query: String, id: Int): JSONObject? {
        val variables = JSONObject().put("id", id).put("fresh", -Random.nextInt(1, Int.MAX_VALUE))
        return client.query(query, variables, AniListSession.token)
    }

    // Reads a title from its answer
    private fun parse(media: JSONObject): TitleUi {
        val titles = media.getJSONObject("title")
        val english = text(titles, "english")
        val romaji = text(titles, "romaji")
        val names = listOfNotNull(english, romaji, text(titles, "native").takeIf { media.optBoolean("isAdult") }).distinct()
        val format = text(media, "format")
        val manga = text(media, "type") == MangaType
        val entry = media.optJSONObject("mediaListEntry")?.let(::listEntry)
        val listStatus = entry?.status
        val cover = media.optJSONObject("coverImage")
        val start = media.optJSONObject("startDate")
        val score = number(media, "averageScore") ?: number(media, "meanScore")
        val next = media.optJSONObject("nextAiringEpisode")?.takeUnless { it.isNull("airingAt") }
            ?.let { NextAiring(it.optInt("episode"), it.getLong("airingAt")) }
        val season = text(media, "season")?.let { seasonNames[it] }
        val seasonYear = number(media, "seasonYear")
        return TitleUi(
            anilistId = media.getInt("id"),
            manga = manga,
            malId = number(media, "idMal"),
            adult = media.optBoolean("isAdult"),
            seasonMarker = SeasonNumber.marker(names),
            partMarker = SeasonNumber.part(names),
            isContinuation = SeasonNumber.isContinuation(names),
            hasPrequel = media.optJSONObject("relations")?.optJSONArray("edges")?.let { edges ->
                (0 until edges.length()).any { edges.getJSONObject(it).optString("relationType") == PrequelRelation }
            } ?: false,
            startDate = start?.let(::localDate),
            title = english ?: romaji.orEmpty(),
            query = ArtQuery(names, start?.let { number(it, "year") }, format == MovieFormat, media.optBoolean("isAdult")),
            format = formatNames[format].orEmpty(),
            // The first genres, in the language of the app, the ones it does not know are left out
            genres = media.optJSONArray("genres")?.let { list -> (0 until list.length()).mapNotNull { genreNames[list.getString(it)] } }.orEmpty()
                .take(MaxGenres).joinToString(", "),
            year = start?.let { number(it, "year") },
            synopsis = AniDescription.markdown(text(media, "description")),
            releaseDay = next?.let { Instant.ofEpochSecond(it.airingAt).atZone(ZoneId.systemDefault()).dayOfWeek },
            score = score?.let { it / ScoreScale },
            listStatus = listStatus,
            nextUnit = entry?.nextUnit ?: 1,
            entry = entry,
            isFavourite = media.optBoolean("isFavourite"),
            releaseState = ReleaseState.of(text(media, "status")),
            nextAiring = next,
            episodes = number(media, "episodes"),
            chapters = number(media, "chapters"),
            volumes = number(media, "volumes"),
            duration = number(media, "duration"),
            seasonText = if (season != null && seasonYear != null) resources.getString(R.string.title_season_year, season, seasonYear) else null,
            studio = studios(media).firstOrNull { it.main && it.animation }?.name,
            coverUrl = cover?.let { text(it, "extraLarge") },
            bannerUrl = text(media, "bannerImage"),
            artColors = colors(cover?.let { text(it, "color") }),
            siteUrl = text(media, "siteUrl")
        )
    }

    // A studio of a title, with whether it is the main one and an animation one
    private class Studio(val id: Int, val name: String, val main: Boolean, val animation: Boolean)

    // Gives the page reference of a studio
    private fun studioRef(studio: Studio): ProfileRef? = studio.id.takeIf { it > 0 }?.let { ProfileRef(ProfileKind.Studio, it) }

    // Reads the studios of a title
    private fun studios(media: JSONObject): List<Studio> {
        val edges = media.optJSONObject("studios")?.optJSONArray("edges") ?: return emptyList()
        return (0 until edges.length()).mapNotNull { index ->
            val edge = edges.getJSONObject(index)
            val node = edge.optJSONObject("node") ?: return@mapNotNull null
            text(node, "name")?.let { Studio(node.optInt("id"), it, edge.optBoolean("isMain"), node.optBoolean("isAnimationStudio")) }
        }
    }

    // The age a manga is for, from its tags and genres in English as AniList gives them, before the names are translated
    private fun mangaAge(media: JSONObject): AgeGroup? {
        val tags = objects(media.optJSONArray("tags")).mapNotNull { tag ->
            text(tag, "name")?.let { AgeTag(it, tag.optInt("rank"), tag.optBoolean("isMediaSpoiler"), tag.optBoolean("isAdult")) }
        }
        return MangaAgeEstimate.of(tags, strings(media.optJSONArray("genres")), media.optBoolean("isAdult"))
    }

    // The data of the title, the places it has among the best, the tags, the trailer and the links to other sites
    private fun parseDetails(media: JSONObject): TitleDetails {
        val numbers = NumberFormat.getIntegerInstance(Locale.getDefault())
        val manga = text(media, "type") == MangaType
        val titles = media.optJSONObject("title")
        val studios = studios(media)
        val data = buildList {
            // Adds a line of data with several values
            fun addAll(label: Int, values: List<String>, refs: List<ProfileRef?> = emptyList(), urls: List<String?> = emptyList(), help: DatumHelp? = null) {
                if (values.isNotEmpty()) add(TitleDatum(resources.getString(label), values, refs, urls, help))
            }

            // Adds a line of data with one value
            fun add(label: Int, value: String?, url: String? = null, help: DatumHelp? = null) =
                addAll(label, listOfNotNull(value?.takeIf { it.isNotBlank() }), urls = listOf(url), help = help)

            // In the order of the page of AniList: kind, length, dates, rating, makers, origin and names
            add(R.string.title_data_format, text(media, "format")?.let { formatNames[it] })

            // The country it comes from, right under the format, since a manga from Korea or from China is told by it
            add(R.string.title_data_origin, text(media, "countryOfOrigin")?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(Locale.getDefault()).takeIf { name -> name.isNotBlank() } })
            if (manga) {
                add(R.string.title_data_chapters, number(media, "chapters")?.let(numbers::format))
                add(R.string.title_data_volumes, number(media, "volumes")?.let(numbers::format))
            } else {
                add(R.string.title_data_episodes, number(media, "episodes")?.let(numbers::format))
                add(R.string.title_data_duration, number(media, "duration")?.let { resources.getString(R.string.title_duration_minutes, it) })
            }
            add(R.string.title_data_status, ReleaseState.of(text(media, "status"))?.let { resources.getString(it.label) })
            add(R.string.title_data_start, media.optJSONObject("startDate")?.let(::dateText))
            add(R.string.title_data_end, media.optJSONObject("endDate")?.let(::dateText))
            if (!manga) {
                val season = text(media, "season")?.let { seasonNames[it] }
                val year = number(media, "seasonYear")

                // The season is a link to the search of AniList for the titles of that season
                val seasonName = text(media, "season")
                val seasonUrl = if (seasonName != null && year != null) "$SearchUrl/anime?year=$year%25&season=$seasonName" else null
                add(R.string.title_data_season, if (season != null && year != null) resources.getString(R.string.title_season_year, season, year) else null, seasonUrl)
            }

            // The weighted score has a hint that is a question mark, and the page of AniList that explains it
            add(
                R.string.title_data_weighted,
                number(media, "averageScore")?.let { resources.getString(R.string.title_data_percent, it) },
                help = DatumHelp(resources.getString(R.string.title_weighted_hint), WeightedScoreUrl)
            )
            add(R.string.title_data_mean, number(media, "meanScore")?.let { resources.getString(R.string.title_data_percent, it) })
            add(R.string.title_data_popularity, number(media, "popularity")?.let(numbers::format))
            add(R.string.title_data_favourites, number(media, "favourites")?.let(numbers::format))

            // The studios and the producers are links to their pages
            val animation = studios.filter { it.animation }
            val others = studios.filterNot { it.animation }
            addAll(R.string.title_data_studios, animation.map { it.name }, animation.map(::studioRef))
            addAll(R.string.title_data_producers, others.map { it.name }, others.map(::studioRef))
            add(R.string.title_data_source, text(media, "source")?.let { sourceNames[it] })

            // The hashtags search for them on X, and each genre searches for the titles of it on AniList, as the pages of AniList do
            val hashtag = text(media, "hashtag")
            val hashtagUrl = hashtag?.split(Regex("\\s+"))?.filter { it.startsWith("#") }?.takeIf { it.isNotEmpty() }
                ?.let { "$HashtagUrl${URLEncoder.encode(it.joinToString(" OR "), Charsets.UTF_8.name())}&src=typd" }
            add(R.string.title_data_hashtag, hashtag, hashtagUrl)
            val genres = strings(media.optJSONArray("genres"))
            addAll(R.string.title_data_genres, genres.map { genreNames[it] ?: it }, urls = genres.map { "$SearchUrl/${if (manga) "manga" else "anime"}/${Uri.encode(it)}" })
            add(R.string.title_data_romaji, titles?.let { text(it, "romaji") })
            add(R.string.title_data_english, titles?.let { text(it, "english") })
            add(R.string.title_data_native, titles?.let { text(it, "native") })
            addAll(R.string.title_data_synonyms, strings(media.optJSONArray("synonyms")))
        }
        val schedule = objects(media.optJSONObject("airingSchedule")?.optJSONArray("nodes")).mapNotNull { node ->
            if (node.isNull("airingAt")) null else NextAiring(node.optInt("episode"), node.getLong("airingAt"))
        }
        return TitleDetails(
            schedule = schedule,
            rankings = rankings(media),
            data = data,
            tags = tags(media.optJSONArray("tags")),
            trailer = media.optJSONObject("trailer")?.let(::trailer),
            links = links(media.optJSONArray("externalLinks")),
            relations = relations(media.optJSONObject("relations")?.optJSONArray("edges")),
            malId = media.optInt("idMal").takeIf { it > 0 },
            ageGroup = if (manga) mangaAge(media) else null
        )
    }

    // The titles tied to this one as cards with the name of the tie, prequel and sequel first, each title once
    private fun relations(edges: JSONArray?): List<TitleRelation> {
        val order = resources.getStringArray(R.array.title_relation_keys).toList()
        return objects(edges)
            .mapNotNull { edge ->
                val type = text(edge, "relationType") ?: return@mapNotNull null
                val card = AniShelvesParser.card(edge.optJSONObject("node")) ?: return@mapNotNull null
                Triple(order.indexOf(type).let { if (it < 0) order.size else it }, card, type)
            }
            .sortedBy { it.first }
            .distinctBy { it.second.id }
            .map { (_, card, type) ->
                val label = relationNames[type] ?: type
                TitleRelation(mapper.card(card, details = label), label, type, card.banner ?: card.cover)
            }
    }

    // The places of the title among the best and the most popular as AniList words them, the best first
    private fun rankings(media: JSONObject): List<TitleRanking> {
        val collator = Collator.getInstance(Locale.getDefault())
        return objects(media.optJSONArray("rankings"))
            .mapNotNull { item ->
                val rank = number(item, "rank") ?: return@mapNotNull null
                val popular = item.optString("type") == PopularRanking
                val year = number(item, "year")
                val season = text(item, "season")?.let { seasonNames[it] }
                val scope = when {
                    item.optBoolean("allTime") -> resources.getString(R.string.title_rank_all_time)
                    year != null && season != null -> resources.getString(R.string.title_rank_in_season, season, year)
                    year != null -> resources.getString(R.string.title_rank_in_year, year)
                    else -> return@mapNotNull null
                }
                val base = resources.getString(if (popular) R.string.title_rank_popular else R.string.title_rank_rated)
                TitleRanking(rank, "#$rank $base $scope")
            }
            .sortedWith(Comparator { a, b -> if (a.rank != b.rank) a.rank.compareTo(b.rank) else collator.compare(a.text, b.text) })
            .take(MaxRankings)
    }

    // All the tags, the ones that give away the story too, in the alphabetical order of the language of the phone
    private fun tags(list: JSONArray?): List<TitleTag> {
        val collator = Collator.getInstance(Locale.getDefault())
        return objects(list)
            .mapNotNull { tag ->
                text(tag, "name")?.let {
                    TitleTag(it, tag.optInt("rank"), tag.optBoolean("isMediaSpoiler") || tag.optBoolean("isGeneralSpoiler"), text(tag, "description"))
                }
            }
            .sortedWith(compareBy(collator) { it.name })
    }

    // The trailer opens on the site that has it, null when that is not one that is known
    private fun trailer(json: JSONObject): TitleTrailer? {
        val id = text(json, "id") ?: return null
        val url = when (text(json, "site")) {
            "youtube" -> "https://www.youtube.com/watch?v=$id"
            "dailymotion" -> "https://www.dailymotion.com/video/$id"
            else -> return null
        }
        return TitleTrailer(url, text(json, "thumbnail"), id.takeIf { text(json, "site") == "youtube" })
    }

    // The links to the sites that have the title, the ones that show it and the ones about it, the ones that are off are left out
    private fun links(list: JSONArray?): List<TitleLink> {
        if (list == null) return emptyList()
        return (0 until list.length()).map { list.getJSONObject(it) }
            .filterNot { it.optBoolean("isDisabled") }
            .mapNotNull { link ->
                val site = text(link, "site")
                val url = text(link, "url")
                if (site == null || url == null) null else TitleLink(site, url, text(link, "type") == StreamingLink, text(link, "language"))
            }
    }

    // The gradient that shows until the picture arrives, from the color of the cover to the page
    private fun colors(hex: String?): List<Color> {
        val base = hex?.let { runCatching { Color(it.toColorInt()) }.getOrNull() } ?: ContainerHigh
        return listOf(base, lerp(base, Background, FadeToPage))
    }

    // Pairs the keys of an array with its names
    private fun names(keys: Int, names: Int): Map<String, String> =
        resources.getStringArray(keys).zip(resources.getStringArray(names)).toMap()

    // Reads the entry of a title on the list of the user, null when it has no known state
    private fun listEntry(json: JSONObject): ListEntry? {
        val status = ListStatus.of(text(json, "status")) ?: return null
        return ListEntry(
            id = json.optInt("id"),
            status = status,
            progress = json.optInt("progress"),
            progressVolumes = json.optInt("progressVolumes"),
            score = json.optDouble("score", 0.0).toFloat(),
            repeat = json.optInt("repeat"),
            notes = text(json, "notes").orEmpty(),
            isPrivate = json.optBoolean("private"),
            hidden = json.optBoolean("hiddenFromStatusLists"),
            startedAt = json.optJSONObject("startedAt")?.let(::localDate),
            completedAt = json.optJSONObject("completedAt")?.let(::localDate),
            customLists = json.optJSONObject("customLists")?.let { lists -> lists.keys().asSequence().filter { lists.optBoolean(it) }.toList() }.orEmpty(),
            advancedScores = json.optJSONObject("advancedScores")?.let { scores -> scores.keys().asSequence().associateWith { scores.optDouble(it, 0.0).toFloat() } }.orEmpty(),
            scoreOutOfTen = json.optInt("userScore") / ScoreTenScale
        )
    }

    // Puts the title on the user's list or changes it, giving the entry as AniList kept it, null when not taken
    suspend fun saveEntry(id: Int, draft: ListDraft): ListEntry? {
        val variables = JSONObject()
            .put("mediaId", id)
            .put("status", draft.status.apiName)
            .put("progress", draft.progress)
            .put("progressVolumes", draft.progressVolumes)
            .put("score", draft.score.toDouble())
            .put("customLists", draft.customLists?.let { JSONArray(it) } ?: JSONObject.NULL)
            .put("advancedScores", draft.advancedScores?.let { scores -> JSONArray().apply { scores.forEach { put(it.toDouble()) } } } ?: JSONObject.NULL)
            .put("repeat", draft.repeat)
            .put("notes", draft.notes)
            .put("private", draft.isPrivate)
            .put("hidden", draft.hidden)
            .put("startedAt", fuzzyDate(draft.startedAt))
            .put("completedAt", fuzzyDate(draft.completedAt))
        return client.query(SaveEntryQuery, variables, AniListSession.token)?.optJSONObject("SaveMediaListEntry")?.let(::listEntry)
    }

    // A day as AniList takes it, and all of it empty when there is no day, which is how a day is taken away
    private fun fuzzyDate(day: LocalDate?): JSONObject =
        JSONObject()
            .put("year", day?.year ?: JSONObject.NULL)
            .put("month", day?.monthValue ?: JSONObject.NULL)
            .put("day", day?.dayOfMonth ?: JSONObject.NULL)

    // How the user scores and the lists they made for a kind of title, kept for a while by user name, null when unreachable
    suspend fun listOptions(manga: Boolean): ListOptions? {
        val user = AniListSession.viewer?.name ?: return null
        val raw = kept(OptionsSpace, user) { client.query(OptionsQuery, JSONObject(), AniListSession.token)?.toString() } ?: return null
        val options = JSONObject(raw).optJSONObject("Viewer")?.optJSONObject("mediaListOptions") ?: return null
        val kind = options.optJSONObject(if (manga) "mangaList" else "animeList")
        return ListOptions(
            scoreFormat = ScoreFormat.of(text(options, "scoreFormat")),
            customLists = strings(kind?.optJSONArray("customLists")),
            advancedScoring = if (kind?.optBoolean("advancedScoringEnabled") == true) strings(kind.optJSONArray("advancedScoring")) else emptyList()
        )
    }

    // Takes the entry off the list and off the copy on the phone, true when AniList did it
    suspend fun removeEntry(entryId: Int): Boolean {
        val removed = client.query(RemoveEntryQuery, JSONObject().put("id", entryId), AniListSession.token)?.optJSONObject("DeleteMediaListEntry")?.optBoolean("deleted") == true
        if (removed) AniListSession.viewer?.id?.let { ListMirror.forget(it, entryId) }
        return removed
    }

    // Turns the title among the favourites of the user, true when AniList did it
    suspend fun toggleFavourite(id: Int, manga: Boolean): Boolean {
        headers.remove(id)
        return client.query(ToggleFavouriteQuery, JSONObject().put(if (manga) "mangaId" else "animeId", id), AniListSession.token) != null
    }

    // Reads a date, null when a part is missing
    private fun localDate(json: JSONObject): LocalDate? {
        val year = number(json, "year") ?: return null
        val month = number(json, "month") ?: return null
        val day = number(json, "day") ?: return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    // A date as written in the language of the phone, as much as AniList knows: all of it, or the month and year, or the year
    private fun dateText(json: JSONObject): String? {
        val year = number(json, "year") ?: return null
        val month = number(json, "month")
        val day = number(json, "day")
        val locale = Locale.getDefault()
        return runCatching {
            when {
                month != null && day != null -> LocalDate.of(year, month, day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
                month != null -> YearMonth.of(year, month).format(DateTimeFormatter.ofPattern(MonthYearPattern, locale))
                else -> year.toString()
            }
        }.getOrNull()
    }

    // Reads a JSON array as texts
    private fun strings(list: JSONArray?): List<String> =
        if (list == null) emptyList() else (0 until list.length()).mapNotNull { list.optString(it).takeIf { text -> text.isNotBlank() } }

    // Reads a positive number, null when it is missing
    private fun number(json: JSONObject, key: String): Int? = if (json.isNull(key)) null else json.optInt(key).takeIf { it > 0 }

    // A null of the server comes as the text "null" with the plain getters, and a field not asked for is absent
    private fun text(json: JSONObject, key: String): String? = if (json.isNull(key)) null else json.getString(key).takeIf { it.isNotBlank() }

    // Constants of the repository
    internal companion object {
        // The pages seen a moment ago, kept so a title that is opened again soon does not ask AniList again, and for how long
        const val ReopenMillis = 3L * 60_000L
        const val ReopenMaxEntries = 30
        val headers = TimedCache<TitleUi>(ReopenMillis, ReopenMaxEntries)
        val communities = TimedCache<TitleCommunity>(ReopenMillis, ReopenMaxEntries)

        // The types, formats, ties and rankings the repository tells apart
        const val MangaType = "MANGA"
        const val MovieFormat = "MOVIE"
        const val PrequelRelation = "PREQUEL"
        const val PopularRanking = "POPULAR"

        // How many places the highlights show, how many titles of a series are looked for at most and how many go in each question
        const val MaxRankings = 8
        const val MaxSeries = 40
        const val SeriesBatch = 50

        // The site of the watch order, asked by the MyAnimeList id, what it needs and what a row begins with, kept six hours
        const val ChiakiOrderUrl = "https://chiaki.site/?/tools/watch_order/id/"
        val ChiakiHeaders = mapOf(
            "Referer" to "https://chiaki.site/?/tools/watch_order",
            "X-Requested-With" to "XMLHttpRequest",
            "Accept" to "text/html"
        )
        val ChiakiRow = Regex("<tr[^>]*\\sdata-id=\"(\\d+)\"")

        // Where the order is kept and for how long, the query of the cards, the most hops and the type of an anime
        const val OrderSpace = "title-order1"
        const val MalCardsQuery = "query (\$ids: [Int]) { Page(perPage: 50) { media(idMal_in: \$ids, type: ANIME) { idMal ${AniShelvesParser.CardFields} } } }"
        const val MaxHops = 6
        const val AnimeType = "ANIME"

        // Where what AniList says of a title and its series is kept on the phone, for half an hour
        const val ExtrasSpace = "title-extras13"
        const val SeriesSpace = "title-series3"

        // What a title of a series keeps in place of the series, the id of the title that has it
        const val SeriesPointer = "@"

        // Where the copies of the top and of the community are kept
        const val HeaderSpace = "title-header1"
        const val CommunitySpace = "title-community1"
        const val CommunityMediaSpace = "title-community-media1"

        // The ties that make the order of a series: before, after, apart from the story and from it
        val SeriesTies = setOf("PREQUEL", "SEQUEL", "SIDE_STORY", "SPIN_OFF", "PARENT")

        // The kind of link of a streaming site and the pattern of a month and a year
        const val StreamingLink = "STREAMING"
        const val MonthYearPattern = "MMMM yyyy"

        // The place of a character and of a person of the staff on the site of AniList, and the most episodes a list shows
        const val CastCharactersQuery = "query (\$id: Int, \$page: Int) { Media(id: \$id) { countryOfOrigin characters(sort: [ROLE, RELEVANCE, FAVOURITES_DESC], page: \$page, perPage: 25) { " +
            "pageInfo { hasNextPage } edges { role node { id name { userPreferred } image { large } description(asHtml: false) } " +
            "voiceActors(sort: [RELEVANCE, ID]) { name { userPreferred } languageV2 } } } } }"

        // The query of the characters and staff of a title
        const val CastStaffQuery = "query (\$id: Int, \$page: Int) { Media(id: \$id) { staff(sort: RELEVANCE, page: \$page, perPage: 25) { " +
            "pageInfo { hasNextPage } edges { role node { id name { userPreferred } image { large } description(asHtml: false) } } } } }"

        // The parts of the staff that are shown in the data, and how many of the people
        val CreatorRole = Regex("(?i)original creator|^story|^art|story & art|^director|chief director|series composition|character design|^music|original character")

        // How many creators, the names of the pages of people, and the most episodes
        const val MaxCreators = 8
        const val CharacterPage = "character"
        const val StaffPage = "staff"
        const val MaxEpisodes = 2000

        // How many chapters a manga with no known end shows past the progress, and the most a list holds
        private const val ChaptersAhead = 25
        private const val MaxChapters = 5000

        // The length of a day written as year, month and day, which sorts as the days do
        const val IsoDateLength = 10

        // How many reviews the community shows
        const val MaxReviews = 5
        const val MaxGenres = 3
        const val FadeToPage = 0.7f

        // AniList scores go from 0 to 100, the page shows them from 0 to 10
        const val ScoreScale = 10f

        // The score of AniList, from 0 to 100, asked whatever the user sees, and shown from 0 to 10
        const val ScoreTenScale = 10f
        const val EntryFields = "id status progress progressVolumes score userScore: score(format: POINT_100) repeat notes private hiddenFromStatusLists customLists advancedScores " +
            "startedAt { year month day } completedAt { year month day }"

        // What the top of the page and the strip under the synopsis need of a title, with a filter that only makes each question new
        const val HeaderQuery = "query (\$id: Int, \$fresh: Int) { Media(id: \$id, popularity_greater: \$fresh) { id idMal type status isAdult isFavourite format " +
            "title { romaji english native } description(asHtml: false) startDate { year month day } genres averageScore meanScore " +
            "episodes chapters volumes duration season seasonYear studios { edges { isMain node { name isAnimationStudio } } } " +
            "coverImage { extraLarge color } bannerImage siteUrl " +
            "nextAiringEpisode { airingAt episode } mediaListEntry { $EntryFields } relations { edges { relationType } } } " +
            "friends: Page(perPage: 15) { mediaList(mediaId: \$id, isFollowing: true, sort: UPDATED_TIME_DESC) { " +
            "status progress score(format: POINT_10_DECIMAL) user { name avatar { large } } } } }"

        // Everything after the top in one question and one name, as AniList charges the limit by name: details, recommendations, cast
        const val ExtrasQuery = "query (\$id: Int) { " +
            "details: Media(id: \$id) { idMal isAdult type format status title { romaji english native } synonyms episodes chapters volumes duration " +
            "season seasonYear startDate { year month day } endDate { year month day } source countryOfOrigin " +
            "studios { edges { isMain node { id name isAnimationStudio } } } popularity favourites " +
            "averageScore meanScore hashtag genres airingSchedule(notYetAired: true, perPage: 12) { nodes { episode airingAt } } rankings { rank type allTime year season } tags { name description rank isMediaSpoiler isGeneralSpoiler isAdult } " +
            "trailer { id site thumbnail } externalLinks { site url type language isDisabled } " +
            "relations { edges { relationType(version: 2) node { ${AniShelvesParser.CardFields} } } } " +
            "recommendations(sort: RATING_DESC, perPage: 20) { nodes { rating mediaRecommendation { ${AniShelvesParser.CardFields} } } } " +
            "characters(sort: [ROLE, RELEVANCE, FAVOURITES_DESC], perPage: 20) { pageInfo { hasNextPage } edges { role node { id name { userPreferred } image { large } } " +
            "voiceActors(sort: [RELEVANCE, ID]) { name { userPreferred } languageV2 } } } " +
            "staff(sort: RELEVANCE, perPage: 20) { pageInfo { hasNextPage } edges { role node { id name { userPreferred } image { large } } } } } }"

        // The titles of a series, each with when it started and what it is tied to, asked many at once
        const val WatchOrderQuery = "query (\$ids: [Int], \$type: MediaType) { Page(perPage: 50) { " +
            "media(id_in: \$ids, type: \$type) { ${AniShelvesParser.CardFields} startDate { year month day } " +
            "relations { edges { relationType(version: 2) node { id type } } } } } }"

        // How many days of activity the community shows
        const val TrendDays = 30

        // What is asked of every thread
        const val ThreadFields = "id title replyCount likeCount isLiked createdAt user { name avatar { large } }"

        // What people are doing around a title, the threads and the activity, which is asked on every pull
        private const val CommunityLiveFields = "threads: Page(perPage: 5) { threads(mediaCategoryId: \$id, sort: REPLIED_AT_DESC) { $ThreadFields } } " +
            "activity: Page(perPage: 10) { activities(mediaId: \$id, type: MEDIA_LIST, sort: ID_DESC) { ... on ListActivity { id status progress createdAt user { name avatar { large } } } } }"
        const val CommunityLiveQuery = "query (\$id: Int) { $CommunityLiveFields }"

        // The whole community, with how the scores and the lists are spread and the reviews
        const val CommunityQuery = "query (\$id: Int, \$fresh: Int) { " +
            "Media(id: \$id, popularity_greater: \$fresh) { popularity favourites stats { scoreDistribution { score amount } statusDistribution { status amount } } " +
            "trends(sort: ID_DESC, perPage: $TrendDays) { nodes { date trending } } " +
            "reviews(perPage: 5, sort: RATING_DESC) { nodes { id summary score rating ratingAmount createdAt user { name avatar { large } } } } } " +
            "$CommunityLiveFields }"

        // What is asked of a thread, a page of them, one with its text, and a page of its comments
        const val ThreadsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: 20) { pageInfo { hasNextPage } " +
            "threads(mediaCategoryId: \$id, sort: REPLIED_AT_DESC) { $ThreadFields } } }"

        // A page of the threads a person started
        const val UserThreadsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: 20) { pageInfo { hasNextPage } " +
            "threads(userId: \$id, sort: ID_DESC) { $ThreadFields } } }"

        // The fields of a thread and the queries that follow it and save a comment
        const val ThreadBodyFields = "$ThreadFields body(asHtml: false) isSubscribed isLocked categories { name } mediaCategories { id title { userPreferred } }"
        const val SubscribeThreadQuery = "mutation (\$id: Int, \$subscribe: Boolean) { ToggleThreadSubscription(threadId: \$id, subscribe: \$subscribe) { id isSubscribed } }"
        const val SaveThreadCommentQuery = "mutation (\$id: Int, \$parent: Int, \$text: String) { SaveThreadComment(threadId: \$id, parentCommentId: \$parent, comment: \$text) { " +
            "id comment(asHtml: false) likeCount isLiked createdAt user { name avatar { large } } childComments } }"

        // The most titles linked in one question, the query of them, and the fields and query of the comments of a thread
        const val LinkedMax = 50
        const val LinkedTitlesQuery = "query (\$ids: [Int]) { Page(perPage: $LinkedMax) { media(id_in: \$ids) { id format startDate { year } title { userPreferred } coverImage { large } } } }"
        const val CommentFields = "id comment(asHtml: false) likeCount isLiked createdAt user { name avatar { large } } childComments"
        const val ThreadCommentsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: 25) { pageInfo { hasNextPage } " +
            "threadComments(threadId: \$id) { $CommentFields } } }"

        // A page of the comments a person wrote, with the thread of each
        const val UserCommentsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: 20) { pageInfo { hasNextPage } " +
            "threadComments(userId: \$id, sort: ID_DESC) { $CommentFields threadId thread { id title } } } }"

        // The query of a thread with its first comments
        const val ThreadWithCommentsQuery = "query (\$id: Int) { Thread(id: \$id) { $ThreadBodyFields } " +
            "comments: Page(page: 1, perPage: 25) { pageInfo { hasNextPage } threadComments(threadId: \$id) { $CommentFields } } }"

        // The review of the user of a title and the ways to save it and to delete it
        const val DeleteReviewQuery = "mutation (\$id: Int) { DeleteReview(id: \$id) { deleted } }"
        const val MyReviewQuery = "query (\$media: Int, \$user: Int) { Review(mediaId: \$media, userId: \$user) { id summary body score private } }"
        const val SaveReviewQuery = "mutation (\$id: Int, \$media: Int, \$body: String, \$summary: String, \$score: Int, \$private: Boolean) { " +
            "SaveReview(id: \$id, mediaId: \$media, body: \$body, summary: \$summary, score: \$score, private: \$private) { id } }"

        // A page of the reviews of a title, the most useful first, and one review with its text
        const val ReviewsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: 20) { pageInfo { hasNextPage } " +
            "reviews(mediaId: \$id, sort: RATING_DESC) { id summary score rating ratingAmount createdAt user { name avatar { large } } } } }"

        // The query of a review
        const val ReviewQuery = "query (\$id: Int) { Review(id: \$id) { id body(asHtml: false) summary score rating ratingAmount userRating createdAt user { name avatar { large } } } }"

        // The mutation that votes on a review
        const val RateReviewQuery = "mutation (\$id: Int, \$rating: ReviewRating) { RateReview(reviewId: \$id, rating: \$rating) { rating ratingAmount userRating } }"

        // Puts a title on the list of the user or changes its entry, and takes it off
        const val SaveEntryQuery = "mutation (\$mediaId: Int, \$status: MediaListStatus, \$progress: Int, \$progressVolumes: Int, \$score: Float, " +
            "\$customLists: [String], \$advancedScores: [Float], \$repeat: Int, \$notes: String, \$private: Boolean, \$hidden: Boolean, \$startedAt: FuzzyDateInput, \$completedAt: FuzzyDateInput) { " +
            "SaveMediaListEntry(mediaId: \$mediaId, status: \$status, progress: \$progress, progressVolumes: \$progressVolumes, score: \$score, " +
            "customLists: \$customLists, advancedScores: \$advancedScores, " +
            "repeat: \$repeat, notes: \$notes, private: \$private, hiddenFromStatusLists: \$hidden, startedAt: \$startedAt, completedAt: \$completedAt) { $EntryFields } }"

        // The mutation that removes an entry, the addresses of the search, hashtags and weighted score, and the options query
        const val RemoveEntryQuery = "mutation (\$id: Int) { DeleteMediaListEntry(id: \$id) { deleted } }"
        const val SearchUrl = "https://anilist.co/search"
        const val HashtagUrl = "https://x.com/search?q="
        const val WeightedScoreUrl = "https://anilist.co/forum/thread/89398"
        const val OptionsQuery = "{ Viewer { mediaListOptions { scoreFormat " +
            "animeList { customLists advancedScoring advancedScoringEnabled } mangaList { customLists advancedScoring advancedScoringEnabled } } } }"

        // Where the options of the lists are kept
        const val OptionsSpace = "list-options1"

        // The favourite of a title, which AniList turns on or off, and something of the answer has to be asked for
        const val ToggleFavouriteQuery = "mutation (\$animeId: Int, \$mangaId: Int) { " +
            "ToggleFavourite(animeId: \$animeId, mangaId: \$mangaId) { anime { pageInfo { total } } } }"
    }
}
