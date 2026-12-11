package com.codenytra.amme.dermaxrai.core.data.remote

import android.content.Context
import android.net.Uri
import com.codenytra.amme.dermaxrai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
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

/** One generic medicine from the repoDB table, e.g. "Adapalene" with scope "exact". */
data class Medicine(
    val genericName: String,
    /** How close the repoDB condition is to the disease: "exact", "related" or "broader". */
    val scope: String
)

/** The generic medicines for the top class (built by notebook section 22, looked up by the server). */
data class Medicines(
    /** The class these medicines are for: always the most likely one. */
    val label: String,
    /** Most specific first: exact, then related, then broader. Can be empty. */
    val items: List<Medicine>,
    /** Why the list is empty (or a remark about it); empty text when there is nothing to say. */
    val note: String,
    val disclaimer: String
)

/** The backend's answer for one photo (backend/server.py, POST /predict). */
data class ScanResult(
    val scanId: String,
    /** Most likely class first. */
    val predictions: List<Prediction>,
    val disclaimer: String,
    /** Null when the server has no medicine tables. */
    val medicines: Medicines?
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
            disclaimer = json.optString("disclaimer"),
            medicines = parseMedicines(json.optJSONObject("medicines"))
        )
    }

    /** Reads the "medicines" object; the server sends null when it has no medicine tables. */
    private fun parseMedicines(json: JSONObject?): Medicines? {
        if (json == null) return null

        // Each item is one generic medicine and how closely it matches the disease
        val items = json.optJSONArray("items") ?: JSONArray()
        val medicines = (0 until items.length()).map { index ->
            val item = items.getJSONObject(index)
            Medicine(
                genericName = item.getString("generic_name"),
                scope = item.optString("scope")
            )
        }
        return Medicines(
            label = json.optString("label"),
            items = medicines,
            note = json.optString("note"),
            disclaimer = json.optString("disclaimer")
        )
    }
}
