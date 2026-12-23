package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.MessageRole
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanBorder
import com.example.ui.theme.ArcCyanGlow
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceHigh
import com.example.ui.theme.JarvisSurfaceUser
import com.example.ui.theme.StarkCrimson
import com.example.ui.theme.StarkCrimsonSoft
import com.example.ui.theme.StarkSky
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun JarvisMessageBubble(
    message: ChatMessage,
    isSpeaking: Boolean,
    onToggleSpeak: (ChatMessage) -> Unit,
    onCopy: (String) -> Unit,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val timeLabel = remember(message.timestampMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMillis))
    }

    when (message.role) {
        MessageRole.USER -> UserBubble(
            text = message.text,
            timeLabel = timeLabel,
            modifier = modifier
        )

        MessageRole.JARVIS -> AssistantBubble(
            message = message,
            timeLabel = timeLabel,
            isSpeaking = isSpeaking,
            onToggleSpeak = onToggleSpeak,
            onCopy = onCopy,
            modifier = modifier
        )

        MessageRole.ERROR -> ErrorBubble(
            message = message,
            timeLabel = timeLabel,
            onRetry = onRetry,
            modifier = modifier
        )
    }
}

@Composable
private fun UserBubble(
    text: String,
    timeLabel: String,
    modifier: Modifier = Modifier
) {
    val shape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp, topEnd = 4.dp, bottomStart = 4.dp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = shape,
            color = JarvisSurfaceUser.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, StarkSky.copy(alpha = 0.55f)),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .testTag("user_message_bubble")
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.user_sender_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkSky
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextMuted
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = HudTextPrimary
                )
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    message: ChatMessage,
    timeLabel: String,
    isSpeaking: Boolean,
    onToggleSpeak: (ChatMessage) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CutCornerShape(topEnd = 16.dp, bottomStart = 14.dp, topStart = 4.dp, bottomEnd = 4.dp)
    val borderColor = if (isSpeaking) ArcCyan else ArcCyanBorder

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = shape,
            color = JarvisSurface.copy(alpha = 0.90f),
            border = BorderStroke(if (isSpeaking) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .widthIn(max = 330.dp)
                .testTag("jarvis_message_bubble")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                if (isSpeaking) ArcCyanGlow else Color.Transparent,
                                JarvisSurfaceHigh.copy(alpha = 0.25f)
                            )
                        )
                    )
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isSpeaking || message.isStreaming) ArcCyan else ArcCyan.copy(alpha = 0.65f))
                    )
                    Text(
                        text = stringResource(R.string.jarvis_sender_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = HudTextMuted
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (message.text.isEmpty() && message.isStreaming) {
                    ThinkingDotsRow(modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp))
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = HudTextPrimary,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }

                if (!message.isStreaming && message.text.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { onToggleSpeak(message) },
                            modifier = Modifier.testTag("speak_message_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(
                                    if (isSpeaking) R.string.cd_stop_speaking else R.string.cd_speak_message
                                ),
                                tint = if (isSpeaking) ArcCyan else HudTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onCopy(message.text) },
                            modifier = Modifier.testTag("copy_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_message),
                                tint = HudTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ErrorBubble(
    message: ChatMessage,
    timeLabel: String,
    onRetry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StarkCrimsonSoft,
            border = BorderStroke(1.dp, StarkCrimson.copy(alpha = 0.7f)),
            modifier = Modifier
                .widthIn(max = 330.dp)
                .testTag("error_message_bubble")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = StarkCrimson,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.jarvis_status_error)} • $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarkCrimson
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = HudTextPrimary
                )
                val retryPrompt = message.retryPrompt
                if (!retryPrompt.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { onRetry(retryPrompt) },
                        colors = ButtonDefaults.textButtonColors(contentColor = ArcCyan),
                        modifier = Modifier.testTag("retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_retry_message),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.retry_label),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingDotsRow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "thinkingDots")
    val a1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "d1"
    )
    val a2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 160), RepeatMode.Reverse),
        label = "d2"
    )
    val a3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, delayMillis = 320), RepeatMode.Reverse),
        label = "d3"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(a1, a2, a3).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ArcCyan.copy(alpha = alpha))
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.thinking_hint),
            style = MaterialTheme.typography.labelMedium,
            color = HudTextSecondary
        )
    }
}
