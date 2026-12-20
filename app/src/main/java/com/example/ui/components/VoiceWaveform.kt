package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AssistantStatus
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SakuraPink
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VoiceWaveform(
    status: AssistantStatus,
    micLevel: Float,
    speakingLevel: Float,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    barCount: Int = 28
) {
    val transition = rememberInfiniteTransition(label = "waveform_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    AssistantStatus.SPEAKING -> 760
                    AssistantStatus.LISTENING -> 950
                    AssistantStatus.THINKING -> 1400
                    else -> 2800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val gradientColors = when (status) {
        AssistantStatus.SPEAKING -> listOf(ElectricCyan, NeonViolet, ElectricCyan)
        AssistantStatus.LISTENING -> listOf(NeonViolet, ElectricCyan, SakuraPink)
        AssistantStatus.THINKING -> listOf(ElectricBlue, NeonViolet, ElectricCyan)
        AssistantStatus.ERROR -> listOf(SakuraPink, NeonViolet)
        AssistantStatus.IDLE -> listOf(NeonViolet.copy(alpha = 0.6f), ElectricCyan.copy(alpha = 0.6f))
    }

    val energy = when (status) {
        AssistantStatus.LISTENING -> (0.25f + micLevel * 0.75f).coerceIn(0.2f, 1f)
        AssistantStatus.SPEAKING -> (0.3f + speakingLevel * 0.7f).coerceIn(0.2f, 1f)
        AssistantStatus.THINKING -> 0.42f
        else -> 0.14f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val totalWidth = size.width
        val totalHeight = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.52f).coerceAtLeast(3.dp.toPx())
        val centerY = totalHeight / 2f
        val maxBarHeight = totalHeight * 0.9f
        val minBarHeight = 5.dp.toPx()

        val brush = Brush.horizontalGradient(colors = gradientColors)

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            // Taper outer bars into an expressive symmetric envelope
            val envelope = sin(normalizedPos * PI).toFloat().coerceAtLeast(0.18f)
            val wave1 = sin(phase + i * 0.55f)
            val wave2 = sin(phase * 1.5f - i * 0.35f)
            val combined = abs(wave1 * 0.62f + wave2 * 0.38f)

            val barHeight = (minBarHeight + (maxBarHeight - minBarHeight) * envelope * energy * (0.28f + combined * 0.72f))
                .coerceIn(minBarHeight, maxBarHeight)

            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            val y = centerY - barHeight / 2f

            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (status == AssistantStatus.IDLE) 0.5f else 0.95f
            )
        }
    }
}
