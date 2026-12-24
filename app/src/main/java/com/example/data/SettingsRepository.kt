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
        val VIDEO_VOICE_DURING_RECORDING = booleanPreferencesKey("video_voice_during_recording")
        val RECORD_AUDIO_ENABLED = booleanPreferencesKey("record_audio_enabled")
        val SPEECH_RATE = stringPreferencesKey("speech_rate")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val AUDIO_TONES = booleanPreferencesKey("audio_tones_enabled")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast_overlay")
        val HORIZON_CHECK = booleanPreferencesKey("horizon_level_check")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front_captures")
        val NIGHT_MODE = booleanPreferencesKey("night_mode_enabled")
        val LIGHTING_GUIDANCE = booleanPreferencesKey("lighting_guidance_enabled")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val GITHUB_REPOSITORY = stringPreferencesKey("github_repository")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
    }

    val settingsFlow: Flow<GuidedSettings> = context.guidedSettingsDataStore.data.map { prefs ->
        readSettings(prefs)
    }

    suspend fun updateSettings(transform: (GuidedSettings) -> GuidedSettings) {
        context.guidedSettingsDataStore.edit { prefs ->
            val current = readSettings(prefs)
            val updated = transform(current)
            prefs[Keys.AUTO_CAPTURE] = updated.autoCaptureEnabled
            prefs[Keys.COUNTDOWN] = updated.countdownDuration.name
            prefs[Keys.VOICE_GUIDANCE] = updated.voiceGuidanceEnabled
            prefs[Keys.VIDEO_VOICE_DURING_RECORDING] = updated.videoVoiceDuringRecording
            prefs[Keys.RECORD_AUDIO_ENABLED] = updated.recordAudioEnabled
            prefs[Keys.SPEECH_RATE] = updated.speechRate.name
            prefs[Keys.HAPTICS] = updated.hapticsEnabled
            prefs[Keys.AUDIO_TONES] = updated.audioTonesEnabled
            prefs[Keys.HIGH_CONTRAST] = updated.highContrastOverlay
            prefs[Keys.HORIZON_CHECK] = updated.horizonLevelCheck
            prefs[Keys.MIRROR_FRONT] = updated.mirrorFrontCaptures
            prefs[Keys.NIGHT_MODE] = updated.nightModeEnabled
            prefs[Keys.LIGHTING_GUIDANCE] = updated.lightingGuidanceEnabled
            prefs[Keys.AUTO_CHECK_UPDATES] = updated.autoCheckUpdates
            prefs[Keys.GITHUB_REPOSITORY] = updated.githubRepository
            prefs[Keys.DISMISSED_UPDATE_TAG] = updated.dismissedUpdateTag
        }
    }

    private fun readSettings(prefs: Preferences): GuidedSettings = GuidedSettings(
        autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: true,
        countdownDuration = prefs[Keys.COUNTDOWN]
            ?.let { runCatching { CountdownDuration.valueOf(it) }.getOrNull() }
            ?: CountdownDuration.THREE_SECONDS,
        voiceGuidanceEnabled = prefs[Keys.VOICE_GUIDANCE] ?: true,
        videoVoiceDuringRecording = prefs[Keys.VIDEO_VOICE_DURING_RECORDING] ?: false,
        recordAudioEnabled = prefs[Keys.RECORD_AUDIO_ENABLED] ?: true,
        speechRate = prefs[Keys.SPEECH_RATE]
            ?.let { runCatching { SpeechRateOption.valueOf(it) }.getOrNull() }
            ?: SpeechRateOption.NORMAL,
        hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
        audioTonesEnabled = prefs[Keys.AUDIO_TONES] ?: true,
        highContrastOverlay = prefs[Keys.HIGH_CONTRAST] ?: false,
        horizonLevelCheck = prefs[Keys.HORIZON_CHECK] ?: true,
        mirrorFrontCaptures = prefs[Keys.MIRROR_FRONT] ?: true,
        nightModeEnabled = prefs[Keys.NIGHT_MODE] ?: false,
        lightingGuidanceEnabled = prefs[Keys.LIGHTING_GUIDANCE] ?: true,
        autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
        githubRepository = prefs[Keys.GITHUB_REPOSITORY] ?: "",
        dismissedUpdateTag = prefs[Keys.DISMISSED_UPDATE_TAG] ?: "",
    )
}
