package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.LanguageMode

private const val TAG = "VoiceInputManager"
private const val FINISH_TIMEOUT_MS = 3_000L
private const val MIN_INPUT_LENGTH_MS = 4_000L
private const val COMPLETE_SILENCE_MS = 2_500L
private const val POSSIBLY_COMPLETE_SILENCE_MS = 2_200L

class VoiceInputManager(
    context: Context,
    private val onReady: () -> Unit,
    private val onRmsLevelChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onRecognitionError: (Int) -> Unit,
    private val onEnd: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isFinishing = false
    private var lastPartialTranscript: String = ""

    private val finishTimeoutRunnable = Runnable {
        if (isFinishing) {
            Log.w(TAG, "Timed out waiting for final speech results after stopListening()")
            val rescued = lastPartialTranscript
            cancelListeningInternal()
            if (rescued.isNotBlank()) {
                onFinalResult(rescued)
            } else {
                onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
            }
            onEnd()
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun buildRecognizerIntent(languageMode: LanguageMode, promptText: String? = null): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageMode.speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageMode.speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (!promptText.isNullOrBlank()) {
                putExtra(RecognizerIntent.EXTRA_PROMPT, promptText)
            }
        }
    }

    /**
     * Inline SpeechRecognizer fallback intent (adds partial results for devices without a voice dialog).
     */
    private fun buildInlineRecognizerIntent(languageMode: LanguageMode): Intent {
        return buildRecognizerIntent(languageMode).apply {
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MIN_INPUT_LENGTH_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                POSSIBLY_COMPLETE_SILENCE_MS
            )
        }
    }

    fun startListening(languageMode: LanguageMode) {
        runOnMain {
            if (!isAvailable()) {
                onRecognitionError(SpeechRecognizer.ERROR_CLIENT)
                return@runOnMain
            }

            cancelListeningInternal()

            try {
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer.setRecognitionListener(createListener())
                speechRecognizer = recognizer
                isListening = false
                isFinishing = false
                lastPartialTranscript = ""
                // Do NOT fake listening status here; wait for Android's real onReadyForSpeech().
                recognizer.startListening(buildInlineRecognizerIntent(languageMode))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                isListening = false
                isFinishing = false
                lastPartialTranscript = ""
                releaseRecognizerOnly()
                onRecognitionError(SpeechRecognizer.ERROR_CLIENT)
                onEnd()
            }
        }
    }

    /**
     * Gracefully tells the recognizer the user finished speaking so onResults() can still deliver.
     */
    fun finishListening() {
        runOnMain {
            val recognizer = speechRecognizer
            if (recognizer == null || !isListening) {
                val rescued = lastPartialTranscript
                cancelListeningInternal()
                if (rescued.isNotBlank()) {
                    onFinalResult(rescued)
                }
                onEnd()
                return@runOnMain
            }
            if (isFinishing) return@runOnMain
            isFinishing = true
            mainHandler.removeCallbacks(finishTimeoutRunnable)
            mainHandler.postDelayed(finishTimeoutRunnable, FINISH_TIMEOUT_MS)
            try {
                recognizer.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error finishing SpeechRecognizer", e)
                val rescued = lastPartialTranscript
                cancelListeningInternal()
                if (rescued.isNotBlank()) {
                    onFinalResult(rescued)
                }
                onEnd()
            }
        }
    }

    /**
     * Immediately aborts listening and releases the recognizer without delivering pending results.
     */
    fun cancelListening() {
        runOnMain {
            cancelListeningInternal()
        }
    }

    private fun cancelListeningInternal() {
        mainHandler.removeCallbacks(finishTimeoutRunnable)
        isFinishing = false
        lastPartialTranscript = ""
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling SpeechRecognizer", e)
        } finally {
            speechRecognizer = null
            isListening = false
            onRmsLevelChanged(0f)
        }
    }

    fun destroy() {
        cancelListening()
    }

    // Extracted internal helper so unit tests can verify real listener transitions without recursion.
    internal fun createListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isListening = true
            onReady()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            onRmsLevelChanged(normalizeRmsDb(rmsdB))
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            onRmsLevelChanged(0f)
        }

        override fun onError(error: Int) {
            Log.w(TAG, "SpeechRecognizer error code=$error")
            mainHandler.removeCallbacks(finishTimeoutRunnable)
            val rescued = lastPartialTranscript
            isListening = false
            isFinishing = false
            lastPartialTranscript = ""
            onRmsLevelChanged(0f)
            releaseRecognizerOnly()

            // Rescue words already heard via partial results instead of discarding them.
            if (rescued.isNotBlank() &&
                (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            ) {
                Log.d(TAG, "Rescued partial transcript after error code=$error")
                onFinalResult(rescued)
                onEnd()
                return
            }

            onRecognitionError(error)
            onEnd()
        }

        override fun onResults(results: Bundle?) {
            mainHandler.removeCallbacks(finishTimeoutRunnable)
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches
                ?.firstOrNull { !it.isNullOrBlank() }
                ?.trim()
                .orEmpty()
                .ifBlank { lastPartialTranscript }

            isListening = false
            isFinishing = false
            lastPartialTranscript = ""
            onRmsLevelChanged(0f)
            releaseRecognizerOnly()

            if (transcript.isNotBlank()) {
                onFinalResult(transcript)
            } else {
                onRecognitionError(SpeechRecognizer.ERROR_NO_MATCH)
            }
            onEnd()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
            if (partial.isNotBlank()) {
                lastPartialTranscript = partial
                onPartialResult(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun releaseRecognizerOnly() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying SpeechRecognizer", e)
        } finally {
            speechRecognizer = null
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        fun normalizeRmsDb(rmsdB: Float): Float = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)

        fun shouldFallbackToSystemActivity(errorCode: Int): Boolean {
            return errorCode == SpeechRecognizer.ERROR_CLIENT ||
                errorCode == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
        }
    }
}
