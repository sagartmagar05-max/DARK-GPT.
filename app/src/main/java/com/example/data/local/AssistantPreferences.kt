package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.assistantDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dark_gpt_prefs"
)

enum class VoiceLocaleOption(val code: String, val label: String) {
    ENGLISH("en-US", "English"),
    NEPALI("ne-NP", "Nepali"),
    AUTO("auto", "Auto")
}

enum class VoiceGenderOption(val code: String, val label: String) {
    FEMALE("female", "Girl / Female"),
    NEUTRAL("neutral", "Neutral")
}

data class AssistantSettings(
    val autoListenOnLaunch: Boolean = false,
    val ttsEnabled: Boolean = true,
    val offlineOnlyMode: Boolean = false,
    val directCallEnabled: Boolean = true,
    val voiceLocale: VoiceLocaleOption = VoiceLocaleOption.ENGLISH,
    val voiceGender: VoiceGenderOption = VoiceGenderOption.FEMALE
)

class AssistantPreferences(private val context: Context) {
    private object Keys {
        val AUTO_LISTEN = booleanPreferencesKey("auto_listen_on_launch")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only_mode")
        val DIRECT_CALL = booleanPreferencesKey("direct_call_enabled")
        val VOICE_LOCALE = stringPreferencesKey("voice_locale")
        val VOICE_GENDER = stringPreferencesKey("voice_gender")
    }

    val settingsFlow: Flow<AssistantSettings> = context.assistantDataStore.data.map { prefs ->
        val localeCode = prefs[Keys.VOICE_LOCALE] ?: VoiceLocaleOption.ENGLISH.code
        val locale = VoiceLocaleOption.entries.firstOrNull { it.code == localeCode }
            ?: VoiceLocaleOption.ENGLISH
        val genderCode = prefs[Keys.VOICE_GENDER] ?: VoiceGenderOption.FEMALE.code
        val gender = VoiceGenderOption.entries.firstOrNull { it.code == genderCode }
            ?: VoiceGenderOption.FEMALE
        AssistantSettings(
            autoListenOnLaunch = prefs[Keys.AUTO_LISTEN] ?: false,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: false,
            directCallEnabled = prefs[Keys.DIRECT_CALL] ?: true,
            voiceLocale = locale,
            voiceGender = gender
        )
    }

    suspend fun setAutoListenOnLaunch(enabled: Boolean) {
        context.assistantDataStore.edit { it[Keys.AUTO_LISTEN] = enabled }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.assistantDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.assistantDataStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    }

    suspend fun setDirectCallEnabled(enabled: Boolean) {
        context.assistantDataStore.edit { it[Keys.DIRECT_CALL] = enabled }
    }

    suspend fun setVoiceLocale(option: VoiceLocaleOption) {
        context.assistantDataStore.edit { it[Keys.VOICE_LOCALE] = option.code }
    }

    suspend fun setVoiceGender(option: VoiceGenderOption) {
        context.assistantDataStore.edit { it[Keys.VOICE_GENDER] = option.code }
    }
}
