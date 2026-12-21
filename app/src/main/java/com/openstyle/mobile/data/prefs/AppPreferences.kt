package com.openstyle.mobile.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.openstyle.mobile.model.ModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val wireValue: String, val label: String) {
    LIGHT("light", "Claro"),
    DARK("dark", "Escuro"),
    SYSTEM("system", "Sistema");

    companion object {
        fun fromWire(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: LIGHT
    }
}

data class UserSettings(
    val activeModelId: String,
    val language: String = "auto",
    val cleanStyle: Boolean = true,
    val threads: Int = 4,
    val keepAudioFiles: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val onboardingCompleted: Boolean = false,
    val voiceImeAutoStart: Boolean = true,
    val voiceImeAutoReturnOnStop: Boolean = false,
    val voiceImeLanguage: String = "",
    val voiceImeModelId: String = "",
    val preferredAudioInput: String = "auto",
) {
    val effectiveVoiceImeLanguage: String
        get() = voiceImeLanguage.ifBlank { language }
}

private val Context.openstyleDataStore: DataStore<Preferences> by preferencesDataStore(name = "openstyle_prefs")

class AppPreferences(
    private val context: Context,
    private val defaultModelId: String = ModelCatalog.ID_COHERE_Q8_0,
) {
    private object Keys {
        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
        val LANGUAGE = stringPreferencesKey("language")
        val CLEAN_STYLE = booleanPreferencesKey("clean_style")
        val THREADS = intPreferencesKey("threads")
        val KEEP_AUDIO = booleanPreferencesKey("keep_audio_files")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val VOICE_IME_AUTO_START = booleanPreferencesKey("voice_ime_auto_start")
        val VOICE_IME_AUTO_RETURN = booleanPreferencesKey("voice_ime_auto_return_on_stop")
        val VOICE_IME_LANGUAGE = stringPreferencesKey("voice_ime_language")
        val VOICE_IME_MODEL_ID = stringPreferencesKey("voice_ime_model_id")
        val PREFERRED_AUDIO_INPUT = stringPreferencesKey("preferred_audio_input")
    }

    val settingsFlow: Flow<UserSettings> = context.openstyleDataStore.data.map { prefs ->
        UserSettings(
            activeModelId = prefs[Keys.ACTIVE_MODEL_ID] ?: defaultModelId,
            language = prefs[Keys.LANGUAGE] ?: ModelCatalog.defaultLanguageForLocale(),
            cleanStyle = prefs[Keys.CLEAN_STYLE] ?: true,
            threads = (prefs[Keys.THREADS] ?: 4).coerceIn(2, 6),
            keepAudioFiles = prefs[Keys.KEEP_AUDIO] ?: true,
            themeMode = ThemeMode.fromWire(prefs[Keys.THEME_MODE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            voiceImeAutoStart = prefs[Keys.VOICE_IME_AUTO_START] ?: true,
            voiceImeAutoReturnOnStop = prefs[Keys.VOICE_IME_AUTO_RETURN] ?: false,
            voiceImeLanguage = prefs[Keys.VOICE_IME_LANGUAGE] ?: "",
            voiceImeModelId = prefs[Keys.VOICE_IME_MODEL_ID] ?: "",
            preferredAudioInput = prefs[Keys.PREFERRED_AUDIO_INPUT] ?: "auto",
        )
    }

    suspend fun setActiveModelId(modelId: String) {
        context.openstyleDataStore.edit { it[Keys.ACTIVE_MODEL_ID] = modelId }
    }

    suspend fun setLanguage(language: String) {
        context.openstyleDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setCleanStyle(clean: Boolean) {
        context.openstyleDataStore.edit { it[Keys.CLEAN_STYLE] = clean }
    }

    suspend fun setThreads(threads: Int) {
        context.openstyleDataStore.edit { it[Keys.THREADS] = threads.coerceIn(2, 6) }
    }

    suspend fun setKeepAudioFiles(keep: Boolean) {
        context.openstyleDataStore.edit { it[Keys.KEEP_AUDIO] = keep }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.openstyleDataStore.edit { it[Keys.THEME_MODE] = mode.wireValue }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.openstyleDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setVoiceImeAutoStart(enabled: Boolean) {
        context.openstyleDataStore.edit { it[Keys.VOICE_IME_AUTO_START] = enabled }
    }

    suspend fun setVoiceImeAutoReturnOnStop(enabled: Boolean) {
        context.openstyleDataStore.edit { it[Keys.VOICE_IME_AUTO_RETURN] = enabled }
    }

    suspend fun setVoiceImeLanguage(language: String) {
        context.openstyleDataStore.edit { it[Keys.VOICE_IME_LANGUAGE] = language }
    }

    suspend fun setVoiceImeModelId(modelId: String) {
        context.openstyleDataStore.edit { it[Keys.VOICE_IME_MODEL_ID] = modelId }
    }

    suspend fun setPreferredAudioInput(mode: String) {
        context.openstyleDataStore.edit { it[Keys.PREFERRED_AUDIO_INPUT] = mode }
    }
}
