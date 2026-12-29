package com.codenytra.amme.dermaxrai

import com.codenytra.amme.dermaxrai.core.data.local.ChatTurn
import com.codenytra.amme.dermaxrai.core.data.local.ScanFinding
import com.codenytra.amme.dermaxrai.core.data.local.SkinCase
import com.codenytra.amme.dermaxrai.core.data.local.buildPrompt
import com.codenytra.amme.dermaxrai.core.data.local.caseQuery
import com.codenytra.amme.dermaxrai.core.data.local.diseasesIn
import com.codenytra.amme.dermaxrai.core.data.local.similarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPromptTest {
    private val findings = listOf(ScanFinding("eczema", 90), ScanFinding("psoriasis", 4), ScanFinding("scabies", 2))

    // "It" means the most likely disease of the photo
    @Test
    fun vagueQuestionIsAboutTheTopDisease() {
        val query = caseQuery("Is it contagious?", emptyList(), findings)
        assertEquals("eczema: Is it contagious?", query.text)
        assertEquals(listOf("eczema", "psoriasis", "scabies"), query.labels)
    }

    // A disease that is not in the photo result is searched too
    @Test
    fun namedDiseaseIsSearchedToo() {
        val query = caseQuery("What do shingles look like?", emptyList(), findings)
        assertEquals("What do shingles look like?", query.text)
        assertTrue("herpes zoster" in query.labels)
    }

    // After a question about scabies, "it" means scabies
    @Test
    fun followUpKeepsTheDiseaseOfTheQuestionBefore() {
        val history = listOf(ChatTurn("What does scabies look like?", "Small bumps [1]."))
        assertEquals("What does scabies look like? Is it contagious?", caseQuery("Is it contagious?", history, findings).text)
    }

    // Without a photo every disease is searched
    @Test
    fun withoutPhotoEverythingIsSearched() {
        assertEquals(emptyList<String>(), caseQuery("Is acne contagious?", emptyList(), emptyList()).labels)
    }

    @Test
    fun onlyWholeWordsAreDiseaseNames() {
        assertEquals(listOf("nevus"), diseasesIn("Are moles dangerous?"))
        assertEquals(emptyList<String>(), diseasesIn("What is a molecule?"))
    }

    // The numbers in the prompt must match the case list on the screen
    @Test
    fun promptNumbersTheCases() {
        val cases = listOf(SkinCase(7, "eczema", "First text."), SkinCase(9, "eczema", "Second text."))
        val prompt = buildPrompt(" Why does it itch? ", findings, cases)
        assertTrue(prompt.contains("eczema 90%, psoriasis 4%"))
        assertTrue(prompt.contains("[1] eczema: First text.\n[2] eczema: Second text.\n"))
        assertTrue(prompt.endsWith("Question: Why does it itch?"))
    }

    @Test
    fun closerCaseScoresHigher() {
        val question = floatArrayOf(1f, 0f)
        assertTrue(similarity(question, byteArrayOf(100, 0)) > similarity(question, byteArrayOf(-100, 20)))
    }
}
