package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun LiveWaveformVisualizer(
    waveform: FloatArray,
    rms: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 100.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_idle")
    val idlePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0F172A))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val midY = size.height / 2f
            val path = Path()

            val primaryColor = Color(0xFF06B6D4)
            val secondaryColor = Color(0xFF8B5CF6)
            val strokeBrush = Brush.horizontalGradient(
                colors = listOf(primaryColor, secondaryColor, Color(0xFFEC4899))
            )

            if (isActive && rms > 0.005f) {
                val step = width / (waveform.size - 1).coerceAtLeast(1)
                for (i in waveform.indices) {
                    val x = i * step
                    // amplify sample with safety clamp
                    val amp = (waveform[i] * midY * 1.8f).coerceIn(-midY * 0.9f, midY * 0.9f)
                    val y = midY + amp
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
            } else if (isActive) {
                // Subtle breathing line when active but silent
                val points = 32
                val step = width / points
                for (i in 0..points) {
                    val x = i * step
                    val y = midY + sin(i * 0.4f + idlePhase) * 6f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
            } else {
                // Inactive flat baseline with soft dots
                drawLine(
                    color = Color.White.copy(alpha = 0.2f),
                    start = Offset(0f, midY),
                    end = Offset(width, midY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@Canvas
            }

            drawPath(
                path = path,
                brush = strokeBrush,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Draw ambient glow under wave
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.35f),
                        secondaryColor.copy(alpha = 0.35f),
                        Color(0xFFEC4899).copy(alpha = 0.35f)
                    )
                ),
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun FrequencyBarSpectrum(
    rms: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 24
) {
    val animatedRms = remember { Animatable(0f) }
    LaunchedEffect(rms) {
        animatedRms.animateTo(
            targetValue = rms.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 60)
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0F172A))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        val currentLevel = if (isActive) animatedRms.value else 0f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val totalWidth = size.width
            val totalHeight = size.height
            val barWidth = (totalWidth / barCount) * 0.65f
            val spacing = (totalWidth - (barWidth * barCount)) / (barCount - 1).coerceAtLeast(1)

            for (i in 0 until barCount) {
                val x = i * (barWidth + spacing)
                // Curve height based on frequency distribution (bell-ish around mid)
                val curve = sin((i.toFloat() / barCount) * Math.PI).toFloat()
                val minH = 4.dp.toPx()
                val maxH = totalHeight * 0.95f
                val barHeight = if (isActive && currentLevel > 0.005f) {
                    (minH + (currentLevel * maxH * (0.6f + curve * 0.8f))).coerceIn(minH, maxH)
                } else {
                    minH
                }

                val barBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF06B6D4),
                        Color(0xFF8B5CF6)
                    ),
                    startY = totalHeight - barHeight,
                    endY = totalHeight
                )

                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(x, totalHeight - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun CircularVoiceRadar(
    rms: Float,
    isActive: Boolean,
    avatarColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val scaleMultiplier = if (isActive) {
        (1.0f + (rms * 1.5f).coerceAtMost(0.6f)) * pulseScale
    } else {
        1.0f
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Outer pulsing ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension / 2.6f
            val radius = baseRadius * scaleMultiplier

            if (isActive) {
                drawCircle(
                    color = avatarColor.copy(alpha = 0.2f),
                    radius = radius.coerceAtMost(this.size.minDimension / 2f),
                    center = center
                )
                drawCircle(
                    color = avatarColor.copy(alpha = 0.45f),
                    radius = (radius * 0.85f).coerceAtMost(this.size.minDimension / 2f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Central Avatar Core
        Box(
            modifier = Modifier
                .size(size * 0.55f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            avatarColor,
                            avatarColor.copy(alpha = 0.75f),
                            Color(0xFF0F172A)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isActive) Icons.Default.GraphicEq else Icons.Default.Mic,
                contentDescription = "Voice Indicator",
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
