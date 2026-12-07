package com.kaisou.app.features.user.data

// JSON
import org.json.JSONObject
// Tests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Reading of the statistics of a person
class UserStatsParserTest {
    // The ranges are ordered by where they start, the unknown last, and what is planned comes from the state
    @Test
    fun ordersTheRangesAndFindsWhatIsPlanned() {
        val kind = """{"count":3,"episodesWatched":40,"minutesWatched":900,
            "lengths":[{"length":null,"count":1},{"length":"101+","count":1},{"length":"7-16","count":5},{"length":"2-6","count":2}],
            "statuses":[{"status":"COMPLETED","count":3,"minutesWatched":900},{"status":"PLANNING","count":8,"minutesWatched":2880}]}"""
        val stats = UserStatsParser.parse(JSONObject("""{"User":{"statistics":{"anime":$kind,"manga":{}}}}"""))!!

        assertEquals(listOf("2-6", "7-16", "101+", null), stats.anime.lengths.map { it.key })
        assertEquals(2880, stats.anime.planned)
        assertEquals("PLANNING", stats.anime.statuses.first().key)
        assertEquals(40, stats.anime.consumed)
        assertEquals(0, stats.manga.count)
    }

    // The entries of a section keep who they are and what stands behind them, and the question carries the order
    @Test
    fun readsTheEntriesOfASection() {
        val answer = """{"User":{"statistics":{"anime":{"voiceActors":[
            {"voiceActor":{"id":7,"name":{"userPreferred":"A"},"image":{"large":"a.png"}},"count":9,"meanScore":60,"minutesWatched":10,"mediaIds":[1,2],"characterIds":[3]},
            {"voiceActor":{"id":8,"name":{"userPreferred":"B"}},"count":4,"meanScore":90,"minutesWatched":50,"mediaIds":[]}]}}}}"""
        val found = UserStatsParser.entries(JSONObject(answer), StatSection.VoiceActors, manga = false)!!

        assertEquals(listOf(1, 2), found.first().titles)
        assertEquals(listOf(3), found.first().characters)
        assertNull(found.last().image)
        assertEquals(listOf("A", "B"), found.map { it.name })
        assertTrue("MEAN_SCORE_DESC" in UserStatsParser.query(StatSection.Staff, true, StatSort.Score))
    }

    // An answer with no person gives nothing
    @Test
    fun givesNothingWithoutAPerson() = assertNull(UserStatsParser.parse(JSONObject()))
}
