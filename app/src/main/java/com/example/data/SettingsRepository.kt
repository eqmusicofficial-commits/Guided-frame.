package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CountdownDuration
import com.example.model.GuidedSettings
import com.example.model.SpeechRateOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guidedSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "guided_frame_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture_enabled")
        val COUNTDOWN = stringPreferencesKey("countdown_duration")
        val VOICE_GUIDANCE = booleanPreferencesKey("voice_guidance_enabled")
        val SPEECH_RATE = stringPreferencesKey("speech_rate")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val AUDIO_TONES = booleanPreferencesKey("audio_tones_enabled")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast_overlay")
        val HORIZON_CHECK = booleanPreferencesKey("horizon_level_check")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front_captures")
    }

    val settingsFlow: Flow<GuidedSettings> = context.guidedSettingsDataStore.data.map { prefs ->
        GuidedSettings(
            autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: true,
            countdownDuration = prefs[Keys.COUNTDOWN]
                ?.let { runCatching { CountdownDuration.valueOf(it) }.getOrNull() }
                ?: CountdownDuration.THREE_SECONDS,
            voiceGuidanceEnabled = prefs[Keys.VOICE_GUIDANCE] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE]
                ?.let { runCatching { SpeechRateOption.valueOf(it) }.getOrNull() }
                ?: SpeechRateOption.NORMAL,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            audioTonesEnabled = prefs[Keys.AUDIO_TONES] ?: true,
            highContrastOverlay = prefs[Keys.HIGH_CONTRAST] ?: false,
            horizonLevelCheck = prefs[Keys.HORIZON_CHECK] ?: true,
            mirrorFrontCaptures = prefs[Keys.MIRROR_FRONT] ?: true,
        )
    }

    suspend fun updateSettings(transform: (GuidedSettings) -> GuidedSettings) {
        context.guidedSettingsDataStore.edit { prefs ->
            val current = GuidedSettings(
                autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: true,
                countdownDuration = prefs[Keys.COUNTDOWN]
                    ?.let { runCatching { CountdownDuration.valueOf(it) }.getOrNull() }
                    ?: CountdownDuration.THREE_SECONDS,
                voiceGuidanceEnabled = prefs[Keys.VOICE_GUIDANCE] ?: true,
                speechRate = prefs[Keys.SPEECH_RATE]
                    ?.let { runCatching { SpeechRateOption.valueOf(it) }.getOrNull() }
                    ?: SpeechRateOption.NORMAL,
                hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
                audioTonesEnabled = prefs[Keys.AUDIO_TONES] ?: true,
                highContrastOverlay = prefs[Keys.HIGH_CONTRAST] ?: false,
                horizonLevelCheck = prefs[Keys.HORIZON_CHECK] ?: true,
                mirrorFrontCaptures = prefs[Keys.MIRROR_FRONT] ?: true,
            )
            val updated = transform(current)
            prefs[Keys.AUTO_CAPTURE] = updated.autoCaptureEnabled
            prefs[Keys.COUNTDOWN] = updated.countdownDuration.name
            prefs[Keys.VOICE_GUIDANCE] = updated.voiceGuidanceEnabled
            prefs[Keys.SPEECH_RATE] = updated.speechRate.name
            prefs[Keys.HAPTICS] = updated.hapticsEnabled
            prefs[Keys.AUDIO_TONES] = updated.audioTonesEnabled
            prefs[Keys.HIGH_CONTRAST] = updated.highContrastOverlay
            prefs[Keys.HORIZON_CHECK] = updated.horizonLevelCheck
            prefs[Keys.MIRROR_FRONT] = updated.mirrorFrontCaptures
        }
    }
}
