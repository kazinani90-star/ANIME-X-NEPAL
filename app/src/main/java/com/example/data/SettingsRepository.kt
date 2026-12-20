package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.assistantDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anime_x_nepal_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val EMOTION = stringPreferencesKey("default_emotion")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("speech_pitch")
        val VOLUME = floatPreferencesKey("speech_volume")
        val AUTO_SPEAK_CHAT = booleanPreferencesKey("auto_speak_chat")
        val CONTINUOUS_CALL = booleanPreferencesKey("continuous_call")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice_name")
    }

    val settingsFlow: Flow<AssistantSettings> = context.assistantDataStore.data.map { prefs ->
        AssistantSettings(
            language = VoiceLanguage.fromCode(prefs[Keys.LANGUAGE]),
            defaultEmotion = VoiceEmotion.fromTag(prefs[Keys.EMOTION]),
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
            pitch = (prefs[Keys.PITCH] ?: 1.08f).coerceIn(0.75f, 1.4f),
            volume = (prefs[Keys.VOLUME] ?: 1.0f).coerceIn(0.1f, 1.0f),
            autoSpeakInChat = prefs[Keys.AUTO_SPEAK_CHAT] ?: true,
            continuousCall = prefs[Keys.CONTINUOUS_CALL] ?: true,
            selectedVoiceName = prefs[Keys.SELECTED_VOICE].orEmpty()
        )
    }

    suspend fun updateSettings(transform: (AssistantSettings) -> AssistantSettings) {
        context.assistantDataStore.edit { prefs ->
            val current = AssistantSettings(
                language = VoiceLanguage.fromCode(prefs[Keys.LANGUAGE]),
                defaultEmotion = VoiceEmotion.fromTag(prefs[Keys.EMOTION]),
                speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
                pitch = (prefs[Keys.PITCH] ?: 1.08f).coerceIn(0.75f, 1.4f),
                volume = (prefs[Keys.VOLUME] ?: 1.0f).coerceIn(0.1f, 1.0f),
                autoSpeakInChat = prefs[Keys.AUTO_SPEAK_CHAT] ?: true,
                continuousCall = prefs[Keys.CONTINUOUS_CALL] ?: true,
                selectedVoiceName = prefs[Keys.SELECTED_VOICE].orEmpty()
            )
            val updated = transform(current)
            prefs[Keys.LANGUAGE] = updated.language.code
            prefs[Keys.EMOTION] = updated.defaultEmotion.tag
            prefs[Keys.SPEECH_RATE] = updated.speechRate.coerceIn(0.6f, 1.6f)
            prefs[Keys.PITCH] = updated.pitch.coerceIn(0.75f, 1.4f)
            prefs[Keys.VOLUME] = updated.volume.coerceIn(0.1f, 1.0f)
            prefs[Keys.AUTO_SPEAK_CHAT] = updated.autoSpeakInChat
            prefs[Keys.CONTINUOUS_CALL] = updated.continuousCall
            prefs[Keys.SELECTED_VOICE] = updated.selectedVoiceName
        }
    }
}
