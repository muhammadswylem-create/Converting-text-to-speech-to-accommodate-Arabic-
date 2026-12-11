package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tts.PunctuationVerbosity
import com.example.tts.SukunConfig
import com.example.tts.SukunScopeMode
import com.example.tts.SukunSynthesisMode
import com.example.tts.TaaMarbutaRule
import com.example.tts.TanwinRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sakinDataStore: DataStore<Preferences> by preferencesDataStore(name = "sakin_tts_settings")

class SakinSettingsRepository(private val context: Context) {

    private object Keys {
        val SUKUN_SCOPE_MODE = stringPreferencesKey("sukun_scope_mode")
        val SYNTHESIS_MODE = stringPreferencesKey("synthesis_mode")
        val PUNCTUATION_VERBOSITY = stringPreferencesKey("punctuation_verbosity")
        val TAA_MARBUTA_RULE = stringPreferencesKey("taa_marbuta_rule")
        val TANWIN_RULE = stringPreferencesKey("tanwin_rule")
        val FORCE_SUKUN_WAW_YA = booleanPreferencesKey("force_sukun_waw_ya")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("pitch")
        val WORD_PAUSE_MS = intPreferencesKey("word_pause_ms")
        val PUNCTUATION_PAUSE_MS = intPreferencesKey("punctuation_pause_ms")
        val BACKEND_ENGINE = stringPreferencesKey("backend_engine")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val LAST_STUDIO_TEXT = stringPreferencesKey("last_studio_text")
    }

    val configFlow: Flow<SukunConfig> = context.sakinDataStore.data.map { prefs ->
        SukunConfig(
            sukunScopeMode = SukunScopeMode.fromId(prefs[Keys.SUKUN_SCOPE_MODE]),
            synthesisMode = SukunSynthesisMode.fromId(prefs[Keys.SYNTHESIS_MODE]),
            punctuationVerbosity = PunctuationVerbosity.fromId(prefs[Keys.PUNCTUATION_VERBOSITY]),
            taaMarbutaRule = TaaMarbutaRule.fromId(prefs[Keys.TAA_MARBUTA_RULE]),
            tanwinRule = TanwinRule.fromId(prefs[Keys.TANWIN_RULE]),
            forceSukunOnWawYa = prefs[Keys.FORCE_SUKUN_WAW_YA] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            pitch = prefs[Keys.PITCH] ?: 1.0f,
            wordPauseMs = prefs[Keys.WORD_PAUSE_MS] ?: 45,
            punctuationPauseMs = prefs[Keys.PUNCTUATION_PAUSE_MS] ?: 280,
            preferredBackendEngine = prefs[Keys.BACKEND_ENGINE] ?: "com.google.android.tts",
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: ""
        )
    }

    val lastStudioTextFlow: Flow<String> = context.sakinDataStore.data.map { prefs ->
        prefs[Keys.LAST_STUDIO_TEXT] ?: SampleTexts.DEFAULT_TEXT
    }

    suspend fun getCurrentConfig(): SukunConfig = configFlow.first()

    suspend fun updateConfig(transform: (SukunConfig) -> SukunConfig) {
        val current = getCurrentConfig()
        val updated = transform(current)
        context.sakinDataStore.edit { prefs ->
            prefs[Keys.SUKUN_SCOPE_MODE] = updated.sukunScopeMode.id
            prefs[Keys.SYNTHESIS_MODE] = updated.synthesisMode.id
            prefs[Keys.PUNCTUATION_VERBOSITY] = updated.punctuationVerbosity.id
            prefs[Keys.TAA_MARBUTA_RULE] = updated.taaMarbutaRule.id
            prefs[Keys.TANWIN_RULE] = updated.tanwinRule.id
            prefs[Keys.FORCE_SUKUN_WAW_YA] = updated.forceSukunOnWawYa
            prefs[Keys.SPEECH_RATE] = updated.speechRate
            prefs[Keys.PITCH] = updated.pitch
            prefs[Keys.WORD_PAUSE_MS] = updated.wordPauseMs
            prefs[Keys.PUNCTUATION_PAUSE_MS] = updated.punctuationPauseMs
            prefs[Keys.BACKEND_ENGINE] = updated.preferredBackendEngine
            prefs[Keys.PREFERRED_VOICE_NAME] = updated.preferredVoiceName
        }
    }

    suspend fun saveLastStudioText(text: String) {
        context.sakinDataStore.edit { prefs ->
            prefs[Keys.LAST_STUDIO_TEXT] = text
        }
    }
}
