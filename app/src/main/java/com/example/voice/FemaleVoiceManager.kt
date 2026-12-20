package com.example.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.AssistantSettings
import com.example.data.AvailableVoice
import com.example.data.VoiceEmotion
import com.example.data.VoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "FemaleVoiceManager"

class FemaleVoiceManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var allInstalledVoices: List<Voice> = emptyList()
    private var pulseJob: Job? = null
    private var onCompleteCallback: (() -> Unit)? = null
    private var pendingSpeak: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingLevel = MutableStateFlow(0f)
    val speakingLevel: StateFlow<Float> = _speakingLevel.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<AvailableVoice>>(emptyList())
    val availableVoices: StateFlow<List<AvailableVoice>> = _availableVoices.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Default Female Voice")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            startSpeakingPulse()
                        }

                        override fun onDone(utteranceId: String?) {
                            finishSpeaking(invokeCallback = true)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            finishSpeaking(invokeCallback = true)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            Log.w(TAG, "TTS errorCode=$errorCode")
                            finishSpeaking(invokeCallback = true)
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            finishSpeaking(invokeCallback = false)
                        }
                    })
                    loadInstalledVoices()
                    pendingSpeak?.let {
                        pendingSpeak = null
                        mainHandler.post(it)
                    }
                } else {
                    Log.e(TAG, "TextToSpeech init failed with status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to construct TextToSpeech", e)
        }
    }

    private fun loadInstalledVoices() {
        val engine = tts ?: return
        try {
            val voices = engine.voices?.toList().orEmpty()
            allInstalledVoices = voices

            val filtered = voices
                .filter { v ->
                    val lang = v.locale?.language.orEmpty().lowercase()
                    lang == "en" || lang == "hi" || lang == "ne"
                }
                .sortedWith(
                    compareByDescending<Voice> { isFemaleLikely(it) }
                        .thenBy { languageRank(it.locale?.language) }
                        .thenByDescending { it.quality }
                        .thenBy { it.isNetworkConnectionRequired }
                )
                .take(40)
                .map { v ->
                    val isFemale = isFemaleLikely(v)
                    val friendlyLang = when (v.locale?.language?.lowercase()) {
                        "hi" -> "Hindi"
                        "ne" -> "Nepali"
                        else -> "English (${v.locale?.country.orEmpty().ifBlank { "Global" }})"
                    }
                    val suffix = if (isFemale) " • Female" else ""
                    val cleanName = v.name
                        .substringAfterLast("-")
                        .replaceFirstChar { it.uppercase() }
                    AvailableVoice(
                        name = v.name,
                        displayName = "$friendlyLang • $cleanName$suffix",
                        localeTag = v.locale?.toLanguageTag().orEmpty(),
                        isFemaleLikely = isFemale,
                        quality = v.quality
                    )
                }

            _availableVoices.value = filtered
            val defaultBest = pickBestFemaleVoice(VoiceLanguage.ENGLISH, "")
            if (defaultBest != null) {
                _activeVoiceLabel.value = friendlyVoiceName(defaultBest)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to inspect TTS voices", e)
        }
    }

    fun speak(
        text: String,
        language: VoiceLanguage,
        emotion: VoiceEmotion,
        settings: AssistantSettings,
        onDone: () -> Unit = {}
    ) {
        val speakable = sanitizeForSpeech(text)
        if (speakable.isBlank()) {
            onDone()
            return
        }

        val action: () -> Unit = {
            val engine = tts
            if (engine == null || !isInitialized) {
                onDone()
            } else {
                try {
                    engine.stop()
                    onCompleteCallback = onDone

                    val targetLocale = resolveLocale(language, speakable)
                    val targetLang = when (targetLocale.language.lowercase()) {
                        "hi" -> VoiceLanguage.HINDI
                        "ne" -> VoiceLanguage.NEPALI
                        else -> VoiceLanguage.ENGLISH
                    }

                    val chosenVoice = pickBestFemaleVoice(targetLang, settings.selectedVoiceName)
                    if (chosenVoice != null) {
                        engine.voice = chosenVoice
                        _activeVoiceLabel.value = friendlyVoiceName(chosenVoice)
                    } else {
                        val availability = engine.isLanguageAvailable(targetLocale)
                        if (availability >= TextToSpeech.LANG_AVAILABLE) {
                            engine.language = targetLocale
                        } else if (targetLocale.language == "ne") {
                            // Nepali falls back gracefully to Hindi Devanagari TTS if ne-NP pack is absent
                            val hiLocale = Locale.forLanguageTag("hi-IN")
                            if (engine.isLanguageAvailable(hiLocale) >= TextToSpeech.LANG_AVAILABLE) {
                                engine.language = hiLocale
                            } else {
                                engine.language = Locale.US
                            }
                        } else {
                            engine.language = Locale.US
                        }
                    }

                    val finalRate = (settings.speechRate + emotion.rateOffset).coerceIn(0.6f, 1.65f)
                    val finalPitch = (settings.pitch + emotion.pitchOffset).coerceIn(0.75f, 1.45f)
                    engine.setSpeechRate(finalRate)
                    engine.setPitch(finalPitch)

                    val utteranceId = UUID.randomUUID().toString()
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.volume.coerceIn(0.1f, 1.0f))
                    }
                    _isSpeaking.value = true
                    startSpeakingPulse()
                    val result = engine.speak(speakable, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                    if (result == TextToSpeech.ERROR) {
                        Log.e(TAG, "TTS speak returned ERROR")
                        finishSpeaking(invokeCallback = true)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "TTS speak failed", e)
                    finishSpeaking(invokeCallback = true)
                }
            }
        }

        if (isInitialized) {
            mainHandler.post(action)
        } else {
            pendingSpeak = action
        }
    }

    fun stop() {
        pendingSpeak = null
        onCompleteCallback = null
        mainHandler.post {
            try {
                tts?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping TTS", e)
            }
            stopSpeakingPulse()
            _isSpeaking.value = false
        }
    }

    fun release() {
        stop()
        mainHandler.post {
            try {
                tts?.shutdown()
            } catch (_: Exception) {
            }
            tts = null
            isInitialized = false
        }
    }

    private fun finishSpeaking(invokeCallback: Boolean) {
        stopSpeakingPulse()
        _isSpeaking.value = false
        val cb = onCompleteCallback
        onCompleteCallback = null
        if (invokeCallback && cb != null) {
            mainHandler.post(cb)
        }
    }

    private fun startSpeakingPulse() {
        pulseJob?.cancel()
        pulseJob = scope.launch {
            var t = 0.0
            while (isActive) {
                val base = (sin(t * 1.9) * 0.35 + 0.52).toFloat()
                val jitter = (Random.nextFloat() - 0.5f) * 0.25f
                _speakingLevel.value = (base + jitter).coerceIn(0.12f, 1.0f)
                t += 0.45
                delay(70L)
            }
        }
    }

    private fun stopSpeakingPulse() {
        pulseJob?.cancel()
        pulseJob = null
        _speakingLevel.value = 0f
    }

    private fun pickBestFemaleVoice(language: VoiceLanguage, preferredName: String): Voice? {
        if (allInstalledVoices.isEmpty()) return null

        // Respect explicit user voice pick if compatible with language or English
        if (preferredName.isNotBlank()) {
            val exact = allInstalledVoices.firstOrNull { it.name == preferredName }
            if (exact != null) {
                val exactLang = exact.locale?.language?.lowercase().orEmpty()
                if (language == VoiceLanguage.AUTO || exactLang == language.code ||
                    (language == VoiceLanguage.NEPALI && exactLang == "hi")
                ) {
                    return exact
                }
            }
        }

        val targetCode = when (language) {
            VoiceLanguage.HINDI -> "hi"
            VoiceLanguage.NEPALI -> "ne"
            else -> "en"
        }

        val matching = allInstalledVoices.filter {
            it.locale?.language?.equals(targetCode, ignoreCase = true) == true
        }
        val candidates = if (matching.isNotEmpty()) {
            matching
        } else if (targetCode == "ne") {
            allInstalledVoices.filter { it.locale?.language?.equals("hi", ignoreCase = true) == true }
        } else {
            emptyList()
        }

        return candidates.maxByOrNull { voice ->
            var score = 0
            if (isFemaleLikely(voice)) score += 100
            if (!isMaleLikely(voice)) score += 30
            if (voice.quality >= Voice.QUALITY_HIGH) score += 20
            if (voice.quality >= Voice.QUALITY_VERY_HIGH) score += 10
            if (!voice.isNetworkConnectionRequired) score += 8
            if (voice.locale?.country.equals("IN", ignoreCase = true) && targetCode == "hi") score += 10
            if (voice.locale?.country.equals("NP", ignoreCase = true) && targetCode == "ne") score += 15
            if (voice.locale?.country.equals("US", ignoreCase = true) && targetCode == "en") score += 6
            score
        }
    }

    private fun isFemaleLikely(voice: Voice): Boolean {
        val n = voice.name.lowercase()
        val femaleHints = listOf(
            "female", "woman", "sfg", "tpf", "iob", "iol", "iom", "ene", "ena", "enp",
            "hia", "hie", "hid", "nea", "neb", "samantha", "karen", "victoria", "moira",
            "tessa", "veena", "lekha", "kalpana", "heera", "zira", "aria", "jenny", "swara",
            "kavya", "priya", "neerja", "rachel", "sara", "sarah", "amy", "emma", "olivia",
            "f00", "f01", "f02", "wavenet-a", "wavenet-c", "wavenet-e", "wavenet-f",
            "neural2-a", "neural2-c", "neural2-e", "neural2-f"
        )
        return femaleHints.any { n.contains(it) } && !isMaleLikely(voice)
    }

    private fun isMaleLikely(voice: Voice): Boolean {
        val n = voice.name.lowercase()
        val maleHints = listOf(
            "#male", "-male", "_male", "tpd", "iom-m", "rjs", "hib", "hic", "david",
            "mark", "george", "daniel", "oliver", "madhur", "prabhat", "m00", "m01"
        )
        return maleHints.any { n.contains(it) }
    }

    private fun languageRank(lang: String?): Int = when (lang?.lowercase()) {
        "en" -> 0
        "hi" -> 1
        "ne" -> 2
        else -> 3
    }

    private fun friendlyVoiceName(voice: Voice): String {
        val lang = when (voice.locale?.language?.lowercase()) {
            "hi" -> "Hindi"
            "ne" -> "Nepali"
            else -> "English"
        }
        val tag = if (isFemaleLikely(voice)) "Female" else "Voice"
        return "$lang $tag"
    }

    private fun resolveLocale(language: VoiceLanguage, text: String): Locale {
        if (language != VoiceLanguage.AUTO) {
            return Locale.forLanguageTag(language.localeTag)
        }
        // Check for Devanagari Unicode block
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) {
            val nepaliMarkers = listOf("छु", "छ", "तिमी", "हामी", "के", "गर्ने", "भन", "नमस्ते", "राम्रो", "मलाई", "हुन्छ")
            return if (nepaliMarkers.any { text.contains(it) }) {
                Locale.forLanguageTag("ne-NP")
            } else {
                Locale.forLanguageTag("hi-IN")
            }
        }
        return Locale.US
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            // Strip fenced code blocks into a short spoken note
            .replace(Regex("```[\\s\\S]*?```"), " Here is the code on your screen. ")
            .replace(Regex("[*_`#~>]"), "")
            .replace(Regex("\\[(.*?)\\]\\((.*?)\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
