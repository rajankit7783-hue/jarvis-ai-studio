package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CoreStatus
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanBright
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.StarkAmber
import com.example.ui.theme.StarkCrimson
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArcReactorCore(
    status: CoreStatus,
    rmsLevel: Float,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = when (status) {
            CoreStatus.ONLINE -> ArcCyan
            CoreStatus.LISTENING -> StarkAmber
            CoreStatus.THINKING -> ArcCyanBright
            CoreStatus.SPEAKING -> ArcCyan
            CoreStatus.ERROR -> StarkCrimson
        },
        animationSpec = tween(260),
        label = "coreAccent"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (status == CoreStatus.LISTENING) rmsLevel else 0f,
        animationSpec = spring(stiffness = 380f),
        label = "coreRms"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "jarvisCore")
    val slowAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slowAngle"
    )
    val fastAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == CoreStatus.THINKING) 2600 else 7200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "fastAngle"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (status == CoreStatus.SPEAKING) 1.07f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    CoreStatus.SPEAKING -> 420
                    CoreStatus.THINKING -> 620
                    CoreStatus.LISTENING -> 520
                    else -> 2100
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val orbScale = pulse + (smoothedRms * 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClickLabel = stringResource(
                    if (status == CoreStatus.LISTENING) R.string.cd_mic_stop else R.string.cd_mic_start
                ),
                onClick = onClick
            )
            .testTag("jarvis_core_button")
    ) {
        // Outer reactive halo & rotating HUD telemetry rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = canvasSize / 2f

            // Ambient radial glow reacting to status and voice amplitude
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f + smoothedRms * 0.22f),
                        accentColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius
                ),
                radius = baseRadius,
                center = center
            )

            // Outer degree tick ring
            val outerRingRadius = baseRadius * 0.94f
            rotate(degrees = slowAngle, pivot = center) {
                for (i in 0 until 36) {
                    val angleRad = Math.toRadians((i * 10).toDouble())
                    val isMajor = i % 3 == 0
                    val innerR = outerRingRadius - if (isMajor) canvasSize * 0.045f else canvasSize * 0.022f
                    val start = Offset(
                        center.x + (cos(angleRad) * innerR).toFloat(),
                        center.y + (sin(angleRad) * innerR).toFloat()
                    )
                    val end = Offset(
                        center.x + (cos(angleRad) * outerRingRadius).toFloat(),
                        center.y + (sin(angleRad) * outerRingRadius).toFloat()
                    )
                    drawLine(
                        color = accentColor.copy(alpha = if (isMajor) 0.72f else 0.28f),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.2f else 1.2f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Counter-rotating segmented scanner arcs
            val arcRadius = baseRadius * 0.82f
            val arcStroke = (canvasSize * 0.018f).coerceIn(2.5f, 5.5f)
            val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcRect = Size(arcRadius * 2f, arcRadius * 2f)

            rotate(degrees = fastAngle, pivot = center) {
                val sweep = if (status == CoreStatus.THINKING) 85f else 62f
                listOf(0f, 120f, 240f).forEach { start ->
                    drawArc(
                        color = accentColor.copy(alpha = 0.86f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcRect,
                        style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                    )
                }
            }

            // Dynamic voice/speaking ring expansion
            if (status == CoreStatus.LISTENING || status == CoreStatus.SPEAKING || status == CoreStatus.THINKING) {
                val waveRadius = baseRadius * (0.71f + smoothedRms * 0.14f) * pulse.coerceAtMost(1.06f)
                drawCircle(
                    color = accentColor.copy(alpha = 0.45f),
                    radius = waveRadius.coerceAtMost(baseRadius * 0.98f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Generated holographic AI core artwork seamlessly blended inside
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize(0.76f)
                .graphicsLayer {
                    scaleX = orbScale
                    scaleY = orbScale
                }
                .clip(CircleShape)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_jarvis_core_1798045560064),
                contentDescription = stringResource(R.string.cd_jarvis_core),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = slowAngle * 0.35f
                    }
            )
            // Radial edge feather into obsidian background
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.Transparent,
                        0.68f to Color.Transparent,
                        0.92f to JarvisVoid.copy(alpha = 0.72f),
                        1.0f to JarvisVoid
                    )
                )
            }
        }

        // Subtle inner rim highlight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        )
    }
}
