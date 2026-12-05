package com.kaisou.app.core.anilist

// JSON parsing
import org.json.JSONArray
import org.json.JSONObject

// Where a title stands on the list of the user, enough to tell that something of it changed
data class ListMark(val status: String, val progress: Int, val score: Int, val updatedAt: Long)

// One copy of the anime and manga lists of the user as AniList sent them, from which the shelves are read without asking again
class ListSnapshot(val root: JSONObject) {
    // The entries of each kind, each title once, the ones that are only in a list the user made included
    private val anime: List<JSONObject> = entries(AnimeKey)
    private val manga: List<JSONObject> = entries(MangaKey)

    // The mark of every title on the lists, by its id
    val marks: Map<Int, ListMark> = (anime + manga).associate { entry ->
        mediaId(entry) to ListMark(entry.optString("status"), entry.optInt("progress"), entry.optInt("score"), entry.optLong("updatedAt"))
    }

    // When the whole lists were last asked, the latest entries put in since then not counting
    val wholeAt: Long = root.optLong(WholeAtKey)

    // The copy with the latest entries put in and the ones seen to be deleted taken out, null when too much changed to tell
    fun updated(latest: List<JSONObject>, asked: Int): ListSnapshot? {
        if (latest.isEmpty()) return takeIf { marks.isEmpty() }
        val full = latest.size >= asked
        if (full && latest.none { marks[mediaId(it)]?.updatedAt == it.optLong("updatedAt") }) return null

        // An entry of the copy touched after the oldest one that came, and not among them, is no longer on the lists
        val came = latest.map(::mediaId).toSet()
        val oldest = if (full) latest.minOf { it.optLong("updatedAt") } else Long.MIN_VALUE
        val gone = marks.filter { (id, mark) -> id !in came && mark.updatedAt > oldest }.keys
        val copy = JSONObject(root.toString())
        listOf(AnimeKey, MangaKey).forEach { key ->
            rewrite(copy, key) { sections -> place(sections, latest.filter { it.optJSONObject("media")?.optString("type") == key.uppercase() }, gone) }
        }
        return ListSnapshot(copy)
    }

    // The copy without an entry, which the user deleted
    fun without(entryId: Int): ListSnapshot {
        val copy = JSONObject(root.toString())
        listOf(AnimeKey, MangaKey).forEach { key ->
            rewrite(copy, key) { sections -> sections.forEach { section -> keep(section) { it.optInt("id") != entryId } } }
        }
        return ListSnapshot(copy)
    }

    // Changes the lists of a kind, the ones left with nothing leaving as AniList does not send them
    private fun rewrite(copy: JSONObject, key: String, change: (MutableList<JSONObject>) -> Unit) {
        val collection = copy.optJSONObject(key) ?: return
        val sections = objects(collection.optJSONArray("lists")).toMutableList()
        change(sections)
        collection.put("lists", JSONArray(sections.filter { objects(it.optJSONArray("entries")).isNotEmpty() }))
    }

    // Takes the entries that came or left out of their lists, and puts the ones that came in the lists that have them now
    private fun place(sections: MutableList<JSONObject>, latest: List<JSONObject>, gone: Set<Int>) {
        // The lists the user made that had each title, for an answer that does not say them
        val had = sections.filter { it.optBoolean("isCustomList") }
            .flatMap { section -> objects(section.optJSONArray("entries")).map { mediaId(it) to section.optString("name") } }
            .groupBy({ it.first }, { it.second })
        val leaving = gone + latest.map(::mediaId)
        sections.forEach { section -> keep(section) { mediaId(it) !in leaving } }

        // From the last to the first, each one going to the front, so the ones touched last stay first
        latest.asReversed().forEach { entry ->
            if (!entry.optBoolean("hiddenFromStatusLists")) front(sections, entry.optString("status"), custom = false, entry)
            val said = entry.optJSONArray("customLists")
            val names = if (said == null) had[mediaId(entry)].orEmpty() else objects(said).filter { it.optBoolean("enabled") }.map { it.optString("name") }
            names.forEach { front(sections, it, custom = true, entry) }
        }
    }

    // Puts an entry at the front of the list of a state or of a list the user made, which is made when it is not there
    private fun front(sections: MutableList<JSONObject>, name: String, custom: Boolean, entry: JSONObject) {
        val section = sections.firstOrNull { it.optBoolean("isCustomList") == custom && it.optString(if (custom) "name" else "status") == name }
            ?: JSONObject().put("name", name).put("isCustomList", custom).put("status", if (custom) JSONObject.NULL else name).also(sections::add)
        section.put("entries", JSONArray(listOf(entry) + objects(section.optJSONArray("entries"))))
    }

    // Leaves in a list only the entries that pass
    private fun keep(section: JSONObject, passes: (JSONObject) -> Boolean) {
        section.put("entries", JSONArray(objects(section.optJSONArray("entries")).filter(passes)))
    }

    // The objects of an array, none when it is missing
    private fun objects(array: JSONArray?): List<JSONObject> = if (array == null) emptyList() else (0 until array.length()).map { array.getJSONObject(it) }

    // The titles of a kind in the states given, the ones touched last first, as many as asked for
    fun shelf(manga: Boolean, statuses: Set<String>, size: Int): List<AniEntry> {
        val chosen = (if (manga) this.manga else anime)
            .filter { it.optString("status") in statuses }
            .sortedByDescending { it.optLong("updatedAt") }
            .take(size)
        val list = JSONObject().put("entries", JSONArray(chosen))
        return AniShelvesParser.entries(JSONObject().put("lists", JSONArray().put(list)))
    }

    // The manga whose recommendations are asked for, the ones read or finished that were touched last
    fun seeds(): Set<Int> = shelf(manga = true, statuses = SeedStates, size = SeedCount).map { it.card.id }.toSet()

    // The score the user gave a title from 0 to 100, null when it is not on the lists or has none
    fun score(mediaId: Int): Int? = marks[mediaId]?.score?.takeIf { it > 0 }

    // Reads the entries of a kind from all its lists, leaving out the ones with no title
    private fun entries(key: String): List<JSONObject> {
        return objects(root.optJSONObject(key)?.optJSONArray("lists"))
            .flatMap { objects(it.optJSONArray("entries")) }
            .filter { mediaId(it) > 0 }
            .distinctBy(::mediaId)
    }

    // The id of the title of an entry, 0 when it has none
    private fun mediaId(entry: JSONObject): Int = entry.optJSONObject("media")?.optInt("id") ?: 0

    // The names of the two lists in the answer, and how many manga of which states feed the recommendations
    companion object {
        // The names in the answer, the time of the whole lists and what feeds the recommendations
        const val WholeAtKey = "wholeAt"
        const val AnimeKey = "anime"
        const val MangaKey = "manga"
        const val SeedCount = 25
        private val SeedStates = setOf("CURRENT", "COMPLETED", "REPEATING")
    }
}

// What changed from one copy of the lists to the next, as the titles that came, left, changed of state or only moved on
data class ListDiff(val added: Set<Int>, val removed: Set<Int>, val moved: Set<Int>, val edited: Set<Int>, private val finished: Boolean, private val reseeded: Boolean) {
    // Whether titles came, left or changed of state, or other manga feed the recommendations, which may then be others
    val changesRecommended: Boolean get() = added.isNotEmpty() || removed.isNotEmpty() || moved.isNotEmpty() || reseeded

    // Whether the sequels the user is missing may be others, after a title was finished, unfinished or taken off
    val changesSequels: Boolean get() = finished || removed.isNotEmpty()

    // The comparison of two copies and the state that says a title is finished
    companion object {
        // The state of a finished title
        private const val Completed = "COMPLETED"

        // The difference between two copies, nothing at all when there was no copy before
        fun between(old: ListSnapshot?, new: ListSnapshot): ListDiff {
            if (old == null) return ListDiff(emptySet(), emptySet(), emptySet(), emptySet(), finished = false, reseeded = false)
            val added = new.marks.keys - old.marks.keys
            val removed = old.marks.keys - new.marks.keys
            val both = new.marks.keys.intersect(old.marks.keys)
            val moved = both.filter { old.marks.getValue(it).status != new.marks.getValue(it).status }.toSet()
            val edited = both.filter { it !in moved && old.marks.getValue(it) != new.marks.getValue(it) }.toSet()
            val finished = added.any { new.marks.getValue(it).status == Completed } ||
                moved.any { new.marks.getValue(it).status == Completed || old.marks.getValue(it).status == Completed }
            return ListDiff(added, removed, moved, edited, finished, reseeded = old.seeds() != new.seeds())
        }
    }
}
