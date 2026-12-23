package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudGridLine
import com.example.ui.theme.JarvisAbyss
import com.example.ui.theme.JarvisVoid

@Composable
fun JarvisHudBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(JarvisAbyss, JarvisVoid, JarvisAbyss)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            // Top atmospheric arc glow behind the JARVIS core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ArcCyan.copy(alpha = 0.14f),
                        ArcCyan.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(width * 0.5f, height * 0.24f),
                    radius = width.coerceAtLeast(height) * 0.52f
                ),
                radius = width.coerceAtLeast(height) * 0.52f,
                center = Offset(width * 0.5f, height * 0.24f)
            )

            // Subtle blueprint grid
            val stepPx = 42.dp.toPx()
            var x = stepPx
            while (x < width) {
                drawLine(
                    color = HudGridLine,
                    start = Offset(x, 0f),
                    end = Offset(x, height),
                    strokeWidth = 1f
                )
                x += stepPx
            }
            var y = stepPx
            while (y < height) {
                drawLine(
                    color = HudGridLine,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1f
                )
                y += stepPx
            }

            // Corner HUD framing brackets
            val margin = 16.dp.toPx()
            val bracketLen = 22.dp.toPx()
            val strokeW = 2.dp.toPx()
            val bracketColor = ArcCyan.copy(alpha = 0.28f)

            // Top-left
            drawLine(bracketColor, Offset(margin, margin), Offset(margin + bracketLen, margin), strokeW, StrokeCap.Round)
            drawLine(bracketColor, Offset(margin, margin), Offset(margin, margin + bracketLen), strokeW, StrokeCap.Round)
            // Top-right
            drawLine(bracketColor, Offset(width - margin, margin), Offset(width - margin - bracketLen, margin), strokeW, StrokeCap.Round)
            drawLine(bracketColor, Offset(width - margin, margin), Offset(width - margin, margin + bracketLen), strokeW, StrokeCap.Round)
            // Bottom-left
            drawLine(bracketColor, Offset(margin, height - margin), Offset(margin + bracketLen, height - margin), strokeW, StrokeCap.Round)
            drawLine(bracketColor, Offset(margin, height - margin), Offset(margin, height - margin - bracketLen), strokeW, StrokeCap.Round)
            // Bottom-right
            drawLine(bracketColor, Offset(width - margin, height - margin), Offset(width - margin - bracketLen, height - margin), strokeW, StrokeCap.Round)
            drawLine(bracketColor, Offset(width - margin, height - margin), Offset(width - margin, height - margin - bracketLen), strokeW, StrokeCap.Round)
        }
        content()
    }
}
