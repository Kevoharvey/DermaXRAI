package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import com.codenytra.amme.dermaxrai.core.data.model.Medicine
import com.codenytra.amme.dermaxrai.core.data.model.Medicines
import java.io.IOException

private const val MEDICINE_DISCLAIMER = "Generic medicines approved for this condition in repoDB. General " +
    "information, not a prescription: ask a doctor or pharmacist before using any medicine."

/**
 * Looks up the generic medicines of one disease in the tables of the medicine/ folder
 * (built by notebook section 22, copied into the app by build.gradle.kts).
 */
object MedicineTable {

    /** The medicines for [label], or null when the tables could not be read. */
    fun medicinesFor(context: Context, label: String): Medicines? = try {
        val medicineRows = readTable(context, "disease_medicines.csv")
        val summaryRows = readTable(context, "disease_medicine_summary.csv")
        findMedicines(medicineRows, summaryRows, label)
    } catch (e: IOException) {
        android.util.Log.e("MedicineTable", "Could not read the medicine tables", e)
        null
    }

    private fun readTable(context: Context, name: String): List<Map<String, String>> =
        context.assets.open(name).bufferedReader().use { parseCsv(it.readLines()) }
}

/** Collects the medicines of one disease; the table is already sorted, most specific matches first. */
fun findMedicines(
    medicineRows: List<Map<String, String>>,
    summaryRows: List<Map<String, String>>,
    label: String
): Medicines {
    val items = medicineRows
        .filter { it["label"] == label }
        .map { Medicine(genericName = it.getValue("generic_name"), scope = it.getValue("scope")) }
    val summary = summaryRows.firstOrNull { it["label"] == label }

    // Same remark as the backend when the disease is in neither table
    val note = summary?.getValue("note")
        ?: if (items.isEmpty()) "No medicine table entry for this label." else ""
    return Medicines(label = label, items = items, note = note, disclaimer = MEDICINE_DISCLAIMER)
}

/** Turns CSV lines into one map per row: column name -> value. The first line has the column names. */
fun parseCsv(lines: List<String>): List<Map<String, String>> {
    val columns = splitCsvLine(lines.first())
    return lines.drop(1).filter { it.isNotEmpty() }.map { columns.zip(splitCsvLine(it)).toMap() }
}

/** Splits one line at its commas, except for commas between double quotes. */
private fun splitCsvLine(line: String): List<String> {
    val values = mutableListOf(StringBuilder())
    var insideQuotes = false
    for (character in line) {
        when {
            character == '"' -> insideQuotes = !insideQuotes
            character == ',' && !insideQuotes -> values.add(StringBuilder())
            else -> values.last().append(character)
        }
    }
    return values.map { it.toString() }
}
