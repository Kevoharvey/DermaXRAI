package com.codenytra.amme.dermaxrai.core.data.local

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Width and height of the model's input. */
const val MODEL_SIZE = 224

/** The colour around photos that are not square: (124, 116, 104), as in training. */
private val PAD_COLOR = intArrayOf(124, 116, 104)

/** Pillow stores its weights as whole numbers, multiplied by 2^22. */
private const val WEIGHT_BITS = 22

/** The old pixels that make one new pixel: [values] are the weights of pixel [first] and the ones after it. */
private class PixelWeights(val first: Int, val values: IntArray)

/**
 * Resizes a photo to fit in a 224 x 224 square and pads the rest, as `preprocess` in
 * model/dermaxrai_predictor.py does with Pillow's `ImageOps.pad(..., BILINEAR)`.
 *
 * Android's own resize gives slightly different pixels, and the model was trained on Pillow's,
 * so the same steps are repeated here: first the width, then the height, rounding after each.
 *
 * [readRow] fills an array with one row of the photo, one 0xAARRGGBB number per pixel.
 * Returns the RGB values from 0 to 255, row by row, ready for the model.
 */
fun padAndResize(width: Int, height: Int, readRow: (Int, IntArray) -> Unit): FloatArray {
    // The longest side becomes 224; the other side keeps the shape of the photo
    var newWidth = MODEL_SIZE
    var newHeight = MODEL_SIZE
    if (width > height) {
        newHeight = max(1, round(height.toDouble() / width * MODEL_SIZE).toInt())
    } else if (height > width) {
        newWidth = max(1, round(width.toDouble() / height * MODEL_SIZE).toInt())
    }

    // Step 1: change the width of every row
    val columnWeights = pixelWeights(width, newWidth)
    val narrow = IntArray(newWidth * height * 3)
    val row = IntArray(width)
    for (y in 0 until height) {
        readRow(y, row)
        for (x in 0 until newWidth) {
            val weights = columnWeights[x]
            var red = 1 shl (WEIGHT_BITS - 1)
            var green = red
            var blue = red
            for (i in weights.values.indices) {
                val pixel = row[weights.first + i]
                red += (pixel shr 16 and 255) * weights.values[i]
                green += (pixel shr 8 and 255) * weights.values[i]
                blue += (pixel and 255) * weights.values[i]
            }
            val position = (y * newWidth + x) * 3
            narrow[position] = toPixelValue(red)
            narrow[position + 1] = toPixelValue(green)
            narrow[position + 2] = toPixelValue(blue)
        }
    }

    // Start with a square filled with the padding colour
    val square = FloatArray(MODEL_SIZE * MODEL_SIZE * 3) { PAD_COLOR[it % 3].toFloat() }
    val left = round((MODEL_SIZE - newWidth) * 0.5).toInt()
    val top = round((MODEL_SIZE - newHeight) * 0.5).toInt()

    // Step 2: change the height, and write the photo in the middle of the square
    val rowWeights = pixelWeights(height, newHeight)
    for (y in 0 until newHeight) {
        val weights = rowWeights[y]
        for (x in 0 until newWidth) {
            for (color in 0..2) {
                var sum = 1 shl (WEIGHT_BITS - 1)
                for (i in weights.values.indices) {
                    sum += narrow[((weights.first + i) * newWidth + x) * 3 + color] * weights.values[i]
                }
                square[((top + y) * MODEL_SIZE + left + x) * 3 + color] = toPixelValue(sum).toFloat()
            }
        }
    }
    return square
}

/** For every new pixel, which old pixels to mix and how much of each (Pillow's bilinear filter). */
private fun pixelWeights(oldSize: Int, newSize: Int): List<PixelWeights> {
    val scale = oldSize.toDouble() / newSize
    val reach = max(scale, 1.0)
    return List(newSize) { index ->
        // The old pixels around the centre of the new pixel
        val center = (index + 0.5) * scale
        val first = max((center - reach + 0.5).toInt(), 0)
        val end = min((center + reach + 0.5).toInt(), oldSize)

        // Closer pixels count more; the weights add up to 1
        val weights = DoubleArray(end - first) { max(0.0, 1 - abs((first + it - center + 0.5) / reach)) }
        val total = weights.sum()
        PixelWeights(first, IntArray(weights.size) { (0.5 + weights[it] / total * (1 shl WEIGHT_BITS)).toInt() })
    }
}

/** Removes the 2^22 factor and keeps the value between 0 and 255. */
private fun toPixelValue(sum: Int): Int = (sum shr WEIGHT_BITS).coerceIn(0, 255)
