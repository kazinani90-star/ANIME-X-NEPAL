package com.example

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiAssistantRepository
import com.example.data.AppScreen
import com.example.data.AssistantStatus
import com.example.data.ChatMessage
import com.example.data.ExternalIntentAction
import com.example.data.MainUiState
import com.example.data.MessageRole
import com.example.data.ParsedVoiceCommand
import com.example.data.SettingsRepository
import com.example.data.VoiceEmotion
import com.example.data.VoiceLanguage
import com.example.voice.FemaleVoiceManager
import com.example.voice.SpeechInputManager
import com.example.voice.VoiceCommandParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val aiRepository = GeminiAssistantRepository()
    private val voiceManager = FemaleVoiceManager(application)
    private val speechManager = SpeechInputManager(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var activeAiJob: Job? = null
    private var callTimerJob: Job? = null
    private var resumeListenJob: Job? = null

    private var lastAssistantSpokenText: String = _uiState.value.lastAssistantPreview
    private var lastAssistantLanguage: VoiceLanguage = VoiceLanguage.ENGLISH
    private var lastAssistantEmotion: VoiceEmotion = VoiceEmotion.CARING

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { loaded ->
                _uiState.update { state ->
                    state.copy(
                        settings = loaded,
                        activeEmotion = if (state.status == AssistantStatus.IDLE) {
                            loaded.defaultEmotion
                        } else {
                            state.activeEmotion
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            voiceManager.isSpeaking.collect { speaking ->
                _uiState.update { state ->
                    val updatedStatus = when {
                        speaking -> AssistantStatus.SPEAKING
                        state.status == AssistantStatus.SPEAKING -> AssistantStatus.IDLE
                        else -> state.status
                    }
                    state.copy(isSpeaking = speaking, status = updatedStatus)
                }
            }
        }
        viewModelScope.launch {
            voiceManager.speakingLevel.collect { level ->
                _uiState.update { it.copy(speakingLevel = level) }
            }
        }
        viewModelScope.launch {
            voiceManager.availableVoices.collect { voices ->
                _uiState.update { it.copy(availableVoices = voices) }
            }
        }
        viewModelScope.launch {
            voiceManager.activeVoiceLabel.collect { label ->
                _uiState.update { it.copy(activeVoiceLabel = label) }
            }
        }
        viewModelScope.launch {
            speechManager.micLevel.collect { level ->
                _uiState.update { it.copy(micLevel = level) }
            }
        }
    }

    fun onMicPermissionChanged(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasMicPermission = granted,
                showMicPermissionRationale = !granted
            )
        }
        if (granted && _uiState.value.isCallActive && !_uiState.value.isMicMuted && !_uiState.value.isSpeaking) {
            beginListeningLoop()
        }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen, errorMessage = null) }
    }

    fun clearPendingExternalAction() {
        _uiState.update { it.copy(pendingExternalAction = null) }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                errorMessage = null,
                status = if (it.status == AssistantStatus.ERROR) AssistantStatus.IDLE else it.status
            )
        }
    }

    // ---- VOICE CALL FLOW ----

    fun startVoiceCall() {
        resumeListenJob?.cancel()
        activeAiJob?.cancel()
        voiceManager.stop()
        speechManager.cancel()

        _uiState.update {
            it.copy(
                currentScreen = AppScreen.VOICE_CALL,
                isCallActive = true,
                isMicMuted = false,
                callDurationSeconds = 0L,
                streamingSubtitle = "",
                liveUserTranscript = "",
                errorMessage = null,
                status = AssistantStatus.IDLE
            )
        }

        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                _uiState.update { it.copy(callDurationSeconds = it.callDurationSeconds + 1L) }
            }
        }

        val state = _uiState.value
        val greeting = when (state.settings.language) {
            VoiceLanguage.HINDI -> "नमस्ते! मैं अनिमे एक्स नेपाल हूँ। बताओ, आज किस बारे में बात करनी है?"
            VoiceLanguage.NEPALI -> "नमस्ते! म एनिमे एक्स नेपाल हुँ। भन न, आज के कुरा गरौं?"
            else -> "Hi! I'm Anime X Nepal. I'm right here—what would you like to talk about?"
        }

        speakAssistantReply(
            text = greeting,
            language = if (state.settings.language == VoiceLanguage.AUTO) VoiceLanguage.ENGLISH else state.settings.language,
            emotion = VoiceEmotion.HAPPY,
            updatePreview = true
        ) {
            if (_uiState.value.isCallActive && !_uiState.value.isMicMuted && _uiState.value.hasMicPermission) {
                scheduleResumeListening(380L)
            }
        }
    }

    fun endVoiceCall() {
        resumeListenJob?.cancel()
        activeAiJob?.cancel()
        callTimerJob?.cancel()
        callTimerJob = null
        speechManager.cancel()
        voiceManager.stop()

        _uiState.update {
            it.copy(
                isCallActive = false,
                isMicMuted = false,
                callDurationSeconds = 0L,
                liveUserTranscript = "",
                streamingSubtitle = "",
                status = AssistantStatus.IDLE,
                currentScreen = AppScreen.HOME
            )
        }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.isMicMuted
        _uiState.update { it.copy(isMicMuted = nextMuted) }
        if (nextMuted) {
            resumeListenJob?.cancel()
            speechManager.cancel()
            if (!_uiState.value.isSpeaking && _uiState.value.status == AssistantStatus.LISTENING) {
                _uiState.update { it.copy(status = AssistantStatus.IDLE) }
            }
        } else if (_uiState.value.isCallActive && !_uiState.value.isSpeaking && _uiState.value.hasMicPermission) {
            beginListeningLoop()
        }
    }

    fun interruptSpeaking() {
        resumeListenJob?.cancel()
        activeAiJob?.cancel()
        voiceManager.stop()
        _uiState.update { it.copy(status = AssistantStatus.IDLE, streamingSubtitle = "") }
        if (_uiState.value.isCallActive && !_uiState.value.isMicMuted && _uiState.value.hasMicPermission) {
            beginListeningLoop()
        }
    }

    fun startListeningNow() {
        if (!_uiState.value.hasMicPermission) {
            _uiState.update { it.copy(showMicPermissionRationale = true) }
            return
        }
        voiceManager.stop()
        beginListeningLoop()
    }

    private fun scheduleResumeListening(delayMs: Long) {
        resumeListenJob?.cancel()
        resumeListenJob = viewModelScope.launch {
            delay(delayMs)
            val s = _uiState.value
            if (s.isCallActive && s.settings.continuousCall && !s.isMicMuted && !s.isSpeaking && s.hasMicPermission) {
                beginListeningLoop()
            }
        }
    }

    private fun beginListeningLoop() {
        val state = _uiState.value
        if (!state.hasMicPermission) return

        _uiState.update {
            it.copy(
                status = AssistantStatus.LISTENING,
                liveUserTranscript = "",
                errorMessage = null
            )
        }

        speechManager.startListening(
            language = state.settings.language,
            onPartial = { partial ->
                _uiState.update { it.copy(liveUserTranscript = partial) }
            },
            onFinal = { finalText ->
                _uiState.update { it.copy(liveUserTranscript = finalText) }
                if (state.currentScreen == AppScreen.VOICE_CALL || state.isCallActive) {
                    handleUserUtterance(finalText, fromVoiceCall = true)
                } else {
                    // Voice dictation triggered from Chat screen
                    handleUserUtterance(finalText, fromVoiceCall = false)
                }
            },
            onNoMatch = {
                val current = _uiState.value
                if (current.isCallActive && !current.isMicMuted && current.settings.continuousCall && !current.isSpeaking) {
                    scheduleResumeListening(600L)
                } else if (current.status == AssistantStatus.LISTENING) {
                    _uiState.update { it.copy(status = AssistantStatus.IDLE) }
                }
            },
            onError = { message ->
                _uiState.update {
                    it.copy(
                        errorMessage = message,
                        status = AssistantStatus.ERROR
                    )
                }
            }
        )
    }

    // ---- CHAT / QUICK COMMAND FLOW ----

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        handleUserUtterance(trimmed, fromVoiceCall = false)
    }

    fun executeQuickCommandFromHome(commandText: String) {
        val parsed = VoiceCommandParser.parse(commandText)
        when (parsed) {
            is ParsedVoiceCommand.OpenApp,
            is ParsedVoiceCommand.SearchWeb,
            is ParsedVoiceCommand.SwitchLanguage,
            ParsedVoiceCommand.StartCall,
            ParsedVoiceCommand.EndCall,
            ParsedVoiceCommand.StopSpeaking,
            ParsedVoiceCommand.RepeatLast -> {
                handleUserUtterance(commandText, fromVoiceCall = false)
            }

            ParsedVoiceCommand.None -> {
                navigateTo(AppScreen.CHAT)
                handleUserUtterance(commandText, fromVoiceCall = false)
            }
        }
    }

    fun startVoiceDictationForChat() {
        if (!_uiState.value.hasMicPermission) {
            _uiState.update { it.copy(showMicPermissionRationale = true) }
            return
        }
        voiceManager.stop()
        beginListeningLoop()
    }

    private fun handleUserUtterance(rawText: String, fromVoiceCall: Boolean) {
        val command = VoiceCommandParser.parse(rawText)
        when (command) {
            ParsedVoiceCommand.StopSpeaking -> {
                voiceManager.stop()
                activeAiJob?.cancel()
                _uiState.update { it.copy(status = AssistantStatus.IDLE, streamingSubtitle = "Okay, I'm quiet.") }
                if (fromVoiceCall && _uiState.value.settings.continuousCall) {
                    scheduleResumeListening(600L)
                }
                return
            }

            ParsedVoiceCommand.RepeatLast -> {
                val repeatText = lastAssistantSpokenText
                _uiState.update { it.copy(streamingSubtitle = repeatText) }
                speakAssistantReply(repeatText, lastAssistantLanguage, lastAssistantEmotion, false) {
                    if (fromVoiceCall) scheduleResumeListening(420L)
                }
                return
            }

            ParsedVoiceCommand.StartCall -> {
                startVoiceCall()
                return
            }

            ParsedVoiceCommand.EndCall -> {
                endVoiceCall()
                return
            }

            is ParsedVoiceCommand.SwitchLanguage -> {
                setLanguage(command.language)
                val confirm = when (command.language) {
                    VoiceLanguage.HINDI -> "बिल्कुल! अब मैं आपसे हिंदी में बात करूँगी।"
                    VoiceLanguage.NEPALI -> "हुन्छ! अब म तिमीसँग नेपालीमा कुरा गर्नेछु।"
                    VoiceLanguage.ENGLISH -> "Of course! I'll speak with you in English now."
                    VoiceLanguage.AUTO -> "Auto language detection is on! Speak English, Hindi, or Nepali anytime."
                }
                appendAssistantSystemNote(rawText, confirm, command.language, VoiceEmotion.HAPPY)
                speakAssistantReply(confirm, command.language, VoiceEmotion.HAPPY, true) {
                    if (fromVoiceCall) scheduleResumeListening(420L)
                }
                return
            }

            is ParsedVoiceCommand.OpenApp -> {
                val reply = "Opening ${command.appLabel} for you right away!"
                appendAssistantSystemNote(rawText, reply, _uiState.value.settings.language, VoiceEmotion.EXCITED)
                _uiState.update {
                    it.copy(
                        pendingExternalAction = ExternalIntentAction.OpenPackageOrUrl(
                            packageName = command.packageName,
                            fallbackUrl = command.fallbackUrl,
                            appLabel = command.appLabel
                        )
                    )
                }
                speakAssistantReply(reply, VoiceLanguage.ENGLISH, VoiceEmotion.EXCITED, true) {
                    if (fromVoiceCall) scheduleResumeListening(700L)
                }
                return
            }

            is ParsedVoiceCommand.SearchWeb -> {
                val reply = "Searching for ${command.query}."
                appendAssistantSystemNote(rawText, reply, _uiState.value.settings.language, VoiceEmotion.HAPPY)
                _uiState.update {
                    it.copy(pendingExternalAction = ExternalIntentAction.SearchWeb(command.query))
                }
                speakAssistantReply(reply, VoiceLanguage.ENGLISH, VoiceEmotion.HAPPY, true) {
                    if (fromVoiceCall) scheduleResumeListening(700L)
                }
                return
            }

            ParsedVoiceCommand.None -> Unit
        }

        // Route to Gemini AI Brain via Firebase AI Logic with streaming + split-timeout failover
        activeAiJob?.cancel()
        val userMsg = ChatMessage(role = MessageRole.USER, text = rawText)
        val placeholderAiId = java.util.UUID.randomUUID().toString()
        val streamingMsg = ChatMessage(
            id = placeholderAiId,
            role = MessageRole.ASSISTANT,
            text = "",
            isStreaming = true,
            emotion = _uiState.value.settings.defaultEmotion
        )

        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMsg + streamingMsg,
                status = AssistantStatus.THINKING,
                streamingSubtitle = "",
                errorMessage = null
            )
        }

        activeAiJob = viewModelScope.launch {
            val currentSettings = _uiState.value.settings
            try {
                val finalReply = aiRepository.streamReply(
                    userMessage = rawText,
                    preferredLanguage = currentSettings.language,
                    preferredEmotion = currentSettings.defaultEmotion,
                    voiceCallMode = fromVoiceCall,
                    onPartialUpdate = { partialClean, emotion, lang ->
                        _uiState.update { state ->
                            val updatedMsgs = state.messages.map { m ->
                                if (m.id == placeholderAiId) {
                                    m.copy(
                                        text = partialClean,
                                        emotion = emotion,
                                        languageTag = lang.code,
                                        isStreaming = true
                                    )
                                } else m
                            }
                            state.copy(
                                messages = updatedMsgs,
                                streamingSubtitle = partialClean,
                                activeEmotion = emotion,
                                detectedLanguage = lang,
                                status = if (state.isSpeaking) AssistantStatus.SPEAKING else AssistantStatus.THINKING
                            )
                        }
                    }
                )

                if (finalReply.text.isBlank()) {
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.filterNot { it.id == placeholderAiId },
                            status = AssistantStatus.ERROR,
                            errorMessage = "I received an empty response. Please try again."
                        )
                    }
                    if (fromVoiceCall) scheduleResumeListening(900L)
                    return@launch
                }

                _uiState.update { state ->
                    val finalized = state.messages.map { m ->
                        if (m.id == placeholderAiId) {
                            m.copy(
                                text = finalReply.text,
                                emotion = finalReply.emotion,
                                languageTag = finalReply.language.code,
                                isStreaming = false
                            )
                        } else m
                    }
                    state.copy(
                        messages = finalized,
                        streamingSubtitle = finalReply.text,
                        lastAssistantPreview = finalReply.text,
                        activeEmotion = finalReply.emotion,
                        detectedLanguage = finalReply.language,
                        status = AssistantStatus.IDLE
                    )
                }

                val shouldSpeak = fromVoiceCall || currentSettings.autoSpeakInChat
                if (shouldSpeak) {
                    speakAssistantReply(
                        text = finalReply.text,
                        language = if (currentSettings.language == VoiceLanguage.AUTO) {
                            finalReply.language
                        } else {
                            currentSettings.language
                        },
                        emotion = finalReply.emotion,
                        updatePreview = true
                    ) {
                        if (fromVoiceCall) scheduleResumeListening(420L)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI reply timed out", e)
                handleAiFailure(placeholderAiId, "Connection timed out. Please try asking again.", fromVoiceCall)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                handleAiFailure(
                    placeholderAiId,
                    e.localizedMessage ?: "Couldn't reach AI right now. Check your connection.",
                    fromVoiceCall
                )
            }
        }
    }

    private fun handleAiFailure(placeholderId: String, message: String, fromVoiceCall: Boolean) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.filterNot { it.id == placeholderId },
                status = AssistantStatus.ERROR,
                errorMessage = message,
                streamingSubtitle = message
            )
        }
        if (fromVoiceCall) {
            scheduleResumeListening(1400L)
        }
    }

    private fun appendAssistantSystemNote(
        userPrompt: String,
        replyText: String,
        language: VoiceLanguage,
        emotion: VoiceEmotion
    ) {
        _uiState.update { state ->
            val userMsg = ChatMessage(role = MessageRole.USER, text = userPrompt)
            val botMsg = ChatMessage(
                role = MessageRole.ASSISTANT,
                text = replyText,
                languageTag = language.code,
                emotion = emotion
            )
            state.copy(
                messages = state.messages + userMsg + botMsg,
                streamingSubtitle = replyText,
                lastAssistantPreview = replyText,
                activeEmotion = emotion
            )
        }
    }

    fun speakMessage(message: ChatMessage) {
        val lang = VoiceLanguage.fromCode(message.languageTag)
        speakAssistantReply(message.text, lang, message.emotion, false)
    }

    fun stopSpeaking() {
        voiceManager.stop()
    }

    fun speakVoicePreview() {
        val settings = _uiState.value.settings
        val emotion = settings.defaultEmotion
        val lang = settings.language
        val preview = when (lang) {
            VoiceLanguage.HINDI -> emotion.sampleHindi
            VoiceLanguage.NEPALI -> emotion.sampleNepali
            else -> emotion.sampleEnglish
        }
        _uiState.update {
            it.copy(
                activeEmotion = emotion,
                lastAssistantPreview = preview,
                errorMessage = null
            )
        }
        speakAssistantReply(preview, lang, emotion, updatePreview = true)
    }

    private fun speakAssistantReply(
        text: String,
        language: VoiceLanguage,
        emotion: VoiceEmotion,
        updatePreview: Boolean,
        onDone: () -> Unit = {}
    ) {
        lastAssistantSpokenText = text
        lastAssistantLanguage = language
        lastAssistantEmotion = emotion
        if (updatePreview) {
            _uiState.update { it.copy(lastAssistantPreview = text, activeEmotion = emotion) }
        }
        voiceManager.speak(
            text = text,
            language = language,
            emotion = emotion,
            settings = _uiState.value.settings,
            onDone = onDone
        )
    }

    // ---- SETTINGS ----

    fun setLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(language = language) }
        }
    }

    fun cycleLanguage() {
        val current = _uiState.value.settings.language
        val values = VoiceLanguage.entries
        val next = values[(values.indexOf(current) + 1) % values.size]
        setLanguage(next)
    }

    fun setEmotion(emotion: VoiceEmotion) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(defaultEmotion = emotion) }
        }
        _uiState.update { it.copy(activeEmotion = emotion) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(speechRate = rate) }
        }
    }

    fun setPitch(pitch: Float) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(pitch = pitch) }
        }
    }

    fun setVolume(volume: Float) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(volume = volume) }
        }
    }

    fun setAutoSpeakInChat(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(autoSpeakInChat = enabled) }
        }
    }

    fun setContinuousCall(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(continuousCall = enabled) }
        }
    }

    fun selectVoice(voiceName: String) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(selectedVoiceName = voiceName) }
        }
    }

    fun clearSessionMemory() {
        aiRepository.clearSession()
        voiceManager.stop()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                streamingSubtitle = "",
                liveUserTranscript = "",
                lastAssistantPreview = "Session memory cleared. Ready for a fresh conversation!",
                errorMessage = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        callTimerJob?.cancel()
        resumeListenJob?.cancel()
        activeAiJob?.cancel()
        speechManager.release()
        voiceManager.release()
    }
}
