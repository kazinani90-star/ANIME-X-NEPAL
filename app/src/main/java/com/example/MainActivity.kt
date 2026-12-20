package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppScreen
import com.example.data.ExternalIntentAction
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceCallScreen
import com.example.ui.theme.AnimeXNepalTheme
import java.net.URLEncoder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )

        setContent {
            AnimeXNepalTheme {
                AnimeXNepalApp()
            }
        }
    }
}

@Composable
fun AnimeXNepalApp(
    viewModel: MainViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicPermissionChanged(granted)
    }

    // Sync initial RECORD_AUDIO permission status
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onMicPermissionChanged(granted)
    }

    // Execute voice-triggered external Android intents cleanly
    LaunchedEffect(state.pendingExternalAction) {
        val action = state.pendingExternalAction ?: return@LaunchedEffect
        try {
            when (action) {
                is ExternalIntentAction.OpenPackageOrUrl -> {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(action.packageName)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launchIntent)
                    } else {
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(action.fallbackUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(browserIntent)
                    }
                }

                is ExternalIntentAction.SearchWeb -> {
                    val encoded = URLEncoder.encode(action.query, "UTF-8")
                    val searchIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=$encoded")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(searchIntent)
                }
            }
        } catch (_: ActivityNotFoundException) {
            // Device has no handler for external intent
        } finally {
            viewModel.clearPendingExternalAction()
        }
    }

    AnimatedContent(
        targetState = state.currentScreen,
        transitionSpec = {
            (fadeIn() + slideInHorizontally { it / 12 }) togetherWith
                (fadeOut() + slideOutHorizontally { -it / 12 })
        },
        label = "screen_transition"
    ) { screen ->
        when (screen) {
            AppScreen.HOME -> {
                HomeScreen(
                    state = state,
                    onStartVoiceCall = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicPermissionChanged(granted)
                        if (!granted) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        viewModel.startVoiceCall()
                    },
                    onOpenChat = { viewModel.navigateTo(AppScreen.CHAT) },
                    onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                    onSelectLanguage = { viewModel.setLanguage(it) },
                    onQuickCommand = { viewModel.executeQuickCommandFromHome(it) },
                    onSpeakPreview = { viewModel.speakVoicePreview() },
                    onDismissError = { viewModel.dismissError() }
                )
            }

            AppScreen.VOICE_CALL -> {
                VoiceCallScreen(
                    state = state,
                    onToggleMute = { viewModel.toggleMute() },
                    onInterrupt = { viewModel.interruptSpeaking() },
                    onCycleLanguage = { viewModel.cycleLanguage() },
                    onEndCall = { viewModel.endVoiceCall() },
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onStartListeningNow = { viewModel.startListeningNow() }
                )
            }

            AppScreen.CHAT -> {
                ChatScreen(
                    state = state,
                    onBack = { viewModel.navigateTo(AppScreen.HOME) },
                    onSendMessage = { viewModel.sendChatMessage(it) },
                    onStartVoiceDictation = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            viewModel.onMicPermissionChanged(true)
                            viewModel.startVoiceDictationForChat()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onStopSpeaking = { viewModel.stopSpeaking() },
                    onSpeakMessage = { viewModel.speakMessage(it) },
                    onStartCall = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicPermissionChanged(granted)
                        if (!granted) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        viewModel.startVoiceCall()
                    },
                    onClearChat = { viewModel.clearSessionMemory() }
                )
            }

            AppScreen.SETTINGS -> {
                SettingsScreen(
                    state = state,
                    onBack = { viewModel.navigateTo(AppScreen.HOME) },
                    onLanguageChange = { viewModel.setLanguage(it) },
                    onEmotionChange = { viewModel.setEmotion(it) },
                    onSpeechRateChange = { viewModel.setSpeechRate(it) },
                    onPitchChange = { viewModel.setPitch(it) },
                    onVolumeChange = { viewModel.setVolume(it) },
                    onAutoSpeakChange = { viewModel.setAutoSpeakInChat(it) },
                    onContinuousCallChange = { viewModel.setContinuousCall(it) },
                    onSelectVoice = { viewModel.selectVoice(it) },
                    onTestVoice = { viewModel.speakVoicePreview() },
                    onClearMemory = { viewModel.clearSessionMemory() }
                )
            }
        }
    }
}
