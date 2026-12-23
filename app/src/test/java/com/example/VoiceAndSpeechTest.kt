package com.example

import android.content.Context
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.example.data.LanguageMode
import com.example.voice.VoiceInputManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceAndSpeechTest {

    @Test
    fun `listener callbacks do not recurse on rmsChanged or onError`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rmsLevels = mutableListOf<Float>()
        val errors = mutableListOf<Int>()
        val partials = mutableListOf<String>()
        val finals = mutableListOf<String>()
        var readyCount = 0
        var endCount = 0

        val manager = VoiceInputManager(
            context = context,
            onReady = { readyCount++ },
            onRmsLevelChanged = { rmsLevels.add(it) },
            onPartialResult = { partials.add(it) },
            onFinalResult = { finals.add(it) },
            onRecognitionError = { errors.add(it) },
            onEnd = { endCount++ }
        )

        val listener = manager.createListener()
        listener.onReadyForSpeech(null)
        listener.onRmsChanged(4f)
        listener.onPartialResults(Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("नमस्ते जार्विस"))
        })
        listener.onResults(Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("नमस्ते जार्विस, समय क्या है?"))
        })
        listener.onError(SpeechRecognizer.ERROR_NETWORK)

        assertEquals(1, readyCount)
        assertTrue(rmsLevels.any { it in 0.4f..0.6f })
        assertEquals(listOf("नमस्ते जार्विस"), partials)
        assertEquals(listOf("नमस्ते जार्विस, समय क्या है?"), finals)
        assertEquals(listOf(SpeechRecognizer.ERROR_NETWORK), errors)
        assertEquals(2, endCount)
    }

    @Test
    fun `rescues partial transcript when ERROR_NO_MATCH fires after speech heard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val finals = mutableListOf<String>()
        val errors = mutableListOf<Int>()

        val manager = VoiceInputManager(
            context = context,
            onReady = {},
            onRmsLevelChanged = {},
            onPartialResult = {},
            onFinalResult = { finals.add(it) },
            onRecognitionError = { errors.add(it) },
            onEnd = {}
        )

        val listener = manager.createListener()
        listener.onReadyForSpeech(null)
        listener.onPartialResults(Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("Hello JARVIS what time is it"))
        })
        listener.onError(SpeechRecognizer.ERROR_NO_MATCH)

        assertEquals(listOf("Hello JARVIS what time is it"), finals)
        assertTrue("Expected partial transcript to rescue ERROR_NO_MATCH", errors.isEmpty())
    }

    @Test
    fun `builds Hindi hi-IN and English en-IN recognizer intents properly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = VoiceInputManager(context, {}, {}, {}, {}, {}, {})

        val autoIntent = manager.buildRecognizerIntent(LanguageMode.AUTO, "Speak")
        assertEquals("en-IN", autoIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals(
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            autoIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL)
        )

        val enIntent = manager.buildRecognizerIntent(LanguageMode.ENGLISH, "Speak")
        assertEquals("en-IN", enIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        val hiIntent = manager.buildRecognizerIntent(LanguageMode.HINDI, "बोलें")
        assertEquals("hi-IN", hiIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("बोलें", hiIntent.getStringExtra(RecognizerIntent.EXTRA_PROMPT))
    }

    @Test
    fun `normalizes rms db and flags system fallback errors accurately`() {
        assertEquals(0f, VoiceInputManager.normalizeRmsDb(-5f), 0.001f)
        assertEquals(0.5f, VoiceInputManager.normalizeRmsDb(4f), 0.001f)
        assertEquals(1f, VoiceInputManager.normalizeRmsDb(15f), 0.001f)
        assertTrue(VoiceInputManager.shouldFallbackToSystemActivity(SpeechRecognizer.ERROR_CLIENT))
        assertTrue(VoiceInputManager.shouldFallbackToSystemActivity(SpeechRecognizer.ERROR_SERVER_DISCONNECTED))
        assertFalse(VoiceInputManager.shouldFallbackToSystemActivity(SpeechRecognizer.ERROR_NO_MATCH))
    }
}
