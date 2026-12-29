package com.codenytra.amme.dermaxrai

import com.codenytra.amme.dermaxrai.core.data.local.findMedicines
import com.codenytra.amme.dermaxrai.core.data.local.parseCsv
import com.codenytra.amme.dermaxrai.core.data.model.Medicine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the medicine lookup with the real tables of the repository. */
class MedicineTableTest {
    private val folder = File("../../../medicine")
    private val medicineRows = parseCsv(File(folder, "disease_medicines.csv").readLines())
    private val summaryRows = parseCsv(File(folder, "disease_medicine_summary.csv").readLines())

    @Test
    fun acneHasItsMedicinesInOrder() {
        val medicines = findMedicines(medicineRows, summaryRows, "acne")
        assertEquals(19, medicines.items.size)
        assertEquals(Medicine("Adapalene", "exact"), medicines.items.first())
        assertEquals("", medicines.note)
    }

    @Test
    fun diseaseWithoutMedicinesExplainsWhy() {
        val medicines = findMedicines(medicineRows, summaryRows, "bullous pemphigoid")
        assertTrue(medicines.items.isEmpty())
        assertTrue(medicines.note.startsWith("No bullous pemphigoid indication in repoDB"))
    }

    @Test
    fun everyClassOfTheModelIsInTheTable() {
        val labels = File("src/main/assets/skin_classes.txt").readLines()
        assertEquals(20, labels.size)
        for (label in labels) assertTrue(label, summaryRows.any { it["label"] == label })
    }
}
