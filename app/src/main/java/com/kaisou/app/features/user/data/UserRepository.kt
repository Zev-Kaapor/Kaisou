package com.kaisou.app.features.user.data

// Android framework
import android.content.Context
// JSON parsing
import org.json.JSONArray
import org.json.JSONObject
// Java time
import java.time.Instant
import java.time.ZoneOffset
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.anilist.AboutSnippet
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.data.ListChanges
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.core.cache.AppStore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.title.data.TitleReview

// Asks AniList for the page of a person and turns the answer into what the screen shows
class UserRepository(context: Context) {
    private val client = AniListClient()
    private val mapper = HomeMapper(context.resources)
    private val genreNames by lazy { context.resources.getStringArray(R.array.genre_keys).zip(context.resources.getStringArray(R.array.genre_names)).toMap() }
    private val tagNames by lazy { context.resources.getStringArray(R.array.tag_keys).zip(context.resources.getStringArray(R.array.tag_names)).toMap() }

    // The page of the person by their name, null when AniList could not be reached or does not know them
    suspend fun user(name: String, copy: Boolean = false): UserUi? {
        if (!copy) pages.get(userKey(name))?.let { return it.value }
        val root = client.copyOrAsk(UserQuery, JSONObject().put("name", name), AniListSession.token, copy) ?: return null
        val json = root.optJSONObject("User") ?: return null
        val id = json.optInt("id").takeIf { it > 0 } ?: return null
        val statistics = json.optJSONObject("statistics")
        val favourites = json.optJSONObject("favourites")
        val built = UserUi(
            id = id,
            name = text(json, "name") ?: name,
            previousNames = objects(json.optJSONArray("previousNames")).mapNotNull { text(it, "name") },
            joinedYear = json.optLong("createdAt").takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).year },
            avatar = json.optJSONObject("avatar")?.let { text(it, "large") },
            banner = text(json, "bannerImage"),
            color = json.optJSONObject("options")?.let { text(it, "profileColor") },
            about = text(json, "about").orEmpty(),
            badge = text(json, "donatorBadge")?.takeIf { json.optInt("donatorTier") > 0 },
            isSelf = AniListSession.viewer?.id == id,
            isFollowing = json.optBoolean("isFollowing"),
            isFollower = json.optBoolean("isFollower"),
            siteUrl = text(json, "siteUrl"),
            anime = totals(statistics?.optJSONObject("anime"), "minutesWatched", MinutesPerDay),
            manga = totals(statistics?.optJSONObject("manga"), "chaptersRead", 1.0),
            activity = days(json.optJSONObject("stats")?.optJSONArray("activityHistory")),
            animeGenres = genres(statistics?.optJSONObject("anime")),
            mangaGenres = genres(statistics?.optJSONObject("manga")),
            favourites = UserFavourites(
                anime = cards(favourites?.optJSONObject("anime")),
                manga = cards(favourites?.optJSONObject("manga")),
                characters = people(favourites?.optJSONObject("characters"), ProfileKind.Character),
                staff = people(favourites?.optJSONObject("staff"), ProfileKind.Staff),
                studios = studios(favourites?.optJSONObject("studios")),
                more = FavouriteKind.entries.filter { favourites?.optJSONObject(it.path)?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true }.toSet()
            )
        )
        if (!copy) pages.put(userKey(name), built)
        return built
    }

    // The statistics of a person, null when AniList could not be reached, a copy young as the lists being the answer
    suspend fun stats(name: String, copy: Boolean = false): UserStats? {
        val variables = JSONObject().put("name", name)
        if (copy) return client.copy(UserStatsParser.Query, variables, AniListSession.token)?.let(UserStatsParser::parse)
        client.copy(UserStatsParser.Query, variables, AniListSession.token, HomeFreshness.returning.value.resumeMillis)?.let { return UserStatsParser.parse(it) }
        return askAllStats(name)?.let(UserStatsParser::parse)
    }

    // Asks for everything in the statistics in one question and keeps it as the answers of each section, so opening one asks nothing
    private suspend fun askAllStats(name: String): JSONObject? {
        val variables = JSONObject().put("name", name)
        val root = client.query(UserStatsParser.AllQuery, variables, AniListSession.token) ?: return null
        withContext(Dispatchers.IO) {
            client.remember(UserStatsParser.Query, variables, AniListSession.token, root)
            for (section in StatSection.entries.filter { it != StatSection.Overview }) {
                for (manga in listOf(false, true)) {
                    if (manga && !section.manga) continue
                    for (sort in StatSort.entries) {
                        val answer = UserStatsParser.sectionAnswer(root, section, manga, sort) ?: continue
                        client.remember(UserStatsParser.query(section, manga, sort), variables, AniListSession.token, answer)
                    }
                }
            }
        }
        return root
    }

    // The entries of one section of the statistics, the genres and tags named in the language of the app
    suspend fun statEntries(name: String, section: StatSection, manga: Boolean, sort: StatSort, copy: Boolean = false): List<StatEntry>? {
        val query = UserStatsParser.query(section, manga, sort)
        val variables = JSONObject().put("name", name)
        val young = HomeFreshness.returning.value.resumeMillis
        val root = when {
            copy -> client.copy(query, variables, AniListSession.token)
            else -> client.copy(query, variables, AniListSession.token, young)
                ?: askAllStats(name)?.let { client.copy(query, variables, AniListSession.token) }
                ?: client.query(query, variables, AniListSession.token, phone = true)
        } ?: return null
        val found = UserStatsParser.entries(root, section, manga) ?: return null
        return when (section) {
            StatSection.Genres -> found.map { it.copy(name = genreNames[it.name] ?: it.name) }
            StatSection.Tags -> found.map { it.copy(name = tagNames[it.name] ?: it.name) }
            else -> found
        }
    }

    // The cards of the titles behind some entries, by their numbers: only the ones that are missing are asked
    suspend fun statTitles(ids: List<Int>): Map<Int, CardUi> {
        val known = withContext(Dispatchers.IO) { ids.mapNotNull { id -> keptCard(id)?.let { id to it } }.toMap() }
        val missing = ids.filter { it !in known }
        if (missing.isEmpty()) return known
        val page = statsAnswer(StatTitlesQuery, JSONObject().put("ids", JSONArray(missing)), false, HomeFreshness.every.value.millis)?.optJSONObject("Page")
        val nodes = objects(page?.optJSONArray("media"))
        val found = nodes.mapNotNull { AniShelvesParser.card(it) }.associate { it.id to mapper.card(it, details = mapper.size(it)) }

        // Each card is kept on the disk by its number, so opening the app again does not ask for it again
        withContext(Dispatchers.IO) { nodes.forEach { node -> AppStore.put(StatCardSpace, node.optInt("id").toString(), node.toString()) } }
        found.forEach { (id, card) -> statCards.put(cardKey(id), card) }
        return known + found
    }

    // The card of a title from memory or from the disk, null when it is not kept or is old
    private fun keptCard(id: Int): CardUi? =
        statCards.get(cardKey(id))?.value ?: AppStore.get(StatCardSpace, id.toString(), HomeFreshness.every.value.millis)
            ?.let { text -> runCatching { AniShelvesParser.card(JSONObject(text)) }.getOrNull() }
            ?.let { mapper.card(it, details = mapper.size(it)) }
            ?.also { statCards.put(cardKey(id), it) }

    // The characters behind some voice actors, by their numbers, asking only for the ones that are missing
    suspend fun statCharacters(ids: List<Int>): Map<Int, TitlePerson> {
        val known = withContext(Dispatchers.IO) { ids.mapNotNull { id -> keptFace(id)?.let { id to it } }.toMap() }
        val missing = ids.filter { it !in known }
        if (missing.isEmpty()) return known
        val page = statsAnswer(StatCharactersQuery, JSONObject().put("ids", JSONArray(missing)), false, HomeFreshness.every.value.millis)?.optJSONObject("Page")
        val nodes = objects(page?.optJSONArray("characters"))
        val found = people(JSONObject().put("nodes", page?.optJSONArray("characters")), ProfileKind.Character).mapNotNull { person -> person.ref?.let { it.id to person } }.toMap()
        withContext(Dispatchers.IO) { nodes.forEach { node -> AppStore.put(StatFaceSpace, node.optInt("id").toString(), node.toString()) } }
        found.forEach { (id, person) -> statFaces.put(id, person) }
        return known + found
    }

    // The character from memory or from the disk, null when it is not kept or is old
    private fun keptFace(id: Int): TitlePerson? =
        statFaces.get(id)?.value ?: AppStore.get(StatFaceSpace, id.toString(), HomeFreshness.every.value.millis)
            ?.let { text -> runCatching { people(JSONObject().put("nodes", JSONArray().put(JSONObject(text))), ProfileKind.Character).firstOrNull() }.getOrNull() }
            ?.also { statFaces.put(id, it) }

    // The key of a title card, which changes with the list of the user, since the card says their score
    private fun cardKey(id: Int): Int = "$id ${ListChanges.version.value}".hashCode()

    // A page of the reviews a person wrote, the newest first, null when AniList could not be reached
    suspend fun reviews(id: Int, page: Int, copy: Boolean = false): UserReviewsPage? {
        val block = client.copyOrAsk(ReviewsQuery, JSONObject().put("id", id).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        val found = objects(block.optJSONArray("reviews")).mapNotNull { review ->
            val media = review.optJSONObject("media")?.let { AniShelvesParser.card(it) } ?: return@mapNotNull null
            val author = review.optJSONObject("user")
            UserReview(
                review = TitleReview(
                    id = review.getInt("id"),
                    author = author?.let { text(it, "name") }.orEmpty(),
                    avatar = author?.optJSONObject("avatar")?.let { text(it, "large") },
                    score = review.optInt("score").takeIf { it > 0 },
                    summary = text(review, "summary").orEmpty(),
                    helpful = review.optInt("rating"),
                    url = "https://anilist.co/review/${review.getInt("id")}",
                    votes = review.optInt("ratingAmount"),
                    createdAt = review.optLong("createdAt")
                ),
                card = mapper.card(media, details = mapper.size(media))
            )
        }
        return UserReviewsPage(found, block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // Sends a message to the page of a person, true when AniList took it
    suspend fun sendMessage(id: Int, text: String, isPrivate: Boolean = false): Boolean = client.sendMessage(id, text, AniListSession.token, isPrivate)

    // A page of the messages a person sent to others, the newest first, null when AniList could not be reached
    suspend fun messages(id: Int, page: Int, copy: Boolean = false): UserMessagesPage? {
        val block = client.copyOrAsk(MessagesQuery, JSONObject().put("id", id).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        val found = objects(block.optJSONArray("activities")).mapNotNull { message ->
            val recipient = message.optJSONObject("recipient")?.let { text(it, "name") } ?: return@mapNotNull null
            UserMessage(
                id = message.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null,
                recipient = recipient,
                avatar = message.optJSONObject("recipient")?.optJSONObject("avatar")?.let { text(it, "large") },
                text = text(message, "message").orEmpty(),
                createdAt = message.optLong("createdAt"),
                likeCount = message.optInt("likeCount"),
                replyCount = message.optInt("replyCount"),
                isLiked = message.optBoolean("isLiked"),
                isSubscribed = message.optBoolean("isSubscribed")
            )
        }
        return UserMessagesPage(found, block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // The copy on the phone of an answer of the statistics when asked for it, else a young one or what AniList says now
    private suspend fun statsAnswer(query: String, variables: JSONObject, copy: Boolean, young: Long): JSONObject? =
        if (copy) {
            client.copy(query, variables, AniListSession.token)
        } else {
            client.copy(query, variables, AniListSession.token, young) ?: client.query(query, variables, AniListSession.token, phone = true)
        }

    // The key of a page or of its tail, which changes with the list of the user, as the totals on their own page do
    private fun pageKey(text: String): Int = "${text.lowercase()} ${ListChanges.version.value}".hashCode()

    // The key of the page of a person, which also changes with the favourites of the user, shown on the page
    private fun userKey(name: String): Int = "${pageKey(name)} ${FavouriteChanges.version.value}".hashCode()

    // The last things the person did, newest first, titles moved and texts cut to their beginning, kept as long as the page
    suspend fun tail(id: Int): UserTail {
        tails.get(pageKey("tail $id"))?.let { return it.value }
        val variables = tailVariables(id)

        // How many follow changes slowly, so while the numbers are young only what the person did is asked
        val counts = withContext(Dispatchers.IO) { AppStore.get(CountsSpace, id.toString(), HomeFreshness.every.value.millis) }?.let(::JSONObject)
        val root = client.query(if (counts == null) TailQuery else TailLiveQuery, variables, AniListSession.token)
        if (root != null) {
            withContext(Dispatchers.IO) {
                if (counts == null) {
                    AppStore.put(CountsSpace, id.toString(), JSONObject().put(Followers, root.opt(Followers)).put(Following, root.opt(Following)).toString())
                } else {
                    root.put(Followers, counts.opt(Followers)).put(Following, counts.opt(Following))
                }
                client.remember(TailQuery, variables, AniListSession.token, root)
            }
        }
        val found = tailOf(root)
        if (root != null) tails.put(pageKey("tail $id"), found)
        return found
    }

    // Forgets what was kept of what a person did, so the next ask of it goes to AniList
    fun forgetRecent(id: Int) {
        tails.remove(pageKey("tail $id"))
    }

    // The copy on the phone of what comes after the page of a person, null when there is none
    suspend fun keptTail(id: Int): UserTail? = client.copy(TailQuery, tailVariables(id), AniListSession.token)?.let(::tailOf)

    // What the question of what comes after the page needs
    private fun tailVariables(id: Int): JSONObject = JSONObject().put("id", id).put("size", RecentShown)

    // Reads what comes after the page of a person
    private fun tailOf(root: JSONObject?): UserTail =
        UserTail(root?.optJSONObject("activity")?.let { activities(it) }.orEmpty(), total(root?.optJSONObject(Followers)), total(root?.optJSONObject(Following)))

    // Reads the total of a block from its page info
    private fun total(block: JSONObject?): Int = block?.optJSONObject("pageInfo")?.optInt("total") ?: 0

    // A page of what the person did, the newest first, null when AniList could not be reached
    suspend fun activityPage(id: Int, page: Int, size: Int = PageSize, copy: Boolean = false): UserActivityPage? {
        val root = client.copyOrAsk(RecentQuery, JSONObject().put("id", id).put("page", page).put("size", size), AniListSession.token, copy) ?: return null
        val block = root.optJSONObject("Page") ?: return null
        return UserActivityPage(activities(block), block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // One activity by its number, with what it says, null when AniList could not be reached or does not have it
    suspend fun activity(id: Int, copy: Boolean = false): UserActivity? {
        val root = client.copyOrAsk(ActivityQuery, JSONObject().put("id", id), AniListSession.token, copy) ?: return null
        val found = root.optJSONObject("Activity") ?: return null
        return activities(JSONObject().put("activities", JSONArray().put(found))).firstOrNull()
    }

    // The things the person did that a page of AniList has, said in the language of the app
    private fun activities(block: JSONObject): List<UserActivity> =
        AniShelvesParser.activities(block.optJSONArray("activities"), withMessages = true).mapNotNull { activity ->
            val card = activity.card
            val line = if (card != null) mapper.line(activity) else AboutSnippet.of(activity.text?.let { Media.replace(it, " ") })
            UserActivity(
                activity.id,
                line ?: return@mapNotNull null,
                card?.let { mapper.card(it, details = mapper.size(it)) },
                activity.createdAt,
                activity.likeCount,
                activity.replyCount,
                activity.isLiked,
                activity.isSubscribed,
                from = activity.userName.takeIf { activity.isMessage },
                fromAvatar = activity.avatar.takeIf { activity.isMessage },
                full = activity.text.orEmpty(),
                authorId = activity.userId
            )
        }

    // A page of the favourites of one kind, 25 at a time, null when AniList could not be reached
    suspend fun favourites(name: String, kind: FavouriteKind, page: Int, copy: Boolean = false): FavouritesPage? {
        val root = client.copyOrAsk(favouritesQuery(kind), JSONObject().put("name", name).put("page", page), AniListSession.token, copy) ?: return null
        val block = root.optJSONObject("User")?.optJSONObject("favourites")?.optJSONObject(kind.path) ?: return null
        return FavouritesPage(
            cards = if (kind == FavouriteKind.Anime || kind == FavouriteKind.Manga) cards(block) else emptyList(),
            people = when (kind) {
                FavouriteKind.Characters -> people(block, ProfileKind.Character)
                FavouriteKind.Staff -> people(block, ProfileKind.Staff)
                else -> emptyList()
            },
            studios = if (kind == FavouriteKind.Studios) studios(block) else emptyList(),
            hasMore = block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
        )
    }

    // The question for a page of the favourites of one kind, with the fields the kind needs
    private fun favouritesQuery(kind: FavouriteKind): String {
        val fields = when (kind) {
            FavouriteKind.Anime, FavouriteKind.Manga -> UserCardFields
            FavouriteKind.Characters, FavouriteKind.Staff -> PersonFields
            FavouriteKind.Studios -> "id name"
        }
        return "query (\$name: String, \$page: Int) { User(name: \$name) { favourites { ${kind.path}(page: \$page, perPage: $PageSize) { pageInfo { hasNextPage } nodes { $fields } } } } }"
    }

    // Sends the favourites of one kind as the user left them in one question: each one taken out, then the order of the ones that stay
    suspend fun saveFavourites(kind: FavouriteKind, removed: List<Int>, order: List<Int>?): Boolean {
        val single = when (kind) {
            FavouriteKind.Anime -> "anime"
            FavouriteKind.Manga -> "manga"
            FavouriteKind.Characters -> "character"
            FavouriteKind.Staff -> "staff"
            FavouriteKind.Studios -> "studio"
        }
        val selection = "{ anime { pageInfo { total } } }"
        val taken = removed.mapIndexed { index, id -> "r$index: ToggleFavourite(${single}Id: $id) $selection" }
        val ordered = order?.let { ids -> listOf("order: UpdateFavouriteOrder(${single}Ids: $ids, ${single}Order: ${ids.indices.map { it + 1 }}) $selection") }.orEmpty()
        return client.query("mutation { ${(taken + ordered).joinToString(" ")} }", JSONObject(), AniListSession.token) != null
    }

    // Forgets what was kept of the page of a person and of the favourites of one kind, so the next ask of them goes to AniList
    suspend fun forgetFavourites(name: String, kind: FavouriteKind) {
        pages.remove(userKey(name))
        client.forgetCopy(UserQuery, JSONObject().put("name", name), AniListSession.token)
        var page = 1
        while (client.forgetCopy(favouritesQuery(kind), JSONObject().put("name", name).put("page", page), AniListSession.token)) page++
    }

    // A page of the people a person follows or is followed by, in the order of their names, null when AniList could not be reached
    suspend fun people(id: Int, kind: PeopleKind, page: Int, copy: Boolean = false): PeoplePage? {
        val query = "query (\$id: Int!, \$page: Int) { Page(page: \$page, perPage: $PeopleSize) { pageInfo { hasNextPage } " +
            "${kind.path}(userId: \$id, sort: USERNAME) { id name avatar { large } isFollowing isFollower } } }"
        val block = client.copyOrAsk(query, JSONObject().put("id", id).put("page", page), AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        val list = block.optJSONArray(kind.path) ?: return null
        val people = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.map { person ->
            UserPerson(
                id = person.optInt("id"),
                name = person.optString("name"),
                avatar = person.optJSONObject("avatar")?.let { avatar -> if (avatar.isNull("large")) null else avatar.optString("large") },
                followsYou = person.optBoolean("isFollower"),
                followed = person.optBoolean("isFollowing")
            )
        }
        return PeoplePage(people, block.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // Follows the person or stops following them, and says what it is now, null when AniList did not take it
    suspend fun toggleFollow(name: String, id: Int): Boolean? {
        val root = client.query(FollowQuery, JSONObject().put("id", id), AniListSession.token) ?: return null

        // What was kept of the page no longer says whether the user follows them, nor how many follow them
        pages.remove(userKey(name))
        tails.remove(pageKey("tail $id"))
        withContext(Dispatchers.IO) { AppStore.remove(CountsSpace, id.toString()) }
        return root.optJSONObject("ToggleFollow")?.optBoolean("isFollowing")
    }

    // The totals of a kind: the amount is the field that says how much of it was done, divided by the unit the page shows it in
    private fun totals(json: JSONObject?, amountKey: String, unit: Double) =
        UserTotals(json?.optInt("count") ?: 0, (json?.optDouble(amountKey, 0.0) ?: 0.0) / unit, json?.optDouble("meanScore", 0.0) ?: 0.0)

    // The genres in the language of the app, the name AniList gives when the app has no other for it
    private fun genres(json: JSONObject?): List<UserGenre> =
        objects(json?.optJSONArray("genres")).mapNotNull { genre -> text(genre, "genre")?.let { UserGenre(genreNames[it] ?: it, genre.optInt("count")) } }

    // Reads the studios of a favourites block
    private fun studios(block: JSONObject?): List<UserStudio> =
        nodes(block).mapNotNull { studio ->
            val studioId = studio.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            UserStudio(text(studio, "name") ?: return@mapNotNull null, ProfileRef(ProfileKind.Studio, studioId))
        }

    // The days of the year the person was active, the date comes in seconds
    private fun days(list: JSONArray?): List<ActivityDay> =
        objects(list).map { day ->
            ActivityDay(Instant.ofEpochSecond(day.optLong("date")).atZone(ZoneOffset.UTC).toLocalDate(), day.optInt("amount"), day.optInt("level"))
        }

    // The titles of a kind of favourite, each once, with the kind of title and its year in the line under it
    private fun cards(block: JSONObject?): List<CardUi> =
        nodes(block).mapNotNull { AniShelvesParser.card(it) }.distinctBy { it.id }.map { card -> mapper.card(card, details = mapper.size(card)) }

    // Reads the people of a favourites block
    private fun people(block: JSONObject?, kind: ProfileKind): List<TitlePerson> =
        nodes(block).mapNotNull { person ->
            val id = person.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val name = person.optJSONObject("name")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            TitlePerson(name, person.optJSONObject("image")?.let { text(it, "large") }, null, null, "https://anilist.co/${kind.path}/$id", ProfileRef(kind, id))
        }

    // Reads the nodes of a block
    private fun nodes(block: JSONObject?): List<JSONObject> = objects(block?.optJSONArray("nodes"))

    // Reads a JSON array as objects
    private fun objects(list: JSONArray?): List<JSONObject> = if (list == null) emptyList() else (0 until list.length()).map { list.getJSONObject(it) }

    // Reads a text, null when it is missing or empty
    private fun text(json: JSONObject, key: String): String? = if (json.isNull(key)) null else json.optString(key).takeIf { it.isNotBlank() && it != "null" }

    // Constants of the repository
    private companion object {
        // The minutes of a day, which is what the days watched are counted from
        const val MinutesPerDay = 1_440.0

        // The pages that were opened, kept for five minutes, so going to a title or to a person and back does not ask again
        private const val PagesMillis = 5L * 60L * 1000L
        private const val MaxPages = 20

        // How many people of a list come at a time, the most AniList gives
        private const val PeopleSize = 50
        private val pages = TimedCache<UserUi>(PagesMillis, MaxPages)
        private val tails = TimedCache<UserTail>(PagesMillis, MaxPages)

        // The cards of titles and characters behind the statistics, by their numbers, so each is asked once and not in every section
        private val statCards = TimedCache<CardUi>(StatCardsMillis, MaxStatCards)
        private val statFaces = TimedCache<TitlePerson>(StatCardsMillis, MaxStatCards)
        private const val StatCardsMillis = 30L * 60L * 1000L
        private const val MaxStatCards = 800

        // Where the same cards are kept on the disk, by their numbers
        private const val StatCardSpace = "statcards1"
        private const val StatFaceSpace = "statfaces1"

        // How many of each kind of favourite come with the page, the rest is in the page of its kind, and how many genres
        const val FavouritesShown = 10
        const val GenresShown = 8

        // How many of the last things the person did come, and the pictures and videos of a text, which are left out of its beginning
        const val RecentShown = 6
        val Media = Regex("(?:img|webm|youtube)\\d*%?\\([^)]*\\)|!\\[[^\\]]*]\\([^)]*\\)", RegexOption.IGNORE_CASE)

        // How many items a page has
        const val PageSize = 25

        // A title needs less here than on the shelves: the cover that is not the biggest, which arrives sooner, and no wide picture
        val UserCardFields = AniShelvesParser.CardFields.replace("bannerImage ", "").replace("coverImage { extraLarge large }", "coverImage { large }")

        // The fields of a person and the query of what they did lately
        const val PersonFields = "id name { userPreferred } image { large }"
        // What an activity of a list, of a text or of a message says, as the pages that ask for activities read it
        const val ActivityFragments = "... on ListActivity { id createdAt likeCount replyCount isLiked isSubscribed status progress user { id name } media { ${AniShelvesParser.CardFields} } } " +
            "... on TextActivity { id createdAt likeCount replyCount isLiked isSubscribed text(asHtml: false) user { id name } } " +
            "... on MessageActivity { id createdAt likeCount replyCount isLiked isSubscribed text: message(asHtml: false) user: messenger { id name avatar { large } } }"
        const val RecentQuery = "query (\$id: Int, \$page: Int, \$size: Int) { Page(page: \$page, perPage: \$size) { pageInfo { hasNextPage } activities(userId: \$id, sort: ID_DESC) { __typename " +
            "$ActivityFragments } } }"
        const val ActivityQuery = "query (\$id: Int) { Activity(id: \$id) { __typename $ActivityFragments } }"

        // The titles and the characters behind the entries of the statistics, asked by their numbers
        val StatTitlesQuery = "query (\$ids: [Int]) { Page(perPage: 50) { media(id_in: \$ids) { $UserCardFields } } }"
        const val StatCharactersQuery = "query (\$ids: [Int]) { Page(perPage: 50) { characters(id_in: \$ids) { $PersonFields } } }"

        // How many reviews of a person come at a time, and the query of a page of them with the title each is about
        const val ReviewsPerPage = 15
        val ReviewsQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: $ReviewsPerPage) { pageInfo { hasNextPage } " +
            "reviews(userId: \$id, sort: CREATED_AT_DESC) { id summary score rating ratingAmount createdAt user { name avatar { large } } media { $UserCardFields } } } }"

        // The messages a person sent, as the Social tab of the site asks them, each with who got it
        val MessagesQuery = "query (\$id: Int, \$page: Int) { Page(page: \$page, perPage: $ReviewsPerPage) { pageInfo { hasNextPage } " +
            "activities(messengerId: \$id, type: MESSAGE, sort: ID_DESC) { ... on MessageActivity { id message(asHtml: false) likeCount replyCount isLiked isSubscribed createdAt " +
            "recipient { name avatar { large } } } } } }"

        // Where the numbers of who follows and is followed are kept, and the names AniList answers them by
        const val CountsSpace = "follow-counts1"
        const val Followers = "followers"
        const val Following = "following"

        // What comes after the page: the last things they did, and how many follow them and are followed, from the totals
        private val TailFields = "activity: Page(page: 1, perPage: \$size) { activities(userId: \$id, sort: ID_DESC) { __typename " +
            "$ActivityFragments } }"
        val TailLiveQuery = "query (\$id: Int!, \$size: Int) { $TailFields }"
        val TailQuery = "query (\$id: Int!, \$size: Int) { $TailFields " +
            "$Followers: Page(perPage: 1) { pageInfo { total } followers(userId: \$id) { id } } " +
            "$Following: Page(perPage: 1) { pageInfo { total } following(userId: \$id) { id } } }"
        val UserQuery = "query (\$name: String) { User(name: \$name) { id name createdAt previousNames { name } about(asHtml: false) bannerImage avatar { large } " +
            "donatorTier donatorBadge isFollowing isFollower siteUrl options { profileColor } stats { activityHistory { date amount level } } " +
            "statistics { anime { count minutesWatched meanScore genres(limit: $GenresShown, sort: COUNT_DESC) { genre count } } " +
            "manga { count chaptersRead meanScore genres(limit: $GenresShown, sort: COUNT_DESC) { genre count } } } " +
            "favourites { anime(perPage: $FavouritesShown) { pageInfo { hasNextPage } nodes { $UserCardFields } } " +
            "manga(perPage: $FavouritesShown) { pageInfo { hasNextPage } nodes { $UserCardFields } } " +
            "characters(perPage: $FavouritesShown) { pageInfo { hasNextPage } nodes { $PersonFields } } " +
            "staff(perPage: $FavouritesShown) { pageInfo { hasNextPage } nodes { $PersonFields } } " +
            "studios(perPage: $FavouritesShown) { pageInfo { hasNextPage } nodes { id name } } } } }"

        // The mutation that follows or unfollows a person
        const val FollowQuery = "mutation (\$id: Int) { ToggleFollow(userId: \$id) { id isFollowing } }"
    }
}
