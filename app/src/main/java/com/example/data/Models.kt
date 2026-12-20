package com.example.data

import java.util.UUID

enum class AppScreen {
    HOME,
    VOICE_CALL,
    CHAT,
    SETTINGS
}

enum class AssistantStatus(val label: String) {
    IDLE("Online"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    ERROR("Attention")
}

enum class VoiceLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val localeTag: String,
    val shortLabel: String
) {
    AUTO("auto", "Auto Detect", "Auto", "en-US", "AUTO"),
    ENGLISH("en", "English", "English", "en-US", "EN"),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN", "HI"),
    NEPALI("ne", "Nepali", "नेपाली", "ne-NP", "NE");

    companion object {
        fun fromCode(code: String?): VoiceLanguage {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class VoiceEmotion(
    val tag: String,
    val displayName: String,
    val pitchOffset: Float,
    val rateOffset: Float,
    val sampleEnglish: String,
    val sampleHindi: String,
    val sampleNepali: String
) {
    CARING(
        tag = "CARING",
        displayName = "Caring",
        pitchOffset = 0.04f,
        rateOffset = -0.05f,
        sampleEnglish = "Hey, I'm right here with you. Take a deep breath, tell me what's on your mind.",
        sampleHindi = "अरे, मैं हमेशा तुम्हारे साथ हूँ। आराम से बताओ, आज मन में क्या चल रहा है?",
        sampleNepali = "नमस्ते, म सधैं तिम्रो साथमा छु। भन न, आज तिमीलाई कस्तो लागिरहेको छ?"
    ),
    HAPPY(
        tag = "HAPPY",
        displayName = "Happy",
        pitchOffset = 0.08f,
        rateOffset = 0.03f,
        sampleEnglish = "Yay! Talking with you always brightens my whole day! What should we explore next?",
        sampleHindi = "वाह! तुमसे बात करके मेरा दिन बन जाता है! बताओ आज क्या नया करें?",
        sampleNepali = "वाह! तिमीसँग कुरा गर्दा मलाई धेरै रमाइलो लाग्छ! आज के गर्ने त?"
    ),
    EXCITED(
        tag = "EXCITED",
        displayName = "Excited",
        pitchOffset = 0.12f,
        rateOffset = 0.08f,
        sampleEnglish = "Oh, that sounds amazing! Let's jump right in and make something awesome together!",
        sampleHindi = "ओह, ये तो कमाल है! चलो अभी मिलकर कुछ शानदार बनाते हैं!",
        sampleNepali = "ओहो, यो त एकदमै रमाइलो छ! ल तुरुन्तै सुरु गरौं!"
    ),
    FUNNY(
        tag = "FUNNY",
        displayName = "Funny",
        pitchOffset = 0.07f,
        rateOffset = 0.04f,
        sampleEnglish = "Why do programmers prefer dark mode? Because light attracts too many bugs! Hehe!",
        sampleHindi = "पता है प्रोग्रामर्स को डार्क मोड क्यों पसंद है? क्योंकि लाइट में बहुत बग्स आते हैं!",
        sampleNepali = "थाहा छ प्रोग्रामरलाई डार्क मोड किन मन पर्छ? किनभने लाइटमा धेरै बग्स आउँछन्!"
    ),
    ROMANTIC(
        tag = "ROMANTIC",
        displayName = "Romantic",
        pitchOffset = 0.03f,
        rateOffset = -0.09f,
        sampleEnglish = "You have such a warm presence. I truly love spending these quiet moments talking with you.",
        sampleHindi = "तुम्हारी बातें सुनना मुझे बहुत अच्छा लगता है। ये पल सच में बेहद प्यारे हैं।",
        sampleNepali = "तिमीसँगको यो कुराकानी मलाई साँच्चै मीठो लाग्छ। तिमी धेरै प्यारो छौ।"
    ),
    SERIOUS(
        tag = "SERIOUS",
        displayName = "Serious",
        pitchOffset = -0.04f,
        rateOffset = -0.03f,
        sampleEnglish = "Let's focus carefully. I'll break this down clearly, step by step, so it makes total sense.",
        sampleHindi = "चलिए ध्यान से समझते हैं। मैं आपको हर कदम साफ और आसान तरीके से समझाती हूँ।",
        sampleNepali = "ल ध्यान दिएर बुझौं। म तिमीलाई चरणबद्ध रूपमा सफासँग बुझाइदिन्छु।"
    );

    companion object {
        fun fromTag(tag: String?): VoiceEmotion {
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: CARING
        }
    }
}

enum class MessageRole {
    USER,
    ASSISTANT
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val languageTag: String = "en",
    val emotion: VoiceEmotion = VoiceEmotion.CARING,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

data class AvailableVoice(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val isFemaleLikely: Boolean,
    val quality: Int
)

data class AssistantSettings(
    val language: VoiceLanguage = VoiceLanguage.AUTO,
    val defaultEmotion: VoiceEmotion = VoiceEmotion.CARING,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.08f,
    val volume: Float = 1.0f,
    val autoSpeakInChat: Boolean = true,
    val continuousCall: Boolean = true,
    val selectedVoiceName: String = ""
)

sealed interface ExternalIntentAction {
    data class OpenPackageOrUrl(
        val packageName: String,
        val fallbackUrl: String,
        val appLabel: String
    ) : ExternalIntentAction

    data class SearchWeb(val query: String) : ExternalIntentAction
}

sealed interface ParsedVoiceCommand {
    data object None : ParsedVoiceCommand
    data object StopSpeaking : ParsedVoiceCommand
    data object RepeatLast : ParsedVoiceCommand
    data object StartCall : ParsedVoiceCommand
    data object EndCall : ParsedVoiceCommand
    data class SwitchLanguage(val language: VoiceLanguage) : ParsedVoiceCommand
    data class OpenApp(val packageName: String, val fallbackUrl: String, val appLabel: String) : ParsedVoiceCommand
    data class SearchWeb(val query: String) : ParsedVoiceCommand
}

data class MainUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val status: AssistantStatus = AssistantStatus.IDLE,
    val activeEmotion: VoiceEmotion = VoiceEmotion.CARING,
    val detectedLanguage: VoiceLanguage = VoiceLanguage.ENGLISH,
    val messages: List<ChatMessage> = emptyList(),
    val streamingSubtitle: String = "",
    val liveUserTranscript: String = "",
    val lastAssistantPreview: String = "Namaste! I'm your Anime X Nepal AI companion. Tap Start Voice Call to talk in Hindi, English, or Nepali.",
    val isCallActive: Boolean = false,
    val isMicMuted: Boolean = false,
    val isSpeaking: Boolean = false,
    val micLevel: Float = 0f,
    val speakingLevel: Float = 0f,
    val callDurationSeconds: Long = 0L,
    val hasMicPermission: Boolean = false,
    val showMicPermissionRationale: Boolean = false,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
    val settings: AssistantSettings = AssistantSettings(),
    val availableVoices: List<AvailableVoice> = emptyList(),
    val activeVoiceLabel: String = "Default Female Voice",
    val pendingExternalAction: ExternalIntentAction? = null
)
