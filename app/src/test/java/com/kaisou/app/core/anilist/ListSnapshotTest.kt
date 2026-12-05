package com.kaisou.app.core.anilist

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Tests of the copy of the lists and of what changed between two of them
class ListSnapshotTest {
    // An entry of a list with its title
    private fun entry(id: Int, status: String, progress: Int = 0, updatedAt: Long = 0, score: Int = 0): JSONObject =
        JSONObject().put("status", status).put("progress", progress).put("score", score).put("updatedAt", updatedAt)
            .put("media", JSONObject().put("id", id).put("title", JSONObject().put("romaji", "Title $id")))

    // A copy with the anime given, each group being one list, and no manga
    private fun snapshot(vararg lists: List<JSONObject>): ListSnapshot {
        val anime = JSONArray()
        lists.forEach { anime.put(JSONObject().put("entries", JSONArray(it))) }
        return ListSnapshot(JSONObject().put("anime", JSONObject().put("lists", anime)).put("manga", JSONObject().put("lists", JSONArray())))
    }

    // An anime entry as the latest ones come, with its id and the lists the user made that have it
    private fun latest(id: Int, status: String, updatedAt: Long, vararg own: String): JSONObject {
        val entry = entry(id, status, updatedAt = updatedAt).put("id", id * 10)
        entry.getJSONObject("media").put("type", "ANIME")
        return entry.put("customLists", JSONArray(own.map { JSONObject().put("name", it).put("enabled", true) }))
    }

    // A copy with one list of a state, whose entries have their ids
    private fun watching(vararg entries: Pair<Int, Long>): ListSnapshot {
        val list = JSONObject().put("name", "Watching").put("isCustomList", false).put("status", "CURRENT")
            .put("entries", JSONArray(entries.map { latest(it.first, "CURRENT", it.second) }))
        return ListSnapshot(JSONObject().put("anime", JSONObject().put("lists", JSONArray(listOf(list)))).put("manga", JSONObject().put("lists", JSONArray())))
    }

    // The ids of the titles of a list of a copy, a state or the name of one the user made
    private fun idsIn(snapshot: ListSnapshot, key: String): List<Int> {
        val lists = snapshot.root.getJSONObject("anime").getJSONArray("lists")
        val list = (0 until lists.length()).map { lists.getJSONObject(it) }
            .firstOrNull { if (it.getBoolean("isCustomList")) it.getString("name") == key else it.getString("status") == key } ?: return emptyList()
        val entries = list.getJSONArray("entries")
        return (0 until entries.length()).map { entries.getJSONObject(it).getJSONObject("media").getInt("id") }
    }

    // A new title goes in, a changed one moves to its new lists and the others stay
    @Test
    fun theLatestEntriesGoIntoTheirLists() {
        val old = watching(1 to 30, 2 to 20, 3 to 10)
        val new = old.updated(listOf(latest(4, "CURRENT", 50), latest(3, "PAUSED", 40, "Mine"), latest(1, "CURRENT", 30)), asked = 3)!!
        assertEquals(listOf(4, 1, 2), idsIn(new, "CURRENT"))
        assertEquals(listOf(3), idsIn(new, "PAUSED"))
        assertEquals(listOf(3), idsIn(new, "Mine"))
    }

    // A title touched after the oldest one that came, and missing, was deleted, and an older one is left alone
    @Test
    fun aMissingTitleNewerThanTheOldestOneWasDeleted() {
        val old = watching(1 to 40, 2 to 30, 3 to 20, 4 to 10)
        val new = old.updated(listOf(latest(1, "CURRENT", 40), latest(3, "CURRENT", 20)), asked = 2)!!
        assertEquals(setOf(1, 3, 4), new.marks.keys)
    }

    // With fewer entries than were asked they are all there is
    @Test
    fun fewerEntriesThanAskedAreAllOfThem() {
        val new = watching(1 to 30, 2 to 20).updated(listOf(latest(2, "CURRENT", 20)), asked = 3)!!
        assertEquals(setOf(2), new.marks.keys)
    }

    // When all that came is new, or nothing came for a copy that has titles, the whole lists are needed
    @Test
    fun whenTheLatestDoNotTellTheWholeListsAreNeeded() {
        val old = watching(1 to 10)
        assertNull(old.updated(listOf(latest(2, "CURRENT", 30), latest(3, "CURRENT", 20)), asked = 2))
        assertNull(old.updated(emptyList(), asked = 2))
    }

    // An answer that does not say the lists the user made leaves the title in the ones that had it
    @Test
    fun anAnswerWithoutTheOwnListsKeepsThem() {
        val old = watching(1 to 10).updated(listOf(latest(1, "CURRENT", 20, "Mine")), asked = 3)!!
        val unsaid = latest(1, "CURRENT", 30).apply { remove("customLists") }
        assertEquals(listOf(1), idsIn(old.updated(listOf(unsaid), asked = 3)!!, "Mine"))
    }

    // A deleted entry leaves the copy, and a list left with nothing leaves too
    @Test
    fun aDeletedEntryLeavesTheCopy() {
        val new = watching(1 to 10).without(entryId = 10)
        assertTrue(new.marks.isEmpty())
        assertEquals(0, new.root.getJSONObject("anime").getJSONArray("lists").length())
    }

    // The next episode counts as out once its time has passed
    @Test
    fun theNextEpisodeCountsOnceItsTimeHasPassed() {
        val next = JSONObject().put("episode", 5).put("airingAt", 100)
        assertEquals(4, AniShelvesParser.aired(next, nowSeconds = 99))
        assertEquals(5, AniShelvesParser.aired(next, nowSeconds = 100))
    }

    // A shelf has the states asked for, the touched last first, a title in two lists only once
    @Test
    fun aShelfHasItsStatesTheTouchedLastFirstAndEachTitleOnce() {
        val watching = listOf(entry(1, "CURRENT", progress = 3, updatedAt = 10), entry(2, "REPEATING", updatedAt = 30))
        val own = listOf(entry(1, "CURRENT", progress = 3, updatedAt = 10), entry(3, "PLANNING", updatedAt = 50))
        val shelf = snapshot(watching, own).shelf(manga = false, statuses = setOf("CURRENT", "REPEATING"), size = 20)
        assertEquals(listOf(2, 1), shelf.map { it.card.id })
        assertEquals(3, shelf.last().progress)
    }

    // What came, what left, what changed of state and what only moved on are told apart
    @Test
    fun theDifferenceTellsWhatCameLeftMovedAndChanged() {
        val old = snapshot(listOf(entry(1, "CURRENT", progress = 1), entry(2, "PLANNING"), entry(3, "CURRENT")))
        val new = snapshot(listOf(entry(1, "CURRENT", progress = 2), entry(2, "CURRENT"), entry(4, "PLANNING")))
        val diff = ListDiff.between(old, new)
        assertEquals(setOf(4), diff.added)
        assertEquals(setOf(3), diff.removed)
        assertEquals(setOf(2), diff.moved)
        assertEquals(setOf(1), diff.edited)
        assertTrue(diff.changesRecommended)
        assertTrue(diff.changesSequels)
    }

    // One more episode changes nothing of what is recommended or of the sequels
    @Test
    fun oneMoreEpisodeChangesNothingElse() {
        val diff = ListDiff.between(snapshot(listOf(entry(1, "CURRENT", progress = 1))), snapshot(listOf(entry(1, "CURRENT", progress = 2))))
        assertFalse(diff.changesRecommended)
        assertFalse(diff.changesSequels)
    }

    // Finishing a title may bring sequels
    @Test
    fun finishingATitleChangesTheSequels() {
        val diff = ListDiff.between(snapshot(listOf(entry(1, "CURRENT"))), snapshot(listOf(entry(1, "COMPLETED"))))
        assertTrue(diff.changesSequels)
    }

    // With no copy before there is nothing to compare with
    @Test
    fun withNoCopyBeforeNothingIsTakenAsChanged() {
        val diff = ListDiff.between(null, snapshot(listOf(entry(1, "COMPLETED"))))
        assertFalse(diff.changesRecommended)
        assertFalse(diff.changesSequels)
    }
}
