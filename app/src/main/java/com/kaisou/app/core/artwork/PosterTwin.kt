package com.kaisou.app.core.artwork

// Android images
import android.graphics.BitmapFactory
// Coroutines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
// Networking
import java.net.HttpURLConnection
import java.net.URL
// Math
import kotlin.math.abs
import kotlin.math.sqrt

// Finds the sharp twin of a poster: the same art among the posters of the series, in a size the season lacks
object PosterTwin {
    // The mean color of a picture over three grids of cells, which is what two copies of the same art share
    class Mark(val fine: DoubleArray, val coarse: DoubleArray, val shape: DoubleArray)

    // The grids of cells, columns by rows: the fine one for the color, the coarse one to check it, the one of the shape in gray
    private const val FineColumns = 8
    private const val FineRows = 12
    private const val CoarseColumns = 4
    private const val CoarseRows = 6
    private const val ShapeColumns = 12
    private const val ShapeRows = 18

    // How much two pictures may differ in color, from 0 to 1, and how many of the closest the other two grids have to agree with
    private const val MaxDifference = 0.15
    private const val Agreeing = 8

    // How many pictures are downloaded at once, how long one may take, and how much the poster is cut down when it is read
    private const val AtOnce = 8
    private const val TimeoutMillis = 8_000
    private const val PosterSample = 2

    // How much each color counts in the brightness of a point, over a thousand, and the highest value of a color
    private const val Red = 299
    private const val Green = 587
    private const val Blue = 114
    private const val Thousand = 1000
    private const val Brightest = 255.0

    // The address of the candidate that looks most like the poster, null when the grids do not agree on one
    suspend fun find(poster: String, candidates: List<GalleryImage>): String? = withContext(Dispatchers.IO) {
        val target = markOf(poster, PosterSample) ?: return@withContext null
        val marked = candidates.chunked(AtOnce).flatMap { group ->
            coroutineScope { group.map { image -> async { markOf(image.thumbnail, 1)?.let { image to it } } }.awaitAll().filterNotNull() }
        }
        choose(target, marked.map { it.second })?.let { marked[it].first.url }
    }

    // The place of the candidate that is the closest in color, when the closest in the other two grids are also among the near ones
    internal fun choose(target: Mark, marks: List<Mark>): Int? {
        if (marks.isEmpty()) return null
        val fine = marks.map { difference(target.fine, it.fine) }
        val best = fine.indices.minBy { fine[it] }
        if (fine[best] > MaxDifference) return null
        val coarse = marks.map { difference(target.coarse, it.coarse) }
        val shape = marks.map { 1 - correlation(target.shape, it.shape) }
        return best.takeIf { it in nearest(coarse) && it in nearest(shape) }
    }

    // The places of the smallest values, in the order of the list when two are equal
    private fun nearest(values: List<Double>): List<Int> = values.indices.sortedBy { values[it] }.take(Agreeing)

    // The mark of a picture from its pixels, each a color of 0xAARRGGBB
    internal fun markOf(pixels: IntArray, width: Int, height: Int): Mark {
        val fine = grid(pixels, width, height, FineColumns, FineRows)
        val coarse = grid(pixels, width, height, CoarseColumns, CoarseRows)
        val colors = grid(pixels, width, height, ShapeColumns, ShapeRows)
        val shape = DoubleArray(ShapeColumns * ShapeRows) { cell ->
            (colors[cell * 3] * Red + colors[cell * 3 + 1] * Green + colors[cell * 3 + 2] * Blue) / Thousand
        }
        return Mark(fine, coarse, shape)
    }

    // The mean red, green and blue of each cell of a grid, the cells cut by whole divisions and at least one pixel wide
    internal fun grid(pixels: IntArray, width: Int, height: Int, columns: Int, rows: Int): DoubleArray {
        val means = DoubleArray(columns * rows * 3)
        for (row in 0 until rows) {
            val top = row * height / rows
            val bottom = maxOf((row + 1) * height / rows, top + 1)
            for (column in 0 until columns) {
                val left = column * width / columns
                val right = maxOf((column + 1) * width / columns, left + 1)
                var red = 0L
                var green = 0L
                var blue = 0L
                for (y in top until bottom) {
                    for (x in left until right) {
                        val color = pixels[y * width + x]
                        red += (color shr 16) and 0xFF
                        green += (color shr 8) and 0xFF
                        blue += color and 0xFF
                    }
                }
                val count = ((bottom - top) * (right - left)).toDouble()
                val at = (row * columns + column) * 3
                means[at] = red / count
                means[at + 1] = green / count
                means[at + 2] = blue / count
            }
        }
        return means
    }

    // The mean difference between two grids, from 0 for the same to 1 for black against white
    internal fun difference(first: DoubleArray, second: DoubleArray): Double {
        var total = 0.0
        for (index in first.indices) total += abs(first[index] - second[index])
        return total / first.size / Brightest
    }

    // How much two grids rise and fall together, from -1 to 1, whatever their brightness
    internal fun correlation(first: DoubleArray, second: DoubleArray): Double {
        val firstMean = first.average()
        val secondMean = second.average()
        var both = 0.0
        var firstSquares = 0.0
        var secondSquares = 0.0
        for (index in first.indices) {
            val a = first[index] - firstMean
            val b = second[index] - secondMean
            both += a * b
            firstSquares += a * a
            secondSquares += b * b
        }
        val scale = sqrt(firstSquares * secondSquares)
        return if (scale == 0.0) 0.0 else both / scale
    }

    // Downloads a picture and gives its mark, null when it could not be read
    private fun markOf(address: String, sample: Int): Mark? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TimeoutMillis
            connection.readTimeout = TimeoutMillis
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            markOf(pixels, bitmap.width, bitmap.height).also { bitmap.recycle() }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
