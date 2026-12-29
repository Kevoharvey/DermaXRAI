package com.codenytra.amme.dermaxrai.features.chat

import android.app.Application
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.local.CaseSearch
import com.codenytra.amme.dermaxrai.core.data.local.ChatModel
import com.codenytra.amme.dermaxrai.core.data.local.ChatTurn
import com.codenytra.amme.dermaxrai.core.data.local.ModelFiles
import com.codenytra.amme.dermaxrai.core.data.local.ScanFinding
import com.codenytra.amme.dermaxrai.core.data.local.SkinCase
import com.codenytra.amme.dermaxrai.core.data.local.buildPrompt
import com.codenytra.amme.dermaxrai.core.data.local.caseQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/** One question and its answer on the screen. */
data class ChatItem(
    val question: String,
    val answer: String = "",
    /** The cases that Gemma was given, in the order of their numbers. */
    val cases: List<SkinCase> = emptyList(),
    val finished: Boolean = false,
    @StringRes val error: Int? = null
)

/** Whether Gemma is on the phone. */
sealed interface ModelState {
    /** The chat library only exists for 64-bit phones. */
    data object NotSupported : ModelState
    data object Missing : ModelState
    data class Copying(val progress: Float) : ModelState
    data class Failed(@StringRes val message: Int) : ModelState
    data object Ready : ModelState
}

/** Finds the matching cases for each question and lets Gemma answer. The chat is never saved. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val context = getApplication<Application>()
    private val caseSearch = CaseSearch(context)
    private val chatModel = ChatModel(context)

    var modelState by mutableStateOf(
        when {
            Build.SUPPORTED_64_BIT_ABIS.isEmpty() -> ModelState.NotSupported
            ModelFiles.hasGemma(context) -> ModelState.Ready
            else -> ModelState.Missing
        }
    )
        private set
    val items = mutableStateListOf<ChatItem>()
    var busy by mutableStateOf(false)
        private set

    /** The result of the photo scan; empty when the chat was opened without a photo. */
    var findings: List<ScanFinding> = emptyList()
        private set

    private var job: Job? = null

    fun start(scanFindings: List<ScanFinding>) {
        findings = scanFindings
    }

    /** Copies the Gemma file that the user picked into the app. */
    fun importModel(uri: Uri) {
        if (modelState is ModelState.Copying) return
        modelState = ModelState.Copying(0f)
        viewModelScope.launch {
            modelState = try {
                ModelFiles.importGemma(context, uri) { modelState = ModelState.Copying(it) }
                ModelState.Ready
            } catch (e: ModelFiles.ImportException) {
                ModelState.Failed(
                    when (e.problem) {
                        ModelFiles.ImportProblem.NOT_A_MODEL -> R.string.chat_import_wrong_file
                        ModelFiles.ImportProblem.NO_SPACE -> R.string.chat_import_no_space
                        ModelFiles.ImportProblem.CANNOT_READ -> R.string.chat_import_unreadable
                    }
                )
            }
        }
    }

    fun ask(question: String) {
        if (busy || question.isBlank()) return
        busy = true

        // Only answered questions are given to Gemma as the earlier chat
        val history = items.filter { it.finished && it.error == null }.map { ChatTurn(it.question, it.answer) }
        val index = items.size
        items.add(ChatItem(question.trim()))

        job = viewModelScope.launch {
            try {
                val query = caseQuery(question, history, findings)
                val cases = caseSearch.find(query.text, query.labels)
                items[index] = items[index].copy(cases = cases)

                chatModel.answer(buildPrompt(question, findings, cases), history).collect { piece ->
                    items[index] = items[index].copy(answer = items[index].answer + piece)
                }
                items[index] = items[index].copy(finished = true)
            } catch (e: TimeoutCancellationException) {
                items[index] = items[index].copy(finished = true, error = R.string.chat_error_slow)
            } catch (e: CancellationException) {
                // The user pressed stop: keep what was written so far
                items[index] = items[index].copy(finished = true)
                throw e
            } catch (e: Exception) {
                // Do not log the question: it is private
                Log.e("ChatViewModel", "No answer: ${e.javaClass.simpleName}")
                items[index] = items[index].copy(finished = true, error = R.string.chat_error)
            } finally {
                busy = false
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    override fun onCleared() {
        // Closing waits for the running answer, so do it away from the screen's thread
        CoroutineScope(Dispatchers.IO + NonCancellable).launch {
            chatModel.close()
            caseSearch.close()
        }
    }
}
