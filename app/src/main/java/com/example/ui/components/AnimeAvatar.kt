package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantStatus
import com.example.data.VoiceEmotion
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.SakuraPink
import com.example.ui.theme.StarlightGold
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private enum class AvatarPose {
    IDLE,
    TALKING,
    THINKING
}

@Composable
fun AnimeAvatar(
    status: AssistantStatus,
    emotion: VoiceEmotion,
    micLevel: Float,
    speakingLevel: Float,
    size: Dp = 240.dp,
    showEmotionBadge: Boolean = true,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "avatar_motion")

    val breathOffset by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_offset"
    )

    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    AssistantStatus.THINKING -> 5500
                    AssistantStatus.SPEAKING -> 7500
                    AssistantStatus.LISTENING -> 9000
                    else -> 16000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )

    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_phase"
    )

    // Periodic gentle blink visual cue
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3800L)
            isBlinking = true
            delay(135L)
            isBlinking = false
        }
    }
    val blinkAlpha by animateFloatAsState(
        targetValue = if (isBlinking && status != AssistantStatus.SPEAKING) 0.62f else 0f,
        animationSpec = tween(durationMillis = 70),
        label = "blink_alpha"
    )

    // Lip-sync frame toggle synced to TTS speech pulse
    val pose = when {
        status == AssistantStatus.SPEAKING && speakingLevel > 0.34f -> AvatarPose.TALKING
        status == AssistantStatus.THINKING -> AvatarPose.THINKING
        status == AssistantStatus.LISTENING && micLevel < 0.25f -> AvatarPose.THINKING
        else -> AvatarPose.IDLE
    }

    val activeLevel = when (status) {
        AssistantStatus.SPEAKING -> speakingLevel
        AssistantStatus.LISTENING -> micLevel
        AssistantStatus.THINKING -> 0.28f + pulsePhase * 0.22f
        else -> 0.1f + pulsePhase * 0.08f
    }
    val animatedLevel by animateFloatAsState(
        targetValue = activeLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "avatar_audio_level"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.SPEAKING -> ElectricCyan
            AssistantStatus.LISTENING -> NeonViolet
            AssistantStatus.THINKING -> ElectricBlue
            AssistantStatus.ERROR -> SakuraPink
            AssistantStatus.IDLE -> when (emotion) {
                VoiceEmotion.ROMANTIC -> SakuraPink
                VoiceEmotion.HAPPY, VoiceEmotion.EXCITED -> StarlightGold
                VoiceEmotion.FUNNY -> EmeraldPulse
                else -> NeonViolet
            }
        },
        animationSpec = tween(420),
        label = "primary_glow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.SPEAKING -> NeonViolet
            AssistantStatus.LISTENING -> ElectricCyan
            AssistantStatus.THINKING -> NeonViolet
            else -> ElectricCyan
        },
        animationSpec = tween(420),
        label = "secondary_glow"
    )

    val avatarDescription = stringResource(R.string.cd_avatar)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size + 52.dp)
                .offset(y = breathOffset.dp)
                .then(
                    if (onTap != null) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = "Interact with Anime X Nepal",
                            onClick = onTap
                        )
                    } else Modifier
                )
                .semantics { contentDescription = avatarDescription }
        ) {
            // Outer reactive neon glow & orbital holographic ring
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseRadius = this.size.minDimension * 0.39f

                // Ambient radial aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.28f + animatedLevel * 0.26f),
                            secondaryGlow.copy(alpha = 0.14f + animatedLevel * 0.12f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius * (1.42f + animatedLevel * 0.2f)
                    ),
                    radius = baseRadius * (1.42f + animatedLevel * 0.2f),
                    center = center
                )

                // Reactive outer echo ring
                drawCircle(
                    color = primaryGlow.copy(alpha = 0.24f + animatedLevel * 0.32f),
                    radius = baseRadius + (8.dp.toPx() + animatedLevel * 18.dp.toPx()),
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Rotating cyber-arc segments
                rotate(degrees = ringRotation, pivot = center) {
                    val arcSize = Size(
                        (baseRadius + 16.dp.toPx()) * 2f,
                        (baseRadius + 16.dp.toPx()) * 2f
                    )
                    val topLeft = Offset(center.x - arcSize.width / 2f, center.y - arcSize.height / 2f)

                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(primaryGlow, secondaryGlow, Color.Transparent, primaryGlow)
                        ),
                        startAngle = 0f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(secondaryGlow, primaryGlow, Color.Transparent, secondaryGlow)
                        ),
                        startAngle = 180f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Orbiting star spark particles
                val particleCount = 6
                val orbitRadius = baseRadius + 22.dp.toPx() + animatedLevel * 5.dp.toPx()
                for (i in 0 until particleCount) {
                    val angleRad = Math.toRadians((ringRotation * 0.7 + i * (360.0 / particleCount)))
                    val px = center.x + (orbitRadius * cos(angleRad)).toFloat()
                    val py = center.y + (orbitRadius * sin(angleRad)).toFloat()
                    drawCircle(
                        color = if (i % 2 == 0) primaryGlow else secondaryGlow,
                        radius = (if (i % 2 == 0) 3.dp else 2.2.dp).toPx(),
                        center = Offset(px, py),
                        alpha = 0.75f
                    )
                }
            }

            // Inner glowing avatar frame
            Box(
                modifier = Modifier
                    .size(size)
                    .shadow(
                        elevation = 24.dp,
                        shape = CircleShape,
                        ambientColor = primaryGlow,
                        spotColor = secondaryGlow
                    )
                    .clip(CircleShape)
                    .border(
                        width = 2.5.dp,
                        brush = Brush.linearGradient(listOf(primaryGlow, secondaryGlow)),
                        shape = CircleShape
                    )
                    .background(ObsidianNight)
            ) {
                Crossfade(
                    targetState = pose,
                    animationSpec = tween(durationMillis = if (status == AssistantStatus.SPEAKING) 85 else 300),
                    label = "avatar_expression_crossfade"
                ) { currentPose ->
                    val drawableRes = when (currentPose) {
                        AvatarPose.TALKING -> R.drawable.img_avatar_talking
                        AvatarPose.THINKING -> R.drawable.img_avatar_thinking
                        AvatarPose.IDLE -> R.drawable.img_avatar_idle
                    }
                    Image(
                        painter = painterResource(id = drawableRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Subtle soft eye-blink twilight veil aligned near the upper eye plane
                if (blinkAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.34f to Color.Transparent,
                                        0.43f to ObsidianNight.copy(alpha = blinkAlpha * 0.55f),
                                        0.49f to Color.Transparent
                                    )
                                )
                            )
                    )
                }

                // Subtle bottom vignette ring inside portrait for crisp edge depth
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Transparent,
                                    ObsidianNight.copy(alpha = 0.35f)
                                )
                            )
                        )
                )
            }
        }

        if (showEmotionBadge) {
            Spacer(modifier = Modifier.size(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .background(GlassSurface.copy(alpha = 0.85f))
                    .border(
                        width = 1.dp,
                        color = primaryGlow.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(50.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = when {
                        status == AssistantStatus.SPEAKING -> Icons.Rounded.GraphicEq
                        status == AssistantStatus.THINKING -> Icons.Rounded.Psychology
                        emotion == VoiceEmotion.ROMANTIC -> Icons.Rounded.Favorite
                        emotion == VoiceEmotion.FUNNY || emotion == VoiceEmotion.HAPPY -> Icons.Rounded.SentimentVerySatisfied
                        else -> Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = primaryGlow,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when (status) {
                        AssistantStatus.LISTENING -> "Listening to you"
                        AssistantStatus.THINKING -> "Thinking…"
                        AssistantStatus.SPEAKING -> "${emotion.displayName} • Speaking"
                        AssistantStatus.ERROR -> "Check connection"
                        AssistantStatus.IDLE -> "${emotion.displayName} Mood"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
