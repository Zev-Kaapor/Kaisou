package com.kaisou.app.core.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Tests of the marks that tell whether two pictures are the same art
class PosterTwinTest {
    // The mark of a picture of 60 by 90 pixels whose color comes from a function of where the pixel is
    private fun picture(color: (Int, Int) -> Int): PosterTwin.Mark {
        val width = 60
        val height = 90
        return PosterTwin.markOf(IntArray(width * height) { index -> color(index % width, index / width) }, width, height)
    }

    // A gray from 0 to 255 as a color of 0xAARRGGBB
    private fun gray(value: Int): Int = (0xFF shl 24) or (value shl 16) or (value shl 8) or value

    // The cells of a grid hold the mean color of the pixels in them
    @Test
    fun aGridHoldsTheMeanColorOfEachCell() {
        val means = PosterTwin.grid(intArrayOf(gray(0), gray(100), gray(200), gray(100)), 2, 2, 1, 1)
        assertEquals(100.0, means[0], 0.001)
        assertEquals(100.0, means[2], 0.001)
    }

    // A grid with more cells than pixels still has a mean for each cell
    @Test
    fun aGridWithMoreCellsThanPixelsStillFills() {
        val means = PosterTwin.grid(intArrayOf(gray(40)), 1, 1, 4, 6)
        assertEquals(4 * 6 * 3, means.size)
        assertTrue(means.all { it == 40.0 })
    }

    // The same art lit a little more is the closest of a few pictures that are not it
    @Test
    fun theSameArtLitMoreIsTheClosest() {
        val target = picture { x, y -> gray(x * 3 + y) }
        val lit = picture { x, y -> gray((x * 3 + y + 12).coerceAtMost(255)) }
        val across = picture { x, y -> gray(255 - (x * 3 + y)) }
        val stripes = picture { x, y -> gray(if ((x / 10 + y / 15) % 2 == 0) 220 else 30) }
        assertEquals(1, PosterTwin.choose(target, listOf(across, lit, stripes)))
    }

    // Nothing is chosen when every picture is far from the poster in color
    @Test
    fun nothingIsChosenWhenEveryPictureIsFar() {
        val black = picture { _, _ -> gray(0) }
        val white = picture { _, _ -> gray(255) }
        assertNull(PosterTwin.choose(black, listOf(white, white)))
    }

    // Nothing is chosen when there are no pictures to look at
    @Test
    fun nothingIsChosenFromNoPictures() {
        assertNull(PosterTwin.choose(picture { _, _ -> gray(10) }, emptyList()))
    }

    // Brightness does not change how two grids rise and fall together, and a grid that falls where the other rises is the opposite
    @Test
    fun correlationIgnoresBrightness() {
        val first = doubleArrayOf(1.0, 2.0, 3.0, 5.0)
        assertEquals(1.0, PosterTwin.correlation(first, doubleArrayOf(11.0, 12.0, 13.0, 15.0)), 0.0001)
        assertEquals(-1.0, PosterTwin.correlation(first, doubleArrayOf(-1.0, -2.0, -3.0, -5.0)), 0.0001)
    }
}
