package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One case text, e.g. label "psoriasis" and a description from a medical book. */
data class SkinCase(val id: Int, val label: String, val text: String)

/**
 * Finds the cases that fit a question by meaning, not only by equal words.
 *
 * The embedding model (EmbeddingGemma for Biomedicine) turns a text into 768 numbers; texts with a similar meaning get similar numbers.
 * The numbers of all cases were made on a computer by model/make_case_database.py and are stored in
 * assets/cases.db. On the phone only the question is turned into numbers.
 */
class CaseSearch(private val context: Context) {
    private var engine: EmbeddingEngine? = null
    private var database: SQLiteDatabase? = null
    private val lock = Mutex()

    /** The [count] best cases for [text]. With [labels], only cases of these diseases are searched. */
    suspend fun find(text: String, labels: List<String>, count: Int = CASES_IN_PROMPT): List<SkinCase> =
        withContext(Dispatchers.Default) {
            lock.withLock {
                val question = embed(text)
                bestCases(question, labels, count)
            }
        }

    /** Turns the question into numbers. The words in front are the ones the model was trained with. */
    private fun embed(text: String): FloatArray {
        val loaded = engine ?: EmbeddingEngine(
            EmbeddingEngineConfig(
                modelPath = ModelFiles.unpack(context, MODEL_FILE).path,
                backend = Backend.CPU(),
                cacheDir = context.cacheDir.path
            )
        ).also {
            it.initialize()
            engine = it
        }
        val input = InputData.Text("task: search result | query: ${text.trim()}")
        return loaded.computeEmbedding(listOf(input), EmbeddingOptions(normalize = true)).embedding
    }

    /** Compares the question with every case and keeps the closest ones. */
    private fun bestCases(question: FloatArray, labels: List<String>, count: Int): List<SkinCase> {
        val db = database ?: SQLiteDatabase.openDatabase(
            ModelFiles.unpack(context, DATABASE_FILE).path, null, SQLiteDatabase.OPEN_READONLY
        ).also { database = it }

        // First only the numbers, then the texts of the winners
        val scores = mutableListOf<Pair<Int, Float>>()
        val filter = if (labels.isEmpty()) "" else "WHERE label IN (${labels.joinToString(",") { "?" }})"
        db.rawQuery("SELECT id, vector FROM cases $filter", labels.toTypedArray()).use { rows ->
            while (rows.moveToNext()) scores.add(rows.getInt(0) to similarity(question, rows.getBlob(1)))
        }
        return scores.sortedByDescending { it.second }.take(count).map { (id, _) -> readCase(db, id) }
    }

    private fun readCase(db: SQLiteDatabase, id: Int): SkinCase =
        db.rawQuery("SELECT label, text FROM cases WHERE id = ?", arrayOf(id.toString())).use { row ->
            row.moveToFirst()
            SkinCase(id, row.getString(0), row.getString(1))
        }

    /** Frees the memory, after the running search has stopped. */
    suspend fun close() = lock.withLock {
        engine?.close()
        database?.close()
        engine = null
        database = null
    }

    private companion object {
        const val MODEL_FILE = "embeddinggemma-biomed-text-270m.litertlm"
        const val DATABASE_FILE = "cases.db"
        const val CASES_IN_PROMPT = 6
    }
}

/**
 * How similar a question and a case are: higher is closer. The case numbers are stored as one byte each
 * (-127 to 127), all scaled by the same amount, so the order of the cases stays right.
 */
fun similarity(question: FloatArray, case: ByteArray): Float {
    var sum = 0f
    for (i in question.indices) sum += question[i] * case[i]
    return sum
}
