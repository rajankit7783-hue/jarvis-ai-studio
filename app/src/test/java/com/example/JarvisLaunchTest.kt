package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class JarvisLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main screen renders welcome message controls cycles language and toggles audio`() {
        composeRule.onNodeWithText("JARVIS AI").assertIsDisplayed()
        composeRule.onNodeWithText("Hello Sir, I am JARVIS. How can I help you?").assertIsDisplayed()
        composeRule.onNodeWithTag("mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("send_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
        composeRule.onNodeWithTag("jarvis_core_button").assertIsDisplayed()

        // Verify per-message speaker button and mute/unmute toggle work cleanly
        composeRule.onNodeWithTag("speak_message_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("auto_speak_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("auto_speak_toggle").performClick()

        // Verify language pill cycles AUTO -> EN -> HI -> AUTO
        composeRule.onNodeWithText("AUTO").assertIsDisplayed()
        composeRule.onNodeWithTag("language_mode_button").performClick()
        composeRule.onNodeWithText("EN").assertIsDisplayed()
        composeRule.onNodeWithTag("language_mode_button").performClick()
        composeRule.onNodeWithText("HI").assertIsDisplayed()
        composeRule.onNodeWithTag("language_mode_button").performClick()
        composeRule.onNodeWithText("AUTO").assertIsDisplayed()
    }
}
