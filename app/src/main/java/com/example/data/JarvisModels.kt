package com.example.data

import java.util.UUID

enum class LanguageMode(val shortCode: String, val speechLocaleTag: String) {
    AUTO("AUTO", "en-IN"),
    ENGLISH("EN", "en-IN"),
    HINDI("HI", "hi-IN");

    fun next(): LanguageMode = when (this) {
        AUTO -> ENGLISH
        ENGLISH -> HINDI
        HINDI -> AUTO
    }
}

enum class CoreStatus {
    ONLINE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class MessageRole {
    USER,
    JARVIS,
    ERROR
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val retryPrompt: String? = null
)

data class JarvisUiState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val isAutoSpeakEnabled: Boolean = true,
    val isGenerating: Boolean = false,
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val micRmsLevel: Float = 0f,
    val speakingMessageId: String? = null,
    val lastError: String? = null
) {
    val coreStatus: CoreStatus
        get() = when {
            isListening -> CoreStatus.LISTENING
            isGenerating -> CoreStatus.THINKING
            speakingMessageId != null -> CoreStatus.SPEAKING
            lastError != null -> CoreStatus.ERROR
            else -> CoreStatus.ONLINE
        }
}
