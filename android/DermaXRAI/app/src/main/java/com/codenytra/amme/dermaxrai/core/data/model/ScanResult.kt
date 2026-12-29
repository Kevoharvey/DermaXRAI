package com.codenytra.amme.dermaxrai.core.data.model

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

/** The generic medicines for the top class (built by notebook section 22, looked up by MedicineTable). */
data class Medicines(
    /** The class these medicines are for: always the most likely one. */
    val label: String,
    /** Most specific first: exact, then related, then broader. Can be empty. */
    val items: List<Medicine>,
    /** Why the list is empty (or a remark about it); empty text when there is nothing to say. */
    val note: String,
    val disclaimer: String
)

/** The answer for one photo; the same content as the backend's POST /predict. */
data class ScanResult(
    val scanId: String,
    /** Most likely class first. */
    val predictions: List<Prediction>,
    val disclaimer: String,
    /** Null when the medicine tables could not be read. */
    val medicines: Medicines?
)

class ScanException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason {
        /** The photo could not be opened. */
        NO_IMAGE,
        /** The file is not an image this phone can read. */
        BAD_IMAGE,
        /** The model could not be loaded or run. */
        MODEL
    }
}
