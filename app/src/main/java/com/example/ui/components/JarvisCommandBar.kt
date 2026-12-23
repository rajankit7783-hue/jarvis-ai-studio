package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LanguageMode
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanBorder
import com.example.ui.theme.ArcCyanDim
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceHigh
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.StarkAmber
import com.example.ui.theme.StarkAmberSoft

@Composable
fun JarvisCommandBar(
    inputText: String,
    languageMode: LanguageMode,
    isGenerating: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    rmsLevel: Float,
    onInputChanged: (String) -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canSend = inputText.isNotBlank() && !isGenerating
    val isHindi = languageMode == LanguageMode.HINDI

    val micContainerColor by animateColorAsState(
        targetValue = if (isListening) StarkAmber else JarvisSurfaceHigh,
        animationSpec = tween(220),
        label = "micBg"
    )
    val micContentColor by animateColorAsState(
        targetValue = if (isListening) JarvisVoid else ArcCyan,
        animationSpec = tween(220),
        label = "micFg"
    )

    val sendContainerColor by animateColorAsState(
        targetValue = if (canSend) ArcCyan else JarvisSurfaceHigh,
        animationSpec = tween(200),
        label = "sendBg"
    )
    val sendContentColor by animateColorAsState(
        targetValue = if (canSend) JarvisVoid else HudTextMuted,
        animationSpec = tween(200),
        label = "sendFg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Live Voice Listening Banner
        AnimatedVisibility(
            visible = isListening,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StarkAmberSoft,
                border = BorderStroke(1.dp, StarkAmber.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("listening_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    VoiceLevelBars(rmsLevel = rmsLevel)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = partialTranscript.ifBlank {
                            stringResource(if (isHindi) R.string.listening_hint_hi else R.string.listening_hint_en)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Bottom Docked Input + Mic + Send
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = JarvisSurface.copy(alpha = 0.94f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isListening) StarkAmber.copy(alpha = 0.8f) else ArcCyanBorder
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    placeholder = {
                        Text(
                            text = stringResource(
                                if (isHindi) R.string.input_placeholder_hi else R.string.input_placeholder_en
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = HudTextPrimary),
                    singleLine = false,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend) onSendClick() }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = ArcCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Spacer(modifier = Modifier.width(4.dp))

                // Microphone Button (48.dp guaranteed touch target)
                Surface(
                    onClick = onMicClick,
                    shape = CircleShape,
                    color = micContainerColor,
                    border = BorderStroke(1.dp, if (isListening) StarkAmber else ArcCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(48.dp)
                        .scale(if (isListening) 1f + (rmsLevel * 0.08f) else 1f)
                        .testTag("mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = stringResource(
                                if (isListening) R.string.cd_mic_stop else R.string.cd_mic_start
                            ),
                            tint = micContentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Send Button (48.dp guaranteed touch target)
                Surface(
                    onClick = onSendClick,
                    enabled = canSend,
                    shape = CircleShape,
                    color = sendContainerColor,
                    border = BorderStroke(
                        1.dp,
                        if (canSend) ArcCyan else ArcCyanDim.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = sendContentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceLevelBars(rmsLevel: Float) {
    val transition = rememberInfiniteTransition(label = "voiceBars")
    val p1 by transition.animateFloat(0.35f, 1f, infiniteRepeatable(tween(340), RepeatMode.Reverse), "b1")
    val p2 by transition.animateFloat(0.45f, 1f, infiniteRepeatable(tween(260, 80), RepeatMode.Reverse), "b2")
    val p3 by transition.animateFloat(0.3f, 1f, infiniteRepeatable(tween(380, 140), RepeatMode.Reverse), "b3")
    val p4 by transition.animateFloat(0.4f, 0.95f, infiniteRepeatable(tween(300, 60), RepeatMode.Reverse), "b4")

    val boost = 0.55f + (rmsLevel * 0.65f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(24.dp)
    ) {
        listOf(p1, p2, p3, p4).forEach { factor ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((6f + 16f * (factor * boost).coerceIn(0.15f, 1f)).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(StarkAmber)
            )
        }
    }
}
