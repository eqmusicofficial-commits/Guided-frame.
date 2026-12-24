package com.example.guidance

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.example.model.GuidanceCue
import com.example.model.LightingStatus
import com.example.model.SpeechRateOption
import java.util.Locale

/**
 * Coordinates spoken Text-to-Speech framing cues, tactile haptic patterns,
 * and optional acoustic lock-on chimes with smart debouncing so cues stay
 * responsive without overlapping or spamming.
 */
class GuidedFeedbackEngine(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady: Boolean = false
    private var currentSpeechRate: Float = SpeechRateOption.NORMAL.multiplier

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var toneGenerator: ToneGenerator? = runCatching {
        ToneGenerator(AudioManager.STREAM_ACCESSIBILITY, 68)
    }.getOrElse {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 68) }.getOrNull()
    }

    private var lastSpokenCue: GuidanceCue? = null
    private var lastCueSpokenAtMs: Long = 0L
    private var lastDirectionHapticAtMs: Long = 0L
    private var lastSpokenLightingStatus: LightingStatus? = null
    private var lastLightingSpokenAtMs: Long = 0L

    init {
        textToSpeech = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = textToSpeech?.setLanguage(Locale.getDefault())
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                textToSpeech?.setLanguage(Locale.US)
            }
            textToSpeech?.setSpeechRate(currentSpeechRate)
            isTtsReady = true
        }
    }

    fun updateSpeechRate(option: SpeechRateOption) {
        currentSpeechRate = option.multiplier
        if (isTtsReady) {
            textToSpeech?.setSpeechRate(currentSpeechRate)
        }
    }

    fun speakGuidanceCue(
        cue: GuidanceCue,
        spokenText: String,
        voiceEnabled: Boolean,
        forceImmediate: Boolean = false,
    ) {
        if (!voiceEnabled || !isTtsReady || spokenText.isBlank()) return

        val now = SystemClock.elapsedRealtime()
        val isSameCue = cue == lastSpokenCue
        val cooldownMs = when {
            forceImmediate -> 0L
            !isSameCue && (cue == GuidanceCue.CENTERED_HOLD || cue == GuidanceCue.CENTERED_READY) -> 250L
            !isSameCue -> 850L
            cue == GuidanceCue.SEARCHING_FACE || cue == GuidanceCue.SEARCHING_SUBJECT -> 3600L
            cue == GuidanceCue.CENTERED_HOLD || cue == GuidanceCue.CENTERED_READY -> 3000L
            else -> 1950L
        }

        if (now - lastCueSpokenAtMs >= cooldownMs) {
            lastSpokenCue = cue
            lastCueSpokenAtMs = now
            textToSpeech?.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "cue_${cue.name}")
        }
    }

    fun announcePriority(text: String, voiceEnabled: Boolean) {
        if (!voiceEnabled || !isTtsReady || text.isBlank()) return
        lastCueSpokenAtMs = SystemClock.elapsedRealtime()
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "priority_${SystemClock.elapsedRealtime()}")
    }

    fun speakLightingCue(
        status: LightingStatus,
        spokenText: String,
        voiceEnabled: Boolean,
        forceImmediate: Boolean = false,
    ) {
        if (!voiceEnabled || !isTtsReady || spokenText.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (forceImmediate) {
            lastSpokenLightingStatus = status
            lastLightingSpokenAtMs = now
            textToSpeech?.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "lighting_now_${status.name}")
            return
        }

        // Don't interrupt an active framing cue spoken within the last 1.6s
        if (now - lastCueSpokenAtMs < 1600L) return

        val cooldownMs = if (status == lastSpokenLightingStatus) 11_000L else 4_500L
        if (now - lastLightingSpokenAtMs >= cooldownMs) {
            lastSpokenLightingStatus = status
            lastLightingSpokenAtMs = now
            textToSpeech?.speak(spokenText, TextToSpeech.QUEUE_ADD, null, "lighting_${status.name}")
        }
    }

    fun playDirectionalNudge(hapticsEnabled: Boolean) {
        if (!hapticsEnabled) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastDirectionHapticAtMs < 650L) return
        lastDirectionHapticAtMs = now
        vibrateOneShot(durationMs = 22L, amplitude = 90)
    }

    fun playLockOnCue(hapticsEnabled: Boolean, tonesEnabled: Boolean) {
        if (hapticsEnabled) {
            vibratePattern(
                timings = longArrayOf(0, 35, 55, 45),
                amplitudes = intArrayOf(0, 175, 0, 230),
            )
        }
        if (tonesEnabled) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 120) }
        }
    }

    fun playCountdownTick(secondsLeft: Int, voiceEnabled: Boolean, hapticsEnabled: Boolean, tonesEnabled: Boolean) {
        if (hapticsEnabled) {
            vibrateOneShot(durationMs = 32L, amplitude = 165)
        }
        if (tonesEnabled) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 85) }
        }
        if (voiceEnabled && isTtsReady) {
            lastCueSpokenAtMs = SystemClock.elapsedRealtime()
            textToSpeech?.speak(secondsLeft.toString(), TextToSpeech.QUEUE_FLUSH, null, "cd_$secondsLeft")
        }
    }

    fun playCaptureConfirmation(spokenMessage: String, voiceEnabled: Boolean, hapticsEnabled: Boolean, tonesEnabled: Boolean) {
        if (hapticsEnabled) {
            vibratePattern(
                timings = longArrayOf(0, 60, 40, 85),
                amplitudes = intArrayOf(0, 220, 0, 255),
            )
        }
        if (tonesEnabled) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 160) }
        }
        announcePriority(spokenMessage, voiceEnabled)
    }

    fun playRecordingStartCue(
        spokenMessage: String,
        voiceEnabled: Boolean,
        hapticsEnabled: Boolean,
        tonesEnabled: Boolean,
    ) {
        if (hapticsEnabled) {
            vibratePattern(
                timings = longArrayOf(0, 45, 50, 75),
                amplitudes = intArrayOf(0, 190, 0, 240),
            )
        }
        if (tonesEnabled) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 110) }
        }
        if (voiceEnabled) {
            announcePriority(spokenMessage, true)
        }
    }

    fun playRecordingPauseToggleCue(hapticsEnabled: Boolean) {
        if (hapticsEnabled) {
            vibrateOneShot(durationMs = 35L, amplitude = 150)
        }
    }

    fun stopSpeaking() {
        textToSpeech?.stop()
    }

    fun release() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsReady = false
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amp = if (v.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
            v.vibrate(VibrationEffect.createOneShot(durationMs, amp))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(durationMs)
        }
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(timings, -1)
        }
    }
}
