package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantStatus
import com.example.data.MainUiState
import com.example.ui.components.AnimeAvatar
import com.example.ui.components.AuroraBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VoiceWaveform
import com.example.ui.theme.CrimsonHangup
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VoiceCallScreen(
    state: MainUiState,
    onToggleMute: () -> Unit,
    onInterrupt: () -> Unit,
    onCycleLanguage: () -> Unit,
    onEndCall: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onStartListeningNow: () -> Unit
) {
    BackHandler { onEndCall() }

    val formattedTime = formatDuration(state.callDurationSeconds)

    AuroraBackdrop {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top call header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(GlassSurface.copy(alpha = 0.72f))
                        .testTag("call_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextPrimary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.assistant_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                        Text(
                            text = "  •  ${state.settings.language.shortLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }

                StatusPill(status = state.status)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Permission rationale banner if mic access isn't granted
            if (!state.hasMicPermission) {
                GlassCard(
                    borderColor = NeonViolet.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.mic_permission_rationale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRequestMicPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                            modifier = Modifier.testTag("grant_mic_button")
                        ) {
                            Text(stringResource(R.string.cta_grant_mic), color = Color.White)
                        }
                    }
                }
            }

            // Large centerpiece animated anime avatar
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimeAvatar(
                    status = state.status,
                    emotion = state.activeEmotion,
                    micLevel = state.micLevel,
                    speakingLevel = state.speakingLevel,
                    size = 248.dp,
                    showEmotionBadge = true,
                    onTap = {
                        when {
                            state.isSpeaking -> onInterrupt()
                            state.hasMicPermission && !state.isMicMuted -> onStartListeningNow()
                            !state.hasMicPermission -> onRequestMicPermission()
                        }
                    }
                )
            }

            // Live audio waveform
            VoiceWaveform(
                status = state.status,
                micLevel = state.micLevel,
                speakingLevel = state.speakingLevel,
                height = 54.dp,
                barCount = 32,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Live conversation subtitles glass card
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    if (state.liveUserTranscript.isNotBlank()) {
                        Text(
                            text = "You: ${state.liveUserTranscript}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricCyan
                        )
                    }

                    val assistantText = when {
                        state.streamingSubtitle.isNotBlank() -> state.streamingSubtitle
                        state.status == AssistantStatus.LISTENING -> "Go ahead, I'm listening in Hindi, English, or Nepali…"
                        state.status == AssistantStatus.THINKING -> "Let me think for a second…"
                        state.errorMessage != null -> state.errorMessage
                        else -> state.lastAssistantPreview
                    }
                    Text(
                        text = assistantText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (state.errorMessage != null && state.streamingSubtitle.isBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            TextPrimary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Contextual Interrupt button when AI is speaking
            AnimatedVisibility(visible = state.isSpeaking) {
                Surface(
                    onClick = onInterrupt,
                    shape = RoundedCornerShape(50.dp),
                    color = ElectricCyan.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, ElectricCyan),
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .testTag("interrupt_speaking_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_interrupt),
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Stop Speaking & Listen",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Bottom call control dock
            GlassCard(
                shape = RoundedCornerShape(32.dp),
                borderColor = GlassBorder.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    // Mute / Unmute Mic
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.isMicMuted) CrimsonHangup.copy(alpha = 0.26f)
                                    else GlassSurface
                                )
                                .border(
                                    1.dp,
                                    if (state.isMicMuted) CrimsonHangup else GlassBorder,
                                    CircleShape
                                )
                                .testTag("call_mute_button")
                        ) {
                            Icon(
                                imageVector = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.cd_mute_mic),
                                tint = if (state.isMicMuted) CrimsonHangup else TextPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.isMicMuted) stringResource(R.string.cta_unmute)
                            else stringResource(R.string.cta_mute),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    // Switch Language
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onCycleLanguage,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(GlassSurface)
                                .border(1.dp, NeonViolet.copy(alpha = 0.6f), CircleShape)
                                .testTag("call_language_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = "Switch language",
                                tint = ElectricCyan,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.settings.language.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    // Stop Speaking / Talk Now
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                if (state.isSpeaking) onInterrupt() else onStartListeningNow()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(NeonViolet.copy(alpha = 0.28f))
                                .border(1.dp, NeonViolet, CircleShape)
                                .testTag("call_interrupt_button")
                        ) {
                            Icon(
                                imageVector = if (state.isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.cd_interrupt),
                                tint = TextPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.isSpeaking) "Stop" else "Speak",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }

                    // End Call
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(60.dp)
                                .shadow(12.dp, CircleShape, ambientColor = CrimsonHangup, spotColor = CrimsonHangup)
                                .clip(CircleShape)
                                .background(CrimsonHangup)
                                .testTag("call_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.cd_end_call),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "End",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}
