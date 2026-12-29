package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.codenytra.amme.dermaxrai.core.data.model.ScanException
import java.io.ByteArrayInputStream
import java.io.IOException

/** Larger photos are read at half size (or less) so that they fit in memory. */
private const val MAX_PIXELS = 25_000_000L

/**
 * Reads the photo at [uri] the same way as `load_image` in model/dermaxrai_predictor.py:
 * colours in sRGB, transparent parts on white, and turned upright.
 */
fun readPhoto(context: Context, uri: Uri): Bitmap {
    val bytes = readBytes(context, uri)

    // First read only the size of the photo
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) throw badImage()

    // Halve the size until the photo is small enough
    var sample = 1
    while (options.outWidth.toLong() * options.outHeight / (sample * sample) > MAX_PIXELS) sample *= 2

    // Read the pixels; Android converts them from the photo's colour profile to sRGB
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    options.inPreferredConfig = Bitmap.Config.ARGB_8888
    options.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    val photo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw badImage()

    return turnUpright(putOnWhite(photo), bytes)
}

private fun badImage() = ScanException(ScanException.Reason.BAD_IMAGE, "Not a readable image")

private fun readBytes(context: Context, uri: Uri): ByteArray {
    val bytes = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }
    if (bytes == null || bytes.isEmpty()) {
        throw ScanException(ScanException.Reason.NO_IMAGE, "Could not read the photo")
    }
    return bytes
}

/** Draws a photo with transparent parts on a white background. */
private fun putOnWhite(photo: Bitmap): Bitmap {
    if (!photo.hasAlpha()) return photo
    val result = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(photo, 0f, 0f, null)
    return result
}

/** Cameras often save the photo sideways and store the rotation in the EXIF data; apply it here. */
private fun turnUpright(photo: Bitmap, bytes: ByteArray): Bitmap {
    val orientation = try {
        ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (e: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    // Turn the photo by this many degrees; some values also mirror it
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90f
        ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f
        ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270f
        else -> 0f
    }
    val mirrored = orientation in listOf(
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL, ExifInterface.ORIENTATION_FLIP_VERTICAL,
        ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE
    )
    if (degrees == 0f && !mirrored) return photo

    val matrix = Matrix()
    matrix.postRotate(degrees)
    if (mirrored) matrix.postScale(-1f, 1f)
    return Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, matrix, false)
}
