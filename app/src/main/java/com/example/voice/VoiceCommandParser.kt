package com.example.voice

import com.example.data.ParsedVoiceCommand
import com.example.data.VoiceLanguage

object VoiceCommandParser {

    fun parse(rawInput: String): ParsedVoiceCommand {
        val cleaned = rawInput.trim().lowercase()
        if (cleaned.isEmpty()) return ParsedVoiceCommand.None

        // Stop speaking / silence
        if (matchesAny(
                cleaned,
                "stop speaking",
                "stop talking",
                "be quiet",
                "shut up",
                "silence",
                "pause",
                "stop",
                "chup ho jao",
                "chup",
                "ruk jao",
                "बोलना बंद करो",
                "चुप",
                "रुक जाओ",
                "बोल्न बन्द गर",
                "रोक"
            )
        ) {
            return ParsedVoiceCommand.StopSpeaking
        }

        // Repeat last response
        if (matchesAny(
                cleaned,
                "repeat that",
                "repeat",
                "say that again",
                "say again",
                "phir se bolo",
                "dobara bolo",
                "फिर से बोलो",
                "दोबारा बोलो",
                "फेरि भन",
                "feri bhana"
            )
        ) {
            return ParsedVoiceCommand.RepeatLast
        }

        // Call controls
        if (matchesAny(
                cleaned,
                "start voice call",
                "start call",
                "voice call",
                "call me",
                "कॉल शुरू करो",
                "कल सुरु गर"
            )
        ) {
            return ParsedVoiceCommand.StartCall
        }

        if (matchesAny(
                cleaned,
                "end call",
                "hang up",
                "stop call",
                "disconnect call",
                "कॉल बंद करो",
                "कल बन्द गर"
            )
        ) {
            return ParsedVoiceCommand.EndCall
        }

        // Language switching
        if (containsAny(
                cleaned,
                "change language to hindi",
                "switch to hindi",
                "speak in hindi",
                "speak hindi",
                "hindi me bolo",
                "hindi mein bolo",
                "hindi ma bola",
                "हिंदी में बोलो",
                "हिन्दी में बोलो",
                "हिंदी भाषा"
            )
        ) {
            return ParsedVoiceCommand.SwitchLanguage(VoiceLanguage.HINDI)
        }

        if (containsAny(
                cleaned,
                "change language to nepali",
                "switch to nepali",
                "speak in nepali",
                "speak nepali",
                "nepali ma bola",
                "nepali mein bolo",
                "नेपालीमा बोल",
                "नेपाली भाषा",
                "नेपाली में बोलो"
            )
        ) {
            return ParsedVoiceCommand.SwitchLanguage(VoiceLanguage.NEPALI)
        }

        if (containsAny(
                cleaned,
                "change language to english",
                "switch to english",
                "speak in english",
                "speak english",
                "english me bolo",
                "english ma bola",
                "अंग्रेजी में बोलो",
                "इंग्लिश में बोलो",
                "अंग्रेजीमा बोल"
            )
        ) {
            return ParsedVoiceCommand.SwitchLanguage(VoiceLanguage.ENGLISH)
        }

        if (containsAny(
                cleaned,
                "auto detect",
                "auto language",
                "automatic language"
            )
        ) {
            return ParsedVoiceCommand.SwitchLanguage(VoiceLanguage.AUTO)
        }

        // Open YouTube
        if (containsAny(
                cleaned,
                "open youtube",
                "launch youtube",
                "start youtube",
                "youtube kholo",
                "youtube khol",
                "यूट्यूब खोलो",
                "युट्युब खोल"
            )
        ) {
            return ParsedVoiceCommand.OpenApp(
                packageName = "com.google.android.youtube",
                fallbackUrl = "https://www.youtube.com",
                appLabel = "YouTube"
            )
        }

        // Open TikTok
        if (containsAny(
                cleaned,
                "open tiktok",
                "open tik tok",
                "launch tiktok",
                "tiktok kholo",
                "tiktok khol",
                "टिकटॉक खोलो",
                "टिकटक खोल"
            )
        ) {
            return ParsedVoiceCommand.OpenApp(
                packageName = "com.zhiliaoapp.musically",
                fallbackUrl = "https://www.tiktok.com",
                appLabel = "TikTok"
            )
        }

        // Search web
        val searchPrefixes = listOf(
            "search for ",
            "search ",
            "google ",
            "look up ",
            "find online ",
            "खोजो ",
            "सर्च करो ",
            "खोज "
        )
        for (prefix in searchPrefixes) {
            if (cleaned.startsWith(prefix)) {
                val query = rawInput.trim().substring(prefix.length).trim()
                if (query.isNotEmpty() && !query.equals("something", ignoreCase = true)) {
                    return ParsedVoiceCommand.SearchWeb(query)
                }
            }
        }
        val searchSuffixes = listOf(" search karo", " khojo", " खोजो", " खोज")
        for (suffix in searchSuffixes) {
            if (cleaned.endsWith(suffix)) {
                val query = rawInput.trim().dropLast(suffix.length).trim()
                if (query.isNotEmpty()) {
                    return ParsedVoiceCommand.SearchWeb(query)
                }
            }
        }

        return ParsedVoiceCommand.None
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        val stripped = text.trimEnd('.', '!', '?', '।')
        return phrases.any { stripped == it }
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { text.contains(it) }
    }
}
