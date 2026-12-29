package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import android.net.Uri
import com.codenytra.amme.dermaxrai.core.data.model.Prediction
import com.codenytra.amme.dermaxrai.core.data.model.ScanException
import com.codenytra.amme.dermaxrai.core.data.model.ScanResult
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.LiteRtException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.round

/**
 * Runs the skin-disease model on the phone. The photo never leaves the device.
 *
 * The model file (assets/skin_model.tflite) holds the two ConvNeXt networks of the backend and
 * their average. It is made by model/convert_to_litert.py and is not in git, because of its size.
 */
object SkinClassifier {
    private const val MODEL_FILE = "skin_model.tflite"
    private const val CLASSES_FILE = "skin_classes.txt"
    private const val DISCLAIMER = "Research model, not a medical diagnosis. Consult a dermatologist."

    /** One photo at a time: the model needs a lot of memory. */
    private val lock = Mutex()

    /** Analyses the photo at [image] and returns the [topK] most likely classes. */
    suspend fun analyze(context: Context, image: Uri, topK: Int = 3): ScanResult = withContext(Dispatchers.Default) {
        val probabilities = lock.withLock { probabilities(context, image) }
        val labels = context.assets.open(CLASSES_FILE).bufferedReader().use { it.readLines() }

        // Most likely class first, with four decimals like the backend
        val predictions = labels.indices
            .sortedByDescending { probabilities[it] }
            .take(topK)
            .map { index ->
                Prediction(
                    label = labels[index],
                    displayName = labels[index].replaceFirstChar { it.uppercase() },
                    probability = round(probabilities[index] * 10_000.0) / 10_000.0
                )
            }

        ScanResult(
            scanId = UUID.randomUUID().toString().take(8).uppercase(),
            predictions = predictions,
            disclaimer = DISCLAIMER,
            // Only for the top class: the lookup follows the single most likely disease
            medicines = MedicineTable.medicinesFor(context, predictions.first().label)
        )
    }

    /** One probability per class, in the order of assets/skin_classes.txt. */
    fun probabilities(context: Context, image: Uri): FloatArray {
        val photo = readPhoto(context, image)
        val pixels = padAndResize(photo.width, photo.height) { y, row ->
            photo.getPixels(row, 0, photo.width, 0, y, photo.width, 1)
        }
        return runModel(context, pixels)
    }

    /** Loads the model, runs it once and closes it again, so it does not keep the memory. */
    private fun runModel(context: Context, pixels: FloatArray): FloatArray = try {
        CompiledModel.create(context.assets, MODEL_FILE, CompiledModel.Options(Accelerator.CPU)).use { model ->
            val inputs = model.createInputBuffers()
            val outputs = model.createOutputBuffers()
            inputs[0].writeFloat(pixels)
            model.run(inputs, outputs)
            val result = outputs[0].readFloat()
            (inputs + outputs).forEach { it.close() }
            result
        }
    } catch (e: LiteRtException) {
        android.util.Log.e("SkinClassifier", "The model could not run (is assets/$MODEL_FILE there?)", e)
        throw ScanException(ScanException.Reason.MODEL, "The model could not run", e)
    }
}
