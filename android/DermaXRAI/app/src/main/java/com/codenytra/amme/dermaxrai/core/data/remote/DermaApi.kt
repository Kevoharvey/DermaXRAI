package com.codenytra.amme.dermaxrai.core.data.remote

import android.content.Context
import android.net.Uri
import com.codenytra.amme.dermaxrai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One class from the model, e.g. "Melanoma" with probability 0.62. */
data class Prediction(
    val label: String,
    val displayName: String,
    val probability: Double
)

/** The backend's answer for one photo (backend/server.py, POST /predict). */
data class ScanResult(
    val scanId: String,
    /** Most likely class first. */
    val predictions: List<Prediction>,
    val disclaimer: String
)

class ScanException(val reason: Reason, message: String) : Exception(message) {
    enum class Reason {
        /** The photo could not be read on the phone. */
        NO_IMAGE,
        /** The server could not be reached. */
        NETWORK,
        /** The server refused the photo (not an image, too large...). The message comes from the server. */
        BAD_IMAGE,
        /** The server failed or answered something unexpected. */
        SERVER
    }
}

/**
 * Client for the DermaXRAI backend.
 *
 * The server address is BuildConfig.API_BASE_URL, set in app/build.gradle.kts from
 * `dermaxrai.apiUrl` in local.properties (default: the computer running the emulator).
 */
object DermaApi {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 60_000 // the model runs on the server's CPU; leave room for a slow first call

    /** Sends the photo at [image] to the server and returns the [topK] most likely classes. */
    suspend fun analyze(context: Context, image: Uri, topK: Int = 3): ScanResult = withContext(Dispatchers.IO) {
        val bytes = readImage(context, image)

        // The photo is sent as it is (no re-encoding), so the server sees the same EXIF rotation
        // and colour profile as the training images had.
        val url = URL("${BuildConfig.API_BASE_URL.trimEnd('/')}/predict?top_k=$topK")
        val connection = try {
            url.openConnection() as HttpURLConnection
        } catch (e: IOException) {
            android.util.Log.e("DermaApi", "Request to $url failed", e)
            throw ScanException(ScanException.Reason.NETWORK, e.message ?: "Network error")
        }
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.setRequestProperty("Content-Type", context.contentResolver.getType(image) ?: "image/jpeg")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(bytes) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).getString("detail") }.getOrNull()
                val reason = when (code) {
                    400, 413, 415 -> ScanException.Reason.BAD_IMAGE
                    else -> ScanException.Reason.SERVER
                }
                throw ScanException(reason, detail ?: "Server error $code")
            }
            parse(body)
        } catch (e: IOException) {
            android.util.Log.e("DermaApi", "Request to $url failed", e)
            throw ScanException(ScanException.Reason.NETWORK, e.message ?: "Network error")
        } catch (e: JSONException) {
            throw ScanException(ScanException.Reason.SERVER, "Unexpected answer from the server")
        } finally {
            connection.disconnect()
        }
    }

    private fun readImage(context: Context, image: Uri): ByteArray {
        val bytes = try {
            context.contentResolver.openInputStream(image)?.use { it.readBytes() }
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

    private fun parse(body: String): ScanResult {
        val json = JSONObject(body)
        val items = json.getJSONArray("predictions")
        val predictions = (0 until items.length()).map { index ->
            val item = items.getJSONObject(index)
            val label = item.getString("label")
            Prediction(
                label = label,
                displayName = item.optString("display_name", label),
                probability = item.getDouble("probability")
            )
        }
        return ScanResult(
            scanId = json.getString("scan_id"),
            predictions = predictions,
            disclaimer = json.optString("disclaimer")
        )
    }
}
