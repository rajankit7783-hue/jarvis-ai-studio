package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.R
import com.example.data.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "JarvisSpeechManager"
private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
private const val INIT_TIMEOUT_MS = 5_000L
private const val MAX_CHUNK_LENGTH = 3400
private const val CHUNK_SEPARATOR = "::chunk::"

private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
private val CODE_BLOCK_REGEX = Regex("```[\\s\\S]*?```")
private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
private val URL_REGEX = Regex("https?://\\S+")
private val MARKDOWN_CLEAN_REGEX = Regex("[*_`#~>]+")
private val LIST_MARKER_REGEX = Regex("(?m)^\\s*[-•+]\\s+")
private val MULTI_SPACE_REGEX = Regex("\\s+")

private data class PendingSpeech(
    val messageId: String,
    val rawText: String,
    val languageMode: LanguageMode
)

class JarvisSpeechManager(
    context: Context,
    private val onHindiPackMissing: () -> Unit = {},
    private val onSpeechError: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val lock = Any()

    private val speechAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var isInitializing = false
    @Volatile
    private var initFailed = false
    @Volatile
    private var triedGoogleEngineFallback = false
    @Volatile
    private var hasWarnedHindiMissing = false
    @Volatile
    private var activeMessageId: String? = null
    @Volatile
    private var activeLastUtteranceId: String? = null
    @Volatile
    private var pendingSpeech: PendingSpeech? = null

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private var initTimeoutRunnable: Runnable? = null

    init {
        initEngine(enginePackage = null)
    }

    private fun scheduleInitTimeout(enginePackage: String?) {
        cancelInitTimeout()
        val runnable = Runnable {
            val shouldFallback = synchronized(lock) {
                if (!isInitializing) return@Runnable
                isInitializing = false
                isInitialized = false
                if (enginePackage == null && !triedGoogleEngineFallback) {
                    triedGoogleEngineFallback = true
                    true
                } else {
                    initFailed = true
                    false
                }
            }
            if (shouldFallback) {
                Log.w(TAG, "TTS init timed out; retrying with Google Speech Services.")
                releaseEngineOnly()
                initEngine(enginePackage = GOOGLE_TTS_PACKAGE)
            } else {
                Log.e(TAG, "TTS init timed out permanently.")
                val hadPending = synchronized(lock) {
                    val p = pendingSpeech
                    pendingSpeech = null
                    p != null
                }
                releaseEngineOnly()
                if (hadPending) {
                    notifyError(appContext.getString(R.string.tts_init_failed))
                }
            }
        }
        initTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, INIT_TIMEOUT_MS)
    }

    private fun cancelInitTimeout() {
        initTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        initTimeoutRunnable = null
    }

    private fun initEngine(enginePackage: String?) {
        synchronized(lock) {
            if (isInitializing) return
            isInitializing = true
            initFailed = false
            isInitialized = false
        }
        scheduleInitTimeout(enginePackage)

        val listener = TextToSpeech.OnInitListener { status ->
            cancelInitTimeout()
            if (status == TextToSpeech.SUCCESS) {
                configureInitializedEngine()
            } else {
                Log.e(TAG, "TextToSpeech init failed (status=$status, engine=$enginePackage)")
                synchronized(lock) {
                    isInitializing = false
                    isInitialized = false
                }
                if (enginePackage == null && !triedGoogleEngineFallback) {
                    triedGoogleEngineFallback = true
                    releaseEngineOnly()
                    Log.w(TAG, "Retrying TTS initialization with Google Speech Services.")
                    initEngine(enginePackage = GOOGLE_TTS_PACKAGE)
                } else {
                    val hadPending = synchronized(lock) {
                        initFailed = true
                        val p = pendingSpeech
                        pendingSpeech = null
                        p != null
                    }
                    if (hadPending) {
                        notifyError(appContext.getString(R.string.tts_init_failed))
                    }
                }
            }
        }

        try {
            tts = if (enginePackage != null) {
                TextToSpeech(appContext, listener, enginePackage)
            } else {
                TextToSpeech(appContext, listener)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception creating TextToSpeech (engine=$enginePackage)", e)
            synchronized(lock) {
                isInitializing = false
                isInitialized = false
            }
            if (enginePackage == null && !triedGoogleEngineFallback) {
                triedGoogleEngineFallback = true
                initEngine(enginePackage = GOOGLE_TTS_PACKAGE)
            } else {
                val hadPending = synchronized(lock) {
                    initFailed = true
                    val p = pendingSpeech
                    pendingSpeech = null
                    p != null
                }
                if (hadPending) {
                    notifyError(appContext.getString(R.string.tts_init_failed))
                }
            }
        }
    }

    private fun configureInitializedEngine() {
        val engine = tts
        if (engine == null) {
            synchronized(lock) {
                isInitializing = false
                initFailed = true
            }
            return
        }

        try {
            engine.setAudioAttributes(speechAttributes)
            engine.setPitch(0.92f)
            engine.setSpeechRate(0.98f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val msgId = extractMessageId(utteranceId) ?: return
                    _speakingMessageId.value = msgId
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == null) return
                    val isFinal = synchronized(lock) {
                        utteranceId == activeLastUtteranceId
                    }
                    if (isFinal) {
                        clearActivePlayback()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    Log.w(TAG, "TTS playback error (legacy) for utterance=$utteranceId")
                    if (isMatchingActiveUtterance(utteranceId)) {
                        clearActivePlayback()
                        notifyError(appContext.getString(R.string.tts_playback_error))
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Log.w(TAG, "TTS playback error (code=$errorCode) for utterance=$utteranceId")
                    if (isMatchingActiveUtterance(utteranceId)) {
                        clearActivePlayback()
                        notifyError(appContext.getString(R.string.tts_playback_error))
                    }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (isMatchingActiveUtterance(utteranceId)) {
                        clearActivePlayback()
                    }
                }
            })

            val pending = synchronized(lock) {
                isInitializing = false
                isInitialized = true
                initFailed = false
                val p = pendingSpeech
                pendingSpeech = null
                p
            }
            Log.d(TAG, "TextToSpeech initialized successfully (defaultEngine=${engine.defaultEngine}).")

            if (pending != null) {
                mainHandler.post {
                    speak(pending.messageId, pending.rawText, pending.languageMode)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed configuring TextToSpeech engine", e)
            val hadPending = synchronized(lock) {
                isInitializing = false
                isInitialized = false
                initFailed = true
                val p = pendingSpeech
                pendingSpeech = null
                p != null
            }
            if (hadPending) {
                notifyError(appContext.getString(R.string.tts_init_failed))
            }
        }
    }

    fun speak(
        messageId: String,
        rawText: String,
        languageMode: LanguageMode
    ) {
        val cleanedText = cleanForSpeech(rawText)
        if (cleanedText.isBlank()) return

        // If engine isn't ready yet, queue this speech so it plays as soon as TTS finishes binding.
        if (!isInitialized || tts == null) {
            val shouldReinit = synchronized(lock) {
                pendingSpeech = PendingSpeech(messageId, rawText, languageMode)
                _speakingMessageId.value = messageId
                activeMessageId = messageId
                !isInitializing && (initFailed || tts == null)
            }
            if (shouldReinit) {
                triedGoogleEngineFallback = false
                initEngine(enginePackage = null)
            }
            return
        }

        val engine = tts ?: return
        warnIfMediaVolumeMuted()

        val shouldUseHindi = when (languageMode) {
            LanguageMode.HINDI -> true
            LanguageMode.ENGLISH -> DEVANAGARI_REGEX.containsMatchIn(cleanedText)
            LanguageMode.AUTO -> DEVANAGARI_REGEX.containsMatchIn(cleanedText)
        }

        val voiceApplied = applyBestVoiceOrLocale(engine, shouldUseHindi)
        if (!voiceApplied) {
            clearActivePlayback()
            notifyError(appContext.getString(R.string.tts_no_voice_available))
            return
        }

        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceIn(500, MAX_CHUNK_LENGTH)
        val chunks = splitIntoChunks(cleanedText, maxLen)
        if (chunks.isEmpty()) return

        requestAudioFocus()

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }

        val lastUtteranceId = buildUtteranceId(messageId, chunks.lastIndex)
        synchronized(lock) {
            activeMessageId = messageId
            activeLastUtteranceId = lastUtteranceId
        }
        _speakingMessageId.value = messageId

        var queuedAny = false
        for (index in chunks.indices) {
            val utteranceId = buildUtteranceId(messageId, index)
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = try {
                engine.speak(chunks[index], queueMode, params, utteranceId)
            } catch (e: Exception) {
                Log.e(TAG, "Exception during TTS speak()", e)
                TextToSpeech.ERROR
            }
            if (result != TextToSpeech.SUCCESS) {
                Log.e(TAG, "TTS speak() returned ERROR ($result) on chunk $index")
                if (!queuedAny) {
                    clearActivePlayback()
                    // Re-initialize lazily for next attempt in case service disconnected
                    synchronized(lock) {
                        isInitialized = false
                        initFailed = true
                    }
                    notifyError(appContext.getString(R.string.tts_playback_error))
                    return
                }
                // If earlier chunks queued, update final utterance ID so playback state clears cleanly
                synchronized(lock) {
                    activeLastUtteranceId = buildUtteranceId(messageId, index - 1)
                }
                break
            }
            queuedAny = true
        }
    }

    private fun applyBestVoiceOrLocale(engine: TextToSpeech, preferHindi: Boolean): Boolean {
        val preferredVoice = try {
            findBestVoice(engine.voices, preferHindi)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query TTS voices list", e)
            null
        }

        if (preferredVoice != null) {
            val voiceResult = try {
                engine.setVoice(preferredVoice)
            } catch (e: Exception) {
                Log.w(TAG, "setVoice failed for ${preferredVoice.name}", e)
                TextToSpeech.ERROR
            }
            if (voiceResult == TextToSpeech.SUCCESS) {
                if (preferHindi && !preferredVoice.locale.language.equals("hi", ignoreCase = true)) {
                    warnHindiMissingOnce()
                }
                return true
            }
        }

        // Fallback to setLanguage() if voice list was unavailable or setVoice() failed
        val candidates = if (preferHindi) {
            listOf(
                Locale.forLanguageTag("hi-IN"),
                Locale.forLanguageTag("en-IN"),
                Locale.UK,
                Locale.US,
                Locale.getDefault()
            )
        } else {
            listOf(
                Locale.UK,
                Locale.forLanguageTag("en-IN"),
                Locale.US,
                Locale.getDefault()
            )
        }

        for (locale in candidates) {
            val result = try {
                engine.setLanguage(locale)
            } catch (e: Exception) {
                Log.w(TAG, "setLanguage failed for $locale", e)
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                if (preferHindi && !locale.language.equals("hi", ignoreCase = true)) {
                    warnHindiMissingOnce()
                }
                return true
            }
        }

        return false
    }

    private fun findBestVoice(voices: Set<Voice>?, preferHindi: Boolean): Voice? {
        if (voices.isNullOrEmpty()) return null

        val usable = voices.filter { voice ->
            val features = voice.features
            val notInstalled = features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
            !notInstalled
        }
        val pool = usable.ifEmpty { voices.toList() }

        if (preferHindi) {
            val hiVoices = pool.filter { it.locale.language.equals("hi", ignoreCase = true) }
            if (hiVoices.isNotEmpty()) {
                return pickPreferredQualityVoice(hiVoices)
            }
            warnHindiMissingOnce()
        }

        val englishLocaleOrder = listOf("en-gb", "en-in", "en-us")
        for (tag in englishLocaleOrder) {
            val matches = pool.filter {
                it.locale.toLanguageTag().equals(tag, ignoreCase = true)
            }
            if (matches.isNotEmpty()) {
                return pickPreferredQualityVoice(matches)
            }
        }

        val anyEnglish = pool.filter { it.locale.language.equals("en", ignoreCase = true) }
        if (anyEnglish.isNotEmpty()) {
            return pickPreferredQualityVoice(anyEnglish)
        }

        return null
    }

    private fun pickPreferredQualityVoice(candidates: List<Voice>): Voice {
        // Prefer offline/local voices for immediate reliable playback, then higher quality
        return candidates.sortedWith(
            compareBy<Voice> { it.isNetworkConnectionRequired }
                .thenByDescending { it.quality }
        ).first()
    }

    private fun warnHindiMissingOnce() {
        if (!hasWarnedHindiMissing) {
            hasWarnedHindiMissing = true
            mainHandler.post { onHindiPackMissing() }
        }
    }

    private fun warnIfMediaVolumeMuted() {
        val manager = audioManager ?: return
        try {
            if (manager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                notifyError(appContext.getString(R.string.tts_volume_muted))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read media volume", e)
        }
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        if (hasAudioFocus) return
        try {
            val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(speechAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = req
                manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            hasAudioFocus = granted
        } catch (e: Exception) {
            Log.w(TAG, "Failed requesting audio focus", e)
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (!hasAudioFocus) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(null)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed abandoning audio focus", e)
        } finally {
            hasAudioFocus = false
        }
    }

    fun stop() {
        synchronized(lock) {
            pendingSpeech = null
        }
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        clearActivePlayback()
    }

    fun shutdown() {
        cancelInitTimeout()
        synchronized(lock) {
            pendingSpeech = null
            activeMessageId = null
            activeLastUtteranceId = null
            isInitialized = false
            isInitializing = false
        }
        abandonAudioFocus()
        releaseEngineOnly()
        _speakingMessageId.value = null
    }

    private fun releaseEngineOnly() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        } finally {
            tts = null
        }
    }

    private fun clearActivePlayback() {
        synchronized(lock) {
            activeMessageId = null
            activeLastUtteranceId = null
        }
        abandonAudioFocus()
        _speakingMessageId.value = null
    }

    private fun isMatchingActiveUtterance(utteranceId: String?): Boolean {
        val msgId = extractMessageId(utteranceId) ?: return false
        return synchronized(lock) { activeMessageId == msgId }
    }

    private fun notifyError(message: String) {
        mainHandler.post { onSpeechError(message) }
    }

    companion object {
        fun cleanForSpeech(text: String): String {
            return text
                .replace(CODE_BLOCK_REGEX, "code block omitted")
                .replace(MARKDOWN_LINK_REGEX, "$1")
                .replace(URL_REGEX, "")
                .replace(MARKDOWN_CLEAN_REGEX, " ")
                .replace(LIST_MARKER_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        fun containsHindi(text: String): Boolean = DEVANAGARI_REGEX.containsMatchIn(text)

        fun buildUtteranceId(messageId: String, chunkIndex: Int): String =
            "$messageId$CHUNK_SEPARATOR$chunkIndex"

        fun extractMessageId(utteranceId: String?): String? =
            utteranceId?.substringBefore(CHUNK_SEPARATOR)?.takeIf { it.isNotBlank() }

        fun splitIntoChunks(text: String, maxLength: Int = MAX_CHUNK_LENGTH): List<String> {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.length <= maxLength) return listOf(trimmed)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < trimmed.length) {
                val tentativeEnd = (start + maxLength).coerceAtMost(trimmed.length)
                if (tentativeEnd == trimmed.length) {
                    chunks.add(trimmed.substring(start).trim())
                    break
                }
                val slice = trimmed.substring(start, tentativeEnd)
                val sentenceBreak = maxOf(
                    slice.lastIndexOf(". "),
                    slice.lastIndexOf("। "),
                    slice.lastIndexOf("? "),
                    slice.lastIndexOf("! "),
                    slice.lastIndexOf('\n')
                )
                val splitEnd = when {
                    sentenceBreak >= maxLength / 2 -> start + sentenceBreak + 1
                    else -> {
                        val wordBreak = slice.lastIndexOf(' ')
                        if (wordBreak >= maxLength / 2) start + wordBreak else tentativeEnd
                    }
                }
                chunks.add(trimmed.substring(start, splitEnd).trim())
                start = splitEnd
                while (start < trimmed.length && trimmed[start].isWhitespace()) start++
            }
            return chunks.filter { it.isNotEmpty() }
        }
    }
}
