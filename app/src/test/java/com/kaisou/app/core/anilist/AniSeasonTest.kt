package com.kaisou.app.core.anilist

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

// Tests of the seasons of AniList: which one a day belongs to and the ones around it
class AniSeasonTest {
    // December belongs to the winter of the next year, and the season before it is the fall that is still airing
    @Test
    fun decemberBelongsToTheWinterOfTheNextYearAndTheSeasonBeforeIsTheFall() {
        val season = AniSeason.of(LocalDate.of(2026, 12, 4))
        assertEquals(AniSeason("WINTER", 2027), season)
        assertEquals(AniSeason("FALL", 2026), season.previous())
    }

    // Going back and then forward gives the same season, for every season of a year
    @Test
    fun goingBackAndThenForwardGivesTheSameSeason() {
        listOf(1, 4, 7, 10).map { AniSeason.of(LocalDate.of(2026, it, 1)) }.forEach { season ->
            assertEquals(season, season.previous().next())
        }
    }
}
