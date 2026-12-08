package com.kaisou.app.features.user.data

// Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
// JSON parsing
import org.json.JSONObject
// Project resources
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.anilist.ListDiff
import com.kaisou.app.core.anilist.ListSnapshot
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.cache.AppStore
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.title.data.ListChanges

// The copy on the phone of the lists of the user, shared by the Home, the Library and their page, and compared each time it is asked
object ListMirror {
    // Where the copy is kept on the disk, for how long one just asked serves the other screens, and how many latest entries are asked
    private const val Space = "mirror1"
    private const val LifeMillis = 10L * 60L * 1000L
    private const val Latest = 30

    // What each entry needs for the shelves of the Home and for the lists, whose filter looks at more of a title
    private const val Entry = "id status progress score(format: POINT_100) createdAt updatedAt startedAt { year month day } completedAt { year month day } " +
        "media { type ${AniShelvesParser.CardFields} source season countryOfOrigin tags { name } genres popularity startDate { month day } }"

    // The lists of a kind with their entries
    private const val Lists = "lists { name isCustomList status entries { $Entry } }"

    // One question for both lists whole, which costs two of the limit however long they are
    private const val WholeQuery = "query (\$userId: Int) { anime: MediaListCollection(userId: \$userId, type: ANIME, forceSingleCompletedList: true) { $Lists } " +
        "manga: MediaListCollection(userId: \$userId, type: MANGA, forceSingleCompletedList: true) { $Lists } }"

    // The entries touched last of both kinds, for one of the limit, with the options of the user so the lists they made always come
    private const val LatestQuery = "query (\$userId: Int) { Page(perPage: $Latest) { mediaList(userId: \$userId, sort: UPDATED_TIME_DESC) { $Entry " +
        "hiddenFromStatusLists customLists(asArray: true) user { mediaListOptions { animeList { customLists } mangaList { customLists } } } } } }"

    // The copy just asked, with the version of the list it saw
    private class Fresh(val version: Int, val snapshot: ListSnapshot)

    private val client = AniListClient()
    private val fresh = TimedCache<Fresh>(LifeMillis, 1)
    private val lock = Mutex()

    // The age from which the whole lists are due after a pull, null when no pull asks for them
    @Volatile
    private var pulledAge: Long? = null

    // A page was pulled, which asks for the whole lists when they are at least as old as given, to find what was deleted elsewhere
    fun pulled(minAgeMillis: Long = 0L) {
        pulledAge = minOf(minAgeMillis, pulledAge ?: minAgeMillis)
    }

    // The copy on the disk, however old, null when there is none
    suspend fun kept(userId: Int): ListSnapshot? = withContext(Dispatchers.IO) { read(userId) }

    // The lists as AniList has them now, null when it did not answer, never waiting for a rest while there is a copy to show
    suspend fun fetch(userId: Int, maxAgeMillis: Long = 0L): ListSnapshot? = lock.withLock { young(userId, maxAgeMillis) ?: ask(userId, waitsWithCopy = false) }

    // The copy on the disk when it was written within the age given, so an app that opens again does not ask what it had
    private suspend fun young(userId: Int, maxAgeMillis: Long): ListSnapshot? = withContext(Dispatchers.IO) {
        if (maxAgeMillis <= 0L) return@withContext null
        AppStore.get(Space, userId.toString(), maxAgeMillis)?.let { text -> runCatching { ListSnapshot(JSONObject(text)) }.getOrNull() }
    }

    // The lists from the one just asked when it still serves, asking otherwise, and the copy when AniList does not answer
    suspend fun latest(userId: Int): ListSnapshot? = lock.withLock { current(userId) ?: ask(userId, waitsWithCopy = true) ?: kept(userId) }

    // The copy just asked while it still serves, null once it is old, pulled away or the list changed since
    fun current(userId: Int): ListSnapshot? = fresh.get(userId)?.value?.takeIf { it.version == ListChanges.version.value }?.snapshot

    // Takes out of the copy an entry the user deleted in the app, since one touched long ago would not show in the latest ones
    suspend fun forget(userId: Int, entryId: Int) = lock.withLock {
        withContext(Dispatchers.IO) {
            val old = read(userId) ?: return@withContext
            save(userId, old, old.without(entryId))
            fresh.remove(userId)
        }
    }

    // Asks for the latest entries to bring the copy up to date, or for the whole lists when they are due or the latest do not tell
    private suspend fun ask(userId: Int, waitsWithCopy: Boolean): ListSnapshot? = withContext(Dispatchers.IO) {
        val version = ListChanges.version.value
        val old = read(userId)
        val variables = JSONObject().put("userId", userId)
        val patient = waitsWithCopy || old == null

        // The whole lists are due with no copy, after a pull that asks for them and once they are older than the time the user picked
        val age = old?.let { System.currentTimeMillis() - it.wholeAt } ?: 0L
        val pulled = pulledAge?.let { age >= it } == true
        if (!pulled) pulledAge = null
        if (old != null && !pulled && age < HomeFreshness.every.value.millis) {
            val answer = client.query(LatestQuery, variables, AniListSession.token, keep = false, patient = patient) ?: return@withContext null
            val found = answer.optJSONObject("Page")?.optJSONArray("mediaList") ?: return@withContext null
            val latest = (0 until found.length()).map { found.getJSONObject(it).apply { remove("user") } }
            old.updated(latest, Latest)?.let { return@withContext keep(userId, version, old, it) }
        }
        val root = client.query(WholeQuery, variables, AniListSession.token, keep = false, patient = patient) ?: return@withContext null
        if (root.optJSONObject(ListSnapshot.AnimeKey) == null || root.optJSONObject(ListSnapshot.MangaKey) == null) return@withContext null
        pulledAge = null
        keep(userId, version, old, ListSnapshot(root.put(ListSnapshot.WholeAtKey, System.currentTimeMillis())))
    }

    // Saves a copy that was just asked, which serves the other screens for a while
    private fun keep(userId: Int, version: Int, old: ListSnapshot?, snapshot: ListSnapshot): ListSnapshot {
        save(userId, old, snapshot)
        fresh.put(userId, Fresh(version, snapshot))
        return snapshot
    }

    // Forgets what the changes of the lists made old and writes the copy on the disk
    private fun save(userId: Int, old: ListSnapshot?, snapshot: ListSnapshot) {
        client.forgetAfter(userId, ListDiff.between(old, snapshot))
        AppStore.put(Space, userId.toString(), snapshot.root.toString())
    }

    // Reads the copy on the disk, null when there is none or it is broken
    private fun read(userId: Int): ListSnapshot? =
        AppStore.getAny(Space, userId.toString())?.let { text -> runCatching { ListSnapshot(JSONObject(text)) }.getOrNull() }
}
