package com.codenytra.amme.dermaxrai.core.data.local

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds

/** Gemma 4 E2B on the phone. Loading takes several seconds, so one [ChatModel] is kept during the chat. */
class ChatModel(private val context: Context) {
    private var engine: Engine? = null

    /** One answer at a time. */
    private val lock = Mutex()

    /** Loads Gemma on the graphics chip, or on the processor when the phone does not support that. */
    private fun loadedEngine(): Engine {
        engine?.let { return it }
        val loaded = try {
            load(Backend.GPU())
        } catch (e: LiteRtLmJniException) {
            Log.w(TAG, "The GPU cannot run Gemma, using the CPU", e)
            load(Backend.CPU())
        }
        engine = loaded
        return loaded
    }

    private fun load(backend: Backend): Engine {
        val config = EngineConfig(
            modelPath = ModelFiles.gemma(context).path,
            backend = backend,
            maxNumTokens = MAX_TOKENS,
            cacheDir = context.cacheDir.path
        )
        // An engine that could not start holds nothing, and closing it would be an error
        return Engine(config).also { it.initialize() }
    }

    /**
     * Answers [prompt] and emits the answer piece by piece. The last turns of the chat are given again
     * each time, without their cases, so the prompt stays short.
     */
    @OptIn(FlowPreview::class)
    fun answer(prompt: String, history: List<ChatTurn>): Flow<String> = flow {
        lock.withLock {
            val earlier = history.takeLast(REMEMBERED_TURNS).flatMap {
                listOf(Message.user(it.question), Message.model(it.answer))
            }
            val config = ConversationConfig(
                systemInstruction = Contents.of(CHAT_RULES),
                initialMessages = earlier,
                // Low temperature: stay close to the cases
                samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.2),
                maxOutputToken = MAX_ANSWER_TOKENS,
                thinkingConfig = ThinkingConfig(enableThinking = false)
            )
            loadedEngine().createConversation(config).use { conversation ->
                // Stop with an error when nothing arrives for a long time, instead of waiting forever
                conversation.sendMessageStream(prompt)
                    .timeout(LONGEST_SILENCE)
                    .collect { emit(it.toString()) }
            }
        }
    }.flowOn(Dispatchers.Default)

    /** Frees the memory, after the running answer has stopped. */
    suspend fun close() = lock.withLock {
        engine?.close()
        engine = null
    }

    private companion object {
        const val TAG = "ChatModel"

        /** Prompt and answer together; more would need more memory. */
        const val MAX_TOKENS = 4096
        const val MAX_ANSWER_TOKENS = 400
        const val REMEMBERED_TURNS = 2
        val LONGEST_SILENCE = 90.seconds
    }
}
