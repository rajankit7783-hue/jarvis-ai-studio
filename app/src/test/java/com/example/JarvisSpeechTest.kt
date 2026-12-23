package com.example

import com.example.data.LanguageMode
import com.example.voice.JarvisSpeechManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisSpeechTest {

    @Test
    fun `detects Devanagari Hindi text accurately`() {
        assertTrue(JarvisSpeechManager.containsHindi("नमस्ते सर, मैं जार्विस हूँ।"))
        assertFalse(JarvisSpeechManager.containsHindi("Hello Sir, I am JARVIS."))
        assertTrue(JarvisSpeechManager.containsHindi("Status: सब कुछ ठीक है"))
    }

    @Test
    fun `cleans markdown formatting and urls before speaking aloud`() {
        val raw = "## Status\n**All systems** are `online`. Visit https://example.com\n- Arc reactor: 100%\n[Read more](https://example.com)"
        val cleaned = JarvisSpeechManager.cleanForSpeech(raw)
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("`"))
        assertFalse(cleaned.contains("##"))
        assertFalse(cleaned.contains("https://example.com"))
        assertTrue(cleaned.contains("All systems"))
        assertTrue(cleaned.contains("Read more"))
    }

    @Test
    fun `splits long responses safely on sentence boundaries`() {
        val sentence = "All systems are operational, Sir. "
        val longText = sentence.repeat(120)
        val chunks = JarvisSpeechManager.splitIntoChunks(longText, maxLength = 500)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 500 && it.isNotBlank() })
        assertTrue(chunks.first().endsWith("."))
    }

    @Test
    fun `extracts message id from chunked utterance id`() {
        val utteranceId = JarvisSpeechManager.buildUtteranceId("msg-123", 2)
        assertEquals("msg-123", JarvisSpeechManager.extractMessageId(utteranceId))
    }

    @Test
    fun `language mode cycles AUTO to ENGLISH to HINDI to AUTO`() {
        assertEquals(LanguageMode.ENGLISH, LanguageMode.AUTO.next())
        assertEquals(LanguageMode.HINDI, LanguageMode.ENGLISH.next())
        assertEquals(LanguageMode.AUTO, LanguageMode.HINDI.next())
    }
}
