package com.kaisou.app.core.anilist

// Android logging
import android.util.Log
// Coroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
// JSON parsing
import org.json.JSONArray
import org.json.JSONObject
// Java networking and time
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.core.net.Gates
import com.kaisou.app.core.net.TooManyRequests
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

// The user that is signed in
data class AniViewer(
    val id: Int,
    val name: String,
    val avatar: String?,
    // What the account has watched and read so far
    val episodesWatched: Int,
    val chaptersRead: Int,
    // Notifications the user has not seen yet, only known after AniList answered
    val unreadNotifications: Int = 0
)

// A title as AniList describes it, the fields that were not asked for come empty
data class AniMedia(
    val id: Int,
    // The English name is the one people know, the romaji is the fallback
    val title: String,
    // Every name the title goes by, the English one first, to look it up on other sites
    val names: List<String>,
    val format: String?,
    val genres: List<String>,
    val year: Int?,
    // The whole day the title started, null when AniList does not know it all
    val startDate: LocalDate?,
    val description: String?,
    // Moment the next episode airs, null when the title is not airing
    val nextAiringAt: Long?,
    // Where the title is on the list of the user, null when it is not on it
    val listStatus: String?,
    val listProgress: Int?,
    // Main color of the cover, like #e4a15d
    val color: String?,
    val cover: String?,
    // The id of the title on MyAnimeList, and whether it is for adults
    val malId: Int?,
    val adult: Boolean,
    // Whether another title comes before this one in the series, which means it is not the first season
    val hasPrequel: Boolean,
    // The other names it may be found by on the other sites, tried only when its own names find nothing
    val aliases: List<String> = emptyList()
)

// What came of asking AniList who the token belongs to: the user, the token being refused, or no answer at all
sealed interface ViewerResult {
    // A viewer that was found
    data class Found(val viewer: AniViewer) : ViewerResult

    // The token was refused
    data object Rejected : ViewerResult

    // AniList could not be reached
    data object Unreachable : ViewerResult
}

// Talks to the GraphQL API of AniList
class AniListClient {

    // The user the token belongs to
    suspend fun viewer(token: String): ViewerResult = withContext(Dispatchers.IO) {
        try {
            Gates.AniList.runWaiting(essential = true) { viewerOnce(token) }
        } catch (_: Exception) {
            ViewerResult.Unreachable
        }
    }

    // Asks AniList once who the token belongs to
    private fun viewerOnce(token: String): ViewerResult {
        val connection = URL(ApiUrl).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TimeoutMillis
            connection.readTimeout = TimeoutMillis
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(JSONObject().put("query", ViewerQuery).toString().toByteArray()) }
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body).optJSONObject("data")?.optJSONObject("Viewer")
                    if (json == null) ViewerResult.Rejected else ViewerResult.Found(parseViewer(json))
                }

                // AniList answers a token that is not valid with a bad request
                HttpURLConnection.HTTP_BAD_REQUEST, HttpURLConnection.HTTP_UNAUTHORIZED -> ViewerResult.Rejected
                TooManyRequests.Code -> throw TooManyRequests.of(connection)
                else -> ViewerResult.Unreachable
            }
        } finally {
            connection.disconnect()
        }
    }

    // The titles for the featured ones, with the season before added while the new one has too few out, as happens in its first weeks
    suspend fun heroPool(token: String?, adultOnly: Boolean, maxAgeMillis: Long): List<AniMedia>? = withContext(Dispatchers.IO) {
        // A season has too few adult titles, so theirs are the ones on the way up of any time
        if (adultOnly) return@withContext pool(AdultPoolName, AdultHeroQuery, JSONObject(), token, maxAgeMillis, adultOnly = true)
        val season = AniSeason.of(LocalDate.now())
        val current = seasonPool(season, token, maxAgeMillis) ?: return@withContext null
        if (current.size >= MinHeroPool) return@withContext current

        // The season before still has its titles on the air, and a failed ask for it leaves the few of the new one
        val before = seasonPool(season.previous(), token, maxAgeMillis).orEmpty()
        (current + before).distinctBy { it.id }
    }

    // The most trending titles of a season, kept for the time given, a season with none yet kept too, null with nothing
    private suspend fun seasonPool(season: AniSeason, token: String?, maxAgeMillis: Long): List<AniMedia>? {
        val variables = JSONObject().put("season", season.name).put("seasonYear", season.year)
        return pool("${season.name} ${season.year}", HeroQuery, variables, token, maxAgeMillis, adultOnly = false)
    }

    // A pool of featured titles by its name, kept and read as the one of a season
    private suspend fun pool(name: String, query: String, variables: JSONObject, token: String?, maxAgeMillis: Long, adultOnly: Boolean): List<AniMedia>? {
        val key = "$name ${if (token != null) "user" else "guest"}"
        AppStore.get(PoolSpace, key, maxAgeMillis)?.let { kept -> parsePool(kept, adultOnly)?.let { return it } }
        val fresh = try {
            post(query, variables, token, patient = AppStore.getAny(PoolSpace, key) == null)?.getJSONObject("Page")?.getJSONArray("media")?.toString()
        } catch (_: Exception) {
            null
        }
        if (fresh != null) {
            AppStore.put(PoolSpace, key, fresh)
            return parsePool(fresh, adultOnly)
        }
        return AppStore.getAny(PoolSpace, key)?.let { parsePool(it, adultOnly) }
    }

    // Reads a kept pool of titles, null when it is broken
    private fun parsePool(text: String, adultOnly: Boolean): List<AniMedia>? =
        try {
            val media = JSONArray(text)
            (0 until media.length())
                .map { media.getJSONObject(it) }
                .filter { it.optBoolean("isAdult") == adultOnly }
                .map(::parseMedia)
        } catch (_: Exception) {
            null
        }

    // The top of the Home, friends and lists in progress, asked again unless a copy is within the age given
    suspend fun topShelves(userId: Int, token: String?, maxAgeMillis: Long = 0L): AniShelves? =
        fetchShelves(TopSpace, userId.toString(), TopQuery, JSONObject().put("userId", userId), token, maxAgeMillis, waitsWithCopy = false)

    // The episodes that aired lately, shown from what was kept while the new ones come
    suspend fun belowShelves(userId: Int, token: String?, maxAgeMillis: Long = 0L): AniShelves? {
        val now = System.currentTimeMillis() / MillisPerSecond
        val variables = JSONObject().put("from", now - NewEpisodesSeconds).put("to", now)
        return fetchShelves(BelowSpace, userId.toString(), BelowQuery, variables, token, maxAgeMillis)
    }

    // The shelves of discovery, the same for everyone, which change slowly and are kept for as long as the user chose
    suspend fun discoverShelves(userId: Int, token: String?, adultOnly: Boolean, maxAgeMillis: Long = 0L): AniShelves? {
        val today = LocalDate.now()
        val season = AniSeason.of(today)
        val next = season.next()
        val variables = JSONObject().put("season", season.name).put("year", season.year).put("nextSeason", next.name).put("nextYear", next.year)
        if (adultOnly) variables.put("since", fuzzyDate(today.minusMonths(RecentMonths))).put("wider", fuzzyDate(today.minusMonths(PopularMonths)))
            .put("aired", fuzzyDate(today.minusDays(AniShelvesParser.AdultAiredDays)))
        val query = if (adultOnly) AdultDiscoverQuery else DiscoverQuery
        return fetchShelves(DiscoverSpace, discoverKey(userId, adultOnly), query, variables, token, maxAgeMillis)
    }

    // The key of the shelves of discovery, which a new season makes another, the adult ones kept apart
    private fun discoverKey(userId: Int, adultOnly: Boolean): String =
        AniSeason.of(LocalDate.now()).let { "$userId ${it.name} ${it.year}" } + if (adultOnly) AdultKey else ""

    // A day as AniList compares dates, the year, the month and the day in one number
    private fun fuzzyDate(day: LocalDate): Int = day.year * YearPlace + day.monthValue * MonthPlace + day.dayOfMonth

    // Asks for shelves and keeps the answer, using one kept within the age given, or when AniList does not answer
    private suspend fun fetchShelves(
        space: String,
        key: String,
        query: String,
        variables: JSONObject,
        token: String?,
        maxAgeMillis: Long = 0L,
        waitsWithCopy: Boolean = true
    ): AniShelves? =
        withContext(Dispatchers.IO) {
            if (maxAgeMillis > 0) AppStore.get(space, key, maxAgeMillis)?.let(::parseShelves)?.let { return@withContext it }
            val fresh = try {
                post(query, variables, token, patient = waitsWithCopy || AppStore.getAny(space, key) == null)?.toString()
            } catch (_: Exception) {
                null
            }
            if (fresh != null) {
                AppStore.put(space, key, fresh)
                return@withContext parseShelves(fresh)
            }
            AppStore.getAny(space, key)?.let(::parseShelves)
        }

    // What was kept of the lower part, however old, so the page can show it at once
    suspend fun keptBelow(userId: Int): AniShelves? = withContext(Dispatchers.IO) { AppStore.getAny(BelowSpace, userId.toString())?.let(::parseShelves) }

    // What was kept of the shelves of discovery, however old
    suspend fun keptDiscover(userId: Int, adultOnly: Boolean): AniShelves? =
        withContext(Dispatchers.IO) { AppStore.getAny(DiscoverSpace, discoverKey(userId, adultOnly))?.let(::parseShelves) }

    // What was kept of the recommendations, however old
    suspend fun keptRecommended(userId: Int, adultOnly: Boolean): AniRecommended? =
        withContext(Dispatchers.IO) { AppStore.getAny(RecommendedSpace, userId.toString())?.let { parseRecommended(it, adultOnly) } }

    // What was kept of the missing sequels, however old
    suspend fun keptSequels(userId: Int, adultOnly: Boolean): List<AniCard>? =
        withContext(Dispatchers.IO) { AppStore.getAny(SequelsSpace, sequelKey(userId, adultOnly))?.let(::parseSequels) }

    // The key of the sequels, the adult ones kept apart
    private fun sequelKey(userId: Int, adultOnly: Boolean): String = userId.toString() + if (adultOnly) AdultKey else ""

    // What is recommended after the list of the user, asked apart because it is heavy, one kept within the age given used as it is
    suspend fun recommended(userId: Int, token: String?, adultOnly: Boolean, maxAgeMillis: Long = 0L): AniRecommended? = withContext(Dispatchers.IO) {
        val key = userId.toString()
        if (maxAgeMillis > 0) AppStore.get(RecommendedSpace, key, maxAgeMillis)?.let { parseRecommended(it, adultOnly) }?.let { return@withContext it }
        val fresh = try {
            post(RecommendedQuery, JSONObject().put("userId", userId), token)?.toString()
        } catch (_: Exception) {
            null
        }
        if (fresh != null) {
            AppStore.put(RecommendedSpace, key, fresh)
            return@withContext parseRecommended(fresh, adultOnly)
        }
        AppStore.getAny(RecommendedSpace, key)?.let { parseRecommended(it, adultOnly) }
    }

    // The sequels of what the user finished and does not have, asked in batches and kept like the shelves
    suspend fun missingSequels(userId: Int, token: String?, adultOnly: Boolean, maxAgeMillis: Long = 0L): List<AniCard>? = withContext(Dispatchers.IO) {
        val key = sequelKey(userId, adultOnly)
        if (maxAgeMillis > 0) AppStore.get(SequelsSpace, key, maxAgeMillis)?.let(::parseSequels)?.let { return@withContext it }
        val fresh = try {
            val ids = sequelIds(key, userId, token, adultOnly)
            if (ids == null) {
                null
            } else {
                val batches = ids.chunked(SequelBatch).take(MaxSequelBatches)
                val media = JSONArray()
                val data = if (batches.isEmpty()) null else post(sequelsQuery(batches, adultOnly), JSONObject(), token)

                // Each batch is a part of the answer, so one that failed is only left out
                data?.keys()?.forEach { alias ->
                    val items = data.optJSONObject(alias)?.optJSONArray("media") ?: return@forEach
                    for (index in 0 until items.length()) media.put(items.getJSONObject(index))
                }
                if (batches.isNotEmpty() && media.length() == 0) null else JSONObject().put("sequels", JSONObject().put("media", media)).toString()
            }
        } catch (_: Exception) {
            null
        }
        if (fresh != null) {
            AppStore.put(SequelsSpace, key, fresh)
            return@withContext parseSequels(fresh)
        }
        AppStore.getAny(SequelsSpace, key)?.let(::parseSequels)
    }

    // The ids of the sequels of what the user finished, kept for hours since they change only on finishing
    private suspend fun sequelIds(key: String, userId: Int, token: String?, adultOnly: Boolean): List<Int>? {
        AppStore.get(SequelIdsSpace, key, SequelIdsMillis)?.let { kept -> parseIds(kept)?.let { return it } }
        val completed = post(CompletedRelationsQuery, JSONObject().put("userId", userId), token) ?: return null
        val ids = AniShelvesParser.sequelIds(completed, adultOnly)
        AppStore.put(SequelIdsSpace, key, JSONArray(ids).toString())
        return ids
    }

    // Reads kept ids
    private fun parseIds(text: String): List<Int>? =
        try {
            JSONArray(text).let { array -> (0 until array.length()).map { array.getInt(it) } }
        } catch (_: Exception) {
            null
        }

    // Reads kept sequels
    private fun parseSequels(text: String): List<AniCard>? =
        try {
            AniShelvesParser.parseSequels(JSONObject(text))
        } catch (_: Exception) {
            null
        }

    // Likes an activity or takes the like back, and says how it stands, null when AniList did not do it
    suspend fun toggleLike(id: Int, reply: Boolean, token: String?): AniLike? = toggleLikeOf(id, if (reply) "ACTIVITY_REPLY" else "ACTIVITY", token)

    // The same for what AniList calls a kind of thing that can be liked, as a thread or a comment of a thread
    suspend fun toggleLikeOf(id: Int, type: String, token: String?): AniLike? = withContext(Dispatchers.IO) {
        try {
            val variables = JSONObject().put("id", id).put("type", type)
            post(ToggleLikeQuery, variables, token)?.optJSONObject("ToggleLikeV2")
                ?.let { AniLike(isLiked = it.optBoolean("isLiked"), likeCount = it.optInt("likeCount")) }
        } catch (_: Exception) {
            null
        }
    }

    // Follows an activity for its new comments or stops following it, null when AniList did not do it
    suspend fun toggleSubscription(activityId: Int, subscribe: Boolean, token: String?): Boolean? = withContext(Dispatchers.IO) {
        try {
            post(SubscribeActivityQuery, JSONObject().put("id", activityId).put("subscribe", subscribe), token)?.optJSONObject("ToggleActivitySubscription")
                ?.optBoolean("isSubscribed")
        } catch (_: Exception) {
            null
        }
    }

    // Deletes an activity of the user from AniList for good, so it is only called after they confirm. True when AniList did it
    suspend fun deleteActivity(activityId: Int, token: String?): Boolean = withContext(Dispatchers.IO) {
        try {
            post(DeleteActivityQuery, JSONObject().put("id", activityId), token)?.optJSONObject("DeleteActivity")?.optBoolean("deleted") == true
        } catch (_: Exception) {
            false
        }
    }

    // Posts a status as the user, only when they press the button, true when AniList took it
    suspend fun postStatus(text: String, token: String?): Boolean = withContext(Dispatchers.IO) {
        try {
            post(SaveStatusQuery, JSONObject().put("text", text), token)?.optJSONObject("SaveTextActivity")?.has("id") == true
        } catch (_: Exception) {
            false
        }
    }

    // Sends a message to the page of another person as the user, only when they press the button, true when AniList took it
    suspend fun sendMessage(recipientId: Int, text: String, token: String?, isPrivate: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        try {
            post(SaveMessageQuery, JSONObject().put("recipient", recipientId).put("text", text).put("private", isPrivate), token)?.optJSONObject("SaveMessageActivity")?.has("id") == true
        } catch (_: Exception) {
            false
        }
    }

    // The comments of an activity, null when AniList did not answer
    suspend fun replies(activityId: Int, token: String?, copy: Boolean = false): List<AniReply>? = withContext(Dispatchers.IO) {
        try {
            val variables = JSONObject().put("id", activityId)
            val answer = if (copy) copy(RepliesQuery, variables, token) else query(RepliesQuery, variables, token, keep = false, phone = true)
            val items = answer?.optJSONObject("Page")?.optJSONArray("activityReplies")
            items?.let { list -> (0 until list.length()).mapNotNull { AniShelvesParser.reply(list.getJSONObject(it)) } }
        } catch (_: Exception) {
            null
        }
    }

    // Deletes a comment of the user for good, so it is only called after they confirm. True when AniList did it
    suspend fun deleteReply(replyId: Int, token: String?): Boolean = withContext(Dispatchers.IO) {
        try {
            post(DeleteReplyQuery, JSONObject().put("id", replyId), token)?.optJSONObject("DeleteActivityReply")?.optBoolean("deleted") == true
        } catch (_: Exception) {
            false
        }
    }

    // Changes the text of a comment of the user, and gives it as AniList kept it. Null when AniList did not take it
    suspend fun editReply(activityId: Int, replyId: Int, text: String, token: String?): AniReply? = withContext(Dispatchers.IO) {
        try {
            val variables = JSONObject().put("id", replyId).put("activity", activityId).put("text", text)
            post(EditReplyQuery, variables, token)?.optJSONObject("SaveActivityReply")?.let(AniShelvesParser::reply)
        } catch (_: Exception) {
            null
        }
    }

    // Writes a comment on an activity as the user, and gives it as AniList kept it. Null when AniList did not take it
    suspend fun reply(activityId: Int, text: String, token: String?): AniReply? = withContext(Dispatchers.IO) {
        try {
            post(SaveReplyQuery, JSONObject().put("id", activityId).put("text", text), token)?.optJSONObject("SaveActivityReply")
                ?.let(AniShelvesParser::reply)
        } catch (_: Exception) {
            null
        }
    }

    // Reads kept recommendations
    private fun parseRecommended(text: String, adultOnly: Boolean): AniRecommended? =
        try {
            AniShelvesParser.parseRecommended(JSONObject(text), adultOnly)
        } catch (_: Exception) {
            null
        }

    // Reads kept shelves
    private fun parseShelves(text: String): AniShelves? =
        try {
            AniShelvesParser.parse(JSONObject(text))
        } catch (_: Exception) {
            null
        }

    // The season before each of the titles in one question, a title with none left out, null when AniList fails
    suspend fun prequels(ids: List<Int>): Map<Int, Int>? {
        val media = query(PrequelQuery, JSONObject().put("ids", JSONArray(ids)), token = null)?.optJSONObject("Page")?.optJSONArray("media") ?: return null
        return (0 until media.length()).map { media.getJSONObject(it) }.mapNotNull { item ->
            val edges = item.optJSONObject("relations")?.optJSONArray("edges") ?: return@mapNotNull null
            (0 until edges.length()).map { edges.getJSONObject(it) }
                .firstOrNull { it.optString("relationType") == "PREQUEL" && it.optJSONObject("node")?.optString("type") == "ANIME" }
                ?.optJSONObject("node")
                ?.optInt("id")
                ?.let { item.getInt("id") to it }
        }.toMap()
    }

    // The copy on the phone of the answer to a question, however old unless an age is given, shown while AniList is asked
    suspend fun copy(query: String, variables: JSONObject, token: String?, maxAgeMillis: Long = Long.MAX_VALUE): JSONObject? = withContext(Dispatchers.IO) {
        AppStore.get(AnswerSpace, answerKey(query, variables, token), maxAgeMillis)?.let { runCatching { JSONObject(it) }.getOrNull() }
    }

    // The copy on the phone of an answer, or the answer of AniList, which is then kept on the phone
    suspend fun copyOrAsk(query: String, variables: JSONObject, token: String?, copy: Boolean): JSONObject? =
        if (copy) copy(query, variables, token) else query(query, variables, token, phone = true)

    // Forgets the copy on the phone of the answer to a question, true when there was one
    suspend fun forgetCopy(query: String, variables: JSONObject, token: String?): Boolean = withContext(Dispatchers.IO) {
        val key = answerKey(query, variables, token)
        (AppStore.getAny(AnswerSpace, key) != null).also { if (it) AppStore.remove(AnswerSpace, key) }
    }

    // A young copy on the phone, else the answer of AniList, the old copy given at once to early and kept for when it is out of reach
    suspend fun kept(query: String, variables: JSONObject, token: String?, maxAgeMillis: Long, fresh: Boolean = false, early: ((JSONObject) -> Unit)? = null): JSONObject? {
        if (!fresh) {
            copy(query, variables, token, maxAgeMillis)?.let { return it }
            if (early != null) copy(query, variables, token)?.let(early)
        }
        return query(query, variables, token, phone = true) ?: copy(query, variables, token)
    }

    // A page of the sequels of what the user finished, a batch of them each, null when AniList could not be reached
    suspend fun sequelsPage(userId: Int, token: String?, adultOnly: Boolean, page: Int): AniCardPage? = withContext(Dispatchers.IO) {
        try {
            val ids = sequelIds(sequelKey(userId, adultOnly), userId, token, adultOnly) ?: return@withContext null
            val batches = ids.chunked(SequelBatch)
            val batch = batches.getOrNull(page - 1) ?: return@withContext AniCardPage(emptyList(), false)
            val data = post(sequelsQuery(listOf(batch), adultOnly), JSONObject(), token) ?: return@withContext null
            val media = JSONArray()
            data.keys().forEach { alias ->
                val items = data.optJSONObject(alias)?.optJSONArray("media") ?: return@forEach
                for (index in 0 until items.length()) media.put(items.getJSONObject(index))
            }
            AniCardPage(AniShelvesParser.sequelCards(JSONObject().put("sequels", JSONObject().put("media", media))), page < batches.size)
        } catch (_: Exception) {
            null
        }
    }

    // Keeps on the phone the answer to a question
    fun remember(query: String, variables: JSONObject, token: String?, data: JSONObject) = AppStore.put(AnswerSpace, answerKey(query, variables, token), data.toString())

    // The name a copy goes by, which changes with who asks
    private fun answerKey(query: String, variables: JSONObject, token: String?): String = "${token.hashCode()}\n$query\n$variables"

    // The smallest question there is, to know whether AniList answers again after it was down
    suspend fun ping(): Boolean = query(PingQuery, JSONObject(), token = null, keep = false) != null

    // Any question to AniList, answered again from memory for a moment unless the screen says not to keep it
    suspend fun query(query: String, variables: JSONObject, token: String?, keep: Boolean = true, patient: Boolean = true, phone: Boolean = false): JSONObject? = withContext(Dispatchers.IO) {
        val key = if (keep && !isChange(query)) "${token.hashCode()}\n$query\n$variables" else null
        key?.let { asked -> answers.get(asked.hashCode())?.value?.takeIf { it.first == asked }?.let { return@withContext it.second } }
        if (key == null) return@withContext ask(query, variables, token, patient, phone, null)

        // The same question asked while it is already on its way is not sent again, all who asked get the one answer
        val flight = synchronized(flights) {
            flights[key] ?: flightScope.async(start = CoroutineStart.LAZY) { ask(query, variables, token, patient, phone, key) }.also { job ->
                flights[key] = job
                job.invokeOnCompletion { synchronized(flights) { if (flights[key] === job) flights.remove(key) } }
            }
        }
        flight.start()
        flight.await()
    }

    // Sends a question and keeps its answer in memory and, when asked, on the phone, null when it did not go
    private suspend fun ask(query: String, variables: JSONObject, token: String?, patient: Boolean, phone: Boolean, key: String?): JSONObject? =
        try {
            post(query, variables, token, patient)?.also { data ->
                key?.let { answers.put(it.hashCode(), it to data) }
                if (phone) remember(query, variables, token, data)
            }
        } catch (_: Exception) {
            null
        }

    // Asks AniList and gives its data, waiting when it asks for rest, and a change forgets the answers kept
    private suspend fun post(query: String, variables: JSONObject, token: String?, patient: Boolean = true): JSONObject? {
        if (!isChange(query)) return Gates.AniList.runWaiting(patient, costOf(query)) { postOnce(query, variables, token) }
        answers.clear()

        // A change goes through even when the screen is left while it waits, and the answers are forgotten again after it
        return withContext(NonCancellable) { Gates.AniList.runWaiting(essential = true) { postOnce(query, variables, token) } }.also { answers.clear() }
    }

    // Tells whether a question changes the account
    private fun isChange(query: String): Boolean = query.trimStart().startsWith("mutation")

    // What a question costs of the limit: AniList counts each field at the top of it, so a question with five of them spends five
    private fun costOf(query: String): Int {
        var depth = 0
        var inArguments = 0
        var inText = false
        var fields = 0
        for (char in query) {
            when {
                inText -> if (char == '"') inText = false
                char == '"' -> inText = true
                char == '(' -> inArguments++
                char == ')' -> inArguments--
                inArguments > 0 -> Unit
                char == '{' -> if (++depth == 2) fields++
                char == '}' -> depth--
            }
        }
        return fields.coerceAtLeast(1)
    }

    // Sends a question to AniList once and reads the answer
    private fun postOnce(query: String, variables: JSONObject, token: String?): JSONObject? {
        val connection = URL(ApiUrl).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TimeoutMillis
            connection.readTimeout = TimeoutMillis
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")

            // What AniList says is always asked again from it, never taken from a copy on the way
            connection.setRequestProperty("Cache-Control", "no-cache")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use {
                it.write(JSONObject().put("query", query).put("variables", variables).toString().toByteArray())
            }
            // An answer that is not a success also spends the limit, so it is noted too, with its code
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.i(QuotaTag, "status=${connection.responseCode} left=${connection.getHeaderField("X-RateLimit-Remaining")} ${query.trim().replace(Blanks, " ").take(QuotaShown)}")
            }
            if (connection.responseCode == TooManyRequests.Code) {
                AniFailures.last = AniFailure.Limit
                AniStatus.answered()
                throw TooManyRequests.of(connection)
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                AniFailures.last = refusal(connection)

                // An error of the server side means AniList is in trouble, any other refusal means it is up and answering
                if (connection.responseCode >= ServerErrorFrom) AniStatus.missed() else AniStatus.answered()
                return null
            }
            AniStatus.answered()

            // Reads how much of the limit is left and makes the next requests wait when little is left
            val left = connection.getHeaderField("X-RateLimit-Remaining")?.trim()?.toIntOrNull()
            Log.i(QuotaTag, "left=$left cost=${costOf(query)} ours=${Gates.AniList.used} ${query.trim().replace(Blanks, " ").take(QuotaShown)}")
            connection.getHeaderField("X-RateLimit-Limit")?.trim()?.toIntOrNull()?.let(Gates.AniList::limitIs)
            val reset = connection.getHeaderField("X-RateLimit-Reset")?.trim()?.toLongOrNull()
            if (left != null && reset != null && left <= RateReserve) Gates.AniList.restUntil(reset * MillisPerSecond)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optJSONObject("data")
        } catch (error: IOException) {
            // A refusal for too many requests already said its reason, anything else here means AniList was not reached
            if (error !is TooManyRequests) {
                AniFailures.last = AniFailure.Offline
                AniStatus.missed()
            }
            throw error
        } finally {
            connection.disconnect()
        }
    }

    // Reads why AniList refused a question, a token that no longer works being the one the person can fix
    private fun refusal(connection: HttpURLConnection): AniFailure {
        val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return if (connection.responseCode == HttpURLConnection.HTTP_BAD_REQUEST && InvalidToken in body) AniFailure.SessionEnded else AniFailure.Unavailable
    }

    // Reads a title
    private fun parseMedia(json: JSONObject): AniMedia {
        val title = json.getJSONObject("title")
        val next = json.optJSONObject("nextAiringEpisode")
        val entry = json.optJSONObject("mediaListEntry")
        val cover = json.optJSONObject("coverImage")
        val english = stringOrNull(title, "english")
        val romaji = stringOrNull(title, "romaji")
        return AniMedia(
            id = json.getInt("id"),
            title = english ?: romaji.orEmpty(),
            names = listOfNotNull(english, romaji, stringOrNull(title, "native").takeIf { json.optBoolean("isAdult") }).distinct(),
            format = stringOrNull(json, "format"),
            genres = json.optJSONArray("genres")?.let { list -> (0 until list.length()).map { list.getString(it) } }.orEmpty(),
            year = json.optJSONObject("startDate")?.takeUnless { it.isNull("year") }?.getInt("year"),
            startDate = json.optJSONObject("startDate")?.let(::parseDate),
            description = stringOrNull(json, "description"),
            nextAiringAt = next?.getLong("airingAt"),
            listStatus = entry?.let { stringOrNull(it, "status") },
            listProgress = entry?.takeUnless { it.isNull("progress") }?.getInt("progress"),
            color = cover?.let { stringOrNull(it, "color") },
            cover = cover?.let { stringOrNull(it, "extraLarge") },
            malId = json.takeUnless { it.isNull("idMal") }?.optInt("idMal")?.takeIf { it > 0 },
            adult = json.optBoolean("isAdult"),
            hasPrequel = json.optJSONObject("relations")?.optJSONArray("edges")?.let { edges ->
                (0 until edges.length()).any { edges.getJSONObject(it).optString("relationType") == "PREQUEL" }
            } ?: false,
            aliases = AniShelvesParser.aliases(json)
        )
    }

    // Reads a date, null when a part is missing
    private fun parseDate(json: JSONObject): LocalDate? =
        if (json.isNull("year") || json.isNull("month") || json.isNull("day")) {
            null
        } else {
            runCatching { LocalDate.of(json.getInt("year"), json.getInt("month"), json.getInt("day")) }.getOrNull()
        }

    // A null of the server comes as the text "null" and a missing field is absent, both count as null
    private fun stringOrNull(json: JSONObject, key: String): String? =
        if (json.isNull(key)) null else json.getString(key)

    // Reads the account of the user with its totals
    private fun parseViewer(json: JSONObject): AniViewer {
        val statistics = json.optJSONObject("statistics")
        return AniViewer(
            id = json.getInt("id"),
            name = json.getString("name"),
            // A value that is null on the server comes as the text "null" with the plain getters
            avatar = json.optJSONObject("avatar")?.takeUnless { it.isNull("large") }?.getString("large"),
            episodesWatched = statistics?.optJSONObject("anime")?.optInt("episodesWatched") ?: 0,
            chaptersRead = statistics?.optJSONObject("manga")?.optInt("chaptersRead") ?: 0,
            unreadNotifications = json.optInt("unreadNotificationCount")
        )
    }

    // Takes away the kept shelves that a change of the lists made old
    fun forgetAfter(userId: Int, diff: ListDiff) {
        val key = userId.toString()
        if (diff.changesRecommended) AppStore.remove(RecommendedSpace, key)
        if (diff.changesSequels) {
            listOf(false, true).map { sequelKey(userId, it) }.forEach {
                AppStore.remove(SequelsSpace, it)
                AppStore.remove(SequelIdsSpace, it)
            }
        }
    }

    // Constants of the client
    private companion object {
        // The questions on their way, by what they ask, so the same one is not sent twice, and where they run
        val flights = HashMap<String, Deferred<JSONObject?>>()
        val flightScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        // The name in the log of what each question left of the limit, how much of the question it shows and the blanks it folds
        const val QuotaTag = "AniListQuota"
        const val QuotaShown = 90
        val Blanks = Regex("\\s+")

        // The answers kept in memory for a moment, by the question, and how many of them
        const val AnswerMillis = 90_000L
        const val MaxAnswers = 40
        val answers = TimedCache<Pair<String, JSONObject>>(AnswerMillis, MaxAnswers)

        // Address of the API and the time to wait for it
        const val ApiUrl = "https://graphql.anilist.co"
        const val TimeoutMillis = 15_000

        // What AniList writes when the token of the session no longer works
        const val InvalidToken = "Invalid token"

        // The answers from this code up are failures of the server, and the question that asks the least
        const val ServerErrorFrom = 500
        const val PingQuery = "query { GenreCollection }"

        // How many requests of the limit are kept for what comes after, when the limit says how many are left
        const val RateReserve = 2

        // How many titles the pool of the featured ones holds and where it is kept on the disk
        const val PoolSize = 40
        const val PoolSpace = "pool"

        // How many titles a season needs out to be the only one the featured ones come from, or it takes in the season before
        const val MinHeroPool = 12

        // Where the copies of the answers of the screens are kept on the disk
        const val AnswerSpace = "answers1"

        // The name the pool of the adult featured titles is kept by
        const val AdultPoolName = "adult"

        // The featured titles of a season and the adult ones of any time
        val HeroQuery = heroQuery("query (${'$'}season: MediaSeason, ${'$'}seasonYear: Int)", "season: ${'$'}season, seasonYear: ${'$'}seasonYear, ", adultOnly = false)
        val AdultHeroQuery = heroQuery("query", "", adultOnly = true)

        // What the featured titles need to be shown
        private fun heroQuery(header: String, season: String, adultOnly: Boolean): String = """
            $header {
              Page(perPage: $PoolSize) {
                media(type: ANIME, ${season}status_in: [RELEASING, FINISHED], sort: TRENDING_DESC, isAdult: $adultOnly) {
                  id
                  idMal
                  isAdult
                  title { romaji english native }
                  synonyms
                  format
                  genres
                  startDate { year month day }
                  description(asHtml: false)
                  nextAiringEpisode { airingAt }
                  mediaListEntry { status progress }
                  coverImage { extraLarge color }
                  relations { edges { relationType } }
                }
              }
            }
        """

        // Where the parts of the shelves are kept on the disk, and how far back the new episodes go
        const val TopSpace = "top3"
        const val BelowSpace = "below4"
        const val DiscoverSpace = "discover2"
        const val MillisPerSecond = 1000L
        const val NewEpisodesSeconds = 48L * 60L * 60L

        // What a card of a shelf needs of a title, and how many of each list and of the new episodes come
        const val ShelfCard = AniShelvesParser.CardFields
        const val ShelfSize = 20

        // What marks the kept adult shelves, how far back the releases lately and the popular recent go, and the places of a date
        const val AdultKey = " adults"
        const val RecentMonths = 6L
        const val PopularMonths = 12L
        const val YearPlace = 10_000
        const val MonthPlace = 100
        const val AiredSize = 50
        const val AiredEpisodes = 25
        const val ActivitySize = 50
        const val MineSize = 25

        // An activity of a list or of a text, with who did it
        const val ActivityFields = "__typename ... on ListActivity { id createdAt likeCount replyCount isLiked isSubscribed status progress user { id name avatar { large } } media { $ShelfCard } } " +
            "... on TextActivity { id createdAt likeCount replyCount isLiked isSubscribed text(asHtml: false) user { id name avatar { large } } }"

        // Likes and comments on the activities
        const val ReplyFields = "id text(asHtml: false) createdAt likeCount isLiked user { id name avatar { large } }"
        const val ToggleLikeQuery = "mutation (${'$'}id: Int, ${'$'}type: LikeableType) { ToggleLikeV2(id: ${'$'}id, type: ${'$'}type) { " +
            "... on ListActivity { isLiked likeCount } ... on TextActivity { isLiked likeCount } ... on ActivityReply { isLiked likeCount } ... on Thread { isLiked likeCount } ... on ThreadComment { isLiked likeCount } } }"

        // Queries that delete and edit the replies of an activity
        const val DeleteReplyQuery = "mutation (${'$'}id: Int) { DeleteActivityReply(id: ${'$'}id) { deleted } }"
        const val EditReplyQuery = "mutation (${'$'}id: Int, ${'$'}activity: Int, ${'$'}text: String) { " +
            "SaveActivityReply(id: ${'$'}id, activityId: ${'$'}activity, text: ${'$'}text) { $ReplyFields } }"

        // Query that follows an activity
        const val SubscribeActivityQuery = "mutation (${'$'}id: Int, ${'$'}subscribe: Boolean) { ToggleActivitySubscription(activityId: ${'$'}id, subscribe: ${'$'}subscribe) { " +
            "... on ListActivity { isSubscribed } ... on TextActivity { isSubscribed } ... on MessageActivity { isSubscribed } } }"

        // Queries that delete an activity, post a status and a reply, and read the replies
        const val DeleteActivityQuery = "mutation (${'$'}id: Int) { DeleteActivity(id: ${'$'}id) { deleted } }"
        const val SaveMessageQuery = "mutation (${'$'}recipient: Int, ${'$'}text: String, ${'$'}private: Boolean) { " +
            "SaveMessageActivity(recipientId: ${'$'}recipient, message: ${'$'}text, private: ${'$'}private) { id } }"
        const val SaveStatusQuery = "mutation (${'$'}text: String) { SaveTextActivity(text: ${'$'}text) { id } }"
        const val RepliesQuery = "query (${'$'}id: Int) { Page(perPage: 50) { activityReplies(activityId: ${'$'}id) { $ReplyFields } } }"
        const val SaveReplyQuery = "mutation (${'$'}id: Int, ${'$'}text: String) { SaveActivityReply(activityId: ${'$'}id, text: ${'$'}text) { $ReplyFields } }"

        // Recommendations: where they are kept, how many come at a time, and how many manga of the user they are taken from
        const val RecommendedSpace = "recommended2"
        const val RecommendationsPage = 50
        const val MangaSeeds = ListSnapshot.SeedCount
        const val PerMangaSeed = 6
        const val RecommendedCard = "$ShelfCard type mediaListEntry { status }"

        // Sequels: where they are kept, how many titles are asked at a time and how many times at most
        const val SequelsSpace = "sequels2"
        const val SequelIdsSpace = "sequelids2"
        const val SequelIdsMillis = 6L * 60L * 60L * 1000L
        const val SequelBatch = 50
        const val MaxSequelBatches = 1

        // A page of titles of the shelves of discovery
        private fun discover(alias: String, arguments: String, adultOnly: Boolean): String =
            "$alias: Page(perPage: $ShelfSize) { media($arguments, isAdult: $adultOnly) { $ShelfCard } }"

        // A page of adult titles with the episodes they aired, found through the titles as the schedule cannot be asked by adult
        private fun airedPage(alias: String, number: Int, arguments: String): String =
            "$alias: Page(page: $number, perPage: $AiredSize) { media($arguments, type: ANIME, isAdult: true) { $ShelfCard " +
                "airingSchedule(notYetAired: false, perPage: $AiredEpisodes) { nodes { episode airingAt } } } }"

        // The top of the shelves: what the friends and the user did lately
        val TopQuery = """
            query (${'$'}userId: Int) {
              activity: Page(perPage: $ActivitySize) {
                activities(isFollowing: true, type_in: [TEXT, ANIME_LIST, MANGA_LIST, MEDIA_LIST], sort: ID_DESC) { $ActivityFields }
              }
              mine: Page(perPage: $MineSize) {
                activities(userId: ${'$'}userId, type_in: [TEXT, ANIME_LIST, MANGA_LIST, MEDIA_LIST], sort: ID_DESC) { $ActivityFields }
              }
            }
        """

        // The part under the top: the episodes that aired lately
        val BelowQuery = """
            query (${'$'}from: Int, ${'$'}to: Int) {
              airing: Page(perPage: $AiredSize) {
                airingSchedules(airingAt_greater: ${'$'}from, airingAt_lesser: ${'$'}to, sort: TIME_DESC) { airingAt episode media { $ShelfCard } }
              }
            }
        """

        // The shelves of discovery, the same for everyone except for the score the user gave
        val DiscoverQuery = discoverQuery(adultOnly = false)

        // The same with only the adult titles, which also brings their new episodes and the anime that came out lately
        val AdultDiscoverQuery = discoverQuery(adultOnly = true)

        // The question of the shelves of discovery, of the titles that are not for adults or of the ones that are
        private fun discoverQuery(adultOnly: Boolean): String {
            val seasons = "${'$'}season: MediaSeason, ${'$'}year: Int, ${'$'}nextSeason: MediaSeason, ${'$'}nextYear: Int"
            val variables = if (adultOnly) "${'$'}since: FuzzyDateInt, ${'$'}wider: FuzzyDateInt, ${'$'}aired: FuzzyDateInt" else seasons

            // A season has too few adult titles, so theirs are the popular ones among the recent, the ones lately and all to come
            val out = "type: ANIME, status_in: [RELEASING, FINISHED]"
            val popular = if (adultOnly) {
                discover("popularRecent", "$out, startDate_greater: ${'$'}wider, sort: POPULARITY_DESC", adultOnly)
            } else {
                discover("popular", "type: ANIME, season: ${'$'}season, seasonYear: ${'$'}year, sort: POPULARITY_DESC", adultOnly)
            }
            val coming = if (adultOnly) "status: NOT_YET_RELEASED" else "season: ${'$'}nextSeason, seasonYear: ${'$'}nextYear"
            val recent = if (adultOnly) discover("recent", "$out, startDate_greater: ${'$'}since, sort: START_DATE_DESC", adultOnly) else ""

            // The adult episodes come from the titles in release, in two pages as they pass one, and the ones that ended lately
            val episodes = if (adultOnly) {
                val releasing = "status: RELEASING, sort: POPULARITY_DESC"
                val pages = AniShelvesParser.AdultAiredPages
                listOf(
                    airedPage(pages[0], 1, releasing),
                    airedPage(pages[1], 2, releasing),
                    airedPage(pages[2], 1, "status: FINISHED, endDate_greater: ${'$'}aired, sort: END_DATE_DESC")
                ).joinToString(" ")
            } else {
                ""
            }
            return """
            query ($variables) {
              ${discover("trending", "type: ANIME, sort: TRENDING_DESC", adultOnly)}
              ${discover("trendingManga", "type: MANGA, sort: TRENDING_DESC", adultOnly)}
              $popular
              ${discover("upcoming", "type: ANIME, $coming, sort: POPULARITY_DESC", adultOnly)}
              ${discover("newAnime", "type: ANIME, sort: ID_DESC, popularity_greater: ${AniShelvesParser.NewMinPopularity}", adultOnly)}
              ${discover("newManga", "type: MANGA, sort: ID_DESC, popularity_greater: ${AniShelvesParser.NewMinPopularity}", adultOnly)}
              $recent
              $episodes
            }
        """
        }

        // Recommendations of the titles on the list of the user, the best rated and the newest, and of the manga read last
        val RecommendedQuery = """
            query (${'$'}userId: Int) {
              byRating: Page(perPage: $RecommendationsPage) {
                recommendations(sort: RATING_DESC, onList: true) { mediaRecommendation { $RecommendedCard } }
              }
              byNew: Page(perPage: $RecommendationsPage) {
                recommendations(sort: ID_DESC, onList: true) { mediaRecommendation { $RecommendedCard } }
              }
              mangaSeeds: MediaListCollection(userId: ${'$'}userId, type: MANGA, status_in: [CURRENT, COMPLETED, REPEATING], sort: UPDATED_TIME_DESC, chunk: 1, perChunk: $MangaSeeds) {
                lists { entries { media { recommendations(sort: RATING_DESC, perPage: $PerMangaSeed) { nodes { mediaRecommendation { $RecommendedCard } } } } } }
              }
            }
        """

        // The sequels of everything the user finished, the whole list is looked at since the old titles are the ones with sequels
        val CompletedRelationsQuery = """
            query (${'$'}userId: Int) {
              completed: MediaListCollection(userId: ${'$'}userId, type: ANIME, status: COMPLETED, sort: UPDATED_TIME_DESC, chunk: 1, perChunk: 500) {
                lists { entries { media { id relations { edges { relationType(version: 2) node { id type isAdult } } } } } }
              }
            }
        """

        // Among the batches of titles, the ones that came out and are not on the list of the user, each batch a part of one question
        fun sequelsQuery(batches: List<List<Int>>, adultOnly: Boolean): String =
            "query { " + batches.mapIndexed { index, ids ->
                "b$index: Page(perPage: $SequelBatch) { media(id_in: [${ids.joinToString(",")}], type: ANIME, status_in: [RELEASING, FINISHED], " +
                    "onList: false, isAdult: $adultOnly) { $ShelfCard } }"
            }.joinToString(" ") + " }"

        // The titles that come before others, to find the series of a season that the other sites do not know yet
        const val PrequelQuery = """
            query (${'$'}ids: [Int]) {
              Page(perPage: 50) {
                media(id_in: ${'$'}ids, type: ANIME) { id relations { edges { relationType node { id type } } } }
              }
            }
        """

        const val ViewerQuery = """
            query {
              Viewer {
                id
                name
                avatar { large }
                unreadNotificationCount
                statistics {
                  anime { episodesWatched }
                  manga { chaptersRead }
                }
              }
            }
        """
    }
}
