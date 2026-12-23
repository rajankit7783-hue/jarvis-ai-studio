package com.example.ui

import android.app.Application
import android.content.Intent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ChatMessage
import com.example.data.JarvisAiRepository
import com.example.data.JarvisUiState
import com.example.data.LanguageMode
import com.example.data.MessageRole
import com.example.voice.JarvisSpeechManager
import com.example.voice.VoiceInputManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "JarvisViewModel"

data class JarvisNotice(
    val message: String,
    val offerVoiceDialog: Boolean = false
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = JarvisAiRepository()
    private val appContext = application.applicationContext

    private val _events = MutableSharedFlow<JarvisNotice>(extraBufferCapacity = 4)
    val events: SharedFlow<JarvisNotice> = _events.asSharedFlow()

    private val _systemRecognizerEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 2)
    val systemRecognizerEvents: SharedFlow<Intent> = _systemRecognizerEvents.asSharedFlow()

    private var consecutiveNoMatchCount = 0

    private val speechManager = JarvisSpeechManager(
        context = appContext,
        onHindiPackMissing = {
            _events.tryEmit(JarvisNotice(appContext.getString(R.string.tts_hindi_missing)))
        },
        onSpeechError = { errorMessage ->
            _events.tryEmit(JarvisNotice(errorMessage))
        }
    )

    private val voiceInputManager = VoiceInputManager(
        context = appContext,
        onReady = {
            _uiState.update { it.copy(isListening = true, partialTranscript = "", lastError = null) }
        },
        onRmsLevelChanged = { level ->
            _uiState.update { it.copy(micRmsLevel = level) }
        },
        onPartialResult = { partial ->
            _uiState.update { it.copy(partialTranscript = partial) }
        },
        onFinalResult = { transcript ->
            consecutiveNoMatchCount = 0
            applyRecognizedText(transcript)
        },
        onRecognitionError = { code ->
            _uiState.update { it.copy(isListening = false, partialTranscript = "", micRmsLevel = 0f) }
            if (VoiceInputManager.shouldFallbackToSystemActivity(code)) {
                Log.w(TAG, "Inline SpeechRecognizer unavailable (code=$code); requesting system dialog fallback.")
                _events.tryEmit(JarvisNotice(appContext.getString(R.string.speech_unavailable)))
                _systemRecognizerEvents.tryEmit(buildSystemSpeechIntent())
                return@VoiceInputManager
            }
            if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                _events.tryEmit(JarvisNotice(appContext.getString(R.string.permission_mic_required)))
                return@VoiceInputManager
            }
            if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                consecutiveNoMatchCount++
                val msgRes = if (code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    R.string.speech_timeout
                } else {
                    R.string.speech_no_match
                }
                _events.tryEmit(
                    JarvisNotice(
                        message = appContext.getString(msgRes),
                        offerVoiceDialog = true
                    )
                )
                return@VoiceInputManager
            }
            _events.tryEmit(JarvisNotice(mapSpeechErrorMessage(code), offerVoiceDialog = true))
        },
        onEnd = {
            _uiState.update { it.copy(isListening = false, partialTranscript = "", micRmsLevel = 0f) }
        }
    )

    private val welcomeMessage = ChatMessage(
        role = MessageRole.JARVIS,
        text = appContext.getString(R.string.jarvis_welcome_message)
    )

    private val _uiState = MutableStateFlow(
        JarvisUiState(messages = listOf(welcomeMessage))
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            speechManager.speakingMessageId.collect { speakingId ->
                _uiState.update { it.copy(speakingMessageId = speakingId) }
            }
        }
        if (_uiState.value.isAutoSpeakEnabled) {
            speechManager.speak(
                messageId = welcomeMessage.id,
                rawText = welcomeMessage.text,
                languageMode = _uiState.value.languageMode
            )
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value) }
    }

    fun cycleLanguageMode() {
        _uiState.update { current ->
            val next = current.languageMode.next()
            current.copy(languageMode = next)
        }
    }

    fun toggleAutoSpeak() {
        val nextEnabled = !_uiState.value.isAutoSpeakEnabled
        _uiState.update { it.copy(isAutoSpeakEnabled = nextEnabled) }
        if (!nextEnabled) {
            speechManager.stop()
        }
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        if (_uiState.value.speakingMessageId == message.id) {
            speechManager.stop()
        } else {
            speechManager.speak(
                messageId = message.id,
                rawText = message.text,
                languageMode = _uiState.value.languageMode
            )
        }
    }

    fun stopSpeaking() {
        speechManager.stop()
    }

    fun isVoiceRecognitionAvailable(): Boolean = voiceInputManager.isAvailable()

    fun buildSystemSpeechIntent(): Intent {
        val mode = _uiState.value.languageMode
        val promptRes = if (mode == LanguageMode.HINDI) R.string.speech_prompt_hi else R.string.speech_prompt_en
        return voiceInputManager.buildRecognizerIntent(
            languageMode = mode,
            promptText = appContext.getString(promptRes)
        )
    }

    fun onExternalSpeechResult(transcript: String) {
        val clean = transcript.trim()
        if (clean.isNotEmpty()) {
            consecutiveNoMatchCount = 0
            applyRecognizedText(clean)
        } else {
            _events.tryEmit(
                JarvisNotice(
                    message = appContext.getString(R.string.speech_no_match),
                    offerVoiceDialog = true
                )
            )
        }
    }

    private fun applyRecognizedText(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            val updated = if (state.inputText.isBlank()) clean else "${state.inputText.trim()} $clean"
            state.copy(
                inputText = updated,
                isListening = false,
                partialTranscript = "",
                micRmsLevel = 0f,
                lastError = null
            )
        }
        _events.tryEmit(JarvisNotice(appContext.getString(R.string.speech_recognized_ready)))
    }

    fun requestSystemVoiceDialog() {
        voiceInputManager.cancelListening()
        speechManager.stop()
        _uiState.update { it.copy(isListening = false, partialTranscript = "", micRmsLevel = 0f) }
        _systemRecognizerEvents.tryEmit(buildSystemSpeechIntent())
    }

    fun toggleVoiceInput() {
        if (_uiState.value.isListening) {
            // Gracefully stop inline fallback recognizer so Android delivers buffered speech
            voiceInputManager.finishListening()
        } else {
            speechManager.stop()
            _uiState.update { it.copy(isListening = false, partialTranscript = "", micRmsLevel = 0f) }
            // Primary method: Android's native RecognizerIntent dialog (Google Voice Typing),
            // which works reliably across phones for Hindi (hi-IN) and English (en-IN).
            _systemRecognizerEvents.tryEmit(buildSystemSpeechIntent())
        }
    }

    fun startInlineVoiceFallback() {
        if (voiceInputManager.isAvailable()) {
            speechManager.stop()
            voiceInputManager.startListening(_uiState.value.languageMode)
        } else {
            _events.tryEmit(JarvisNotice(appContext.getString(R.string.speech_unavailable)))
        }
    }

    fun sendCurrentInput() {
        val prompt = _uiState.value.inputText.trim()
        if (prompt.isNotEmpty()) {
            sendMessage(prompt)
        }
    }

    fun sendMessage(rawPrompt: String, isRetry: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return

        voiceInputManager.cancelListening()
        speechManager.stop()

        val historyBeforeSend = _uiState.value.messages
        val userMessage = ChatMessage(role = MessageRole.USER, text = prompt)
        val placeholderAiMessage = ChatMessage(
            role = MessageRole.JARVIS,
            text = "",
            isStreaming = true
        )

        _uiState.update { state ->
            val baseMessages = if (isRetry) {
                state.messages.filterNot { it.role == MessageRole.ERROR && it.retryPrompt == prompt }
            } else {
                state.messages + userMessage
            }
            state.copy(
                messages = baseMessages + placeholderAiMessage,
                inputText = "",
                isGenerating = true,
                isListening = false,
                partialTranscript = "",
                lastError = null
            )
        }

        val currentLanguage = _uiState.value.languageMode

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            try {
                val finalReply = aiRepository.streamReply(
                    history = if (isRetry) historyBeforeSend.filterNot { it.role == MessageRole.ERROR } else historyBeforeSend,
                    userPrompt = prompt,
                    languageMode = currentLanguage,
                    onPartialText = { streamed ->
                        _uiState.update { state ->
                            state.copy(
                                messages = state.messages.map { msg ->
                                    if (msg.id == placeholderAiMessage.id) {
                                        msg.copy(text = streamed, isStreaming = true)
                                    } else {
                                        msg
                                    }
                                }
                            )
                        }
                    }
                )

                if (finalReply.isBlank()) {
                    val emptyMsg = appContext.getString(R.string.error_empty_response)
                    replaceWithError(placeholderAiMessage.id, emptyMsg, prompt)
                } else {
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.map { msg ->
                                if (msg.id == placeholderAiMessage.id) {
                                    msg.copy(text = finalReply.trim(), isStreaming = false)
                                } else {
                                    msg
                                }
                            },
                            isGenerating = false,
                            lastError = null
                        )
                    }
                    if (_uiState.value.isAutoSpeakEnabled) {
                        speechManager.speak(
                            messageId = placeholderAiMessage.id,
                            rawText = finalReply.trim(),
                            languageMode = currentLanguage
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                replaceWithError(
                    placeholderAiMessage.id,
                    appContext.getString(R.string.error_timeout),
                    prompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini inference failed", e)
                val errorText = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: appContext.getString(R.string.error_generic)
                replaceWithError(placeholderAiMessage.id, errorText, prompt)
            }
        }
    }

    private fun replaceWithError(placeholderId: String, message: String, retryPrompt: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == placeholderId) {
                        msg.copy(
                            role = MessageRole.ERROR,
                            text = message,
                            isStreaming = false,
                            retryPrompt = retryPrompt
                        )
                    } else {
                        msg
                    }
                },
                isGenerating = false,
                lastError = message
            )
        }
    }

    fun clearChat() {
        generationJob?.cancel()
        voiceInputManager.cancelListening()
        speechManager.stop()
        _uiState.update {
            JarvisUiState(
                messages = listOf(
                    ChatMessage(role = MessageRole.JARVIS, text = appContext.getString(R.string.jarvis_welcome_message))
                ),
                languageMode = it.languageMode,
                isAutoSpeakEnabled = it.isAutoSpeakEnabled
            )
        }
    }

    fun emitNotice(message: String) {
        _events.tryEmit(JarvisNotice(message))
    }

    private fun mapSpeechErrorMessage(errorCode: Int): String {
        val messageRes = when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH -> R.string.speech_no_match
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.speech_timeout
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER -> R.string.speech_error_network
            SpeechRecognizer.ERROR_AUDIO -> R.string.speech_error_audio
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> R.string.speech_error_busy
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.speech_error_language
            SpeechRecognizer.ERROR_CLIENT -> R.string.speech_unavailable
            else -> R.string.speech_error_generic
        }
        return appContext.getString(messageRes)
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        voiceInputManager.destroy()
        speechManager.shutdown()
    }
}
