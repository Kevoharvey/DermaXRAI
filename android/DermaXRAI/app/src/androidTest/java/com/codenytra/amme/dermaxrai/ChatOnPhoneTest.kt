package com.codenytra.amme.dermaxrai

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.codenytra.amme.dermaxrai.core.data.local.CaseSearch
import com.codenytra.amme.dermaxrai.core.data.local.ChatModel
import com.codenytra.amme.dermaxrai.core.data.local.ModelFiles
import com.codenytra.amme.dermaxrai.core.data.local.ScanFinding
import com.codenytra.amme.dermaxrai.core.data.local.buildPrompt
import com.codenytra.amme.dermaxrai.core.data.local.caseQuery
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The case search and Gemma on the phone. Skipped when their files, which are not in git, are missing. */
@RunWith(AndroidJUnit4::class)
class ChatOnPhoneTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val findings = listOf(ScanFinding("eczema", 90), ScanFinding("psoriasis", 4), ScanFinding("scabies", 2))

    @Test
    fun searchFindsCasesOfTheRightDisease() = runBlocking {
        assumeTrue("cases.db" in app.assets.list("").orEmpty())
        val search = CaseSearch(app)
        try {
            // Question without a photo -> the disease its cases must be about
            val questions = mapOf(
                "How can I tell molluscum bumps from genital warts?" to "molluscum contagiosum",
                "White patches on my hands where the colour is gone" to "vitiligo",
                "How do I know if a mole is melanoma?" to "melanoma"
            )
            for ((question, disease) in questions) {
                val started = System.currentTimeMillis()
                val cases = search.find(question, emptyList())
                Log.i(TAG, "${System.currentTimeMillis() - started} ms, ids ${cases.map { it.id }}: $question")
                assertEquals(6, cases.size)
                assertEquals(question, disease, cases.first().label)
            }

            // After a scan, "it" is the most likely disease
            val query = caseQuery("Is it contagious?", emptyList(), findings)
            assertTrue(search.find(query.text, query.labels).all { it.label == "eczema" })
        } finally {
            search.close()
        }
    }

    @Test
    fun gemmaAnswersFromTheCases() = runBlocking {
        assumeTrue(ModelFiles.hasGemma(app))
        val search = CaseSearch(app)
        val model = ChatModel(app)
        try {
            val question = "What does it look like?"
            val query = caseQuery(question, emptyList(), findings)
            val started = System.currentTimeMillis()
            val answer = model.answer(buildPrompt(question, findings, search.find(query.text, query.labels)), emptyList())
                .toList().joinToString("")
            Log.i(TAG, "${System.currentTimeMillis() - started} ms: $answer")
            assertTrue(answer.length > 40)
        } finally {
            model.close()
            search.close()
        }
    }

    private companion object {
        const val TAG = "ChatOnPhoneTest"
    }
}
