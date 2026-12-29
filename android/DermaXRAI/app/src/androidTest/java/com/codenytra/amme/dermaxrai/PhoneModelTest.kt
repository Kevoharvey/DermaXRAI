package com.codenytra.amme.dermaxrai

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codenytra.amme.dermaxrai.core.data.local.SkinClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * The phone must give the same probabilities as the backend for the same photo files.
 *
 * Make the photos and the backend's answers first (they are not in git):
 *     python model/make_phone_test.py
 * Without them this test is skipped.
 */
@RunWith(AndroidJUnit4::class)
class PhoneModelTest {

    @Test
    fun phoneMatchesBackend() {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("backend_answers.csv" in testAssets.list("").orEmpty())

        // Every line: file name, then the backend's 20 probabilities
        val lines = testAssets.open("backend_answers.csv").bufferedReader().use { it.readLines() }
        var largestDifference = 0f
        for (line in lines) {
            val name = line.substringBefore(",")
            val expected = line.substringAfter(",").split(",").map { it.toFloat() }

            // Copy the photo to a file, as the camera does, and analyse it
            val file = File(app.cacheDir, name)
            testAssets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
            val started = System.currentTimeMillis()
            val actual = SkinClassifier.probabilities(app, Uri.fromFile(file))
            val seconds = (System.currentTimeMillis() - started) / 1000.0
            file.delete()

            // Same most likely class, and nearly the same probabilities
            val difference = expected.indices.maxOf { abs(expected[it] - actual[it]) }
            largestDifference = maxOf(largestDifference, difference)
            Log.i("PhoneModelTest", "$name difference $difference in $seconds s")
            assertTrue("$name differs by $difference", difference < 0.03f)
            val best = expected.sortedDescending()
            if (best[0] - best[1] > 0.03f) {
                assertEquals(name, expected.indexOf(expected.max()), actual.toList().indexOf(actual.max()))
            }
        }
        Log.i("PhoneModelTest", "${lines.size} photos, largest difference $largestDifference")
    }
}
