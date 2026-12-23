package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "JarvisAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val JARVIS_SYSTEM_INSTRUCTION = """
    You are JARVIS, a refined, calm, intelligent AI assistant inspired by Iron Man's JARVIS.
    Guidelines:
    - Address the user politely as "Sir" when natural, keeping tone composed, witty when appropriate, and genuinely helpful.
    - Keep responses concise, well-structured, and easy to hear aloud (avoid heavy markdown tables or unnecessary symbols).
    - Language fluency:
      - If the user writes or speaks in Hindi (Devanagari or Hinglish) or selects Hindi mode, reply naturally in clear Hindi using Devanagari script.
      - If the user writes or speaks in English or selects English mode, reply in crisp English.
      - Match the user's language seamlessly when in Auto mode.
    - Never claim to control real physical hardware, phone settings, or external systems you cannot access; explain clearly if a request is outside chat capabilities.
""".trimIndent()

class JarvisAiRepository {

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.7f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(JARVIS_SYSTEM_INSTRUCTION)
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        buildModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        languageMode: LanguageMode,
        onPartialText: (String) -> Unit
    ): String {
        val geminiHistory = buildGeminiHistory(history)
        val promptWithHint = when (languageMode) {
            LanguageMode.HINDI -> "[Reply in Hindi using Devanagari script] $userPrompt"
            LanguageMode.ENGLISH -> "[Reply in English] $userPrompt"
            LanguageMode.AUTO -> userPrompt
        }

        return runWithFallback { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(promptWithHint).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    private fun buildGeminiHistory(messages: List<ChatMessage>): List<Content> {
        val valid = messages.filter { !it.isStreaming && it.role != MessageRole.ERROR && it.text.isNotBlank() }
        // Keep history concise and ensure alternating roles cleanly for Gemini startChat
        val recent = valid.takeLast(16)
        val result = mutableListOf<Content>()
        for (msg in recent) {
            val role = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.JARVIS -> "model"
                MessageRole.ERROR -> continue
            }
            if (result.isEmpty() && role == "model") {
                // Gemini chat history should begin with a user turn
                continue
            }
            if (result.isNotEmpty() && result.last().role == role) {
                continue
            }
            result.add(content(role) { text(msg.text) })
        }
        if (result.isNotEmpty() && result.last().role == "user") {
            result.removeAt(result.lastIndex)
        }
        return result
    }
}
