package com.codenytra.amme.dermaxrai

import com.codenytra.amme.dermaxrai.core.data.local.MODEL_SIZE
import com.codenytra.amme.dermaxrai.core.data.local.padAndResize
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The resize must give exactly the pixels that Pillow gives in the backend.
 * The expected numbers come from `preprocess` in model/dermaxrai_predictor.py for the same drawn pictures.
 */
class PillowResizeTest {

    @Test
    fun widePhotoMatchesPillow() = check(500, 301, 18356701, 9239563697, listOf(163, 102, 142), listOf(124, 116, 104))

    @Test
    fun smallTallPhotoMatchesPillow() = check(97, 150, 18393097, 9252224652, listOf(49, 50, 234), listOf(124, 116, 104))

    @Test
    fun photoOfTheRightSizeStaysTheSame() = check(224, 224, 19051520, 9590920056, listOf(96, 0, 96), listOf(0, 0, 0))

    private fun check(width: Int, height: Int, sum: Long, weightedSum: Long, middle: List<Int>, corner: List<Int>) {
        // Draw a colourful pattern instead of using a photo
        val pixels = padAndResize(width, height) { y, row ->
            for (x in 0 until width) {
                val red = (x * 7 + y * 3) % 256
                val green = (x * y) % 256
                val blue = (x * 13 + y * 29) % 256
                row[x] = (255 shl 24) or (red shl 16) or (green shl 8) or blue
            }
        }.map { it.toInt() }

        // The weighted sum changes when a pixel has another value or another place
        assertEquals(MODEL_SIZE * MODEL_SIZE * 3, pixels.size)
        assertEquals(sum, pixels.sumOf { it.toLong() })
        assertEquals(weightedSum, pixels.indices.sumOf { pixels[it].toLong() * (it % 1009) })
        val middlePosition = (112 * MODEL_SIZE + 112) * 3
        assertEquals(middle, pixels.subList(middlePosition, middlePosition + 3))
        assertEquals(corner, pixels.subList(0, 3))
    }
}
