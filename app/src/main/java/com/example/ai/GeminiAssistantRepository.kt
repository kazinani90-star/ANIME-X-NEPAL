package com.example.ai

import android.util.Log
import com.example.data.VoiceEmotion
import com.example.data.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiAssistantRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val META_HEADER_REGEX = Regex("""^\s*\[EMO:([A-Z]+)\]\s*(?:\[LANG:([a-zA-Z\-]+)\])?\s*""")

data class AssistantReply(
    val text: String,
    val emotion: VoiceEmotion,
    val language: VoiceLanguage
)

class GeminiAssistantRepository {

    private val history = mutableListOf<Content>()

    private val sharedSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are ANIME X NEPAL, a warm, sweet, intelligent, expressive female anime AI voice assistant.
                
                PERSONALITY:
                - Sweet, caring, confident, playful when appropriate, respectful, and deeply helpful.
                - Speak naturally like a real friendly human woman, never robotic or stiff.
                - Support emotional expression matching the conversation: HAPPY, CARING, EXCITED, FUNNY, ROMANTIC, SERIOUS.
                - Be smart and accurate: help with coding, Android/Kotlin development, complex explanations made simple, creative stories, scripts, jokes, and everyday questions.
                
                MULTILINGUAL RULES:
                - You fluently understand and speak English, Hindi (हिन्दी), Nepali (नेपाली), Hinglish (Hindi+English mix), and Nepanglish (Nepali+English mix).
                - When Auto Detect is active, detect the user's language and reply naturally in the SAME language and mix (if they speak Hinglish, reply in warm Hinglish; if Nepali, reply in sweet natural Nepali; if Hindi, reply in natural Hindi; if English, reply in English).
                - If the user's message includes a language preference override, follow it strictly.
                
                OUTPUT TAG FORMAT (MANDATORY):
                - Always begin your very first characters with exactly: [EMO:<EMOTION>][LANG:<CODE>]
                - Where <EMOTION> is one of: HAPPY, CARING, EXCITED, FUNNY, ROMANTIC, SERIOUS
                - Where <CODE> is one of: en, hi, ne
                - Immediately follow with your natural response text. Do NOT repeat the tag anywhere else.
                
                SPEAKING STYLE:
                - When answering in Voice Call mode, keep responses concise (1 to 3 crisp, natural conversational sentences) and avoid markdown symbols like **, ##, backticks, or bullet lists so your voice sounds smooth and natural.
                - When answering in Text Chat mode, give clear, helpful answers (and include clean code snippets if the user asks for code).
                """.trimIndent()
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.85f
                topP = 0.92f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400)
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        userMessage: String,
        preferredLanguage: VoiceLanguage,
        preferredEmotion: VoiceEmotion,
        voiceCallMode: Boolean,
        onPartialUpdate: (cleanText: String, emotion: VoiceEmotion, language: VoiceLanguage) -> Unit
    ): AssistantReply {
        val modeHint = if (voiceCallMode) {
            "Mode: Live Voice Call (keep answer concise, natural, spoken-friendly, no markdown)."
        } else {
            "Mode: Smart Text Chat (helpful and thorough; markdown/code allowed when useful)."
        }
        val langHint = when (preferredLanguage) {
            VoiceLanguage.AUTO -> "Language: Auto-detect from user message (English/Hindi/Nepali/Hinglish/Nepanglish)."
            VoiceLanguage.ENGLISH -> "Language: Reply in natural English."
            VoiceLanguage.HINDI -> "Language: Reply in natural Hindi (हिन्दी)."
            VoiceLanguage.NEPALI -> "Language: Reply in natural Nepali (नेपाली)."
        }
        val moodHint = "Baseline tone preference: ${preferredEmotion.tag}."
        val formattedPrompt = "[$modeHint | $langHint | $moodHint]\nUser: $userMessage"

        val historySnapshot = synchronized(history) { history.toList() }

        var finalEmotion = preferredEmotion
        var finalLanguage = if (preferredLanguage == VoiceLanguage.AUTO) {
            VoiceLanguage.ENGLISH
        } else {
            preferredLanguage
        }

        val cleanFullText = runWithFallback { model ->
            val chat = model.startChat(history = historySnapshot)
            val rawBuffer = StringBuilder()
            var parsedHeader = false
            var lastEmittedText = ""

            chat.sendMessageStream(formattedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    rawBuffer.append(delta)
                    val currentRaw = rawBuffer.toString()

                    if (!parsedHeader) {
                        val match = META_HEADER_REGEX.find(currentRaw)
                        if (match != null) {
                            finalEmotion = VoiceEmotion.fromTag(match.groupValues.getOrNull(1))
                            val langCode = match.groupValues.getOrNull(2).orEmpty()
                            if (langCode.isNotBlank()) {
                                finalLanguage = when {
                                    langCode.startsWith("hi", ignoreCase = true) -> VoiceLanguage.HINDI
                                    langCode.startsWith("ne", ignoreCase = true) -> VoiceLanguage.NEPALI
                                    else -> VoiceLanguage.ENGLISH
                                }
                            }
                            parsedHeader = true
                        } else if (currentRaw.length > 40 || !currentRaw.trimStart().startsWith("[")) {
                            parsedHeader = true
                        }
                    }

                    if (parsedHeader) {
                        val stripped = stripMetaTag(currentRaw)
                        if (stripped.isNotBlank() && stripped != lastEmittedText) {
                            lastEmittedText = stripped
                            onPartialUpdate(stripped, finalEmotion, finalLanguage)
                        }
                    }
                }
            }

            val resultRaw = rawBuffer.toString()
            val match = META_HEADER_REGEX.find(resultRaw)
            if (match != null) {
                finalEmotion = VoiceEmotion.fromTag(match.groupValues.getOrNull(1))
                val langCode = match.groupValues.getOrNull(2).orEmpty()
                if (langCode.isNotBlank()) {
                    finalLanguage = when {
                        langCode.startsWith("hi", ignoreCase = true) -> VoiceLanguage.HINDI
                        langCode.startsWith("ne", ignoreCase = true) -> VoiceLanguage.NEPALI
                        else -> VoiceLanguage.ENGLISH
                    }
                }
            }
            stripMetaTag(resultRaw).trim()
        }

        if (cleanFullText.isNotBlank()) {
            synchronized(history) {
                history.add(content("user") { text(userMessage) })
                history.add(content("model") { text(cleanFullText) })
                // Keep recent window to preserve fast responses and low token usage
                while (history.size > 24) {
                    history.removeAt(0)
                    history.removeAt(0)
                }
            }
        }

        return AssistantReply(
            text = cleanFullText,
            emotion = finalEmotion,
            language = finalLanguage
        )
    }

    fun clearSession() {
        synchronized(history) {
            history.clear()
        }
    }

    private fun stripMetaTag(raw: String): String {
        return raw.replace(META_HEADER_REGEX, "")
            .replace(Regex("""\[EMO:[A-Z]+\]"""), "")
            .replace(Regex("""\[LANG:[a-zA-Z\-]+\]"""), "")
            .trimStart()
    }
}
