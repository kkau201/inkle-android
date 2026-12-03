package com.kaylakautai.inkle.ui.session.catchup

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.delay
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Chapter summaries from Gemini through Firebase AI Logic, on the Gemini Developer API's free
 * tier. App Check protects the project (see `AppCheckSetup`). Only what [catchUpPrompt] builds is
 * sent. The reply is structured, so the checks in [checkReply] work on fields, not on text.
 *
 * The model name is a constant for now; Firebase advises moving it, and the prompt, to Remote
 * Config before a wide release so they can change without an app update.
 */
internal class FirebaseRecapGenerator @Inject constructor() : RecapGenerator {
    override val available: Boolean = true

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = REPLY_SCHEMA
                // Steady and short: a recap should be the same on a second ask, and brief.
                temperature = 0.2f
                maxOutputTokens = MAX_OUTPUT_TOKENS
            },
            systemInstruction = content { text(catchUpSystemInstruction()) },
        )
    }

    override suspend fun generate(request: CatchUpRequest): ChapterReply {
        val response = generateWithRetry(MAX_RETRIES, INITIAL_DELAY) {
            model.generateContent(catchUpPrompt(request))
        }
        val text = response.text ?: error("The AI gave no reply")
        return parseChapterReply(text)
    }

    private suspend fun <T> generateWithRetry(
        maxRetries: Int,
        initialDelay: Duration,
        block: suspend () -> T
    ): T {
        var currentDelay = initialDelay
        repeat(maxRetries - 1) {
            try {
                return block()
            } catch (e: Exception) {
                if (!isRetryable(e)) throw e
            }
            delay(currentDelay)
            currentDelay *= 2
        }
        return block()
    }

    internal fun isRetryable(e: Exception): Boolean = when (e) {
        is RequestTimeoutException -> true
        is ServerException -> isTransientServerException(e)
        else -> false
    }

    private fun isTransientServerException(e: ServerException): Boolean {
        val message = e.message ?: return false
        val msg = message.lowercase()
        if (msg.contains("appcheck") ||
            msg.contains("app check") ||
            msg.contains("quota") ||
            msg.contains("permission") ||
            msg.contains("forbidden") ||
            msg.contains("unauthorized") ||
            msg.contains("not found") ||
            msg.contains("invalid")
        ) {
            return false
        }
        return msg.contains("high demand") ||
            msg.contains("spikes in demand") ||
            msg.contains("try again") ||
            msg.contains("temporarily") ||
            msg.contains("overloaded") ||
            msg.contains("unavailable") ||
            msg.contains("resource exhausted") ||
            msg.contains("rate limit") ||
            msg.contains("503") ||
            msg.contains("500") ||
            msg.contains("502") ||
            msg.contains("504") ||
            msg.contains("429") ||
            msg.contains("internal error") ||
            msg.contains("server error")
    }

    private companion object {
        /** A free-tier model that supports structured output (the docs mark billing as not required). */
        const val MODEL_NAME = "gemini-3.5-flash-lite"

        /** Room for a short answer plus any thinking the model does first. */
        const val MAX_OUTPUT_TOKENS = 1024

        const val MAX_RETRIES = 3
        val INITIAL_DELAY = 1000.milliseconds

        val REPLY_SCHEMA: Schema = Schema.obj(
            mapOf(
                "matchedChapter" to Schema.string(
                    description = "The chapter you understood the reader to mean, with its number and title if it has one. Null if you cannot place it.",
                    nullable = true
                ),
                "chapterEndPercent" to Schema.integer(
                    description = "Where in the whole book that chapter ends, as a percentage from 0 to 100. Null if unsure.",
                    nullable = true
                ),
                "confidence" to Schema.enumeration(
                    values = listOf("high", "low"),
                    description = "high only if you are sure which chapter this is and what happens in it."
                ),
                "summary" to Schema.string(
                    description = "At most 4 plain sentences about that chapter only. No outcomes or anything later."
                ),
                "latestEventPercent" to Schema.integer(
                    description = "How far into the whole book the latest event you mention happens, as a percentage from 0 to 100. Null if unsure.",
                    nullable = true
                )
            )
        )
    }
}
